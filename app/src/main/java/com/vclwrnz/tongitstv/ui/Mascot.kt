package com.vclwrnz.tongitstv.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.InputStream
import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.vclwrnz.tongitstv.audio.SoundFx
import com.vclwrnz.tongitstv.game.GameSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * The menu mascot: Elisabeth, rendered straight from her FBX: her own skeleton, skin weights, face shapes and toon textures.
 *
 * What the clips are (assets/mascot/<clip>_NN.webp, 30 fps, one picture per frame, each rendered, not interpolated; every clip's pictures are
 * trimmed to the part of the 840 x 600 frame she actually uses, see CROPS):
 *   idle_a, idle_b   she breathes, shifts her weight, blinks; her hair and skirt swing by spring physics (they loop and alternate)
 *   wave, cheer, shy, think, surprised, happy, wink, peace, annoyed   real arm poses (two-bone IK on her arm bones), hand poses on her
 *                    finger bones, and her own face shapes (eyes, brows, blush); the hair and skirt follow her movement
 *   hello, lets_play, how_is_your_day, welcome_back, good_luck, nice_to_meet_you   she talks: her own A E I O U mouth shapes
 *                    in time with the words, plus a gesture. The mouth is hidden in every other clip, so it fades in and out with the 0.2 s dissolve.
 *   sleepy, petted   loops: eyes closing and nodding off / a head pat (eyes smiling shut, leaning in)
 * Her mouth is hidden in every clip except the talking ones (its lips are drawn in plain skin colour there). Nothing is drawn on top of her pictures: the hearts, notes, "!" and so on
 * are separate little effects around her.
 *
 * How she is used: she stands in the free left half of the menu pages (home, Choose Mode, online), behind the bottom bar: the frame ends
 * at her waist, exactly on the gold line (y = 975). One composable placed once in TableScreen, so the pages slide without restarting her.
 *   - she idles; every 8-14 s she does something by herself;
 *   - tap her: a random reaction; tap quickly many times: she gets annoyed;
 *   - hold her (or stroke her by dragging): she is petted, until you let go;
 *   - a playing-card speech bubble shows the words of each talking clip (two ready pictures, see drawBubble), tilted a little, with a trail
 *     of dots to her; the words are wiped in while she says them;
 *   - say hello when she appears (welcome back when the menu returns after a game); pick a tile: she cheers or says let's play; leave her alone for a minute: she falls asleep and wakes up startled.
 * Clips cross-fade into each other; on a 60 Hz screen the 30 fps pictures are also blended frame to frame, so the motion looks smooth.
 *
 * Keeping the GPU calm (nothing is animated live: she is pictures, so the work is decoding them and getting them onto the GPU):
 *   - pictures are decoded on background threads straight into GPU (hardware) bitmaps, so the drawing thread never uploads a texture;
 *   - only a small window of frames around the playhead is kept, and the start of the clip that plays next is decoded ahead of time;
 *   - the empty space around her is trimmed away (about 40% fewer pixels);
 *   - the same 30 fps set is used for every graphics mode; low graphics just skips the effects and the frame-to-frame blending, and she
 *     still reacts to taps, pats and picks.
 */

/** Where she stands (1920 x 1080 page space). The picture is 840 x 600 and is shown 880 wide. */
internal const val MASCOT_W = 880f
internal const val MASCOT_H = MASCOT_W * 600f / 840f
internal const val MASCOT_X = 415f - MASCOT_W / 2f
internal const val MASCOT_FLOOR = 975f                     // the gold line at the top of the bottom bar: the picture ends here
internal const val MASCOT_Y = MASCOT_FLOOR - MASCOT_H

private const val FPS = 30f
private const val AHEAD = 12          // frames kept decoded in front of the playhead (0.4 s)
private const val FW = 840f           // picture size in pixels
private const val FH = 600f
private const val FADE = 0.2f         // seconds of cross-fade between clips

