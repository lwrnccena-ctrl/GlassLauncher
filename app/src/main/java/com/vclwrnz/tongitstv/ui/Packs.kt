package com.vclwrnz.tongitstv.ui

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import kotlin.coroutines.coroutineContext

/**
 * Art packs the player downloads from inside the game (Settings > Downloads), so the APK stays small.
 *
 * The packs live in a public GitHub repo (images only): one release holds manifest.json (name, size and sha256 of every pack) and the zips.
 * A pack is downloaded to a .part file (a dropped connection resumes), checked against its sha256, unpacked into a temporary folder and
 * only then moved to filesDir/packs/<dir>, with a marker file packs/<id>.ok. So a half-finished download never shows up as installed.
 * Only .webp / .png / .jpg files are taken out of a zip. The loaders in Mascot.kt look in filesDir/packs/ first and in assets second.
 */
internal object Packs {
    const val MANIFEST_URL = "https://github.com/lwrnccena-ctrl/vclawrnz-assets/releases/latest/download/manifest.json"

    class Info(val id: String, val dir: String, val title: String, val note: String, val approxMb: Int)

    val LIST = listOf(
        Info("mascot_elisabeth", "mascot", "Elisabeth, all animations", "Her wave, cheer, shy, sleepy and the rest. Her idle and hello are always in the game.", 29),
        Info("mascot_rose", "mascot_rose", "Rose Oriana", "A second mascot with 8 animations. Then switch to her in Display > Mascot.", 10),
    )

    /** Snapshot state: the screens that read these redraw when a pack is installed, deleted or moves on. */
    val installedMap = mutableStateMapOf<String, Boolean>()
    val progress = mutableStateMapOf<String, Float>()      // 0..1 while a pack is being fetched; absent otherwise
    val message = mutableStateMapOf<String, String>()      // the last result, shown under the row

    private val jobs = HashMap<String, Job>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var ready = false

    private fun root(ctx: Context) = File(ctx.filesDir, "packs")

    /** Reads what is installed. Cheap and safe to call from any screen. */
    fun init(ctx: Context) {
        if (ready) return
        ready = true
        for (p in LIST) installedMap[p.id] = File(root(ctx), "${p.id}.ok").isFile && File(root(ctx), p.dir).isDirectory
        // leftovers of a download that was cut off while the app was killed (the .part file is kept on purpose, it resumes)
        root(ctx).listFiles()?.filter { it.isDirectory && it.name.endsWith(".tmp") }?.forEach { it.deleteRecursively() }
    }

    fun installed(id: String): Boolean = installedMap[id] == true

    fun start(ctx: Context, id: String) {
        init(ctx)
        if (jobs[id]?.isActive == true) return
        progress[id] = 0f
        message.remove(id)
        val app = ctx.applicationContext
        jobs[id] = scope.launch {
            try {
                download(app, id)
                installedMap[id] = true
                message[id] = "Installed"
            } catch (e: CancellationException) {
                message[id] = "Canceled. Press to download again, it continues where it stopped"
                throw e
            } catch (e: Exception) {
                message[id] = "Could not download: ${e.message ?: "unknown error"}. Press to try again"
            } finally {
                progress.remove(id)
            }
        }
    }

    fun cancel(id: String) { jobs[id]?.cancel() }

    fun delete(ctx: Context, id: String) {
        init(ctx)
        cancel(id)
        val info = LIST.firstOrNull { it.id == id } ?: return
        File(root(ctx), "$id.ok").delete()
        File(root(ctx), info.dir).deleteRecursively()
        File(root(ctx), ".$id.part").delete()
        installedMap[id] = false
        message.remove(id)
    }

    // ---------------------------------------------------------------- the download itself (runs on a background thread)

    private fun open(url: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 20000
        c.instanceFollowRedirects = true       // GitHub sends the file from another host
        c.setRequestProperty("User-Agent", "TongitsTV")
        return c
    }

    private suspend fun download(ctx: Context, id: String) {
        val info = LIST.first { it.id == id }
        // 1. the manifest
        val mc = open(MANIFEST_URL)
        val manifest = try {
            if (mc.responseCode != 200) throw IOException("the list is not reachable (${mc.responseCode})")
            JSONObject(mc.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
        } finally { mc.disconnect() }
        val base = manifest.getString("base")
        val arr = manifest.getJSONArray("packs")
        var pk: JSONObject? = null
        for (i in 0 until arr.length()) if (arr.getJSONObject(i).getString("id") == id) pk = arr.getJSONObject(i)
        if (pk == null) throw IOException("this pack is not published yet")
        val bytes = pk.getLong("bytes")
        val sha = pk.getString("sha256").lowercase()
        val fileName = pk.getString("file")
        if (fileName.contains('/') || fileName.contains("..")) throw IOException("bad file name")

        val root = root(ctx); root.mkdirs()
        if (root.usableSpace < bytes * 2 + 50_000_000L) throw IOException("not enough free space")
        val part = File(root, ".$id.part")

        // 2. the zip, resuming where a cut connection stopped
        var have = if (part.isFile) part.length() else 0L
        if (have > bytes) { part.delete(); have = 0L }
        if (have < bytes) {
            val c = open(base + fileName)
            try {
                if (have > 0) c.setRequestProperty("Range", "bytes=$have-")
                val code = c.responseCode
                if (code != 200 && code != 206) throw IOException("the server answered $code")
                val append = code == 206
                if (!append) have = 0L
                c.inputStream.use { ins ->
                    FileOutputStream(part, append).use { out ->
                        val buf = ByteArray(64 * 1024)
                        var total = have
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = ins.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            total += n
                            progress[id] = (total.toFloat() / bytes).coerceIn(0f, 1f) * 0.9f
                        }
                    }
                }
            } finally { c.disconnect() }
        }
        if (part.length() != bytes) throw IOException("the download is incomplete")

        // 3. check it is the file that was published
        val md = MessageDigest.getInstance("SHA-256")
        part.inputStream().use { ins ->
            val buf = ByteArray(64 * 1024)
            while (true) { coroutineContext.ensureActive(); val n = ins.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        }
        if (md.digest().joinToString("") { "%02x".format(it) } != sha) { part.delete(); throw IOException("the file is damaged") }
        progress[id] = 0.93f

        // 4. unpack into a temporary folder (pictures only, nothing outside of it), then move it into place
        val tmp = File(root, ".$id.tmp")
        tmp.deleteRecursively(); tmp.mkdirs()
        try {
            val tmpPath = tmp.canonicalPath + File.separator
            ZipInputStream(part.inputStream().buffered()).use { zin ->
                while (true) {
                    coroutineContext.ensureActive()
                    val e = zin.nextEntry ?: break
                    if (e.isDirectory) continue
                    val name = e.name.lowercase()
                    if (!(name.endsWith(".webp") || name.endsWith(".png") || name.endsWith(".jpg"))) continue
                    val out = File(tmp, e.name)
                    if (!out.canonicalPath.startsWith(tmpPath)) throw IOException("the pack has a bad path")
                    out.parentFile?.mkdirs()
                    FileOutputStream(out).use { zin.copyTo(it) }
                }
            }
            progress[id] = 0.98f
            val unpacked = File(tmp, info.dir)
            if (!unpacked.isDirectory || (unpacked.list()?.isEmpty() != false)) throw IOException("the pack is empty")
            val target = File(root, info.dir)
            File(root, "$id.ok").delete()
            target.deleteRecursively()
            if (!unpacked.renameTo(target)) throw IOException("could not install the pack")
            File(root, "$id.ok").writeText("ok")
        } finally {
            tmp.deleteRecursively()
        }
        part.delete()
    }
}
