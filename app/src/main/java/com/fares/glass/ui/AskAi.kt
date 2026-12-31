package com.fares.glass.ui

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.text.InputType
import android.view.KeyEvent
import android.widget.EditText
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fares.glass.data.AppEntry
import com.fares.glass.data.AppRepository
import com.fares.glass.sys.AdbController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Ask AI: a Gemini question box under the icon bar, with no panel, only a soft shadow. Off until switched on. */
object AskAi {
    private const val MODEL = "gemini-3.5-flash-lite"

    /** Shows the tile on the icon bar. */
    var on by mutableStateOf(false); private set
    var open by mutableStateOf(false)
    var hasKey by mutableStateOf(false); private set

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("glass_ask_ai", Context.MODE_PRIVATE)

    fun load(c: Context) {
        on = prefs(c).getBoolean("on", false)
        hasKey = !prefs(c).getString("key", "").isNullOrEmpty()
    }

    fun toggle(c: Context) {
        on = !on
        if (!on) open = false
        prefs(c).edit().putBoolean("on", on).apply()
    }

    /** The key stays on this TV. It is never part of the code. */
    fun editKey(c: Context) {
        val input = EditText(c).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine()
            setText(prefs(c).getString("key", ""))
        }
        android.app.AlertDialog.Builder(c, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Gemini API key (from aistudio.google.com)")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val key = input.text.toString().trim()
                prefs(c).edit().putString("key", key).apply()
                hasKey = key.isNotEmpty()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private class Reply(val text: String, val call: String?, val args: JSONObject)

    private fun tool(name: String, about: String, params: Map<String, String>) = JSONObject()
        .put("name", name).put("description", about)
        .put("parameters", JSONObject().put("type", "object")
            .put("properties", JSONObject().apply { params.forEach { (k, v) -> put(k, JSONObject().put("type", "string").put("description", v)) } })
            .put("required", JSONArray(params.keys)))

    private val featureNames = "verse, music, lyrics, weather, clock, greeting, rain, liquid glass, wallpaper blur"

    private fun send(key: String, question: String, apps: List<String>): Reply {
        val tools = JSONArray()
            .put(tool("open_app", "Open an installed app", mapOf("name" to "The app name, exactly as installed")))
            .put(tool("set_feature", "Turn a launcher feature on or off", mapOf("feature" to "One of: $featureNames", "state" to "on or off")))
            .put(tool("force_stop_app", "Force stop an installed app. The launcher asks the person to confirm",
                mapOf("name" to "The app name, exactly as installed")))
            .put(tool("set_volume", "Change the TV volume", mapOf("change" to "up, down or mute")))
        val rules = "You are the assistant of a TV launcher. Answer in at most 45 words, plain text. " +
            "Use a function when the person asks you to do something. Installed apps: ${apps.joinToString(", ")}"
        fun parts(text: String) = JSONArray().put(JSONObject().put("text", text))
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", parts(rules)))
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts(question))))
            .put("tools", JSONArray().put(JSONObject().put("functionDeclarations", tools)))

        val link = URL("https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent").openConnection() as HttpURLConnection
        link.connectTimeout = 10_000
        link.readTimeout = 30_000
        link.requestMethod = "POST"
        link.doOutput = true
        link.setRequestProperty("Content-Type", "application/json")
        link.setRequestProperty("x-goog-api-key", key)
        link.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = link.responseCode
        if (code !in 200..299) return Reply(
            when (code) {
                400, 401, 403 -> "Gemini refused the request. Check your API key in Settings."
                429 -> "The Gemini limit is used up. Try again later."
                else -> "Gemini error $code."
            }, null, JSONObject())

        val answer = JSONObject(link.inputStream.bufferedReader().use { it.readText() })
        val list = answer.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
        var text = ""
        for (i in 0 until list.length()) {
            val part = list.getJSONObject(i)
            part.optJSONObject("functionCall")?.let { return Reply("", it.optString("name"), it.optJSONObject("args") ?: JSONObject()) }
            if (!part.optBoolean("thought")) text += part.optString("text")
        }
        return Reply(text.trim().ifEmpty { "I didn't get an answer. Try again." }, null, JSONObject())
    }

    private fun setFeature(c: Context, repo: AppRepository, feature: String, want: Boolean): String {
        val locked = HeroWallpaper.on && feature in listOf("verse", "music", "lyrics", "clock", "greeting")
        if (locked) return "That is locked while the hero wallpaper is on."
        if (feature == "weather" && DepthSettingsOn()) return "Simple mode shows the weather under the clock."
        when (feature) {
            "verse" -> if (Features.verse != want) Features.toggleVerse()
            "music" -> if (Features.music != want) Features.toggleMusic()
            "lyrics" -> if (Features.lyrics != want) Features.toggleLyrics()
            "weather" -> if (Features.weather != want) Features.toggleWeather()
            "clock" -> if (Features.clock != want) Features.toggleClock()
            "greeting" -> if (Greeting.on != want) Greeting.toggle(c)
            "rain" -> if ((RainSettings.level > 0) != want) RainSettings.toggle()
            "liquid glass" -> if (TileGlass.reduce == want) TileGlass.toggleReduce(c)
            "wallpaper blur" -> if (TileGlass.wallpaperBlur != want) TileGlass.toggleWallpaperBlur(c)
            else -> return "I can't change that one yet."
        }
        return "Turned $feature ${if (want) "on" else "off"}."
    }

    /** Asks first. The command is written here; only the package of an installed app goes into it. */
    private fun confirmStop(c: Activity, app: AppEntry, done: (Boolean) -> Unit) {
        var yes = false
        android.app.AlertDialog.Builder(c, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Force stop ${app.label}?")
            .setMessage("It closes right away and unsaved progress is lost.")
            .setPositiveButton("Force stop") { _, _ -> yes = true }
            .setNegativeButton("Cancel", null)
            .setOnDismissListener { done(yes) }
            .show()
    }

    private val packageName = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")

    private fun DepthSettingsOn() = com.fares.glass.gfx.DepthSettings.on

    private fun setVolume(c: Context, change: String): String {
        val audio = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val way = when (change) {
            "up" -> AudioManager.ADJUST_RAISE
            "down" -> AudioManager.ADJUST_LOWER
            else -> AudioManager.ADJUST_TOGGLE_MUTE
        }
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, way, AudioManager.FLAG_SHOW_UI)
        return if (change == "up" || change == "down") "Volume $change." else "Mute switched."
    }

    @Composable
    fun Overlay(repo: AppRepository, onOpenApp: (AppEntry) -> Unit) {
        val context = LocalContext.current
        val keyboard = LocalSoftwareKeyboardController.current
        val field = remember { FocusRequester() }
        val scope = rememberCoroutineScope()
        var typed by remember { mutableStateOf("") }
        var asked by remember { mutableStateOf("") }
        var answer by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        val soft = Shadow(Color.Black, blurRadius = 16f)
        fun style(size: Int, color: Color = Color.White) =
            TextStyle(color, size.sp, fontFamily = Typo.family, textAlign = TextAlign.End, shadow = soft)

        fun ask() {
            val question = typed.trim()
            if (question.isEmpty() || busy) return
            val key = prefs(context).getString("key", "").orEmpty()
            if (key.isEmpty()) { (context as? Activity)?.let { editKey(it) }; return }
            keyboard?.hide()
            asked = question
            typed = ""
            answer = "Thinking\u2026"
            busy = true
            scope.launch {
                val apps = repo.apps.toList()
                val reply = withContext(Dispatchers.IO) {
                    runCatching { send(key, question, apps.map { it.label }) }
                        .getOrElse { Reply("No connection to Gemini.", null, JSONObject()) }
                }
                busy = false
                answer = when (reply.call) {
                    "open_app" -> {
                        val name = reply.args.optString("name")
                        val app = apps.firstOrNull { it.label.equals(name, true) }
                        if (app != null) {
                            open = false
                            onOpenApp(app)
                            "Opening ${app.label}."
                        } else "$name is not installed."
                    }
                    "force_stop_app" -> {
                        val name = reply.args.optString("name")
                        val app = apps.firstOrNull { it.label.equals(name, true) }
                        val activity = context as? Activity
                        when {
                            app == null -> "$name is not installed."
                            app.pkg == context.packageName -> "I can't stop the launcher itself."
                            !packageName.matches(app.pkg) || activity == null -> "I can't stop ${app.label}."
                            else -> {
                                confirmStop(activity, app) { yes ->
                                    if (!yes) answer = "Cancelled."
                                    else scope.launch {
                                        answer = "Stopping ${app.label}\u2026"
                                        val result = AdbController.run(context, "am force-stop ${app.pkg}")
                                        answer = when {
                                            !result.ok -> "ADB isn't connected. Set it up in Settings > Permissions & setup."
                                            result.output == "Done" -> "Stopped ${app.label}."
                                            else -> "Couldn't stop ${app.label}: ${result.output.take(80)}"
                                        }
                                    }
                                }
                                "Waiting for you to confirm."
                            }
                        }
                    }
                    "set_feature" -> setFeature(context, repo, reply.args.optString("feature").lowercase(), reply.args.optString("state") == "on")
                    "set_volume" -> setVolume(context, reply.args.optString("change"))
                    else -> reply.text
                }
            }
        }

        LaunchedEffect(Unit) {
            field.requestFocus()
            if (hasKey) keyboard?.show() else (context as? Activity)?.let { editKey(it) }
        }

        // The shadow is strongest under the icon bar and fades away: no panel and no edge.
        Box(Modifier.fillMaxSize().drawBehind {
            drawRect(Brush.radialGradient(
                0f to Color.Black.copy(alpha = 0.86f), 0.55f to Color.Black.copy(alpha = 0.55f), 1f to Color.Transparent,
                center = Offset(size.width * 0.82f, size.height * 0.34f), radius = size.width * 0.62f))
        }) {
            Column(
                Modifier.align(Alignment.TopEnd).padding(top = 104.dp, end = Metrics.Margin).width(380.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (asked.isNotEmpty()) BasicText(asked, style = style(14, Color(0xFFD7D7DE)))
                if (answer.isNotEmpty()) BasicText(answer, style = style(20).copy(lineHeight = 29.sp), maxLines = 9)
                Box(contentAlignment = Alignment.CenterEnd) {
                    if (typed.isEmpty()) BasicText("Ask anything\u2026", style = style(18, Color(0xFFB8B8C0)))
                    BasicTextField(
                        value = typed,
                        onValueChange = { typed = it },
                        singleLine = true,
                        textStyle = style(18),
                        cursorBrush = SolidColor(Color.White),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { ask() }),
                        modifier = Modifier.width(380.dp).background(Color.Transparent).focusRequester(field)
                            // OK on the remote brings the keyboard back after an answer.
                            .onPreviewKeyEvent {
                                if (it.nativeKeyEvent.keyCode != KeyEvent.KEYCODE_DPAD_CENTER) false
                                else { if (it.nativeKeyEvent.action == KeyEvent.ACTION_UP) keyboard?.show(); true }
                            },
                    )
                }
            }
        }
    }
}