private val CLIPS = mapOf(
    "idle_a" to 150, "idle_b" to 150, "wave" to 86, "cheer" to 57, "shy" to 90, "think" to 90, "surprised" to 60,
    "happy" to 81, "wink" to 72, "peace" to 75, "sleepy" to 120, "annoyed" to 75, "petted" to 120,
    "hello" to 63, "lets_play" to 63, "how_is_your_day" to 90, "welcome_back" to 75, "good_luck" to 63, "nice_to_meet_you" to 87,
)
/** Where each clip's trimmed pictures sit in the 840 x 600 frame: x, y, width, height (pixels, all even). */
private val CROPS = mapOf(
    "idle_a" to intArrayOf(102, 144, 634, 456),
    "idle_b" to intArrayOf(102, 144, 634, 456),
    "wave" to intArrayOf(100, 12, 702, 588),
    "cheer" to intArrayOf(114, 0, 630, 600),
    "shy" to intArrayOf(0, 142, 734, 458),
    "think" to intArrayOf(110, 146, 662, 454),
    "surprised" to intArrayOf(106, 146, 660, 454),
    "happy" to intArrayOf(38, 130, 702, 470),
    "wink" to intArrayOf(10, 146, 726, 454),
    "peace" to intArrayOf(38, 146, 702, 454),
    "sleepy" to intArrayOf(82, 142, 712, 458),
    "annoyed" to intArrayOf(110, 146, 680, 454),
    "petted" to intArrayOf(124, 144, 716, 456),
    "hello" to intArrayOf(118, 146, 686, 454),
    "lets_play" to intArrayOf(72, 142, 662, 458),
    "how_is_your_day" to intArrayOf(104, 146, 708, 454),
    "welcome_back" to intArrayOf(74, 142, 702, 458),
    "good_luck" to intArrayOf(114, 144, 656, 456),
    "nice_to_meet_you" to intArrayOf(72, 144, 726, 456),
)
private val LOOPING = setOf("idle_a", "idle_b", "sleepy", "petted")
private val REACTIONS = listOf(
    "wave", "cheer", "shy", "think", "surprised", "happy", "wink", "peace",
    "hello", "lets_play", "how_is_your_day", "good_luck", "nice_to_meet_you",   // she talks: her mouth shapes in time with the words, and her voice plays (res/raw/voice_<clip>.ogg)
)
// When she speaks in each talking clip (seconds into the clip): the words are revealed between the first two times, the card goes away at the third.
private val TALK_TIME = mapOf(
    "hello" to floatArrayOf(0.35f, 1.25f, 1.95f), "lets_play" to floatArrayOf(0.35f, 1.5f, 2.05f), "how_is_your_day" to floatArrayOf(0.3f, 1.4f, 2.5f),
    "welcome_back" to floatArrayOf(0.35f, 1.3f, 2.3f), "good_luck" to floatArrayOf(0.35f, 1.5f, 2.05f), "nice_to_meet_you" to floatArrayOf(0.35f, 1.55f, 2.6f),
)
// The clips that have a voice file (res/raw/voice_<clip>.ogg). Her voice starts at the first time of TALK_TIME, together with the words of the card.
private val VOICED = setOf("hello", "lets_play", "how_is_your_day", "welcome_back", "good_luck", "nice_to_meet_you")

/** One mascot: her clips (frame counts), where the trimmed pictures sit in the 840 x 600 frame, and how she behaves. [dir] is the folder in assets. */
internal class MascotSet(
    val id: String, val label: String, val dir: String, val fps: Float, val clips: Map<String, Int>, val crops: Map<String, IntArray>,
    val looping: Set<String>, val reactions: List<String>, val talk: Map<String, FloatArray>, val voiced: Set<String>,
    val fallback: Map<String, String>,      // a clip she does not have -> the one she plays instead
    val pack: String,                       // the id of her download pack (Packs.LIST)
    val starter: Set<String>,               // the clips that are inside the APK, so she is there before any download
)

private val ELISABETH = MascotSet("elisabeth", "ELISABETH", "mascot", FPS, CLIPS, CROPS, LOOPING, REACTIONS, TALK_TIME, VOICED, emptyMap(), "mascot_elisabeth", setOf("idle_a", "hello"))

