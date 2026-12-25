package com.fares.glass.ui

import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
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
            if (focus == 3) {
                if (dy < 0) focus = 1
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
            }
            return false
        }
        val row = outputs(c).getOrNull(focus) ?: return false
        if (row.inUse) return false
        val action = if (row.speaker) Settings.ACTION_SOUND_SETTINGS else Settings.ACTION_BLUETOOTH_SETTINGS
        return runCatching { c.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }

    class Output(val name: String, val speaker: Boolean, val inUse: Boolean)

    /** TV speakers plus audio devices that are already paired. Nothing is scanned, paired or removed. */
    fun outputs(c: Context): List<Output> {
        val connected = audio(c).getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }.map { it.productName.toString() }
        val paired = runCatching {
            (c.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter.bondedDevices
                .filter { it.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO }
                .map { it.name ?: "Bluetooth device" }
        }.getOrDefault(emptyList())
        return listOf(Output("TV speakers", true, connected.isEmpty())) +
            (paired + connected).distinct().map { Output(it, false, it in connected) }
    }
}

private val Glass = Color.White.copy(alpha = 0.22f)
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

/** The thin strip of page icons on the right edge. */
@Composable
fun CcSideRail() {
    Column(
        Modifier.width(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.10f)).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        listOf(Icons.Rounded.Favorite, Icons.Rounded.MusicNote, Icons.Rounded.SettingsInputAntenna).forEachIndexed { i, icon ->
            val here = CcRail.tab == i
            Box(
                Modifier.size(30.dp).background(if (here && CcRail.onRail) Color.White.copy(alpha = 0.3f) else Color.Transparent, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Symbol(icon, 18.dp, if (here) Color.White else Color.White.copy(alpha = 0.4f)) }
        }
    }
}

private fun clock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

@Composable
private fun Control(icon: ImageVector, size: Dp, focused: Boolean) {
    val f by animateFloatAsState(if (focused) 1f else 0f, label = "ccControl")
    Box(
        Modifier.size(64.dp).graphicsLayer { scaleX = 1f + 0.08f * f; scaleY = 1f + 0.08f * f }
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
    val card = RoundedCornerShape(44.dp)
    Column(
        Modifier.fillMaxSize().clip(card).background(Glass).border(1.dp, Color.White.copy(alpha = 0.45f), card)
            .padding(horizontal = 26.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(248.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.3f)), contentAlignment = Alignment.Center) {
            val art = NowPlaying.art
            if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Symbol(Icons.Rounded.MusicNote, 72.dp, Dim)
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BasicText(
                    if (NowPlaying.active) NowPlaying.title else "Not playing",
                    style = txt(Color.White, 16.sp, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                BasicText(NowPlaying.artist, style = txt(Dim, 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Symbol(Icons.Rounded.GraphicEq, 20.dp, Dim)
        }
        Spacer(Modifier.height(16.dp))
        Bar(if (length > 0) at.toFloat() / length else 0f, 7.dp, Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            BasicText(clock(at), Modifier.weight(1f), style = txt(Dim, 11.sp))
            BasicText("\u2212" + clock(length - at), style = txt(Dim, 11.sp))
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
            Control(Icons.Rounded.FastRewind, 42.dp, focus == 0)
            Control(if (NowPlaying.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, 52.dp, focus == 1)
            Control(Icons.Rounded.FastForward, 42.dp, focus == 2)
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Symbol(Icons.Rounded.VolumeMute, 16.dp, Dim)
            Bar(CcRail.volume, if (focus == 3) 12.dp else 7.dp, Modifier.weight(1f).padding(horizontal = 10.dp))
            Symbol(Icons.Rounded.VolumeUp, 18.dp, Dim)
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
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicText("Sound output", style = txt(Color.White, 22.sp, FontWeight.Bold))
        rows.take(8).forEachIndexed { i, row ->
            val on = !CcRail.onRail && CcRail.focus == i
            val fg = if (on) Color.Black else Color.White
            Row(
                Modifier.fillMaxWidth().height(52.dp).background(if (on) Color.White else Glass, RoundedCornerShape(26.dp))
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Symbol(if (row.speaker) Icons.Rounded.VolumeUp else Icons.Rounded.Bluetooth, 20.dp, fg)
                BasicText(row.name, Modifier.weight(1f).padding(horizontal = 12.dp), style = txt(fg, 14.sp, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (row.inUse) Symbol(Icons.Rounded.Check, 20.dp, fg)
            }
        }
    }
}
