package com.fares.glass.ui

import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.SystemClock
import androidx.compose.ui.platform.LocalDensity
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fares.glass.sys.NowPlaying
import kotlinx.coroutines.delay
import kotlin.math.abs

/** Control Center side pages: 0 the tiles, 1 the music player, 2 sound output. */
object CcRail {
    var tab by mutableIntStateOf(0)
    var onRail by mutableStateOf(false)
    /** Music page: 0 previous, 1 play, 2 next, 3 volume. Output page: the row. */
    var focus by mutableIntStateOf(1)
    var volume by mutableFloatStateOf(0f)
    var saved = 0

    fun reset() { tab = 0; onRail = false; focus = 1 }

    private fun audio(c: Context) = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun readVolume(c: Context) {
        val a = audio(c)
        volume = a.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / a.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }

    /** Keys inside the music and output pages. Right at the edge goes to the rail. */
    fun movePage(c: Context, dx: Int, dy: Int) {
        if (tab == 1) {
            if (focus == 4) {
                if (dy < 0) focus = 3
                if (dx > 0) onRail = true
            } else if (focus == 3) {
                if (dy < 0) focus = 1
                if (dy > 0) focus = 4
                if (dx != 0) {
                    audio(c).adjustStreamVolume(AudioManager.STREAM_MUSIC, if (dx > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
                    readVolume(c)
                }
            } else {
                if (dy > 0) focus = 3
                if (dx > 0) { if (focus < 2) focus++ else onRail = true }
                if (dx < 0 && focus > 0) focus--
            }
        } else {
            val count = outputs(c).size
            if (dy != 0) focus = (focus + dy).coerceIn(0, (count - 1).coerceAtLeast(0))
            if (dx > 0) onRail = true
        }
    }

    /** OK on a page. True when Control Center should close because a system screen opened. */
    fun press(c: Context): Boolean {
        if (tab == 1) {
            when (focus) {
                0 -> NowPlaying.previous()
                1 -> NowPlaying.togglePlayPause()
                2 -> NowPlaying.next()
                4 -> { tab = 2; focus = 0 }
            }
            return false
        }
        val row = outputs(c).getOrNull(focus) ?: return false
        return pick(c, row)
    }

    /** The row being connected or disconnected, and what to say beside it. */
    var noteFor by mutableStateOf<String?>(null); private set
    var note by mutableStateOf(""); private set
    private var busy = false

    /**
     * OK on a device connects it, OK again disconnects it, and TV speakers disconnects them all.
     * Returns true only when the TV refused before and its Bluetooth settings were opened instead.
     */
    private fun pick(c: Context, row: Output): Boolean {
        if (busy || (row.speaker && row.inUse)) return false
        if (noteFor == row.name && note == FAILED) {
            noteFor = null
            return runCatching {
                c.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
        }
        // The speakers row switches the Bluetooth ones off; a device row flips that device.
        val on = !row.speaker && !row.inUse
        busy = true
        noteFor = row.name
        note = if (on) "Connecting\u2026" else "Disconnecting\u2026"
        com.fares.glass.sys.BluetoothController(c).audioLink(row.address, on) { done ->
            busy = false
            if (done) noteFor = null else note = FAILED
        }
        return false
    }

    private const val FAILED = "Failed \u00B7 OK for settings"

    class Output(val name: String, val speaker: Boolean, val inUse: Boolean, val address: String? = null)

    /** TV speakers plus audio devices that are already paired. Nothing is scanned, paired or removed. */
    fun outputs(c: Context): List<Output> {
        val connected = audio(c).getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }.map { it.productName.toString() }
        val paired = runCatching {
            (c.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter.bondedDevices
                .filter { it.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO }
                .map { (it.name ?: "Bluetooth device") to it.address }
        }.getOrDefault(emptyList())
        val known = paired.map { (name, address) -> Output(name, false, name in connected, address) }
        val others = connected.distinct().filter { name -> paired.none { it.first == name } }
            .map { Output(it, false, true) }
        return listOf(Output("TV speakers", true, connected.isEmpty())) + known + others
    }
}

private val Dim = Color.White.copy(alpha = 0.65f)

@Composable
private fun Symbol(icon: ImageVector, size: Dp, color: Color = Color.White) =
    Image(icon, null, Modifier.size(size), colorFilter = ColorFilter.tint(color))

@Composable
private fun Bar(value: Float, height: Dp, modifier: Modifier) {
    Box(modifier.height(height).clip(CircleShape).background(Color.White.copy(alpha = 0.35f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(value.coerceIn(0f, 1f)).background(Color.White))
    }
}

/** The iOS-like spring for page changes. Motion style "off" jumps straight there. */
@Composable
private fun ccScroll(): State<Float> = animateFloatAsState(
    CcRail.tab.toFloat(),
    if (DockSettings.anim == 0) snap() else spring(dampingRatio = 0.82f, stiffness = 180f),
    label = "ccScroll",
)

/**
 * The three side pages stacked vertically. Changing page scrolls them like the iOS Control Center:
 * the new page glides in from below (or above) while the old one shrinks and fades away.
 * The tiles page stays composed, so it does not have to be rebuilt on the way back.
 */
@Composable
fun CcPager(page: @Composable (Int) -> Unit) {
    val pos = ccScroll()
    Box(Modifier.fillMaxSize()) {
        for (i in 0..2) key(i) {
            val near by remember { derivedStateOf { abs(i - pos.value) < 1f } }
            if (i == 0 || i == CcRail.tab || near) {
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val d = i - pos.value
                        val away = abs(d).coerceAtMost(1f)
                        translationY = d * (size.height + 24.dp.toPx())
                        scaleX = 1f - 0.08f * away
                        scaleY = 1f - 0.08f * away
                        alpha = 1f - away
                    },
                ) { page(i) }
            }
        }
    }
}

/** The page icons on the right edge. The selected one turns white when the remote is on it. */
@Composable
fun CcSideRail() {
    Column(
        Modifier.width(36.dp).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        listOf(Icons.Rounded.Favorite, Icons.Rounded.MusicNote, Icons.Rounded.SettingsInputAntenna).forEachIndexed { i, icon ->
            val alpha = when {
                CcRail.tab != i -> 0.4f
                CcRail.onRail -> 1f
                else -> 0.65f // the open page, while the remote is elsewhere
            }
            Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                Symbol(icon, 18.dp, Color.White.copy(alpha = alpha))
            }
        }
    }
}

private fun clock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

@Composable
private fun Control(icon: ImageVector, area: Dp, size: Dp, focused: Boolean) {
    val f by animateFloatAsState(if (focused) 1f else 0f, label = "ccControl")
    Box(
        Modifier.size(area).graphicsLayer { scaleX = 1f + 0.08f * f; scaleY = 1f + 0.08f * f }
            .background(Color.White.copy(alpha = 0.22f * f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Symbol(icon, size) }
}

@Composable
fun CcMusicPage() {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            CcRail.readVolume(context)
            delay(500)
        }
    }
    val length = NowPlaying.durationMs
    val at = NowPlaying.position(now)
    val focus = if (CcRail.onRail) -1 else CcRail.focus
    // Every number below is a pixel position measured on the reference card, which is 570 x 1016.
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val k = minOf(maxWidth.value / 570f, maxHeight.value / 1016f)
        fun u(px: Int) = (px * k).dp
        val density = LocalDensity.current
        fun font(px: Int) = with(density) { u(px).toSp() }
        fun spot(x: Int, y: Int) = Modifier.offset(u(x), u(y))
        val card = RoundedCornerShape(u(72))
        Box(Modifier.size(u(570), u(1016)).clip(card).background(restFill(false, 0.12f), card).glassEdge(false, 0f, card)) {
            Box(spot(43, 42).size(u(485)).clip(RoundedCornerShape(u(18))).background(Color.Black.copy(alpha = 0.3f)), contentAlignment = Alignment.Center) {
                val art = NowPlaying.art
                if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Symbol(Icons.Rounded.MusicNote, u(140), Dim)
            }
            Column(spot(43, 565).width(u(420))) {
                BasicText(
                    if (NowPlaying.active) NowPlaying.title else "Not playing",
                    style = txt(Color.White, font(28), FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                BasicText(NowPlaying.artist, style = txt(Dim, font(27)), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(spot(470, 580)) { Symbol(Icons.Rounded.GraphicEq, u(44), Dim) }
            Bar(if (length > 0) at.toFloat() / length else 0f, u(13), spot(43, 665).width(u(485)))
            Row(spot(43, 694).width(u(485))) {
                BasicText(clock(at), Modifier.weight(1f), style = txt(Dim, font(20)))
                BasicText("\u2212" + clock(length - at), style = txt(Dim, font(20)))
            }
            Box(spot(120, 724)) { Control(Icons.Rounded.FastRewind, u(100), u(82), focus == 0) }
            Box(spot(235, 724)) { Control(if (NowPlaying.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, u(100), u(100), focus == 1) }
            Box(spot(350, 724)) { Control(Icons.Rounded.FastForward, u(100), u(82), focus == 2) }
            Box(spot(40, 863)) { Symbol(Icons.Rounded.VolumeMute, u(30), Dim) }
            val thick = if (focus == 3) 22 else 13
            Bar(CcRail.volume, u(thick), spot(87, 878 - thick / 2).width(u(381)))
            Box(spot(491, 860)) { Symbol(Icons.Rounded.VolumeUp, u(36), Dim) }
            // Sits where the reference has AirPlay; it opens the sound output page.
            val on = focus == 4
            Row(
                spot(211, 917).size(u(148), u(57)).clip(CircleShape).background(if (on) Color.White else Color.White.copy(alpha = 0.14f)),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Symbol(Icons.Rounded.SpeakerGroup, u(28), if (on) Color.Black else Color.White)
                BasicText(" Output", style = txt(if (on) Color.Black else Color.White, font(23), FontWeight.Medium))
            }
        }
    }
}

@Composable
fun CcOutputPage() {
    val context = LocalContext.current
    var rows by remember { mutableStateOf(CcRail.outputs(context)) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1500)
            rows = CcRail.outputs(context)
        }
    }
    val list = rememberLazyListState()
    // Keep the selected device near the middle, gliding there.
    LaunchedEffect(CcRail.focus, rows.size) {
        if (CcRail.tab == 2) list.animateScrollToItem((CcRail.focus - 3).coerceAtLeast(0))
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicText("Sound output", style = txt(Color.White, 22.sp, FontWeight.Bold))
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = list,
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(rows) { i, row ->
                val on = !CcRail.onRail && CcRail.focus == i
                val fg = if (on) Color.Black else Color.White
                val f by animateFloatAsState(
                    if (on) 1f else 0f,
                    if (DockSettings.anim == 0) snap() else spring(dampingRatio = 0.6f, stiffness = 300f),
                    label = "ccOutput",
                )
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 6.dp).height(52.dp)
                        .graphicsLayer { scaleX = 1f + 0.04f * f; scaleY = 1f + 0.04f * f }
                        .background(androidx.compose.ui.graphics.lerp(restFill(false, 0.12f), Color.White, f.coerceIn(0f, 1f)), RoundedCornerShape(26.dp))
                        .glassEdge(false, f.coerceIn(0f, 1f), RoundedCornerShape(26.dp))
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Symbol(if (row.speaker) Icons.Rounded.VolumeUp else Icons.Rounded.Bluetooth, 20.dp, fg)
                    BasicText(row.name, Modifier.weight(1f).padding(horizontal = 12.dp), style = txt(fg, 14.sp, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (CcRail.noteFor == row.name) BasicText(CcRail.note, style = txt(fg.copy(alpha = 0.65f), 11.sp, FontWeight.Medium), maxLines = 1)
                    else if (row.inUse) Symbol(Icons.Rounded.Check, 20.dp, fg)
                }
            }
        }
    }
}