/** Rose Oriana: a smaller set at 20 fps (the frames are blended, so it still looks smooth). She has no sleepy / petted / surprised / annoyed clips. */
private val ROSE = MascotSet(
    "rose", "ROSE", "mascot_rose", 20f,
    mapOf("idle_a" to 60, "idle_b" to 60, "wave" to 57, "happy" to 54, "shy" to 60, "think" to 60, "hello" to 42, "good_luck" to 42),
    mapOf(
    "idle_a" to intArrayOf(132, 78, 576, 522),
    "idle_b" to intArrayOf(132, 78, 576, 522),
    "wave" to intArrayOf(134, 38, 642, 562),
    "happy" to intArrayOf(60, 66, 644, 534),
    "shy" to intArrayOf(60, 76, 648, 524),
    "think" to intArrayOf(136, 78, 586, 522),
    "hello" to intArrayOf(136, 78, 644, 522),
    "good_luck" to intArrayOf(134, 78, 612, 522),
    ),
    setOf("idle_a", "idle_b"),
    listOf("wave", "happy", "shy", "think", "hello", "good_luck"),
    mapOf("hello" to floatArrayOf(0.35f, 1.25f, 1.95f), "good_luck" to floatArrayOf(0.35f, 1.5f, 2.05f)),
    setOf("hello", "good_luck"),
    mapOf(
        "cheer" to "happy", "lets_play" to "good_luck", "welcome_back" to "hello", "how_is_your_day" to "hello", "nice_to_meet_you" to "hello",
        "surprised" to "shy", "annoyed" to "shy", "petted" to "happy", "wink" to "happy", "peace" to "happy",
    ),
    "mascot_rose", emptySet(),
)

internal val MASCOT_SETS = listOf(ELISABETH, ROSE)
/** A mascot can stand there when some of her clips are in the APK (the starter) or her pack is downloaded. */
internal fun mascotAvailable(ms: MascotSet): Boolean = ms.starter.isNotEmpty() || Packs.installed(ms.pack)
internal fun mascotSet(id: String): MascotSet = MASCOT_SETS.firstOrNull { it.id == id && mascotAvailable(it) } ?: ELISABETH
/** The clips of this mascot that are on the device right now: only the starter ones until her pack is downloaded. */
internal fun mascotClips(ms: MascotSet): Map<String, Int> = if (Packs.installed(ms.pack)) ms.clips else ms.clips.filterKeys { it in ms.starter }

private var greeted = false      // she says hello the first time she appears, welcome back after that
private val FX_NAMES = listOf(
    "fx_heart", "fx_note", "fx_exclaim", "fx_drop", "fx_z", "fx_anger", "fx_question", "fx_star",
    "bubble_card", "bubble_text_hello", "bubble_text_lets_play", "bubble_text_how_is_your_day", "bubble_text_welcome_back",
    "bubble_text_good_luck", "bubble_text_nice_to_meet_you",
)

/** Ways the rest of the menu talks to her. Safe to call from anywhere. */
internal object MascotCue {
    internal val queue = ConcurrentLinkedQueue<Int>()   // 1 picked a tile, 2 tapped, 3 hold (head pat), 4 released, 5 drag started, 6 drag ended
    /** How far she is being pulled sideways by a drag, -1..1 (she leans a little and springs back). */
    @Volatile internal var lean = 0f
    /** A tile was picked: she cheers. */
    fun pick() { queue.add(1) }
    /** She was tapped. */
    fun tap() { queue.add(2) }
    internal fun hold() { queue.add(3) }
    internal fun release() { queue.add(4) }
    internal fun dragStart() { queue.add(5) }
    internal fun dragEnd() { queue.add(6) }
    internal fun greet() { queue.add(7) }
    internal fun drag(dx: Float) { lean = (lean + dx * 0.6f).coerceIn(-1f, 1f) }
}

private val frameCache = ConcurrentHashMap<String, ImageBitmap>()
private val fxCache = ConcurrentHashMap<String, ImageBitmap>()

private fun frameKey(ms: MascotSet, clip: String, i: Int): String = "${ms.dir}/%s_%02d.webp".format(clip, i)

/** A picture of a downloaded pack (filesDir/packs/<path>) if it is there, else the one inside the APK. */
private fun openPicture(ctx: Context, path: String): InputStream {
    val f = File(ctx.filesDir, "packs/$path")
    return if (f.isFile) f.inputStream() else ctx.assets.open(path)
}

/** Decodes a picture straight into GPU memory (a hardware bitmap) where the device allows it, so drawing it never stalls on an upload. */
private fun decodePicture(ctx: Context, path: String): ImageBitmap? {
    try {
        openPicture(ctx, path).use { st ->
            val o = BitmapFactory.Options()
            if (Build.VERSION.SDK_INT >= 26) o.inPreferredConfig = Bitmap.Config.HARDWARE
            val b = BitmapFactory.decodeStream(st, null, o)
            if (b != null) return b.asImageBitmap()
        }
    } catch (_: Throwable) { }
    return try { openPicture(ctx, path).use { BitmapFactory.decodeStream(it)?.asImageBitmap() } } catch (_: Throwable) { null }
}

