package com.vclwrnz.tongitstv.audio

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import com.vclwrnz.tongitstv.game.GameSettings
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.Locale

/**
 * Speaks the opponents' lines out loud in Tagalog or English (Android's built-in text-to-speech).
 * Each line is spoken in the language it is written in. Each character gets their own installed TTS voice
 * (different voices are spread across the cast), plus their own pitch and speed on top.
 * If the TV has no Tagalog voice installed, Tagalog lines fall back to English
 * (install "Filipino" in Settings > Device Preferences > Text-to-speech to get it).
 */
object Speech {
    @Volatile var enabled = true
    private var tts: TextToSpeech? = null
    @Volatile private var ready = false
    private var tagalog: Locale? = null
    private var english: Locale = Locale.US
    private var current: Locale? = null
    private var pending: Triple<String, String, Boolean>? = null   // asked for before the engine finished starting

    /** pitch, speed per character name. Women high, men low, with wide gaps so no two sound alike. */
    private val voices = mapOf(
        "Merly" to (1.20f to 0.95f), "Carlos" to (0.80f to 0.92f), "Lwrnz" to (1.00f to 1.15f),
        "Magda" to (1.60f to 1.15f), "Mizche" to (1.40f to 1.00f), "Kaylot" to (1.50f to 1.25f),
        "Bogsie" to (1.05f to 0.80f), "Dante" to (0.60f to 0.85f), "Jolo" to (0.90f to 1.25f),
        "Vic" to (0.75f to 1.02f), "Tonyo" to (0.68f to 1.12f), "Lea" to (1.30f to 1.05f),
    )

    /**
     * Characters ranked by pitch. Rank n gets voice n of the installed voices, so characters who sound
     * close in pitch never share a voice, and anyone sharing one is far apart in pitch.
     */
    private val rank: Map<String, Int> = voices.entries.sortedBy { it.value.first }.mapIndexed { i, e -> e.key to i }.toMap()

    private var enVoices: List<Voice> = emptyList()
    private var tlVoices: List<Voice> = emptyList()
    private var currentVoice: String? = null
    private val live: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()   // lines queued or playing

    private val tagalogWords = setOf(
        "akin", "ako", "ikaw", "ka", "mo", "ko", "ang", "ng", "sa", "na", "naman", "lang", "ba", "po", "ay",
        "salamat", "ayan", "baba", "dagdag", "sakto", "hala", "nasapaw", "sapaw", "laban", "tayo", "kaya",
        "panalo", "aray", "sayang", "hirap", "nito", "sana", "swertihin", "anak", "naku", "hay", "bawi",
        "tatay", "nanay", "kumain", "diskarte", "yan", "'yan", "iyan", "kinakabahan", "nag-iisip", "kaba",
        "naamoy", "bluff", "tara", "bata", "sige", "pustahan", "pasensya", "pre", "bilis", "kalye", "ng",
        "easy", "charot", "wait", "tama", "mali", "iho", "ibang", "ko'to", "'to", "to", "ito", "hindi", "oo",
    )
    private val tagalogOnly = setOf(
        "akin", "salamat", "ayan", "baba", "dagdag", "sakto", "hala", "nasapaw", "laban", "tayo", "panalo",
        "aray", "sayang", "hirap", "nito", "sana", "swertihin", "anak", "naku", "hay", "bawi", "tatay", "nanay",
        "kumain", "diskarte", "kinakabahan", "nag-iisip", "kaba", "naamoy", "tara", "sige", "pustahan",
        "pasensya", "pre", "bilis", "kalye", "charot", "iho", "naman", "ko", "mo", "ka", "ang", "ba", "lang", "ako", "ikaw",
        "ano", "kaya", "'to", "ito", "yan", "'yan", "iyan", "yun", "yung", "hindi", "oo", "mali", "tama", "na", "sa", "ng", "ay", "po",
        "mga", "ayoko", "gusto", "talaga", "bakit", "paano", "sino", "saan", "kailan", "ngayon", "dito", "doon", "muna", "din", "rin",
        "nga", "daw", "raw", "eh", "ewan", "grabe", "pwede", "puwede", "wala", "kasi", "pero", "tapos", "lahat", "siya", "kami", "kayo",
        "sila", "ganito", "ganyan", "ganun", "ganon", "talo", "lamang", "atin", "natin", "namin", "niyo", "nyo", "mo'", "dapat",
    )

