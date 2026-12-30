package com.fares.glass.sys

import com.fares.glass.ui.FocusMode
import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.fares.glass.ui.Features

/** One message shown on the TV of the living-room wallpaper. */
class Notice(
    val id: String,
    val pkg: String,
    val app: String,
    val title: String,
    val text: String,
    val icon: ImageBitmap?,
    val postedAt: Long,
    /** How long it stays on the TV. */
    val ttlMs: Long,
    /** The "Glass has an update" message (tapping it opens the update card). */
    val isUpdate: Boolean = false,
)

/**
 * The notifications the TV screen of the living-room wallpaper shows when there are no lyrics on it: the ones the
 * system gets from other apps (through the notification access Glass already has for the music card) and the
 * "Glass has an update" message. Ongoing ones (downloads, music players, services), group headers and the silent
 * ones are skipped. A message leaves the TV by itself after a while.
 */
object Notices {
    const val SYSTEM_TTL_MS = 20_000L
    const val UPDATE_TTL_MS = 90_000L

    val items = mutableStateListOf<Notice>()

    /** True while lyrics are on the TV: the messages wait until they are gone. */
    var lyricsShowing by mutableStateOf(false)

    private val main = Handler(Looper.getMainLooper())

    /** Everything that arrived, newest first, for the list beside Control Center. */
    val log = mutableStateListOf<Notice>()

    private const val LOG_TTL_MS = 5 * 60_000L

    fun post(n: Notice, onTv: Boolean = true) {
        main.post {
            log.removeAll { it.id == n.id }
            log.add(0, n)
            // Leaves the list by itself after five minutes. An update to the same id starts over.
            // In Focus mode it waits in the list until Focus is turned off.
            if (!FocusMode.on) main.postDelayed({ if (!FocusMode.on) log.removeAll { it === n } }, LOG_TTL_MS)
            while (log.size > 20) log.removeAt(log.size - 1)
            if (!onTv || FocusMode.on) return@post
            items.removeAll { it.id == n.id }
            items.add(0, n)
            while (items.size > 6) items.removeAt(items.size - 1)
        }
    }

    fun focusChanged(on: Boolean) {
        main.post {
            if (on) items.clear()
            else log.toList().forEach { n -> main.postDelayed({ if (!FocusMode.on) log.removeAll { it === n } }, LOG_TTL_MS) }
        }
    }

    fun remove(id: String) {
        main.post { items.removeAll { it.id == id } }
    }

    /** Called about once a second by the TV (main thread). */
    fun prune(now: Long) {
        items.removeAll { now >= it.postedAt + it.ttlMs }
    }

    fun fromSystem(context: Context, sbn: StatusBarNotification) {
        if (sbn.packageName == context.packageName) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (n.priority <= Notification.PRIORITY_MIN) return
        when (n.category) {
            Notification.CATEGORY_TRANSPORT, Notification.CATEGORY_PROGRESS, Notification.CATEGORY_SERVICE,
            Notification.CATEGORY_SYSTEM, Notification.CATEGORY_STATUS -> return
        }
        val e = n.extras ?: return
        val title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val text = (e.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: e.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString().orEmpty().trim()
        if (title.isEmpty() && text.isEmpty()) return
        val pm = context.packageManager
        val app = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(sbn.packageName, 0)).toString() }
            .getOrDefault(sbn.packageName)
        post(
            Notice(
                id = sbn.key ?: (sbn.packageName + sbn.id),
                pkg = sbn.packageName,
                app = app,
                title = title,
                text = text,
                icon = iconOf(context, sbn.packageName),
                postedAt = System.currentTimeMillis(),
                ttlMs = SYSTEM_TTL_MS,
            ),
            onTv = Features.tvNotices,
        )
    }

    /** "Glass x.y.z is ready": shown on the TV (tap it to open the update card). */
    fun postUpdate(context: Context, version: String, note: String?) {
        if (!Features.tvNotices) return
        post(
            Notice(
                id = "glass-update",
                pkg = context.packageName,
                app = "Glass",
                title = "Update ready: Glass $version",
                text = note ?: "Tap to see what is new and install it.",
                icon = iconOf(context, context.packageName),
                postedAt = System.currentTimeMillis(),
                ttlMs = UPDATE_TTL_MS,
                isUpdate = true,
            ),
        )
    }

    private fun iconOf(context: Context, pkg: String): ImageBitmap? = runCatching {
        val d: Drawable = context.packageManager.getApplicationIcon(pkg)
        val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, 96, 96)
        d.draw(Canvas(bmp))
        bmp.asImageBitmap()
    }.getOrNull()
}