private fun loadFrame(ctx: Context, ms: MascotSet, clip: String, i: Int) {
    val k = frameKey(ms, clip, i)
    if (frameCache.containsKey(k)) return
    val bmp = decodePicture(ctx, k) ?: return
    frameCache[k] = bmp
}

private fun loadFx(ctx: Context) {
    for (n in FX_NAMES) {
        if (fxCache.containsKey(n)) continue
        val b = decodePicture(ctx, "mascot_fx/$n.png")
        if (b != null) fxCache[n] = b
    }
}

/**
 * The mascot. (x, y) is the top-left of her picture, [scale] 1 = 880 design units wide. [visible] fades her in and out; while she is
 * fully hidden nothing is decoded or animated (the decoded frames stay in memory, so she is instantly there when she comes back).
 */
@Composable
internal fun AnimeMascot(x: Float = MASCOT_X, y: Float = MASCOT_Y, scale: Float = 1f, visible: Boolean = true) {
    val fade = animateFloatAsState(if (visible) 1f else 0f, tween(380, easing = FastOutSlowInEasing), label = "mascotFade")
    if (!visible && fade.value <= 0.001f) return
    val ctx = LocalContext.current
    val low = GameSettings.lowGraphics
    val lo = false                                            // one 30 fps set for every graphics mode (kept as a flag in the helpers)
    val ms = mascotSet(GameSettings.mascot)                  // which mascot stands here (Settings > Display)
    Packs.init(ctx)
    val have = mascotClips(ms)                                // her clips on this device (the starter ones until her pack is downloaded)
    val fps = ms.fps
    val aheadN = AHEAD
    fun cnt(clip: String): Int { val n = have[clip] ?: ms.clips[clip] ?: 1; return if (lo) (n + 1) / 2 else n }
    val clipName = remember { mutableStateOf("idle_a") }     // the clip being played
    val pos = remember { mutableStateOf(0f) }                // frame position in that clip
    val fromClip = remember { mutableStateOf("") }           // the clip we are cross-fading out of, and where it stopped
    val fromFrame = remember { mutableStateOf(0) }
    val fromA = remember { mutableStateOf(0f) }              // how much of the old clip is still visible (1 -> 0)
    val spark = remember { mutableStateOf(0f) }
    val held = remember { arrayOfNulls<ImageBitmap>(1) }
    val heldClip = remember { arrayOf("idle_a") }
    val leanState = remember { mutableStateOf(0f) }

    // Decoder: keeps the next few frames of the playing clip ready (and the first frames of whatever comes next).
    LaunchedEffect(low, ms.id, have.size) {
        if (!low) withContext(Dispatchers.Default) { loadFx(ctx) }
        while (true) {
            val c = clipName.value
            val n = cnt(c)
            val p = pos.value.toInt().coerceIn(0, n - 1)
            val fc = fromClip.value
            val ff = fromFrame.value
            withContext(Dispatchers.Default) {
                val keep = HashSet<String>()
                val todo = ArrayList<Int>()
                for (d in 0..aheadN) {
                    val i = if (ms.looping.contains(c)) (p + d) % n else min(p + d, n - 1)
                    keep.add(frameKey(ms, c, i))
                    if (!frameCache.containsKey(frameKey(ms, c, i))) todo.add(i)
                }
                // decode the missing ones on several threads at once, so 60 frames a second are easy to keep up with
                coroutineScope { todo.map { i -> async { loadFrame(ctx, ms, c, i) } }.awaitAll() }
                if (fc.isNotEmpty()) keep.add(frameKey(ms, fc, ff))
                // idle clips loop into each other: have the start of the other one ready
                if (c.startsWith("idle") && p >= n - aheadN - 2) {
                    val o = if (c == "idle_a" && have.containsKey("idle_b")) "idle_b" else "idle_a"
                    for (i in 0..3) { loadFrame(ctx, ms, o, i); keep.add(frameKey(ms, o, i)) }
                }
                if (frameCache.size > 2 * aheadN + 8) {
                    val drop = frameCache.keys.filter { it !in keep }
                    for (k in drop) frameCache.remove(k)
                }
            }
            delay(12)
        }
    }

    // Leaving the menu (a game starts) silences her.
    DisposableEffect(Unit) { onDispose { SoundFx.stopMascotVoice() } }

    // She greets you whenever she appears (the menu comes back after a game).
    LaunchedEffect(Unit) { MascotCue.greet() }

    // Scheduler: advances the clip and decides what she does.
    LaunchedEffect(low, ms.id, have.size) {
        var cur = "idle_a"
        var t = 0f
        clipName.value = "idle_a"; pos.value = 0f; fromClip.value = ""; fromFrame.value = 0; fromA.value = 0f      // (a new mascot starts from her idle)
        var lastNs = 0L
        var stalledMs = 0f
        var clock = 0f
        var sinceCue = 0f
        var randomIn = Random8()
        var lastReaction = ""
        val taps = ArrayList<Float>()
        var dragging = false
        var dragTime = 0f
        var leanS = 0f
        var fa = 0f
        var voicedClip = ""
        fun switchTo(name: String) {
            if (name == cur) return
            if (ms.voiced.contains(cur)) SoundFx.stopMascotVoice()      // tapped into another clip: cut the voice
            voicedClip = ""
            fromClip.value = cur; fromFrame.value = t.toInt().coerceIn(0, cnt(cur) - 1)
            fa = 1f; fromA.value = 1f
            cur = name; t = 0f; clipName.value = cur
        }
        fun goIdle() { switchTo(if (have.containsKey("idle_b") && kotlin.random.Random.nextBoolean()) "idle_b" else "idle_a") }
        fun fb(n: String): String = if (have.containsKey(n)) n else (ms.fallback[n]?.takeIf { have.containsKey(it) } ?: (if (have.containsKey("happy")) "happy" else "hello"))      // a clip this mascot does not have
        fun react(name: String) { val real = fb(name); lastReaction = real; switchTo(real) }
        fun randomReaction(): String { val pool = ms.reactions.filter { have.containsKey(it) && it != lastReaction }; return if (pool.isEmpty()) fb("hello") else pool[kotlin.random.Random.nextInt(pool.size)] }
        while (true) {
            val ns = withFrameNanos { it }
            if (lastNs != 0L) {
                val dt = ((ns - lastNs) / 1_000_000_000f).coerceAtMost(0.1f)
                clock += dt
                val n = cnt(cur)
                // --- play (wait briefly if the frame we are about to show is not decoded yet)
                val ni = t.toInt() + 1
                val needIdx = if (ms.looping.contains(cur)) ni % n else min(ni, n - 1)
                if (frameCache.containsKey(frameKey(ms, cur, needIdx)) || stalledMs > 1500f) { t += dt * fps; stalledMs = 0f } else stalledMs += dt * 1000f
                // her voice starts when the words of the card start
                if (ms.voiced.contains(cur) && voicedClip != cur && t / fps >= (ms.talk[cur]?.get(0) ?: 0.35f)) { voicedClip = cur; SoundFx.mascotVoice(cur) }
                spark.value = (spark.value + dt / 12f) % 1f
                if (fa > 0f) { fa = max(0f, fa - dt / FADE); fromA.value = fa }
                // --- cues from the menu
                while (true) {
                    val cue = MascotCue.queue.poll() ?: break
                    sinceCue = 0f
                    val sleeping = cur == "sleepy"
                    when (cue) {
                        1 -> react(if (sleeping) "surprised" else if (kotlin.random.Random.nextBoolean()) "cheer" else "lets_play")
                        7 -> { react(if (greeted) "welcome_back" else "hello"); greeted = true }
                        2 -> {
                            taps.add(clock)
                            taps.removeAll { clock - it > 6f }
                            val recent = taps.count { clock - it <= 3f }
                            if (sleeping) react("surprised")
                            else if (taps.size >= 9) { react("annoyed"); taps.clear() }       // poked a lot: annoyed
                            else if (recent >= 5 && cur != "annoyed") react("annoyed")         // poked quickly: annoyed
                            else react(randomReaction())
                        }
                        3 -> if (sleeping) react("surprised") else if (have.containsKey("petted")) switchTo("petted")        // held: head pat
                        4 -> if (cur == "petted") goIdle()                                    // let go
                        5 -> { dragging = true; dragTime = 0f }
                        6 -> { dragging = false; if (cur == "petted") goIdle() }
                    }
                }
                // stroking her (dragging) for a moment counts as petting
                if (dragging) {
                    dragTime += dt; sinceCue = 0f
                    if (dragTime > 0.5f && cur != "petted" && cur != "sleepy" && have.containsKey("petted")) switchTo("petted")
                }
                // she leans a little with the drag and springs back
                if (!dragging) MascotCue.lean *= (1f - min(1f, dt * 6f))
                leanS += (MascotCue.lean - leanS) * min(1f, dt * 18f)
                leanState.value = leanS
                // --- what she does by herself
                val busy = !cur.startsWith("idle") && cur != "sleepy" && cur != "petted"
                if (cur.startsWith("idle")) {
                    sinceCue += dt
                    randomIn -= dt
                    if (sinceCue > 55f && have.containsKey("sleepy")) switchTo("sleepy")
                    else if (randomIn <= 0f) { react(randomReaction()); randomIn = Random8() }
                } else if (busy && t >= n - 1) {
                    goIdle(); sinceCue = 0f; randomIn = Random8()
                }
            }
            lastNs = ns
            val n2 = cnt(cur)
            if (t >= n2) {
                if (cur.startsWith("idle")) {            // idle clips alternate
                    val other = if (cur == "idle_a" && have.containsKey("idle_b")) "idle_b" else "idle_a"
                    fromClip.value = cur; fromFrame.value = n2 - 1; fa = 1f; fromA.value = 1f
                    cur = other; t -= n2; clipName.value = cur
                } else t -= n2                            // sleepy / petted loop
            }
            pos.value = t
        }
    }

    Box(
        at(x, y, MASCOT_W * scale, MASCOT_H * scale).clipToBounds().graphicsLayer { alpha = fade.value }
            .pointerInput(low) {
                detectTapGestures(
                    onPress = { tryAwaitRelease(); MascotCue.release() },
                    onLongPress = { MascotCue.hold() },
                    onTap = { MascotCue.tap() },
                )
            }
            .pointerInput(low) {
                detectDragGestures(
                    onDragStart = { MascotCue.dragStart() },
                    onDragEnd = { MascotCue.dragEnd() },
                    onDragCancel = { MascotCue.dragEnd() },
                ) { _, amount -> MascotCue.drag(amount.x / (size.width / 2f)) }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val kx = size.width / FW
            val ky = size.height / FH
            val c = clipName.value
            val n = cnt(c)
            val p = pos.value
            val i0 = p.toInt().coerceIn(0, n - 1)
            val f = if (low) 0f else p - i0
            // draws one trimmed picture of a clip where it belongs in her frame
            fun pic(clip: String, img: ImageBitmap, alpha: Float) {
                val cr = ms.crops[clip] ?: return
                drawImage(
                    img, dstOffset = IntOffset((cr[0] * kx).roundToInt(), (cr[1] * ky).roundToInt()),
                    dstSize = IntSize((cr[2] * kx).roundToInt(), (cr[3] * ky).roundToInt()), alpha = alpha.coerceIn(0f, 1f),
                    filterQuality = FilterQuality.Medium,
                )
            }
            rotate(leanState.value * 3f, Offset(size.width / 2f, size.height)) {
                // the clip we are fading out of (drawn first, the new clip fades in over it)
                val fc = fromClip.value
                val fading = fc.isNotEmpty() && fromA.value > 0.003f
                if (fading) { val old = frameCache[frameKey(ms, fc, fromFrame.value)]; if (old != null) pic(fc, old, 1f) }
                val a = frameCache[frameKey(ms, c, i0)]
                val fadeIn = if (fading) 1f - fromA.value else 1f
                if (a != null) {
                    held[0] = a; heldClip[0] = c
                    pic(c, a, fadeIn)
                    val i1 = if (ms.looping.contains(c)) (i0 + 1) % n else min(i0 + 1, n - 1)
                    val b = frameCache[frameKey(ms, c, i1)]
                    if (b != null && f > 0.02f && i1 != i0) pic(c, b, f * fadeIn)
                } else {
                    val h = held[0]
                    if (h != null) pic(heldClip[0], h, 1f)
                }
            }
            if (!low) drawEffects(c, p / fps, kx, ky, spark.value)
            drawBubble(ms.talk, c, p / fps, size.width / MASCOT_W)
        }
    }
}