    fun init(ctx: Context) {
        if (tts != null) return
        tts = TextToSpeech(ctx.applicationContext) { status ->
            val t = tts
            if (status != TextToSpeech.SUCCESS || t == null) return@TextToSpeech
            tagalog = listOf(Locale("fil", "PH"), Locale("tl", "PH"), Locale("fil"), Locale("tl"))
                .firstOrNull { ok(t.isLanguageAvailable(it)) }
            english = listOf(Locale.US, Locale.ENGLISH).firstOrNull { ok(t.isLanguageAvailable(it)) } ?: Locale.getDefault()
            enVoices = voicePool(t, setOf("en"))
            tlVoices = voicePool(t, setOf("fil", "tl"))
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) { if (id != null) live.remove(id) }
                @Deprecated("Deprecated in Java") override fun onError(id: String?) { if (id != null) live.remove(id) }
                override fun onError(id: String?, errorCode: Int) { if (id != null) live.remove(id) }
                override fun onStop(id: String?, interrupted: Boolean) { if (id != null) live.remove(id) }
            })
            ready = true
            pending?.let { (who, text, _) -> pending = null; play(who, text) }
        }
    }

    /** The usable installed voices for these languages, in a stable order (offline ones first when there are enough). */
    private fun voicePool(t: TextToSpeech, langs: Set<String>): List<Voice> {
        val all = try { t.voices?.toList() ?: emptyList() } catch (_: Exception) { emptyList() }
        val installed = all.filter {
            it.locale.language in langs && !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
        }
        val offline = installed.filter { !it.isNetworkConnectionRequired }
        return (if (offline.size >= 3) offline else installed).sortedBy { it.name }
    }

    private fun ok(r: Int) = r == TextToSpeech.LANG_AVAILABLE || r == TextToSpeech.LANG_COUNTRY_AVAILABLE || r == TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE

    /** True when the line is Tagalog (or Taglish): it has Tagalog words in it. */
    private fun isTagalog(text: String): Boolean {
        val words = text.lowercase(Locale.ROOT).replace('\u2019', '\'').split(Regex("[^\\p{L}'-]+")).filter { it.isNotBlank() }
        return words.any { it in tagalogOnly }
    }

    /**
     * How long a line waits before it is spoken. The opponents' actions come ~1 s apart (meld, then sapaw, then sapaw...),
     * each with its own line. If a newer line arrives within this time the older one is dropped without being said,
     * so only the LAST line of a burst is spoken, and it is spoken in full instead of being cut off.
     */
    private const val WAIT_MS = 1300L
    private val handler = Handler(Looper.getMainLooper())
    private var queuedLine: Pair<String, String>? = null
    private val sayNow = Runnable {
        val l = queuedLine ?: return@Runnable
        queuedLine = null
        if (enabled) play(l.first, l.second)
    }

    /** Say [text] in [who]'s voice (after a short wait, see WAIT_MS). Emoji are dropped. A newer line replaces this one. */
    fun speak(who: String, text: String, flush: Boolean = true) {
        if (!enabled) return
        val clean = text.replace(Regex("[^\\p{L}\\p{N}\\p{P}\\s]"), "").replace(Regex("\\s+"), " ").trim()
        if (clean.isEmpty()) return
        queuedLine = who to clean
        handler.removeCallbacks(sayNow)
        handler.postDelayed(sayNow, WAIT_MS)
    }

    private fun play(who: String, clean: String) {
        val t = tts
        if (t == null || !ready) { pending = Triple(who, clean, true); return }
        val tl = tagalog != null   // every line is Tagalog now; without an installed Tagalog voice they fall back to English
        val pool = if (tl) tlVoices else enVoices
        val voice = if (pool.isEmpty()) null else pool[(rank[who] ?: 0) % pool.size]
        var set = false
        if (voice != null) {
            if (currentVoice == voice.name) set = true
            else if (t.setVoice(voice) == TextToSpeech.SUCCESS) { currentVoice = voice.name; current = null; set = true }
        }
        if (!set) {   // no per-voice choice available: just pick the language
            val loc = if (tl) tagalog!! else english
            if (current != loc || currentVoice != null) { t.language = loc; current = loc; currentVoice = null }
        }
        val (pitch, rate) = voices[who] ?: (1.0f to 1.0f)
        t.setPitch(pitch)
        t.setSpeechRate(rate)
        // Only the newest line is spoken: a new line replaces any line still queued or playing.
        val prm = android.os.Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, GameSettings.masterVolume) }
        t.speak(clean, TextToSpeech.QUEUE_FLUSH, prm, "tongits-${System.nanoTime()}")
    }

    fun stop() { handler.removeCallbacks(sayNow); queuedLine = null; live.clear(); tts?.stop() }

    fun shutdown() {
        handler.removeCallbacks(sayNow); queuedLine = null; live.clear(); tts?.stop(); tts?.shutdown(); tts = null; ready = false; current = null; currentVoice = null
    }
}