// ---- The speech card: a playing card with the words, tilted a little, and a trail of dots to her ----------------------------------------

private val CARD_WHITE = Color(0xFFFAF7F0)
private val CARD_INK = Color(0xFF28181E)
private val CARD_PLUM = Color(0xFF3A1622)
private val CARD_RED = Color(0xFFC8283C)
private val CARD_GOLD = Color(0xFFF2C14E)

/** How visible the card is (0..1) and how far it has popped open, at time [t] of a talking clip. */
private fun cardVis(talk: Map<String, FloatArray>, clip: String, t: Float): FloatArray {
    val tm = talk[clip] ?: return floatArrayOf(0f, 0f)
    val inn = ((t - (tm[0] - 0.12f)) / 0.28f).coerceIn(0f, 1f)
    val out = ((tm[2] - t) / 0.25f).coerceIn(0f, 1f)
    val pop = 1f - (1f - inn) * (1f - inn) * (1f - inn)
    return floatArrayOf(min(inn, out), 0.7f + 0.3f * pop + 0.07f * sin(PI.toFloat() * inn))
}

/**
 * The speech card, drawn as two pictures (assets/mascot_fx/bubble_card.png: card, suits and the trail of dots; bubble_text_<clip>.png: only
 * the words): nothing is laid out or drawn as text while she talks, the GPU only scales, fades and wipes two ready textures.
 * [ku] = pixels per design unit of her box. The pictures are 330 x 235 units and start at (480, 113) in her box.
 */
private fun DrawScope.drawBubble(talk: Map<String, FloatArray>, clip: String, t: Float, ku: Float) {
    val tm = talk[clip] ?: return
    val v = cardVis(talk, clip, t)
    if (v[0] <= 0.003f) return
    val card = fx("bubble_card") ?: return
    val ox = 480f * ku
    val oy = 113f * ku
    val off = IntOffset(ox.roundToInt(), oy.roundToInt())
    val sz = IntSize((330f * ku).roundToInt(), (235f * ku).roundToInt())
    withTransform({ scale(v[1], v[1], Offset(ox + 105f * ku, oy + 160f * ku)) }) {
        drawImage(card, dstOffset = off, dstSize = sz, alpha = v[0], filterQuality = FilterQuality.Medium)
        val words = fx("bubble_text_$clip")
        val k = ((t - tm[0]) / (tm[1] - tm[0])).coerceIn(0f, 1f)
        if (words != null && k > 0f) {
            // the words appear from left to right while she says them
            val left = ox + 78f * ku
            clipRect(left, oy, left + 242f * ku * k, oy + 235f * ku) {
                drawImage(words, dstOffset = off, dstSize = sz, alpha = v[0], filterQuality = FilterQuality.Medium)
            }
        }
    }
}

private fun Random8(): Float = kotlin.random.Random.nextFloat() * 6f + 8f

// ---- Little effects around her (separate pictures, not drawn onto her) ----------------------------------------------------

private fun fx(name: String): ImageBitmap? = fxCache[name]

/** A picture of 4 pixels per unit, centred at ([cx], [cy]) in her 840 x 600 picture. */
private fun DrawScope.spr(img: ImageBitmap?, cx: Float, cy: Float, kx: Float, ky: Float, alpha: Float, sc: Float = 1f, rot: Float = 0f) {
    if (img == null || alpha <= 0.003f) return
    val w = img.width * 0.25f * 2f * kx * sc
    val h = img.height * 0.25f * 2f * kx * sc
    val px = cx * kx
    val py = cy * ky
    val off = IntOffset((px - w / 2f).roundToInt(), (py - h / 2f).roundToInt())
    val sz = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1))
    if (rot != 0f) rotate(rot, Offset(px, py)) { drawImage(img, dstOffset = off, dstSize = sz, alpha = alpha.coerceIn(0f, 1f), filterQuality = FilterQuality.Medium) }
    else drawImage(img, dstOffset = off, dstSize = sz, alpha = alpha.coerceIn(0f, 1f), filterQuality = FilterQuality.Medium)
}

private fun env(t: Float, a: Float, b: Float, c: Float, d: Float): Float =
    if (t <= a || t >= d) 0f else if (t < b) (t - a) / (b - a) else if (t <= c) 1f else 1f - (t - c) / (d - c)

private fun DrawScope.drawEffects(clip: String, t: Float, kx: Float, ky: Float, spark: Float) {
    val tau = (2.0 * PI).toFloat()
    when (clip) {
        "happy", "petted" -> {
            val xs = floatArrayOf(300f, 560f, 380f, 520f)
            val life = if (clip == "petted") 0.5f else 0.7f
            val a0 = if (clip == "petted") 0f else 0.4f
            for (i in 0..3) {
                val tt = (t * life + i / 4f) % 1f
                val e = if (clip == "petted") 1f else env(t, a0, a0 + 0.3f, 2.1f, 2.6f)
                spr(fx("fx_heart"), xs[i] + 14f * sin(tau * (tt * 1.2f + i * 0.25f)), 330f - tt * 280f, kx, ky, e * sin(PI.toFloat() * tt), 1.5f + 0.4f * ((i + 1) % 3) / 2f)
            }
        }
        "cheer" -> {
            val xs = floatArrayOf(190f, 650f, 120f)
            val e = env(t, 0.1f, 0.4f, 1.3f, 1.9f)
            for (i in 0..2) {
                val tt = (t * 0.9f + i / 3f) % 1f
                spr(fx("fx_note"), xs[i] + 16f * sin(tau * (tt * 1.3f + i * 0.3f)), 300f - tt * 240f, kx, ky, e * sin(PI.toFloat() * tt), 1.7f, 8f * sin(tau * (tt + i * 0.2f)))
            }
        }
        "surprised" -> {
            val e = env(t, 0f, 0.08f, 1.3f, 1.9f)
            val s = if (t < 0.2f) t / 0.2f * 1.3f else (1.3f - 0.3f * min(1f, (t - 0.2f) / 0.15f))
            spr(fx("fx_exclaim"), 590f, 150f, kx, ky, e, 1.5f * s, 6f * sin(tau * 5f * t))
            if (t > 0.45f) spr(fx("fx_drop"), 285f, 250f + 10f * (t - 0.45f), kx, ky, e, 1.6f)
        }
        "shy" -> spr(fx("fx_drop"), 585f, 235f + 4f * sin(t * 3f), kx, ky, env(t, 0.2f, 0.8f, 2.4f, 3.0f), 1.7f)
        "think" -> spr(fx("fx_question"), 600f, 140f + 6f * sin(tau * 1.2f * t), kx, ky, env(t, 0.3f, 0.8f, 2.4f, 3.0f), 1.8f, 8f * sin(tau * 0.8f * t))
        "annoyed" -> spr(fx("fx_anger"), 590f, 190f, kx, ky, env(t, 0.1f, 0.4f, 1.9f, 2.5f), 1.7f + 0.3f * sin(tau * 3f * t), 10f * sin(tau * 2f * t))
        "sleepy" -> {
            val e = min(1f, t / 1.5f)
            for (i in 0..2) {
                val tt = (t * 0.3f + i / 3f) % 1f
                spr(fx("fx_z"), 560f + tt * 90f, 250f - tt * 150f, kx, ky, e * sin(PI.toFloat() * tt), 1.0f + tt * 1.0f)
            }
        }
        "wink" -> twinkle(430f, 262f, 22f, env(t, 0.5f, 0.7f, 0.9f, 1.4f), kx, ky)
        "peace" -> {
            twinkle(205f, 300f, 20f, env(t, 0.55f, 0.75f, 0.95f, 1.5f), kx, ky)
            twinkle(150f, 380f, 14f, env(t, 0.7f, 0.9f, 1.1f, 1.7f), kx, ky)
        }
        "wave" -> twinkle(740f, 90f, 16f, env(t, 0.7f, 0.9f, 1.1f, 1.7f), kx, ky)
    }
    // ambient twinkles
    val a = max(0f, sin(tau * (spark * 3f))) 
    if (a > 0.02f) twinkle(90f, 300f, 12f, a, kx, ky)
    val b = max(0f, sin(tau * (spark * 3f + 0.4f)))
    if (b > 0.02f) twinkle(760f, 330f, 14f, b, kx, ky)
}

private fun DrawScope.twinkle(cx: Float, cy: Float, r: Float, a: Float, kx: Float, ky: Float) {
    if (a <= 0.02f) return
    val x = cx * kx
    val y = cy * ky
    val rr = r * 2f * kx * a
    val p = Path().apply {
        moveTo(x, y - rr)
        quadraticBezierTo(x, y, x + rr, y)
        quadraticBezierTo(x, y, x, y + rr)
        quadraticBezierTo(x, y, x - rr, y)
        quadraticBezierTo(x, y, x, y - rr)
        close()
    }
    drawPath(p, Color(0xFFFFF0B0))
}
