package com.fares.glass.ui

import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.PaddingValues
import com.fares.glass.sys.Notices
import androidx.compose.runtime.DisposableEffect
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.Dock
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.OpenWith
import android.os.PowerManager
import com.fares.glass.gfx.SkyWallpaper
import com.fares.glass.gfx.McWallpaper
import com.fares.glass.gfx.DeskWallpaper
import com.fares.glass.gfx.DeskPictures
import com.fares.glass.data.WeatherRepository
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Mutex
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.runtime.produceState
import android.media.MediaMetadataRetriever
import android.graphics.Bitmap
import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.KeyEvent as AndroidKey
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import com.fares.glass.R
import com.fares.glass.UpdateChecker
import com.fares.glass.data.AppRepository
import com.fares.glass.gfx.CustomIcons
import com.fares.glass.gfx.DeskSettings
import com.fares.glass.gfx.McSettings
import com.fares.glass.gfx.DepthSettings
import com.fares.glass.gfx.Wallpapers
import com.fares.glass.sys.AdbController
import com.fares.glass.sys.BluetoothController
import com.fares.glass.sys.BtKind
import com.fares.glass.sys.DimOverlay
import com.fares.glass.sys.NowPlaying
import com.fares.glass.sys.QuickActions
import com.fares.glass.sys.SettingsShortcuts
import com.fares.glass.sys.SettingsShortcuts.Section
import com.fares.glass.sys.SystemInfo
import com.fares.glass.sys.WifiController
import com.fares.glass.sys.WifiNet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Main = the control center itself.
 * GlassSettings = the small page opened by the "Glass settings" round button (Personalization + Check for update).
 * Personalization = the wide settings page (categories on the left, choices on the right).
 * Widgets / Clock / Icons / Wallpapers are kept only so older code that opens them still works:
 * they now open the Personalization page on the matching category.
 */
enum class CcPage { Main, Wifi, Bluetooth, Adb, GlassSettings, Personalization, Widgets, Clock, Icons, Wallpapers }

private val LocalTap = androidx.compose.runtime.compositionLocalOf<(() -> Unit)?> { null }

/** Narrow, tall sheet, like the tvOS Control Center. */
val PanelWidth = 340.dp
val PanelHeight = 516.dp

/** The panel gets wider for the Personalization page. */
val PersonalWidth = 580.dp
val PersonalHeight = 440.dp

/** Where the panel sits on the screen (HomeScreen places it with these, the animation needs them too). */
val PanelTop = 12.dp
val PanelEnd = 24.dp

/** "Check for update" looks at the latest release of this GitHub repository. Change it if you move the project. */
private const val UPDATE_REPO = "lwrnccena-ctrl/GlassLauncher"

// ---- Open / close animation: the whole Control Center grows out of the top-right corner as one block ----

/** Opening: the block grows just past full size, then settles back. Closing is faster, without the bounce. */
private const val OpenGrowMs = 340
private const val OpenSettleMs = 220
private const val GapSpringMs = 480
const val CcOpenMs = OpenGrowMs + GapSpringMs
const val CcCloseMs = 460

/** Closing: how long one piece takes to be pulled in, and how much later the farthest one leaves. */
private const val AbsorbPieceMs = 290f
private const val AbsorbLagMs = 170f

private const val StartScale = 0.2f
private const val Overshoot = 0.01f
/** How much each gap between rows widens at the peak. */
private val GapStretch = 6.dp
private val StandardStretch = 11.dp

/**
 * Progress of the open / close animation: 0 -> 1 when opening, 1 -> 0 when closing.
 * It is read only while drawing, so the animation never recomposes the screen.
 */
/** Which way Control Center opens and closes: Enhanced (out of the corner) or Standard (pulled down). */
object CcStyle {
    var standard by mutableStateOf(false); private set
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("glass_cc_style", Context.MODE_PRIVATE)
    fun load(c: Context) { standard = prefs(c).getBoolean("standard", false) }
    fun toggle(c: Context) {
        standard = !standard
        prefs(c).edit().putBoolean("standard", standard).apply()
    }
}

class CcReveal(val progress: () -> Float, val opening: () -> Boolean)

/**
 * True when there is no blurred wallpaper behind the Control Center (for example the Top Shelf
 * video is showing). Then the big panel is not drawn and every tile gets a milky frosted fill.
 */
private val LocalClear = compositionLocalOf { false }

/**
 * Resting fill of a tile. There is no panel behind the tiles any more, so each tile is a thin
 * sheet of glass: a light see-through white. [glassEdge] adds the sheen and the bright rim on top.
 */
/** True on the Settings screen: flat solid tiles instead of glass. */
private val LocalSolid = compositionLocalOf { false }
internal fun restFill(clear: Boolean, normal: Float, solid: Boolean = false): Color =
    if (solid) Color(0xFF3A3A3C) else TileGlass.fill(normal)

/**
 * Liquid-glass finish, drawn on top of the fill: a soft highlight on the top half, a slight darkening
 * at the bottom (depth, and it keeps white text readable) and a thin bright rim that is strongest at the
 * top-left, faint in the middle and medium at the bottom-right. Fades out when the tile is focused
 * (the focused tile turns solid white instead).
 */
internal fun Modifier.glassEdge(clear: Boolean, focus: Float, shape: Shape, solid: Boolean = false, source: Backdrop? = null): Modifier = if (solid) this else this
    .tileBackdrop(focus, shape, source)
    // Lite skips the two sheen layers and keeps only the picture and the rim.
    .then(if (TileGlass.lite) Modifier else Modifier.background(
        Brush.verticalGradient(
            0f to White.copy(alpha = (0.20f * TileGlass.shine).coerceAtMost(1f) * (1f - focus)),
            0.45f to White.copy(alpha = 0.03f * TileGlass.shine * (1f - focus)),
            1f to Color.Black.copy(alpha = 0.10f * (1f - focus)),
        ),
        shape,
    ).background(
        Brush.linearGradient(
            0f to White.copy(alpha = 0.12f * TileGlass.shine * (1f - focus)),
            0.4f to Color.Transparent,
            0.75f to Color.Transparent,
            1f to TileGlass.color.copy(alpha = 0.14f * TileGlass.shine * (1f - focus)),
        ),
        shape,
    ))
    .border(
        1.2.dp,
        Brush.linearGradient(
            0f to White.copy(alpha = (0.90f * TileGlass.shine).coerceAtMost(1f) * (1f - 0.7f * focus)),
            0.5f to White.copy(alpha = 0.12f),
            1f to White.copy(alpha = (0.55f * TileGlass.shine).coerceAtMost(1f) * (1f - 0.7f * focus)),
        ),
        shape,
    )

/** Soft dark shadow behind text so it stays readable over a bright video. */
private fun TextStyle.shade(on: Boolean): TextStyle =
    if (on) copy(shadow = Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 1f), 4f)) else this

/**
 * Draws everything inside as one block that comes out of the panel's top-right corner. On the way the
 * lower left is pulled in; it flattens as the block arrives. Only drawing changes, never the layout.
 */
private fun Modifier.openFromCorner(reveal: CcReveal, byPiece: () -> Boolean): Modifier {
    val matrix = android.graphics.Matrix()
    val from = FloatArray(8)
    val to = FloatArray(8)
    // The block's corners, clockwise from the top left, as fractions of its size: flat, and on the way.
    val flat = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)
    val bent = floatArrayOf(0f, 0.04f, 1f, 0f, 0.96f, 0.96f, 0.39f, 1f)
    return drawWithContent {
        val t = reveal.progress().coerceIn(0f, 1f)
        val opening = reveal.opening()
        if (t >= 1f || (!opening && byPiece())) {
            drawContent()
            return@drawWithContent
        }
        if (CcStyle.standard) {
            // Straight down from above the screen, and straight back up. The extra covers the stretched gaps.
            val hidden = if (opening) Math.pow(1.0 - (t * CcOpenMs / OpenGrowMs).coerceAtMost(1f), 2.4).toFloat()
                else (1f - t) * (1f - t)
            val canvas = drawContext.canvas.nativeCanvas
            val saved = canvas.save()
            canvas.translate(0f, -(PanelHeight + 72.dp).toPx() * hidden)
            drawContent()
            canvas.restoreToCount(saved)
            return@drawWithContent
        }
        val ms = t * CcOpenMs
        val x = if (opening) (ms / OpenGrowMs).coerceAtMost(1f) else t
        val peak = if (opening) 1f + Overshoot else 1f
        val scale = if (opening && ms > OpenGrowMs) {
            val y = ((ms - OpenGrowMs) / OpenSettleMs).coerceIn(0f, 1f)
            peak - Overshoot * (0.5f - 0.5f * kotlin.math.cos(Math.PI.toFloat() * y))
        } else {
            StartScale + (peak - StartScale) * (1f - Math.pow(1.0 - x, 2.4).toFloat())
        }
        val v = ((x - 0.25f) / 0.75f).coerceIn(0f, 1f)
        val bend = 1f - v * v * (3f - 2f * v)

        // The main panel sits at the top right of this box, inside 8 dp of padding.
        val w = (PanelWidth + 28.dp).toPx()
        val h = (PanelHeight - 16.dp).toPx()
        val top = 8.dp.toPx()
        val left = size.width - 8.dp.toPx() - w
        for (i in 0 until 8 step 2) {
            val px = flat[i] + (bent[i] - flat[i]) * bend
            val py = flat[i + 1] + (bent[i + 1] - flat[i + 1]) * bend
            from[i] = left + flat[i] * w
            from[i + 1] = top + flat[i + 1] * h
            // Scaled around the top-right corner.
            to[i] = left + w + (px * w - w) * scale
            to[i + 1] = top + py * h * scale
        }
        matrix.setPolyToPoly(from, 0, to, 0, 4)
        val canvas = drawContext.canvas.nativeCanvas
        val saved = canvas.save()
        canvas.concat(matrix)
        drawContent()
        canvas.restoreToCount(saved)
    }
}

/**
 * How stretched the gaps between rows are (1 = fully). They widen from the first frame, peak together with
 * the overshoot, then spring back. Opening only.
 */
private fun gapAmount(reveal: CcReveal): Float {
    val t = reveal.progress().coerceIn(0f, 1f)
    if (t >= 1f) return 0f
    if (!reveal.opening()) {
        if (!CcStyle.standard) return 0f
        // Closing: the gaps widen as the panel leaves, then ease a little.
        val u = 1f - t
        val k = if (u < 0.5f) u * 2f else (u - 0.5f) * 2f
        val smooth = k * k * (3f - 2f * k)
        return if (u < 0.5f) smooth else 1f - 0.65f * smooth
    }
    val ms = t * CcOpenMs
    if (ms <= OpenGrowMs) return 1f - Math.pow(1.0 - ms / OpenGrowMs, 2.4).toFloat()
    val after = ms - OpenGrowMs
    val w = (2.0 * Math.PI / 380.0).toFloat()
    val spring = kotlin.math.exp(-after / 100f) * (kotlin.math.cos(w * after) + kotlin.math.sin(w * after) / (100f * w))
    // Fades the last trace out, so it lands exactly at rest.
    return spring * (1f - ((after - 380f) / 100f).coerceIn(0f, 1f))
}

/** Moves a whole row down by the gaps above it. The rows themselves never stretch. */
private fun Modifier.gapShift(reveal: CcReveal, row: Int): Modifier =
    graphicsLayer { translationY = row * (if (CcStyle.standard) StandardStretch else GapStretch).toPx() * gapAmount(reveal) }

/** Where the whole panel is on screen, and the animation its pieces follow. */
private class AbsorbHost(val reveal: CcReveal) {
    var bounds = androidx.compose.ui.geometry.Rect.Zero
}

private val LocalAbsorb = androidx.compose.runtime.staticCompositionLocalOf<AbsorbHost?> { null }

/**
 * Closing: the panel's top-right corner pulls this piece in. Nearest pieces leave first, so the gaps stretch,
 * while each piece keeps its shape. Only the layer changes, nothing is laid out again.
 */
private fun Modifier.absorbed(): Modifier = composed {
    val host = LocalAbsorb.current ?: return@composed Modifier
    val piece = remember { arrayOf(androidx.compose.ui.geometry.Rect.Zero) }
    Modifier
        // Measured only while opening or at rest, never while the piece is on its way to the corner.
        .onGloballyPositioned { if (host.reveal.opening()) piece[0] = it.boundsInRoot() }
        .graphicsLayer {
            val t = host.reveal.progress().coerceIn(0f, 1f)
            val r = piece[0]
            if (CcStyle.standard || host.reveal.opening() || r.isEmpty) return@graphicsLayer
            val inset = 8.dp.toPx()
            val dx = host.bounds.right - inset - r.center.x
            val dy = host.bounds.top + inset - r.center.y
            val far = kotlin.math.hypot(host.bounds.width, host.bounds.height).coerceAtLeast(1f)
            val lag = (kotlin.math.hypot(dx, dy) / far).coerceIn(0f, 1f) * AbsorbLagMs
            val x = (((1f - t) * CcCloseMs - lag) / AbsorbPieceMs).coerceIn(0f, 1f)
            val pull = x * x * (1.6f - 0.6f * x)
            translationX = dx * pull
            translationY = dy * pull
            scaleX = 1f - x * x * x
            scaleY = scaleX
            alpha = 1f - ((x - 0.75f) / 0.25f).coerceIn(0f, 1f)
            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
        }
}

private val Ink = Color(0xFF111114)
private val White = Color.White
private val WifiBlue = Color(0xFF0A84FF)
private val Green = Color(0xFF30D158)
private val Orange = Color(0xFFFF9F0A)
private val Purple = Color(0xFFBF5AF2)

/**
 * Selection numbers on the main page:
 *
 *   Wi-Fi        | Bluetooth
 *   Miracast     | brightness + volume (two vertical sliders, two rows tall)
 *   Hidden apps  | (same sliders)
 *   Screen dim   | Screenshot
 *   Sleep        | Shutdown
 *   round buttons (the center one is "Glass settings")
 *
 * ADB_BTN is the round ADB button at the top right, next to the clock.
 * CcMediaTile is the now playing tile (two tile rows tall) to the left of the panel (Left from Wi-Fi, Miracast or Hidden apps).
 */
private const val WIFI = 0
private const val BLUETOOTH = 1
private const val MIRACAST = 2
private const val HIDDEN = 3
private const val BRIGHTNESS = 4
private const val VOLUME = 5
private const val DIM = 6
private const val SHOT = 7
private const val SLEEP = 8
private const val SHUTDOWN = 9
private const val FIRST_BOTTOM = 10
private const val ADB_BTN = 100
/** Places of the two switches in the bottom row. */
private const val FOCUS_SLOT = 2
private const val MUTE_SLOT = 3

/** The square now playing tile next to the panel (HomeScreen draws it and reads this number). */
const val CcMediaTile = 101

private val SunYellow = Color(0xFFFFD60A)

/** One row of a detail page (Wi-Fi, Bluetooth, ADB, Icon pack). */
private sealed interface Line {
    val focusable: Boolean get() = true
    /** Stable identity: focus follows the item even when the list changes (device found, scan…). */
    val key: String
    data class Toggle(val title: String, val on: Boolean) : Line { override val key get() = "toggle" }
    data class Header(val title: String) : Line { override val focusable get() = false; override val key get() = "header:$title" }
    data class Network(val net: WifiNet) : Line { override val key get() = "net:${net.ssid}" }
    data class Device(val address: String, val name: String, val subtitle: String, val icon: ImageVector, val bonded: Boolean, val connected: Boolean) : Line {
        override val key get() = "dev:$address"
    }
    data class Action(val title: String, val icon: ImageVector, val id: String = "action") : Line { override val key get() = "action:$id" }
    /** An ADB permission row: shows a check once it is granted. */
    data class Cmd(val id: String, val title: String, val subtitle: String, val done: Boolean) : Line { override val key get() = "cmd:$id" }
    data class Link(val title: String, val section: Section) : Line { override val key get() = "link" }
    data class Note(val text: String) : Line { override val focusable get() = false; override val key get() = "note:$text" }
    /** An icon pack choice. pkg = null means "Default" (the apps' own banners and logos). */
    data class Pack(val pkg: String?, val title: String, val subtitle: String, val selected: Boolean) : Line {
        override val key get() = "pack:${pkg ?: "default"}"
    }
    /** A wallpaper choice. index matches AppRepository.wallpaperIndex (the last one is "Auto"). */
    data class Wall(val index: Int, val title: String, val selected: Boolean, val subtitle: String = "") : Line {
        override val key get() = "wall:$index"
    }
}

private class Tile(val icon: ImageVector, val title: String, val status: String, val active: Boolean, val accent: Color)

/** One tile of the Widgets choices in Personalization. */
private const val LOCKED = "Locked while the movie wallpaper is on. Choose another wallpaper first."

private class WidgetItem(val icon: ImageVector, val title: String, val on: Boolean, val note: String? = null)

private val Section.icon: ImageVector
    get() = when (this) {
        Section.Display -> Icons.Rounded.Tv
        Section.Devices -> Icons.Rounded.SettingsRemote
        Section.Apps -> Icons.Rounded.Apps
        Section.Accessibility -> Icons.Rounded.Accessibility
        Section.About -> Icons.Rounded.Info
        Section.Network -> Icons.Rounded.Wifi
        Section.All -> Icons.Rounded.Settings
    }

/**
 * tvOS-style Control Center: a grid of modules, round shortcuts (with "Glass settings" in the middle),
 * and Wi-Fi / Bluetooth / ADB pages that slide inside the panel. "Glass settings" opens a small page with
 * Personalization and Check for update, and Personalization opens its own wide page.
 * All remote navigation for it lives here.
 */
class ControlCenter(
    private val context: Context,
    private val repo: AppRepository,
    val wifi: WifiController,
    val bt: BluetoothController,
    val sys: SystemInfo,
    private val settings: SettingsShortcuts,
    private val onOpen: (Intent) -> Unit,
    /** Asks the user for missing runtime permissions (location, and Bluetooth on recent Android). */
    private val onRequestPermissions: (Array<String>) -> Unit,
    private val onNextWallpaper: () -> Unit,
    private val onClose: () -> Unit,
) {
    init {
        // Reads the saved verse / music / lyrics switches.
        Features.load(context)
        FocusMode.load(context)
        DockSettings.load(context)
        ClockSettings.load(context)
        LayoutSettings.load(context)
        RainSettings.load(context)
        AskAi.load(context)
        // Is the video the wallpaper?
        VideoSettings.load(context)
        // Does "Auto" show the desk room or the living room?
        DeskSettings.load(context)
        McSettings.load(context)
        // Is Simple mode (depth wallpaper) on?
        DepthSettings.load(context)
    }

    /** Brightness and volume for the two sliders. */
    private val levels = Levels(context)

    var page by mutableStateOf(CcPage.Main)
    var index by mutableIntStateOf(0)
    /** The network or device whose buttons are showing (its row key), and the chosen button. */
    private var expanded by mutableStateOf<String?>(null)
    private var choice by mutableIntStateOf(0)
    /** The page growing out of its tile (kept while it shrinks back), its progress, and where the tiles are. */
    private var morphPage by mutableStateOf<CcPage?>(null)
    private var morph by mutableStateOf(androidx.compose.animation.core.Animatable(0f))
    private var wifiRect by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
    private var btRect by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
    /** The selected card in the notification list (the number of cards = "Clear all"), or -1. */
    private var logIndex by mutableIntStateOf(-1)
    private var beforeLog = 0
    /** The Software Update page, shown over the System settings. */
    private var updatePage by mutableStateOf(false)
    /** The Get app page, shown over the Apps settings. */
    private var appPage by mutableStateOf(false)

    private fun openGetApp() {
        GetApp.leave = { close() }
        GetApp.open(context)
        appPage = true
    }

    private val notesScroll = androidx.compose.foundation.ScrollState(0)
    /** Up / Down presses on the changelog. The page does the scrolling: animations need its frame clock. */
    private var notesMove by mutableIntStateOf(0)
    private val bundledNotes by lazy {
        runCatching {
            com.fares.glass.UpdateChecker.parseNotes(context.assets.open("RELEASE_NOTES.md").bufferedReader().use { it.readText() })
        }.getOrDefault(emptyList())
    }

    /** Software Update stays up while an update downloads or waits to be installed, so Install now is still there. */
    val holdsUpdate: Boolean
        get() = updatePage && com.fares.glass.UpdateChecker.let { it.progress >= 0 || it.file != null } || appPage && GetApp.busy

    fun openUpdate() {
        if (page != CcPage.Personalization) openPersonalization(0)
        group = 7
        groupRow = 0
        updatePage = true
        notesMove = 0
        scope.launch { notesScroll.scrollTo(0) }
        com.fares.glass.UpdateChecker.check(context)
    }

    private fun leaveLog() {
        if (logIndex < 0) return
        logIndex = -1
        index = beforeLog
    }

    private fun clearFromLog() {
        if (logIndex >= Notices.log.size) Notices.log.clear() else Notices.log.removeAt(logIndex)
        if (Notices.log.isEmpty()) leaveLog() else logIndex = logIndex.coerceAtMost(Notices.log.size - 1)
    }
    /** Selected button of the now playing tile: 0 = previous, 1 = play/pause, 2 = next. */
    var mediaSub by mutableIntStateOf(1)
    var onWeather: () -> Unit = {}
    /**
     * Where the Wi-Fi row and the Miracast row sit on the screen (pixels, only the vertical part: the panel
     * never slides up or down). The now playing tile lines up with them: it starts level with Wi-Fi and
     * ends level with the bottom of Miracast, so it is exactly two tile rows tall.
     */
    private var row1Top by mutableFloatStateOf(-1f)
    private var row1Height by mutableFloatStateOf(0f)
    private var row2Top by mutableFloatStateOf(-1f)

    /** (top, bottom) in pixels of the two-row slot for the now playing tile, or null before the panel was laid out. */
    fun mediaSlot(): Pair<Float, Float>? =
        if (row1Top < 0f || row2Top < 0f || row1Height <= 0f) null else row1Top to (row2Top + row1Height)
    /** Selected item on a detail page, identified by its key. */
    var rowKey by mutableStateOf("toggle")
    /** Network whose password is being typed (the on-screen keyboard is open). */
    var passwordFor by mutableStateOf<WifiNet?>(null)
    var password by mutableStateOf("")
    private var forgetArmed: String? = null
    /** Bumped to re-read memory, storage and animations. */
    var tick by mutableIntStateOf(0)

    // ---- Glass settings page state ----
    /** 0 = Personalization, 1 = Check for update. */
    private var glassIndex by mutableIntStateOf(0)
    private var updateStatus by mutableStateOf("")
    private var updateUrl by mutableStateOf<String?>(null)
    private var updateBusy = false

    // ---- Personalization page state ----
    /** Category on the left: 0 Wallpaper, 1 Icon pack, 2 Clock, 3 Widgets, 4 Animations, 5 Dock & icons, 6 Simple mode. */
    private var personalCat by mutableIntStateOf(0)
    /** 0 = the left list has the focus, 1 = the choices on the right have it. */
    private var personalZone by mutableIntStateOf(0)
    /** Settings page: -1 = the front page, 0 = Personalization, 1..5 = the other categories. */
    private var group by mutableIntStateOf(-1)
    private var frontRow by mutableIntStateOf(0)
    private var groupRow by mutableIntStateOf(0)
    /** Wi-Fi, Bluetooth and ADB pages opened from Settings go back to Settings. */
    private var fromSettings = false
    /** Selected choice on the right. */
    private var paneIndex by mutableIntStateOf(0)

    // ---- Icon pack state ----
    /** The icon pack in use (package name), or null for the default. MainActivity loads it before this class is created. */
    private var iconPack by mutableStateOf(CustomIcons.selectedPack())
    /** Installed icon packs (package -> label), read when the Personalization page opens. */
    private var packs: Map<String, String> = emptyMap()
    private var packKeys: List<String> = emptyList()

    // ---- Wallpaper state ----
    /** Names of all wallpapers, read when the Personalization page opens. Then "Auto", "Desk", "Video". */
    private var wallpaperNames: List<String> = emptyList()

    // ---- ADB state ----
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    var adbStatus by mutableStateOf("")
    var adbConnected by mutableStateOf(false)
    private var adbBusy = false
    private var adbTick by mutableIntStateOf(0)
    /** 0 = not typing, 1 = typing the pairing port, 2 = typing the 6-digit code, 3 = typing the TV's IP address. */
    var pairStep by mutableIntStateOf(0)
    var pairText by mutableStateOf("")
    private var pairPort = 0

    // ---- Quick tiles: Screen dim, Screenshot, Sleep, Shutdown ----
    /** Shutdown needs two presses of OK within 3 seconds. */
    private var shutdownArmed by mutableStateOf(false)
    private var armedAt = 0L

    private fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()

    private fun quickDim() {
        scope.launch { QuickActions.toggleDim(context)?.let(::toast) }
    }

    private fun quickScreenshot() {
        close() // so the panel is not in the picture
        scope.launch {
            val r = QuickActions.screenshot(context)
            toast(if (r.ok) "Saved: ${r.output}" else "Screenshot failed: ${r.output}")
        }
    }

    private fun quickSleep() {
        close()
        scope.launch {
            Shutter.close()
            val r = QuickActions.sleep(context)
            if (!r.ok) {
                Shutter.open()
                toast("Sleep failed: ${r.output}")
            } else {
                // If the screen stayed on after all, don't leave it covered.
                delay(3000)
                val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                if (power.isInteractive) Shutter.open()
            }
        }
    }

    private fun quickShutdown() {
        val now = System.currentTimeMillis()
        if (!shutdownArmed) {
            shutdownArmed = true
            armedAt = now
            scope.launch { delay(3000); shutdownArmed = false }
            return
        }
        if (now - armedAt < 500) return // ignore an accidental double press
        shutdownArmed = false
        close()
        scope.launch {
            val r = QuickActions.shutdown(context)
            if (!r.ok) toast("Shutdown failed: ${r.output}")
        }
    }

    val typing get() = passwordFor != null || pairStep != 0 || searchTyping || GetApp.typing

    /** The letters are going into the Settings search box. */
    private var searchTyping by mutableStateOf(false)
    private var searchText by mutableStateOf("")

    /** Round shortcuts: sections this TV really lets Glass open (up to 4), plus "All settings". */
    private val shortcuts: List<Section> by lazy {
        listOf(Section.Display, Section.Devices, Section.Apps, Section.Accessibility, Section.About)
            .filter(settings::available).take(4) + Section.All
    }

    /** The round buttons at the bottom: Display, Glass settings, Focus mode, Mute. */
    private val bottom: List<Section?> by lazy {
        val first = shortcuts.firstOrNull { it == Section.Display } ?: shortcuts.first()
        listOf(first, null, null, null)
    }

    private fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun open(section: Section) {
        val intent = settings.intent(section) ?: settings.intent(Section.All) ?: return
        onOpen(intent)
    }

    private fun askPermissions() {
        val wanted = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.NEARBY_WIFI_DEVICES)
            if (Build.VERSION.SDK_INT >= 31) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }.filter { sys.missing(it) }
        if (wanted.isNotEmpty()) onRequestPermissions(wanted.toTypedArray())
    }

    /** The picker the user wanted to open while the photo permission was still being asked for. */
    private var pendingPick: ImagePicker.Kind? = null

    /** The video list the user wanted to open while the video permission was still being asked for. */
    private var pendingVideoPick = false

    /** After the user answers the permission requests. */
    fun onPermissionsResult() {
        wifi.refresh()
        wifi.scan()
        bt.refresh()
        // The photo permission was asked for by the in-app picture picker: open it now.
        pendingPick?.let { kind ->
            pendingPick = null
            if (ImagePicker.hasPermission(context)) {
                ImagePicker.show(context, kind) { picked(kind) }
            } else {
                toast("Photo access is needed. Run: adb shell pm grant ${context.packageName} ${ImagePicker.permission()}")
            }
        }
        // The video permission was asked for by the video picker: open the list now.
        if (pendingVideoPick) {
            pendingVideoPick = false
            if (VideoPicker.hasPermission(context)) {
                openVideoPicker()
            } else {
                toast("Video access is needed. Run: adb shell pm grant ${context.packageName} ${VideoPicker.permission()}")
            }
        }
    }

    /** Opens the list of videos on this TV; the chosen one becomes the wallpaper (the first row = built-in). */
    private fun openVideoPicker() {
        if (!VideoPicker.hasPermission(context)) {
            pendingVideoPick = true
            onRequestPermissions(arrayOf(VideoPicker.permission()))
            return
        }
        VideoPicker.show(context) { uri ->
            HeroWallpaper.off(context)
            VideoSettings.setCustom(context, uri?.toString())
            VideoSettings.set(context, uri != null)
            if (uri != null) toast("Video saved")
            tick++
        }
    }

    fun open(target: CcPage) {
        fromSettings = false
        // Forget a tile left expanded last time. The panel can redraw while closing and bring
        // morphPage back after close() has cleared it, so this is reset here, on the way in.
        morphPage = null
        morph = androidx.compose.animation.core.Animatable(0f)
        when (target) {
            CcPage.Personalization -> openPersonalization(0)
            CcPage.Wallpapers -> openPersonalization(0)
            CcPage.Icons -> openPersonalization(1)
            CcPage.Clock -> openPersonalization(2)
            CcPage.Widgets -> openPersonalization(3)
            CcPage.GlassSettings -> openGlassSettings()
            else -> {
                page = target
                index = if (target == CcPage.Bluetooth) BLUETOOTH else 0
            }
        }
        rowKey = "toggle"
        wifi.start()
        bt.start()
        tick++
        levels.refresh()
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastAutoCheck > 60 * 60 * 1000L) {
            lastAutoCheck = nowMs
            checkUpdate(silent = true)
        }
    }

    fun close() {
        searchTyping = false
        updatePage = false
        appPage = false
        subPage = 0
        GetApp.typing = false
        leaveLog()
        fromSettings = false
        wifi.stop()
        bt.stop()
        passwordFor = null
        expanded = null
        morphPage = null
        pairStep = 0
        pairText = ""
        onClose()
    }

    // ---- Glass settings page ----

    private fun openGlassSettings() {
        openPersonalization(0)
        group = -1
        frontRow = 0
    }

    private fun selectGlass() {
        if (glassIndex == 0) openPersonalization(0) else openUpdate()
    }

    private fun moveGlass(dx: Int, dy: Int) {
        if (dx < 0) { page = CcPage.Main; return }
        if (dy != 0) glassIndex = (glassIndex + dy).coerceIn(0, 1)
    }

    // ---- Settings categories ----

    init { TileGlass.load(context); CcStyle.load(context) }

    private class SetRow(
        val title: String,
        val status: String,
        val adjust: ((Int) -> Unit)? = null,
        val run: () -> Unit,
    )

    private val UPDATE_PANE = 99
    private val APP_PANE = 98
    private val PAIR_PANE = 97
    private val ABOUT_PANE = 96
    private val REMOTE_PANE = 95
    /** The open Pair phone remote or About page, or 0. */
    private var subPage by mutableStateOf(0)
    private var pairRound by mutableStateOf(0)

    private val groupNames = listOf("Personalization", "Display & sound", "Network & devices", "Home content", "Apps", "Permissions & setup", "Toggle features", "System", "ADB setup", "Search results")
    private val FRONT_GROUPS = 8
    private var adbFrom = 7
    private val groupHints = listOf("Look and layout", "Brightness, volume, glass", "Wi-Fi, Bluetooth, Miracast",
        "Movies, anime, Live TV", "Hidden apps, Get app", "Launcher, services, ADB",
        "Turn features on or off",
        "Updates, units", "Connect once to allow Glass", "Settings that match your words")
    /** The drawing for each category above. */
    private val groupGlyphs = listOf(10, 13, 12, 15, 14, 11, 3, 16, 17, 10)
    /** Personalization in the order it is listed; the numbers are the pages' own ids. */
    private val personalOrder = listOf(0, 1, 5, 7, 2, 3, 8, 4, 6, 9)

    private fun subPage(open: () -> Unit) {
        open()
        fromSettings = true
    }

    private fun leaveDetail() {
        forgetArmed = null
        page = if (fromSettings) CcPage.Personalization else CcPage.Main
        fromSettings = false
    }

    private fun groupRows(g: Int): List<SetRow> {
        fun adb(title: String) = SetRow(title, "Set up") { openAdbSetup() }
        return when (g) {
            1 -> listOf(
                SetRow("Brightness", if (levels.canSetBrightness) "Left / Right" else "No access", { levels.adjustBrightness(it) }) {},
                SetRow("Volume", "Left / Right", { levels.adjustVolume(it) }) { levels.toggleMute() },
                SetRow("Screen dim", if (DimOverlay.on) "On" else "Off") { quickDim() },
                SetRow("Tile glass style", TileGlass.styleName, { TileGlass.toggleStyle(context, it) }) { TileGlass.toggleStyle(context) },
                SetRow("Tile glass strength", "${TileGlass.strength}%", { TileGlass.adjust(context, it) }) {},
                SetRow("Tile glass tint", TileGlass.tintName, { TileGlass.nextTint(context, it) }) { TileGlass.nextTint(context) },
                SetRow("Control Center animation", if (CcStyle.standard) "Standard" else "Enhanced", { CcStyle.toggle(context) }) { CcStyle.toggle(context) },
                SetRow("Wallpaper blur", if (TileGlass.wallpaperBlur) "On" else "Off", { TileGlass.toggleWallpaperBlur(context) }) { TileGlass.toggleWallpaperBlur(context) },
                SetRow("Reduce transparency", if (TileGlass.reduce) "On" else "Off", { TileGlass.toggleReduce(context) }) { TileGlass.toggleReduce(context) },
            )
            2 -> listOf(
                SetRow("Wi-Fi", "") { subPage { open(CcPage.Wifi) } },
                SetRow("Bluetooth", "") { subPage { open(CcPage.Bluetooth) } },
                SetRow("Miracast", "") { openMiracast() },
            )
            3 -> listOf(
                SetRow("Movies & anime (TMDB key)", if (ForYou.hasKey) "On" else "Off") { ForYou.editKey(context) },
                SetRow("Gemini API key", if (AskAi.hasKey) "On" else "Off") { AskAi.editKey(context) },
                SetRow("App picker apps", "Choose") { AppPicker.chooseApps(context) },
                SetRow("Greeting", if (HeroWallpaper.on) "Locked" else if (Greeting.on) "On" else "Off") { if (HeroWallpaper.on) toast(LOCKED) else Greeting.toggle(context) },
                SetRow("Continue watching", if (MediaRows.continueOn) "On" else "Off") { MediaRows.toggle(context, false) },
                SetRow("Recommended", if (MediaRows.recommendOn) "On" else "Off") { MediaRows.toggle(context, true) },
                SetRow("Cards per row", "${MediaRows.count}") { MediaRows.nextCount(context) },
                SetRow("Watch apps", "Choose") { MediaRows.chooseApps(context) },
                SetRow("Live TV (IPTV)", if (repo.iptvOn) "On" else "Off") { repo.setIptv(!repo.iptvOn) },
                SetRow("All TV channels", if (MediaRows.channelsOn) "On" else "Off") { MediaRows.toggleChannels(context) },
            )
            4 -> listOf(
                SetRow("Hidden apps", "${repo.hiddenCount} hidden, OK shows all") { repo.unhideAll() },
                SetRow("Messaging", if (repo.messagingOn) "On" else "Off") { repo.setMessaging(!repo.messagingOn) },
                SetRow("Get app", "Download code or link") { openGetApp() },
            )
            5 -> listOf(
                adb("Default launcher"),
                adb("Home button"),
                adb("Control Center overlay"),
                adb("Recent apps previews"),
                adb("Secure settings"),
                adb("Media listener"),
                adb("Location"),
                adb("Brightness access"),
                SetRow("ADB connection", "") { openAdbSetup() },
            )
            6 -> {
                fun sw(title: String, on: Boolean, locked: Boolean = false, flip: () -> Unit) =
                    SetRow(title, if (locked) "Locked" else if (on) "On" else "Off") { if (locked) toast(LOCKED) else flip() }
                val hero = HeroWallpaper.on
                listOf(
                    // These cost the most on a weak TV. Liquid glass off draws solid panels everywhere.
                    sw("Phone remote", com.fares.glass.sys.RemoteServer.on) { com.fares.glass.sys.RemoteServer.toggle(context) },
                    sw("Ask AI", AskAi.on) { AskAi.toggle(context) },
                    sw("Liquid glass", !TileGlass.reduce) { TileGlass.toggleReduce(context) },
                    sw("Wallpaper blur", TileGlass.wallpaperBlur) { TileGlass.toggleWallpaperBlur(context) },
                    sw("Rain on glass", RainSettings.level > 0) { RainSettings.toggle() },
                    sw("Enhanced animations", !CcStyle.standard) { CcStyle.toggle(context) },
                    sw("Verse", Features.verse, hero) { Features.toggleVerse() },
                    sw("Music", Features.music, hero) { Features.toggleMusic() },
                    sw("Lyrics", Features.lyrics, hero) { Features.toggleLyrics() },
                    SetRow("Weather", if (DepthSettings.on) "Under the clock" else if (Features.weather) "On" else "Off") {
                        if (DepthSettings.on) toast("Simple mode shows the weather under the clock") else Features.toggleWeather()
                    },
                    sw("Clock", Features.clock, hero) { Features.toggleClock() },
                    sw("TV alerts", Features.tvNotices, hero) { Features.toggleTvNotices() },
                    sw("Greeting", Greeting.on, hero) { Greeting.toggle(context) },
                    sw("Continue watching", MediaRows.continueOn) { MediaRows.toggle(context, false) },
                    sw("Recommended", MediaRows.recommendOn) { MediaRows.toggle(context, true) },
                    sw("Live TV (IPTV)", repo.iptvOn) { repo.setIptv(!repo.iptvOn) },
                    sw("All TV channels", MediaRows.channelsOn) { MediaRows.toggleChannels(context) },
                    sw("Messaging", repo.messagingOn) { repo.setMessaging(!repo.messagingOn) },
                    sw("Expand cover art", PlayerIdle.enabled) { PlayerIdle.toggle(context) },
                )
            }
            7 -> listOf(
                SetRow("Pair phone remote", "Open") { subPage = PAIR_PANE },
                SetRow("Download remote app", "Open") { subPage = REMOTE_PANE },
                SetRow("About", "Open") { subPage = ABOUT_PANE },
                SetRow("Check for update", updateStatus.ifEmpty { "Press OK to check" }) { openUpdate() },
                SetRow("Temperature unit", if (TempUnit.fahrenheit) "Fahrenheit (\u00B0F)" else "Celsius (\u00B0C)") { TempUnit.toggle(context) },
            )
            8 -> adbRows()
            SEARCH_GROUP -> searchRows()
            else -> emptyList()
        }
    }

    // ---- Search ----

    private val SEARCH_GROUP = 9
    private var query by mutableStateOf("")

    /** Every setting as (the words to search, the row that takes you there). */
    private fun searchIndex(): List<Pair<String, SetRow>> {
        val found = mutableListOf<Pair<String, SetRow>>()
        fun add(title: String, where: String, run: () -> Unit) {
            found.add("$title $where" to SetRow(title, where, run = run))
        }
        // A Personalization page, with the focus on one of its choices when pane is given.
        fun page(title: String, where: String, cat: Int, pane: Int = -1) = add(title, where) {
            openPersonalization(cat)
            if (pane >= 0) { personalZone = 1; paneIndex = pane }
        }
        listOf("Wallpaper" to 0, "Icon pack" to 1, "Dock & icons" to 5, "Layout" to 7, "Clock" to 2, "Widgets" to 3,
            "Font" to 8, "Animations" to 4, "Simple mode" to 6, "Family chat" to 9)
            .forEach { (title, cat) -> page(title, "Personalization", cat) }
        val dock = DockSettings.rows()
        dock.forEachIndexed { i, r -> page(r.first, "Dock & icons", 5, i) }
        page("Expand cover art", "Dock & icons", 5, dock.size)
        ClockSettings.rows().forEachIndexed { i, r -> page(r.first, "Clock", 2, ClockStyle.COUNT + i) }
        widgetItems().forEachIndexed { i, w -> page(w.title, "Widgets", 3, i) }
        page("Import font file", "Font", 8, 0)
        page("Use default font", "Font", 8, 1)
        page("Choose background", "Simple mode", 6, 6)
        page("Choose cutout", "Simple mode", 6, 7)
        add("Toggle features", "Settings") { group = 6; groupRow = 0 }
        // Its switches are already listed under their own categories.
        for (g in 1 until FRONT_GROUPS) if (g != 6) groupRows(g).forEachIndexed { i, r ->
            add(r.title, groupNames[g]) { group = g; groupRow = i }
        }
        return found
    }

    private fun searchRows(): List<SetRow> {
        val words = query.lowercase().split(" ").filter { it.isNotEmpty() }
        val hits = searchIndex().filter { (text, _) -> words.all { it in text.lowercase() } }.map { it.second }
        val again = SetRow(if (hits.isEmpty()) "No settings found" else "Search again", "\u201C$query\u201D") { openSearch() }
        return listOf(again) + hits
    }

    private fun openSearch() {
        searchText = if (group == SEARCH_GROUP) query else ""
        searchTyping = true
    }

    private fun submitSearch() {
        searchTyping = false
        val text = searchText.trim()
        if (text.isEmpty()) return
        query = text
        group = SEARCH_GROUP
        groupRow = 0
    }

    /** The white search box at the top of Settings. What is typed shows inside it. */
    @Composable
    private fun SearchBox(focused: Boolean, shown: String) {
        val f = focusAmount(focused)
        val shape = RoundedCornerShape(14.dp)
        val gray = Color(0xFF8E8E93)
        val field = remember { FocusRequester() }
        val keyboard = LocalSoftwareKeyboardController.current
        LaunchedEffect(searchTyping) {
            if (searchTyping && focused) {
                field.requestFocus()
                keyboard?.show()
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .graphicsLayer { scaleX = 1f + 0.03f * f; scaleY = 1f + 0.03f * f }
                .background(White, shape)
                .border(2.dp, WifiBlue.copy(alpha = f.coerceIn(0f, 1f)), shape)
                .pointerInput(Unit) { detectTapGestures { openSearch() } }
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                val text = if (searchTyping) searchText else shown
                if (text.isEmpty()) BasicText("Search", style = txt(gray, 15.sp, FontWeight.Medium))
                if (searchTyping && focused) {
                    BasicTextField(
                        value = searchText,
                        onValueChange = { searchText = it },
                        singleLine = true,
                        textStyle = txt(Ink, 15.sp, FontWeight.Medium),
                        cursorBrush = SolidColor(WifiBlue),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            keyboard?.hide()
                            submitSearch()
                        }),
                        modifier = Modifier.fillMaxWidth().focusRequester(field),
                    )
                } else if (text.isNotEmpty()) {
                    BasicText(text, style = txt(Ink, 15.sp, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Icon(Icons.Rounded.Search, gray, 20)
        }
    }

    private fun openAdbSetup() {
        adbFrom = group
        group = 8
        groupRow = 0
        adbTick++
    }

    private fun devSetting(name: String) =
        Settings.Global.getInt(context.contentResolver, name, 0) == 1

    private fun openSystem(action: String) {
        val opened = runCatching { onOpen(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        if (!opened) open(Section.All)
    }

    /** One press: connect to ADB, then grant every permission Glass uses. */
    private fun adbAllowAll() {
        if (adbBusy) return
        adbBusy = true
        adbStatus = "Connecting\u2026 choose Always allow on the TV"
        scope.launch {
            var r = AdbController.connect(context)
            adbConnected = r.ok
            if (r.ok) {
                adbStatus = "Allowing\u2026"
                val failed = listOf(
                    AdbController.CMD_WRITE_SECURE, AdbController.CMD_MEDIA_LISTENER,
                    AdbController.CMD_LOCATION, AdbController.CMD_WRITE_SETTINGS,
                ).count { !AdbController.run(context, it).ok }
                adbStatus = if (failed == 0) "Done" else "$failed could not be allowed"
            } else adbStatus = "Not connected. Check steps 1 and 2."
            adbBusy = false
            levels.refresh()
            adbTick++
        }
    }

    private fun adbRows(): List<SetRow> {
        @Suppress("UNUSED_EXPRESSION") adbTick
        fun state(done: Boolean, no: String = "Needed") = if (done) "Allowed" else no
        return listOf(
            SetRow("Connect and allow all", if (adbBusy) "Working\u2026" else "OK") { adbAllowAll() },
            SetRow("1. Developer options", if (devSetting(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED)) "On" else "Tap Build number 7 times") {
                openSystem(if (devSetting(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED)) Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS
                    else Settings.ACTION_DEVICE_INFO_SETTINGS)
            },
            SetRow("2. USB debugging", if (devSetting(Settings.Global.ADB_ENABLED)) "On" else "Turn on") {
                openSystem(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            },
            SetRow("Connect by IP address", AdbController.localIp() ?: "No network") {
                onOpen(Intent(context, com.fares.glass.AdbIpActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            },
            SetRow("Secure settings", state(adbSecure())) { adbRun(AdbController.CMD_WRITE_SECURE) },
            SetRow("Media listener", state(adbListener())) { adbRun(AdbController.CMD_MEDIA_LISTENER) },
            SetRow("Location", state(adbLocation())) { adbRun(AdbController.CMD_LOCATION) },
            SetRow("Brightness", state(Settings.System.canWrite(context))) { adbRun(AdbController.CMD_WRITE_SETTINGS) },
            SetRow("Default launcher", state(isDefaultHome(), "Set")) { adbRun(AdbController.CMD_DEFAULT_HOME) },
            SetRow("Home button", state(AdbController.isAccessibilityOn(context, AdbController.HOME_SERVICE), "Enable")) { adbEnable(AdbController.HOME_SERVICE) },
            SetRow("Recent apps previews", state(AdbController.isAccessibilityOn(context, AdbController.PREVIEW_SERVICE), "Enable")) { adbEnable(AdbController.PREVIEW_SERVICE) },
            SetRow("Control Center overlay", state(AdbController.isAccessibilityOn(context, AdbController.OVERLAY_SERVICE), "Enable")) { adbEnable(AdbController.OVERLAY_SERVICE) },
        )
    }

    private fun selectGroup() {
        if (group < 0) {
            if (frontRow < 0) openSearch() else if (frontRow == 0) openPersonalization(0) else {
                group = frontRow
                groupRow = 0
            }
        } else {
            groupRows(group).getOrNull(groupRow)?.run?.invoke()
        }
    }

    private fun moveGroup(dx: Int, dy: Int) {
        if (group < 0) {
            if (dy != 0) frontRow = (frontRow + dy).coerceIn(-1, FRONT_GROUPS - 1)
            else if (dx > 0) selectGroup()
            return
        }
        val rows = groupRows(group)
        if (dy != 0) groupRow = (groupRow + dy).coerceIn(0, rows.lastIndex)
        else rows.getOrNull(groupRow)?.adjust?.invoke(dx)
    }

    // ---- Check for update ----

    private fun versionParts(v: String): List<Int> =
        Regex("\\d+").findAll(v).mapNotNull { it.value.toIntOrNull() }.toList()

    private fun isNewer(remote: String, local: String): Boolean {
        val a = versionParts(remote)
        val b = versionParts(local)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun fetchLatestRelease(): Result<Pair<String, String>> = try {
        val conn = URL("https://api.github.com/repos/$UPDATE_REPO/releases/latest").openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            when (conn.responseCode) {
                200 -> {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(body)
                    Result.success(
                        json.getString("tag_name") to json.optString("html_url", "https://github.com/$UPDATE_REPO/releases"),
                    )
                }
                404 -> Result.failure<Pair<String, String>>(Exception("No release has been published on GitHub yet."))
                else -> Result.failure<Pair<String, String>>(Exception("GitHub answered ${conn.responseCode}. Try again later."))
            }
        } finally {
            conn.disconnect()
        }
    } catch (e: Exception) {
        Result.failure<Pair<String, String>>(Exception("Couldn't reach GitHub. Check the Wi-Fi."))
    }

    private var lastAutoCheck = 0L

    /** silent = true: runs in the background and only reports when a newer version exists. */
    private fun checkUpdate(silent: Boolean = false) {
        if (updateBusy) return
        if (silent && updateUrl != null) return
        updateBusy = true
        scope.launch {
            val local = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "0"
            val result = withContext(Dispatchers.IO) { fetchLatestRelease() }
            result.onSuccess { (tag, url) ->
                if (isNewer(tag, local)) {
                    updateUrl = url
                    updateStatus = "New version $tag available (you have $local). Press OK to see it."
                } else if (!silent) {
                    updateStatus = "You're up to date ($local)."
                }
            }.onFailure {
                if (!silent) updateStatus = it.message ?: "Couldn't check for updates."
            }
            updateBusy = false
        }
    }

    // ---- Personalization page ----

    private fun openPersonalization(category: Int) {
        updatePage = false
        subPage = 0
        appPage = false
        packs = CustomIcons.listPacks(context)
        packKeys = packs.keys.toList()
        val count = Wallpapers.count(context)
        // The normal wallpapers, then "Auto" (living room), "Desk", the video and the Ambient Minecraft.
        wallpaperNames = List(count + 5) { i ->
            when (i) {
                count + 4 -> "My photos"
                count + 3 -> "Ambient Minecraft"
                count -> "Auto (sky & weather)"
                count + 1 -> "Desk (time & weather)"
                count + 2 -> "My video"
                else -> runCatching { Wallpapers.name(context, i) }.getOrDefault("Wallpaper ${i + 1}")
            }
        }
        personalCat = category
        personalZone = 0
        paneIndex = 0
        group = 0
        fromSettings = false
        page = CcPage.Personalization
    }

    private fun paneCount(): Int = when (personalCat) {
        0 -> wallpaperNames.size
        1 -> 5 + 1 + packKeys.size
        2 -> ClockStyle.COUNT + ClockSettings.ROWS
        3 -> 6
        5 -> DockSettings.rows().size + 1
        6 -> 8
        7 -> LayoutSettings.COUNT + 1 + 3
        4 -> 2
        8 -> 2
        else -> 1
    }

    private fun paneCols(): Int = when (personalCat) {
        0, 2, 3 -> 2
        else -> 1
    }

    /** Moves the focus to the choices on the right, on the one that is in use. */
    private fun enterPane() {
        paneIndex = when (personalCat) {
            0 -> currentWallpaper()
            1 -> DockSettings.iconStyle
            2 -> repo.clockStyle
            else -> 0
        }
        personalZone = 1
    }

    private fun movePersonal(dx: Int, dy: Int) {
        if (personalZone == 0) {
            when {
                dy != 0 -> personalCat = personalOrder[(personalOrder.indexOf(personalCat) + dy).coerceIn(0, personalOrder.lastIndex)]
                dx > 0 -> enterPane()
                dx < 0 -> Unit // only Back leaves Settings
            }
            return
        }
        if (personalCat == 2) { moveClockPane(dx, dy); return }
        // Simple mode: Left and Right change the clock size, glass and style.
        if (personalCat == 6 && dx != 0 && paneIndex in 2..4) { stepSimple(paneIndex, dx); return }
        // Dock sliders take Left and Right; at the left end, Left goes back to the categories.
        if (personalCat == 5 && dx != 0) {
            val level = dockLevel(paneIndex)
            if (level != null && level.move(dx)) return
        }
        val n = paneCount()
        val cols = paneCols()
        val col = paneIndex % cols
        when {
            dx < 0 -> if (col == 0) personalZone = 0 else paneIndex -= 1
            dx > 0 -> if (col < cols - 1 && paneIndex + 1 < n) paneIndex += 1
            dy > 0 -> if (paneIndex + cols < n) paneIndex += cols
            dy < 0 -> if (paneIndex - cols >= 0) paneIndex -= cols
        }
    }

    /** Clock page: the style tiles (2 columns), then the settings rows (Right or OK changes the value). */
    private fun moveClockPane(dx: Int, dy: Int) {
        val styles = ClockStyle.COUNT
        if (paneIndex < styles) {
            val col = paneIndex % 2
            when {
                dx < 0 -> if (col == 0) personalZone = 0 else paneIndex -= 1
                dx > 0 -> if (col == 0 && paneIndex + 1 < styles) paneIndex += 1
                dy > 0 -> paneIndex = if (paneIndex + 2 < styles) paneIndex + 2 else styles
                dy < 0 -> if (paneIndex - 2 >= 0) paneIndex -= 2
            }
        } else {
            when {
                dx < 0 -> if (clockLevel(paneIndex - styles)?.move(-1) != true) personalZone = 0
                dx > 0 -> clockLevel(paneIndex - styles).let { if (it != null) it.move(1) else ClockSettings.cycle(paneIndex - styles) }
                dy > 0 -> if (paneIndex + 1 < styles + ClockSettings.ROWS) paneIndex += 1
                dy < 0 -> paneIndex = if (paneIndex - 1 >= styles) paneIndex - 1 else styles - 1
            }
        }
    }

    private fun selectPersonal() {
        if (personalZone == 0) { enterPane(); return }
        when (personalCat) {
            9 -> {
                context.startActivity(
                    android.content.Intent(context, com.fares.glass.FamilyChatActivity::class.java)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            8 -> if (paneIndex == 0) {
                context.startActivity(
                    android.content.Intent(context, com.fares.glass.FontImportActivity::class.java)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } else {
                Typo.imported(context).delete()
                context.startActivity(
                    android.content.Intent(context, com.fares.glass.MainActivity::class.java)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK),
                )
            }
            0 -> setWallpaper(paneIndex)
            1 -> if (paneIndex < 5) DockSettings.chooseIconStyle(paneIndex) else applyIconPack(if (paneIndex == 5) null else packKeys.getOrNull(paneIndex - 6))
            2 -> if (paneIndex < ClockStyle.COUNT) repo.changeClockStyle(paneIndex) else ClockSettings.cycle(paneIndex - ClockStyle.COUNT)
            3 -> if (HeroWallpaper.on && paneIndex != 3) toast(LOCKED) else when (paneIndex) {
                0 -> Features.toggleVerse()
                1 -> Features.toggleMusic()
                2 -> Features.toggleLyrics()
                3 -> if (DepthSettings.on) toast("Simple mode shows the weather under the clock") else Features.toggleWeather()
                4 -> Features.toggleClock()
                5 -> Features.toggleTvNotices()
            }
            5 -> if (paneIndex == DockSettings.rows().size) PlayerIdle.toggle(context) else DockSettings.cycle(paneIndex)
            6 -> when (paneIndex) {
                0 -> toggleSimpleMode()
                1 -> DepthSettings.toggleSunArc(context)
                2, 3, 4 -> stepSimple(paneIndex, 1)
                5 -> {
                    // Moved on the real screen, so Simple mode has to be showing.
                    if (!DepthSettings.on) toggleSimpleMode()
                    DepthSettings.beginMove()
                    close()
                }
                6 -> openPicker(ImagePicker.Kind.Background)
                else -> openPicker(ImagePicker.Kind.Cutout)
            }
            7 -> when {
                paneIndex < LayoutSettings.COUNT -> {
                    LayoutSettings.begin(paneIndex)
                    close() // the home screen is shown so the part can be moved there
                }
                paneIndex == LayoutSettings.COUNT -> LayoutSettings.reset()
                else -> LayoutSettings.toggleIcon(paneIndex - LayoutSettings.COUNT - 1)
            }
            else -> if (paneIndex == 1) RainSettings.cycle() else { sys.cycleAnimations(); tick++ }
        }
    }

    // ---- Simple mode (depth wallpaper) ----

    /** Turns the depth wallpaper (your photo, big clock behind the cutout) on or off. It replaces the video while on. */
    private fun toggleSimpleMode() {
        val turnOn = !DepthSettings.on
        if (turnOn) HeroWallpaper.off(context)
        if (turnOn) {
            VideoSettings.set(context, false)
        }
        DepthSettings.set(context, turnOn)
    }

    /**
     * Opens the in-app picture picker (a grid of the photos on the TV). It needs the photo permission:
     * the first time it is asked for, and the picker opens as soon as it is granted.
     */
    private fun picked(kind: ImagePicker.Kind) {
        HeroWallpaper.off(context)
        if (kind != ImagePicker.Kind.Slides) {
            reloadDepth()
            return
        }
        VideoSettings.set(context, false)
        SlideSettings.set(context, true)
    }

    private fun openPicker(kind: ImagePicker.Kind) {
        if (!ImagePicker.hasPermission(context)) {
            pendingPick = kind
            onRequestPermissions(arrayOf(ImagePicker.permission()))
            return
        }
        ImagePicker.show(context, kind) { picked(kind) }
    }

    /** A picture was saved: switching Simple mode off and on makes the home screen read it again. */
    private fun reloadDepth() {
        VideoSettings.set(context, false)
        DepthSettings.set(context, false)
        DepthSettings.set(context, true)
        toast("Picture saved")
        tick++
    }

    // ---- Icon pack ----

    /** Saves the choice, loads the pack, and redraws every tile with it. */
    private fun applyIconPack(pkg: String?) {
        iconPack = pkg
        context.getSharedPreferences("glass_icons", Context.MODE_PRIVATE)
            .edit().putString("icon_pack", pkg).apply()
        scope.launch {
            withContext(Dispatchers.Default) { CustomIcons.selectPack(context, pkg) }
            repo.rebuildTiles()
        }
    }

    private fun iconPackLabel(pkg: String?): String {
        if (pkg == null) return "Default"
        return packs[pkg] ?: runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)
    }

    // ---- Wallpaper ----

    private val profile = "https://github.com/lwrnccena-ctrl"

    private fun openProfile() {
        runCatching {
            context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(profile))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { toast(profile) }
    }

    @Composable
    private fun PairPane() {
        var round by remember { mutableStateOf(0) }
        val code = remember(round, pairRound) { com.fares.glass.sys.RemoteServer.pairingCode(context) }
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (code == null) BasicText("Connect the TV to Wi-Fi first", style = txt(White, 18.sp, FontWeight.Medium))
            else {
                androidx.compose.foundation.Image(code.asImageBitmap(), "Pairing QR code",
                    Modifier.size(240.dp).clip(RoundedCornerShape(16.dp)))
                Spacer(Modifier.height(16.dp))
                BasicText("Scan with Glass Remote", style = txt(White, 18.sp, FontWeight.SemiBold))
                Spacer(Modifier.height(6.dp))
                BasicText("Hold OK to unpair all phones", style = txt(White.copy(alpha = 0.6f), 13.sp, FontWeight.Medium))
            }
        }
    }

    @Composable
    private fun RemoteAppPane() {
        val code = remember { com.fares.glass.sys.RemoteServer.downloadCode() }
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            androidx.compose.foundation.Image(code.asImageBitmap(), "Download QR code",
                Modifier.size(240.dp).clip(RoundedCornerShape(16.dp)))
            Spacer(Modifier.height(16.dp))
            BasicText("Scan with your phone camera", style = txt(White, 18.sp, FontWeight.SemiBold))
            Spacer(Modifier.height(6.dp))
            BasicText("Android phones only", style = txt(White.copy(alpha = 0.6f), 13.sp, FontWeight.Medium))
        }
    }

    @Composable
    private fun AboutPane() {
        val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }
        val soft = txt(White.copy(alpha = 0.7f), 14.sp, FontWeight.Medium)
        Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.Center) {
            BasicText("GlassLauncher", style = txt(White, 24.sp, FontWeight.SemiBold))
            BasicText("Version $version", style = soft)
            Spacer(Modifier.height(14.dp))
            BasicText("A home screen for your TV with a liquid glass look. Your apps, shows and settings, all in one place.", style = soft)
            Spacer(Modifier.height(14.dp))
            BasicText("Movie and anime picks, full-screen hero wallpapers, music and lyrics, weather and clock, Control Center, " +
                "and Ask AI powered by Gemini.", style = soft)
            Spacer(Modifier.height(14.dp))
            BasicText("Made by", style = soft)
            Tap({ openProfile() }) {
                BasicText("lwrnccena-ctrl  \u203A", style = txt(Color(0xFF8AB4F8), 16.sp, FontWeight.SemiBold))
            }
            BasicText("\u00A9 2026 lwrnccena-ctrl", style = soft)
            Spacer(Modifier.height(14.dp))
            BasicText("This product uses the TMDB API but is not endorsed or certified by TMDB.", style = soft)
        }
    }

    /**
     * Picks one wallpaper. MainActivity only knows "next", so step back one and press "next".
     * The video is not part of those: it is a switch (VideoSettings) that sits on top of them,
     * and picking any normal wallpaper turns it off.
     */
    private fun setWallpaper(i: Int) {
        val n = Wallpapers.count(context) + 1 // the normal wallpapers + "Auto"
        if (i == n + 3) { // My photos: OK opens the picker (again, to change them)
            openPicker(ImagePicker.Kind.Slides)
            return
        }
        HeroWallpaper.off(context)
        SlideSettings.set(context, false)
        if (i == n + 1) { // Video
            // Already the wallpaper: OK again lets you choose which video.
            if (VideoSettings.active || !VideoSettings.hasCustom) { openVideoPicker(); return }
            VideoSettings.set(context, true)
            return
        }
        VideoSettings.set(context, false)
        // "Desk" and "Ambient Minecraft" are the Auto wallpaper drawn as the desk room / the valley instead of the living room.
        val desk = i == n
        val valley = i == n + 2
        val target = if (desk || valley) n - 1 else i
        if (repo.wallpaperIndex % n == target && DeskSettings.on == desk && McSettings.valley == valley) return
        DeskSettings.set(context, desk)
        McSettings.set(context, valley)
        repo.setWallpaper((target - 1 + n) % n)
        onNextWallpaper()
    }

    /** Which card is in use: a normal wallpaper, Auto (living room), Desk or the video. */
    private fun currentWallpaper(): Int {
        val count = Wallpapers.count(context)
        if (SlideSettings.on) return count + 4
        if (VideoSettings.on) return count + 2
        val i = repo.wallpaperIndex % (count + 1)
        if (i == count && DeskSettings.on) return count + 1
        return if (i == count && McSettings.valley) count + 3 else i
    }

    private fun wallpaperStatus(): String {
        HeroWallpaper.row?.let { return it }
        if (VideoSettings.on) return "My video \u00B7 OK to change"
        return wallpaperNames.getOrNull(currentWallpaper())?.substringBefore(" (") ?: "Auto"
    }

    /** Name on a wallpaper card: the video card says "My video" once you chose your own. */
    private fun wallpaperLabel(i: Int, n: Int): String =
        wallpaperNames[i].substringBefore(" (")

    private fun animStatus(): String {
        @Suppress("UNUSED_EXPRESSION") tick
        val anim = sys.animationScale()
        return if (!sys.canWriteSettings()) str(R.string.cc_anim_adb) else when (anim) {
            1f -> str(R.string.cc_anim_normal)
            0f -> str(R.string.cc_anim_off)
            else -> str(R.string.cc_anim_fast, anim)
        }
    }

    // ---- ADB ----

    private fun adbSecure() =
        context.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == PackageManager.PERMISSION_GRANTED

    private fun adbListener() =
        (Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: "")
            .contains(context.packageName)

    private fun adbLocation() =
        context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Is Glass the launcher the Home button opens? */
    private fun isDefaultHome(): Boolean {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val found = context.packageManager.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)
        return found?.activityInfo?.packageName == context.packageName
    }

    private fun openAdb() {
        page = CcPage.Adb
        rowKey = "action:connect"
        adbTick++
    }

    private fun adbConnect(host: String? = null) {
        if (adbBusy) return
        adbBusy = true
        adbStatus = "Connecting… (accept the prompt on the TV)"
        scope.launch {
            val r = AdbController.connect(context, host)
            adbConnected = r.ok
            adbStatus = if (r.ok) "Connected" else r.output
            adbBusy = false
            adbTick++
        }
    }

    private fun adbRun(command: String) {
        if (adbBusy) return
        adbBusy = true
        adbStatus = "Running…"
        scope.launch {
            val r = AdbController.run(context, command)
            adbConnected = adbConnected || r.ok
            adbStatus = if (r.ok) "Done" else r.output
            adbBusy = false
            levels.refresh()
            adbTick++
        }
    }

    /** Switches on one of Glass's accessibility services over ADB, keeping the others. */
    private fun adbEnable(service: String) {
        if (adbBusy) return
        adbBusy = true
        adbStatus = "Enabling…"
        scope.launch {
            val r = AdbController.enableAccessibility(context, service)
            adbConnected = adbConnected || r.ok
            adbStatus = if (r.ok) "Done" else r.output
            adbBusy = false
            adbTick++
        }
    }

    /** Called when OK / Done is pressed in the text field (IP address, pairing port or code). */
    fun submitPair() {
        if (pairStep == 3) {
            val ip = pairText.trim()
            pairText = ""
            pairStep = 0
            if (ip.isNotEmpty()) adbConnect(ip) else adbStatus = "Type the TV's IP address."
            return
        }
        val text = pairText.filter(Char::isDigit)
        pairText = ""
        if (pairStep == 1) {
            pairPort = text.toIntOrNull() ?: 0
            pairStep = if (pairPort > 0) 2 else 0
            return
        }
        pairStep = 0
        if (pairPort <= 0 || text.length != 6) {
            adbStatus = "Enter the port, then the 6-digit code."
            return
        }
        if (adbBusy) return
        adbBusy = true
        adbStatus = "Pairing…"
        scope.launch {
            val r = AdbController.pair(context, pairPort, text)
            adbConnected = r.ok
            adbStatus = if (r.ok) "Paired and connected" else r.output
            adbBusy = false
            adbTick++
        }
    }

    // ---- Main page ----

    /** Wi-Fi (0), Bluetooth (1) and Hidden apps (2). */
    private fun tiles(): List<Tile> {
        @Suppress("UNUSED_EXPRESSION") tick
        return listOf(
            Tile(if (wifi.enabled) IosIcons.Wifi else IosIcons.WifiOff, "Wi-Fi",
                if (!wifi.enabled) str(R.string.cc_off) else wifi.current ?: str(R.string.cc_not_connected), wifi.enabled && wifi.current != null, WifiBlue),
            Tile(IosIcons.Bluetooth, "Bluetooth",
                when {
                    !bt.available -> str(R.string.cc_unavailable)
                    !bt.enabled -> str(R.string.cc_off)
                    else -> bt.paired.count { it.connected }.let {
                        if (it == 0) str(R.string.cc_no_devices) else context.resources.getQuantityString(R.plurals.cc_connected_count, it, it)
                    }
                }, bt.enabled, WifiBlue),
            Tile(IosIcons.Eye, str(R.string.cc_hidden_apps),
                if (repo.hiddenCount == 0) str(R.string.cc_hidden_none) else str(R.string.cc_hidden_count, repo.hiddenCount),
                repo.hiddenCount > 0, Green),
        )
    }

    /** A quick tile. [active] lights up its icon circle. */
    private fun placeholder(icon: ImageVector, title: String, accent: Color, status: String = "Placeholder", active: Boolean = false) =
        Tile(icon, title, status, active, accent)

    /** Opens the TV's cast / screen mirroring settings, or Display settings if there is none. */
    private fun openMiracast() {
        val pm = context.packageManager
        val actions = listOf(
            "android.settings.CAST_SETTINGS",
            "android.settings.WIFI_DISPLAY_SETTINGS",
            "com.android.settings.WIFI_DISPLAY_SETTINGS",
        )
        for (a in actions) {
            val i = Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (i.resolveActivity(pm) != null) { onOpen(i); return }
        }
        open(Section.Display)
    }

    private fun selectMain() {
        when (index) {
            WIFI -> { page = CcPage.Wifi; rowKey = "toggle"; askPermissions() }
            BLUETOOTH -> { page = CcPage.Bluetooth; rowKey = "toggle"; askPermissions() }
            MIRACAST -> if (NowPlaying.active) {
                CcRail.saved = MIRACAST; CcRail.tab = 1; CcRail.focus = 1; CcRail.onRail = false; CcRail.readVolume(context)
            } else onWeather()
            HIDDEN -> repo.unhideAll()
            BRIGHTNESS -> Unit // Up / Down change it
            VOLUME -> levels.toggleMute()
            DIM -> quickDim()
            SHOT -> quickScreenshot()
            SLEEP -> quickSleep()
            SHUTDOWN -> quickSleep()
            CcMediaTile -> when (mediaSub) {
                0 -> NowPlaying.previous()
                1 -> NowPlaying.togglePlayPause()
                else -> NowPlaying.next()
            }
            ADB_BTN -> open(Section.All)
            else -> {
                val s = bottom.getOrNull(index - FIRST_BOTTOM)
                when (index - FIRST_BOTTOM) {
                    FOCUS_SLOT -> FocusMode.toggle(context)
                    MUTE_SLOT -> levels.toggleMute()
                    else -> if (s == null) openGlassSettings() else open(s)
                }
            }
        }
    }

    private fun moveMain(dx: Int, dy: Int) {
        // Moving away from Shutdown cancels the "press OK again" confirmation.
        if (index != SHUTDOWN) shutdownArmed = false
        val i = index
        // The ADB button sits above the first row of tiles.
        if (i == ADB_BTN) {
            if (dy > 0) index = BLUETOOTH else if (dx < 0) index = WIFI
            return
        }
        // The two sliders are vertical: Up / Down change the value, Left / Right move the selection.
        if (dy != 0 && i == BRIGHTNESS) { levels.adjustBrightness(-dy); return }
        if (dy != 0 && i == VOLUME) { levels.adjustVolume(-dy); return }
        index = when (i) {
            WIFI -> when {
                dx > 0 -> BLUETOOTH
                dy > 0 -> MIRACAST
                dy < 0 -> ADB_BTN
                else -> i
            }
            BLUETOOTH -> when {
                dx < 0 -> WIFI
                dy > 0 -> BRIGHTNESS
                dy < 0 -> ADB_BTN
                else -> i
            }
            MIRACAST -> when {
                dx > 0 -> BRIGHTNESS
                dy < 0 -> WIFI
                dy > 0 -> DIM
                else -> i
            }
            HIDDEN -> when {
                dx > 0 -> BRIGHTNESS
                dy < 0 -> MIRACAST
                dy > 0 -> DIM
                else -> i
            }
            BRIGHTNESS -> when {
                dx < 0 -> MIRACAST
                dx > 0 -> VOLUME
                else -> i
            }
            VOLUME -> if (dx < 0) BRIGHTNESS else i
            DIM, SHOT, SLEEP, SHUTDOWN -> when {
                dx < 0 && i > DIM -> i - 1
                dx > 0 && i < SHUTDOWN -> i + 1
                dy < 0 -> when (i) { SLEEP -> BRIGHTNESS; SHUTDOWN -> VOLUME; else -> MIRACAST }
                dy > 0 -> FIRST_BOTTOM + (i - DIM).coerceAtMost(bottom.lastIndex)
                else -> i
            }
            else -> {
                val k = i - FIRST_BOTTOM
                when {
                    dx < 0 && k > 0 -> i - 1
                    dx > 0 && k < bottom.lastIndex -> i + 1
                    dy < 0 -> DIM + k.coerceIn(0, 3)
                    else -> i
                }
            }
        }
    }

    // ---- Widgets choices (Personalization) ----

    private fun widgetItems() = listOf(
        WidgetItem(Icons.Rounded.MenuBook, "Verse", Features.verse, if (HeroWallpaper.on) "Locked" else null),
        WidgetItem(Icons.Rounded.MusicNote, "Music", Features.music, if (HeroWallpaper.on) "Locked" else null),
        WidgetItem(Icons.Rounded.Subtitles, "Lyrics", Features.lyrics, if (HeroWallpaper.on) "Locked" else null),
        // In Simple mode the weather is drawn under the big clock, so this switch is locked off.
        WidgetItem(Icons.Rounded.WbSunny, "Weather", Features.weather && !DepthSettings.on, if (DepthSettings.on) "Under the clock" else null),
        WidgetItem(Icons.Rounded.AccessTime, "Clock", Features.clock, if (HeroWallpaper.on) "Locked" else null),
        WidgetItem(Icons.Rounded.Notifications, "TV alerts", Features.tvNotices, if (HeroWallpaper.on) "Locked" else null),
    )

    private fun baseClockName(style: Int): String = str(
        when (style) {
            ClockStyle.STACKED -> R.string.clock_stacked
            ClockStyle.ANALOG -> R.string.clock_analog
            ClockStyle.PILL -> R.string.clock_pill
            ClockStyle.FLIP -> R.string.clock_flip
            else -> R.string.clock_classic
        },
    )

    private fun clockName(style: Int): String = when (style) {
        ClockStyle.DIGITAL -> "Digital"
        ClockStyle.WORDS -> "Words"
        ClockStyle.RINGS -> "Rings"
        ClockStyle.NUMERALS -> "Numerals"
        ClockStyle.CALENDAR -> "Calendar"
        ClockStyle.NEON -> "Neon"
        ClockStyle.ELEGANT -> "Elegant"
        else -> baseClockName(style)
    }

    // ---- Detail pages (Wi-Fi, Bluetooth, ADB) ----

    private fun rows(page: CcPage = this.page): List<Line> = when (page) {
        CcPage.Wifi -> buildList {
            add(Line.Toggle("Wi-Fi", wifi.enabled))
            if (wifi.enabled) {
                add(Line.Header(str(R.string.wifi_networks)))
                wifi.networks.forEach { add(Line.Network(it)) }
                if (wifi.networks.isEmpty()) {
                    add(Line.Note(str(if (wifi.searching) R.string.wifi_searching else R.string.wifi_none_found)))
                }
                add(Line.Action(str(R.string.wifi_rescan), Icons.Rounded.Search))
            }
            wifi.status?.let { add(Line.Note(it)) }
            if (settings.available(Section.Network)) add(Line.Link(str(R.string.wifi_system_settings), Section.Network))
        }
        CcPage.Bluetooth -> buildList {
            add(Line.Toggle("Bluetooth", bt.enabled))
            if (bt.enabled) {
                add(Line.Header(str(R.string.bt_my_devices)))
                bt.paired.forEach {
                    add(Line.Device(it.address, it.name, str(if (it.connected) R.string.bt_connected_kind else R.string.bt_not_connected_kind, str(it.kind.label)),
                        iconFor(it.kind), true, it.connected))
                }
                if (bt.paired.isEmpty()) add(Line.Note(str(R.string.bt_none_paired)))
                add(Line.Header(str(R.string.bt_other_devices)))
                bt.found.forEach { add(Line.Device(it.address, it.name, str(R.string.bt_ok_to_pair, str(it.kind.label)), iconFor(it.kind), false, false)) }
                add(Line.Action(str(if (bt.discovering) R.string.bt_searching else R.string.bt_search), Icons.Rounded.Search))
            }
            bt.status?.let { add(Line.Note(it)) }
            if (settings.available(Section.Devices)) add(Line.Link(str(R.string.bt_system_settings), Section.Devices))
        }
        CcPage.Adb -> buildList {
            @Suppress("UNUSED_EXPRESSION") adbTick
            val secure = adbSecure()
            val listener = adbListener()
            val location = adbLocation()
            val canWrite = Settings.System.canWrite(context)
            val homeOn = AdbController.isAccessibilityOn(context, AdbController.HOME_SERVICE)
            val previewOn = AdbController.isAccessibilityOn(context, AdbController.PREVIEW_SERVICE)
            val overlayOn = AdbController.isAccessibilityOn(context, AdbController.OVERLAY_SERVICE)
            val isHome = isDefaultHome()
            add(Line.Action(if (adbConnected) "ADB connected" else "Connect", Icons.Rounded.Terminal, "connect"))
            add(Line.Header("Permissions"))
            add(Line.Cmd("secure", "Secure settings", if (secure) "Granted" else "OK to grant", secure))
            add(Line.Cmd("listener", "Media listener", if (listener) "Allowed" else "OK to allow", listener))
            add(Line.Cmd("location", "Location", if (location) "Granted" else "OK to grant", location))
            add(Line.Cmd("settings", "Brightness", if (canWrite) "Granted" else "OK to grant", canWrite))
            add(Line.Header("Services"))
            add(Line.Cmd("default_home", "Default launcher", if (isHome) "Glass is the default" else "OK to set", isHome))
            add(Line.Cmd("svc_home", "Home button", if (homeOn) "Enabled" else "OK to enable", homeOn))
            add(Line.Cmd("svc_preview", "Recent apps previews", if (previewOn) "Enabled" else "OK to enable", previewOn))
            add(Line.Cmd("svc_overlay", "Control Center overlay", if (overlayOn) "Enabled" else "OK to enable", overlayOn))
            if (adbStatus.isNotEmpty()) add(Line.Note(adbStatus))
        }
        else -> emptyList()
    }

    private fun iconFor(kind: BtKind) = when (kind) {
        BtKind.Audio -> Icons.Rounded.Headphones
        BtKind.Remote -> Icons.Rounded.SettingsRemote
        BtKind.Gamepad -> Icons.Rounded.SportsEsports
        BtKind.Phone -> Icons.Rounded.Smartphone
        BtKind.Computer -> Icons.Rounded.Computer
        BtKind.Other -> Icons.Rounded.Devices
    }

    private fun focusableRows(list: List<Line>) = list.indices.filter { list[it].focusable }

    /** Index of the selected item; if it has left the list, the first selectable one. */
    private fun rowIndex(list: List<Line>): Int =
        list.indexOfFirst { it.key == rowKey }.takeIf { it >= 0 } ?: focusableRows(list).firstOrNull() ?: 0

    private fun moveDetail(dy: Int) {
        val list = rows()
        val stops = focusableRows(list)
        if (stops.isEmpty()) return
        val pos = stops.indexOf(rowIndex(list)).coerceAtLeast(0)
        rowKey = list[stops[(pos + dy).coerceIn(0, stops.lastIndex)]].key
    }

    private fun selectDetail() {
        val list = rows()
        val r = list.getOrNull(rowIndex(list)) ?: return
        when (r) {
            is Line.Toggle -> if (page == CcPage.Wifi) {
                // Android 10+ doesn't let apps turn Wi-Fi on or off: open the system screen.
                if (!wifi.turn(!r.on)) {
                    if (wifi.viaAdb) scope.launch { wifi.turnAdb(!r.on) } else open(Section.Network)
                }
            } else {
                // Android 13+: turn on through the standard system dialog, turn off in Settings.
                if (!bt.turn(!r.on)) {
                    if (!r.on) onOpen(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    else open(Section.Devices)
                }
            }
            is Line.Network, is Line.Device -> {
                if (options(r).isEmpty()) bt.status = str(R.string.bt_protected)
                else { expanded = r.key; choice = 0 }
            }
            is Line.Action -> when (page) {
                CcPage.Wifi -> wifi.scan()
                CcPage.Bluetooth -> bt.discover()
                CcPage.Adb -> when (r.id) {
                    "connect" -> { pairText = AdbController.lastHost ?: AdbController.localIp() ?: ""; pairStep = 3 }
                }
                else -> Unit
            }
            is Line.Cmd -> when (r.id) {
                "secure" -> adbRun(AdbController.CMD_WRITE_SECURE)
                "listener" -> adbRun(AdbController.CMD_MEDIA_LISTENER)
                "location" -> adbRun(AdbController.CMD_LOCATION)
                "settings" -> adbRun(AdbController.CMD_WRITE_SETTINGS)
                "default_home" -> adbRun(AdbController.CMD_DEFAULT_HOME)
                "svc_home" -> adbEnable(AdbController.HOME_SERVICE)
                "svc_preview" -> adbEnable(AdbController.PREVIEW_SERVICE)
                "svc_overlay" -> adbEnable(AdbController.OVERLAY_SERVICE)
            }
            is Line.Link -> open(r.section)
            is Line.Pack -> applyIconPack(r.pkg)
            is Line.Wall -> setWallpaper(r.index)
            else -> Unit
        }
    }

    /** The buttons that open under a network or device. */
    private fun options(r: Line): List<Pair<String, () -> Unit>> = buildList {
        if (r is Line.Network) {
            val net = r.net
            val join: () -> Unit = {
                when {
                    !wifi.viaAdb && !wifi.canConnect -> open(Section.Network) // Android 10
                    wifi.needsPassword(net) -> { password = ""; passwordFor = net }
                    wifi.viaAdb -> { scope.launch { wifi.connectAdb(net, null) } }
                    else -> wifi.connect(net)
                }
            }
            val forget: () -> Unit = { scope.launch { wifi.forget(net.ssid) } }
            if (net.connected) add("Disconnect & forget" to forget)
            else {
                add("Connect" to join)
                if (net.saved) add("Forget" to forget)
            }
        } else if (r is Line.Device) {
            val dev = (bt.paired + bt.found).firstOrNull { it.address == r.address }
            if (!r.bonded) add("Pair" to { bt.pair(r.address) })
            else {
                if (dev?.kind == BtKind.Audio) add((if (r.connected) "Disconnect" else "Connect") to { bt.link(r.address, !r.connected) })
                if (dev?.protected != true) add("Unpair" to { bt.forget(r.address) })
            }
        }
    }

    fun submitPassword() {
        val net = passwordFor ?: return
        passwordFor = null
        val typed = password
        if (typed.isNotEmpty()) {
            if (wifi.viaAdb) scope.launch { wifi.connectAdb(net, typed) } else wifi.connect(net, typed)
        }
        password = ""
    }

    fun cancelPassword() {
        searchTyping = false
        GetApp.typing = false
        passwordFor = null
        password = ""
        pairStep = 0
        pairText = ""
    }

    /** Keys while the Control Center is open. Returns true if the key is consumed. */
    fun onKey(e: AndroidKey): Boolean {
        if (typing) {
            if (e.keyCode == AndroidKey.KEYCODE_BACK) {
                if (e.action == AndroidKey.ACTION_UP) cancelPassword()
                return true
            }
            return false // the text field and the on-screen keyboard handle the rest
        }
        if (e.action != AndroidKey.ACTION_DOWN) return true
        val (dx, dy) = when (e.keyCode) {
            AndroidKey.KEYCODE_DPAD_LEFT -> -1 to 0
            AndroidKey.KEYCODE_DPAD_RIGHT -> 1 to 0
            AndroidKey.KEYCODE_DPAD_UP -> 0 to -1
            AndroidKey.KEYCODE_DPAD_DOWN -> 0 to 1
            else -> 0 to 0
        }
        val menu = expanded
        if (menu != null && (page == CcPage.Wifi || page == CcPage.Bluetooth)) {
            val buttons = rows().firstOrNull { it.key == menu }?.let { options(it) }.orEmpty()
            when (e.keyCode) {
                AndroidKey.KEYCODE_DPAD_LEFT -> choice = (choice - 1).coerceAtLeast(0)
                AndroidKey.KEYCODE_DPAD_RIGHT -> choice = (choice + 1).coerceAtMost((buttons.size - 1).coerceAtLeast(0))
                AndroidKey.KEYCODE_DPAD_CENTER, AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_NUMPAD_ENTER ->
                    if (e.repeatCount == 0) { expanded = null; buttons.getOrNull(choice)?.second?.invoke() }
                AndroidKey.KEYCODE_BACK, AndroidKey.KEYCODE_DPAD_UP, AndroidKey.KEYCODE_DPAD_DOWN -> if (e.repeatCount == 0) expanded = null
                AndroidKey.KEYCODE_MENU -> close()
            }
            return true
        }
        if (page == CcPage.Personalization && appPage) {
            when (e.keyCode) {
                AndroidKey.KEYCODE_DPAD_CENTER, AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_NUMPAD_ENTER ->
                    if (e.repeatCount == 0) GetApp.press()
                in AndroidKey.KEYCODE_0..AndroidKey.KEYCODE_9 -> GetApp.digit("${e.keyCode - AndroidKey.KEYCODE_0}")
                AndroidKey.KEYCODE_BACK -> if (e.repeatCount == 0 && !GetApp.back()) appPage = false
                AndroidKey.KEYCODE_MENU -> close()
                else -> if ((dx != 0 || dy != 0) && !GetApp.move(dx, dy)) appPage = false
            }
            return true
        }
        if (page == CcPage.Personalization && subPage != 0) {
            when (e.keyCode) {
                AndroidKey.KEYCODE_DPAD_CENTER, AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_NUMPAD_ENTER ->
                    if (subPage == ABOUT_PANE) { if (e.repeatCount == 0) openProfile() }
                    else if (subPage == PAIR_PANE && e.repeatCount == 1) {
                        com.fares.glass.sys.RemoteServer.forget(context)
                        pairRound++
                        toast("All phones unpaired")
                    }
                AndroidKey.KEYCODE_BACK, AndroidKey.KEYCODE_DPAD_LEFT -> if (e.repeatCount == 0) subPage = 0
                AndroidKey.KEYCODE_MENU -> close()
            }
            return true
        }
        if (page == CcPage.Personalization && updatePage) {
            when (e.keyCode) {
                AndroidKey.KEYCODE_DPAD_CENTER, AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_NUMPAD_ENTER ->
                    if (e.repeatCount == 0) com.fares.glass.UpdateChecker.action(context)
                AndroidKey.KEYCODE_BACK, AndroidKey.KEYCODE_DPAD_LEFT -> if (e.repeatCount == 0) updatePage = false
                AndroidKey.KEYCODE_DPAD_UP, AndroidKey.KEYCODE_DPAD_DOWN -> notesMove += dy
                AndroidKey.KEYCODE_MENU -> close()
            }
            return true
        }
        when (e.keyCode) {
            AndroidKey.KEYCODE_DPAD_CENTER, AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_NUMPAD_ENTER ->
                if (e.repeatCount == 0) {
                    when (page) {
                        CcPage.Main -> when {
                            logIndex >= 0 -> clearFromLog()
                            CcRail.onRail -> Unit
                            CcRail.tab == 0 -> selectMain()
                            CcRail.press(context) -> close()
                        }
                        CcPage.GlassSettings -> selectGlass()
                        CcPage.Personalization -> if (group == 0) selectPersonal() else selectGroup()
                        else -> selectDetail()
                    }
                }
            AndroidKey.KEYCODE_BACK -> if (e.repeatCount == 0) {
                when (page) {
                    CcPage.Main -> close()
                    CcPage.Personalization -> when {
                        group == 0 && personalZone == 1 -> personalZone = 0
                        group == 8 -> { group = adbFrom; groupRow = 0 }
                        group >= 0 -> group = -1
                        else -> close()
                    }
                    else -> leaveDetail()
                }
            }
            AndroidKey.KEYCODE_MENU -> if (e.repeatCount == 0) close()
            else -> if (dx != 0 || dy != 0) {
                when (page) {
                    CcPage.Main -> when {
                        logIndex >= 0 -> {
                            if (dx > 0) leaveLog()
                            else if (dy != 0) logIndex = (logIndex + dy).coerceIn(0, Notices.log.size)
                        }
                        CcRail.onRail -> {
                            if (dy != 0) {
                                CcRail.tab = (CcRail.tab + dy).coerceIn(0, 2)
                                CcRail.focus = if (CcRail.tab == 1) 1 else 0
                                if (CcRail.tab == 1) CcRail.readVolume(context)
                            }
                            if (dx < 0) {
                                CcRail.onRail = false
                                if (CcRail.tab == 0) index = CcRail.saved
                            }
                        }
                        CcRail.tab == 0 -> {
                            // Right with nowhere further to go steps onto the side rail.
                            val before = index
                            moveMain(dx, dy)
                            // Left with nowhere further to go steps into the notification list.
                            if (dx < 0 && (index == before || index == CcMediaTile)) {
                                index = before
                                if (Notices.log.isNotEmpty()) {
                                    beforeLog = before
                                    index = -1
                                    logIndex = 0
                                }
                            }
                            if (dx > 0 && index == before) {
                                CcRail.saved = before
                                index = -1
                                CcRail.onRail = true
                            }
                        }
                        else -> CcRail.movePage(context, dx, dy)
                    }
                    CcPage.GlassSettings -> moveGlass(dx, dy)
                    CcPage.Personalization -> if (group == 0) movePersonal(dx, dy) else moveGroup(dx, dy)
                    else -> if (dx < 0) leaveDetail() else if (dy != 0) moveDetail(dy)
                }
            }
        }
        return true
    }

    // ---- Rendering ----

    /**
     * The Control Center. There is NO big panel behind it any more: every tile is its own piece of
     * liquid glass floating over the home screen, like the Apple TV Control Center.
     *
     * Each page is laid out at its final size and pinned to the top-right corner, so tiles are never
     * squeezed or clipped when the page changes (for example Glass settings -> Personalization).
     * [reveal] drives the open / close animation: the whole panel moves as one block (see openFromCorner).
     */
    private var previewBackdrop: Backdrop? = null

    @Composable
    fun Panel(backdrop: Backdrop, wallpaperName: String, reveal: CcReveal, modifier: Modifier) {
        androidx.compose.runtime.CompositionLocalProvider(LocalTileBackdrop provides backdrop) {
            PanelBody(backdrop, wallpaperName, reveal, modifier)
        }
    }

    @Composable
    private fun PanelBody(backdrop: Backdrop, wallpaperName: String, reveal: CcReveal, modifier: Modifier) {
        previewBackdrop = backdrop
        val absorb = remember(reveal) { AbsorbHost(reveal) }
        // The main page is taken apart on the way out; other pages leave as one block.
        val byPiece = { !CcStyle.standard && page == CcPage.Main && CcRail.tab == 0 }
        CompositionLocalProvider(LocalClear provides true, LocalAbsorb provides absorb) {
            Box(
                modifier
                    .size(PersonalWidth, maxOf(PanelHeight, PersonalHeight))
                    .onGloballyPositioned { absorb.bounds = it.boundsInRoot() }
                    .openFromCorner(reveal, byPiece)
                    .graphicsLayer {
                        alpha = if (!reveal.opening() && byPiece()) 1f else (reveal.progress() * 2f).coerceIn(0f, 1f)
                    },
            ) {
                val growing = (page == CcPage.Wifi || page == CcPage.Bluetooth) && !fromSettings
                if (growing) morphPage = page
                val shownPage = if (growing) CcPage.Main else page
                LaunchedEffect(growing) {
                    if (morphPage == null) morph.snapTo(0f) else {
                        morph.animateTo(if (growing) 1f else 0f,
                            androidx.compose.animation.core.tween(420, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                        if (!growing) morphPage = null
                    }
                }
                if (shownPage == CcPage.Main) {
                    var panelTop by remember { mutableFloatStateOf(0f) }
                    Box(Modifier.fillMaxSize().onGloballyPositioned { panelTop = it.boundsInRoot().top })
                    // Its first card starts level with the Wi-Fi tile.
                    val wifiTop = with(LocalDensity.current) {
                        if (row1Top < 0f) 60.dp else (row1Top - panelTop).coerceAtLeast(0f).toDp()
                    }
                    NotificationLog(
                        Modifier.align(Alignment.TopEnd)
                            .padding(top = (wifiTop - 6.dp).coerceAtLeast(0.dp), end = PanelWidth + 46.dp)
                            .width(196.dp).height(PanelHeight - 80.dp)
                            .absorbed()
                    )
                }
                AnimatedContent(
                    shownPage,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        val forward = targetState.ordinal > initialState.ordinal
                        // The old page fades out quickly before the new one fades in, so they don't overlap.
                        (slideInHorizontally(tween(260)) { if (forward) it / 4 else -it / 4 } + fadeIn(tween(200, delayMillis = 90))) togetherWith
                            (slideOutHorizontally(tween(220)) { if (forward) -it / 4 else it / 4 } + fadeOut(tween(110)))
                    },
                    label = "ccPage",
                ) { p ->
                    val pageW = if (p == CcPage.Personalization) PersonalWidth else if (p == CcPage.Main) PanelWidth + 44.dp else PanelWidth
                    val pageH = if (p == CcPage.Personalization) PersonalHeight else PanelHeight
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
                        Box(
                            Modifier
                                .requiredSize(pageW, pageH)
                                .padding(8.dp),
                        ) {
                            when (p) {
                                CcPage.Main -> {
                                    DisposableEffect(Unit) {
                                        onDispose {
                                            if (CcRail.onRail && CcRail.tab == 0) index = CcRail.saved
                                            CcRail.reset()
                                        }
                                    }
                                    Row(
                                        // Steps back while a tile is open. Only the layer changes, nothing is laid out again.
                                        Modifier.graphicsLayer {
                                            val v = morph.value.coerceIn(0f, 1f)
                                            alpha = 1f - v
                            scaleX = 1f - 0.18f * v
                            scaleY = 1f - 0.18f * v
                                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                        },
                                        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(Modifier.weight(1f).fillMaxHeight()) {
                                            CcPager { tab ->
                                                when (tab) {
                                                    1 -> CcMusicPage()
                                                    2 -> CcOutputPage()
                                                    else -> MainPage(reveal)
                                                }
                                            }
                                        }
                                        Box(Modifier.absorbed()) { CcSideRail() }
                                    }
                                }
                                CcPage.GlassSettings -> GlassSettingsPage()
                                CcPage.Personalization -> Unit // drawn full screen by SettingsScreen
                                CcPage.Wifi, CcPage.Bluetooth, CcPage.Adb -> DetailPage(p)
                                else -> Unit
                            }
                        }
                    }
                }
                morphPage?.let { p -> ExpandingPage(p, Modifier.align(Alignment.TopEnd)) }
            }
        }
    }

    /** The Wi-Fi or Bluetooth page, laid out once at full size and uncovered from the shape of its tile. */
    @Composable
    private fun ExpandingPage(p: CcPage, modifier: Modifier) {
        var originY by remember { mutableFloatStateOf(0f) }
        val top = remember { row1Top }
        Box(modifier.onGloballyPositioned { originY = it.positionInRoot().y }) {
            val shape = RoundedCornerShape(44.dp)
            // With a moving video or the Clear style there is no blur, so the panel stays dark to be readable.
            val glass = if (VideoSettings.active || TileGlass.clear) Modifier.background(Color(0xE61E1E28))
                // The same Liquid or Frosted glass as the tiles, shaded so the white text stays readable.
                else Modifier.glassEdge(true, 0f, shape).background(Color.Black.copy(alpha = 0.35f), shape)
            Box(
                Modifier.padding(end = 74.dp)
                    // Placed by layout, not by the layer, so the glass knows where it is on screen.
                    .offset { IntOffset(0, (top - originY).coerceAtLeast(0f).toInt()) }
                    .size((PanelHeight - 16.dp) * (570f / 1016f), 410.dp)
                    .graphicsLayer {
                        val v = morph.value.coerceIn(0f, 1f)
                        alpha = v
                        val k = if (page == p) 0.88f + 0.12f * v else 1f
                        scaleX = k; scaleY = k
                    }
                    .clip(shape)
                    .then(glass),
            ) { DetailPage(p) }
        }
    }

    @Composable
    private fun MainPage(reveal: CcReveal) {
        val clear = LocalClear.current
        val (time, date) = rememberClock(rememberNow())
        val t = tiles()
        Column(Modifier.fillMaxSize().wrapContentWidth(Alignment.CenterHorizontally).width((PanelHeight - 16.dp) * (570f / 1016f))) {
            // Clock on the left, round ADB button on the right.
            Row(
                Modifier.fillMaxWidth().gapShift(reveal, 0),
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1f).absorbed()) {
                    BasicText(time, style = txt(White, 28.sp, FontWeight.Bold).shade(clear))
                    BasicText(date, style = txt(White.copy(alpha = 0.7f), 13.sp, FontWeight.Medium).shade(clear))
                }
                Tap({ CcRail.onRail = false; CcRail.tab = 0; index = ADB_BTN }) { Box(Modifier.absorbed()) { RoundButton(IosIcons.Gear, index == ADB_BTN) } }
            }
            Spacer(Modifier.height(8.dp))

            // Row 1: Wi-Fi | Bluetooth
            Row(
                Modifier.fillMaxWidth().gapShift(reveal, 1).onGloballyPositioned {
                    val b = it.boundsInRoot()
                    row1Top = b.top
                    row1Height = b.height
                },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Tap({ CcRail.onRail = false; CcRail.tab = 0; index = WIFI }) { ModuleTile(t[0], index == WIFI, Modifier.weight(1f)
                    .onGloballyPositioned { wifiRect = it.boundsInRoot() }
                    .absorbed()
                    ) }
                Tap({ CcRail.onRail = false; CcRail.tab = 0; index = BLUETOOTH }) { ModuleTile(t[1], index == BLUETOOTH, Modifier.weight(1f)
                    .onGloballyPositioned { btRect = it.boundsInRoot() }
                    .absorbed()
                    ) }
            }
            Spacer(Modifier.height(8.dp))

            // Rows 2-3: Miracast / Hidden apps on the left, two vertical sliders on the right.
            Row(
                Modifier.fillMaxWidth().gapShift(reveal, 2).height(TileHeight * 2 + 8.dp).onGloballyPositioned { row2Top = it.boundsInRoot().top },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Tap({ CcRail.onRail = false; CcRail.tab = 0; index = MIRACAST }) { SmartTile(index == MIRACAST, Modifier.weight(1f).fillMaxHeight().absorbed()) }
                // Up / Down change the level, OK on the volume mutes.
                Row(
                    Modifier.weight(1f).fillMaxHeight(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Tap({ CcRail.onRail = false; CcRail.tab = 0; index = BRIGHTNESS }) { VerticalLevelSlider(
                        IosIcons.Sun, SunYellow, levels.brightness,
                        if (levels.canSetBrightness) null else "No access", index == BRIGHTNESS,
                        Modifier.weight(1f).absorbed(),
                    ) }
                    Tap({ CcRail.onRail = false; CcRail.tab = 0; index = VOLUME }) { VerticalLevelSlider(
                        if (levels.volume == 0) IosIcons.SpeakerOff else IosIcons.Speaker,
                        SunYellow, levels.volume, null, index == VOLUME,
                        Modifier.weight(1f).absorbed(),
                    ) }
                }
            }
            Spacer(Modifier.height(8.dp))

            Column(Modifier.fillMaxWidth()) {
            // Row 4: four round, icon-only controls, one under each column.
            Row(Modifier.fillMaxWidth().gapShift(reveal, 3), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(IosIcons.Dim, IosIcons.Screenshot, IosIcons.Moon, IosIcons.Power).forEachIndexed { k, icon ->
                    Box(Modifier.weight(1f).absorbed(), contentAlignment = Alignment.Center) {
                        Tap({ CcRail.onRail = false; CcRail.tab = 0; index = DIM + k }) { RoundButton(icon, index == DIM + k, TileHeight, if (k == 0 && DimOverlay.on) Orange else null) }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().gapShift(reveal, 4),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                bottom.forEachIndexed { k, section ->
                    val focused = index == FIRST_BOTTOM + k
                    Box(Modifier.weight(1f).absorbed(), contentAlignment = Alignment.Center) {
                        when (k) {
                            FOCUS_SLOT -> Box {
                                FocusRipple(FocusMode.on, Modifier.size(TileHeight))
                                Tap({ CcRail.onRail = false; CcRail.tab = 0; index = FIRST_BOTTOM + k }) { RoundButton(IosIcons.Moon, focused, TileHeight, press = togglePress(FocusMode.on)) { f ->
                                    FocusIcon(FocusMode.on, f, Ink)
                                } }
                            }
                            MUTE_SLOT -> {
                                val muted = levels.volume == 0
                                Tap({ CcRail.onRail = false; CcRail.tab = 0; index = FIRST_BOTTOM + k }) { RoundButton(IosIcons.Speaker, focused, TileHeight, press = togglePress(muted)) { f ->
                                    MuteIcon(muted, f, Ink)
                                } }
                            }
                            else -> Box {
                                Tap({ CcRail.onRail = false; CcRail.tab = 0; index = FIRST_BOTTOM + k }) { RoundButton(
                                    when (section) {
                                        null -> IosIcons.Sliders
                                        Section.Display -> IosIcons.Tv
                                        else -> section.icon
                                    },
                                    focused, TileHeight,
                                ) }
                                if (section == null && updateUrl != null) {
                                    Box(Modifier.align(Alignment.TopEnd).size(11.dp).clip(CircleShape).background(Color(0xFFFF453A)))
                                }
                            }
                        }
                    }
                }
            }
            }
            Spacer(Modifier.height(6.dp))
            val k = index - FIRST_BOTTOM
            BasicText(
                when {
                    index == ADB_BTN -> str(Section.All.title)
                    index == MIRACAST -> if (NowPlaying.active) "Now playing" else "Weather"
                    index == DIM -> if (DimOverlay.on) "Screen dim \u00B7 On" else "Screen dim \u00B7 Off"
                    index == SHOT -> "Screenshot"
                    index == SLEEP -> "Sleep"
                    index == SHUTDOWN -> "Power"
                    k in bottom.indices -> {
                        val s = bottom[k]
                        if (k == FOCUS_SLOT) (if (FocusMode.on) "Focus \u00B7 On" else "Focus \u00B7 Off") else if (k == MUTE_SLOT) (if (levels.volume == 0) "Mute \u00B7 On" else "Mute \u00B7 Off") else if (s == null) (if (updateUrl != null) "Glass settings \u00B7 Update available" else "Glass settings") else str(s!!.title)
                    }
                    else -> " "
                },
                Modifier.fillMaxWidth(),
                style = txt(White.copy(alpha = 0.85f), 13.sp, FontWeight.SemiBold)
                    .copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    .shade(clear),
            )
        }
    }

    /** Notifications from the last five minutes, newest first. OK clears the selected one. */
    @Composable
    private fun NotificationLog(modifier: Modifier) {
        val clear = LocalClear.current
        val list = rememberLazyListState()
        val size = Notices.log.size
        val newest = Notices.log.firstOrNull()
        // Cards also leave by themselves: keep the selection on one that exists.
        LaunchedEffect(size) {
            if (size == 0) leaveLog() else if (logIndex > size) logIndex = size
        }
        LaunchedEffect(logIndex, newest) {
            if (size > 0) list.animateScrollToItem((logIndex - 2).coerceAtLeast(0))
        }
        LazyColumn(
            modifier,
            state = list,
            contentPadding = PaddingValues(6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(Notices.log, key = { _, n -> n.id }) { i, n ->
                val f = focusAmount(logIndex == i)
                val fg = lerp(White, Ink, f)
                val shape = RoundedCornerShape(26.dp)
                Column(
                    Modifier.animateItem()
                        .fillMaxWidth()
                        .graphicsLayer { scaleX = 1f + 0.05f * f; scaleY = 1f + 0.05f * f }
                        .background(lerp(restFill(clear, 0.10f), White.copy(alpha = 0.95f), f), shape)
                        .glassEdge(clear, f, shape)
                        .pointerInput(n) { detectTapGestures { Notices.log.remove(n) } }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        n.icon?.let {
                            Image(it, null, Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)))
                            Spacer(Modifier.width(6.dp))
                        }
                        BasicText(
                            n.app, Modifier.weight(1f), style = txt(fg.copy(alpha = 0.65f), 11.sp).shade(f < 0.5f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (n.title.isNotEmpty()) {
                        BasicText(n.title, style = txt(fg, 13.sp, FontWeight.SemiBold).shade(f < 0.5f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (n.text.isNotEmpty()) {
                        BasicText(n.text, style = txt(fg.copy(alpha = 0.85f), 12.sp).shade(f < 0.5f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (size > 0) item(key = "clearAll") {
                val f = focusAmount(logIndex == size)
                val shape = RoundedCornerShape(26.dp)
                Box(
                    Modifier.animateItem()
                        .fillMaxWidth()
                        .background(lerp(restFill(clear, 0.10f), White.copy(alpha = 0.95f), f), shape)
                        .glassEdge(clear, f, shape)
                        .pointerInput(Unit) { detectTapGestures { Notices.log.clear() } }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) { BasicText("Clear all", style = txt(lerp(White, Ink, f), 12.sp, FontWeight.SemiBold)) }
            }
        }
    }

    /** Right side of Software Update, inside Settings. */
    @Composable
    private fun UpdatePane() {
        val update = com.fares.glass.UpdateChecker
        val release = update.release
        val progress = update.progress
        val downloading = progress >= 0
        val filled by animateFloatAsState(progress.coerceAtLeast(0) / 100f, tween(200), label = "updateFill")
        val shape = RoundedCornerShape(14.dp)
        Column(Modifier.fillMaxSize().padding(8.dp)) {
            Column(Modifier.fillMaxWidth().weight(1f)) {
                val notes = release?.notes?.takeIf { it.isNotEmpty() } ?: bundledNotes
                var moved by remember { mutableIntStateOf(notesMove) }
                LaunchedEffect(notesMove) {
                    val presses = notesMove - moved
                    moved = notesMove
                    // A third of the visible notes for each press.
                    if (presses != 0) notesScroll.animateScrollBy(presses * (notesScroll.viewportSize / 3).coerceAtLeast(60).toFloat())
                }
                Column(Modifier.fillMaxSize().background(White.copy(alpha = 0.1f), shape).padding(16.dp)) {
                    if (release == null) {
                        BasicText(update.message, style = txt(White, 14.sp, FontWeight.SemiBold))
                        Spacer(Modifier.height(8.dp))
                    }
                    BasicText("Changelogs", style = txt(White.copy(alpha = 0.6f), 13.sp, FontWeight.SemiBold))
                    Column(
                        Modifier.fillMaxWidth().weight(1f).verticalScroll(notesScroll),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        notes.forEach {
                            if (it.startsWith("## ")) BasicText(it.removePrefix("## "), Modifier.padding(top = 6.dp), style = txt(White, 14.sp, FontWeight.SemiBold))
                            else BasicText("\u2022  $it", style = txt(White, 13.sp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            // Same size and shape in every state: a clear outline that fills with the download.
            Box(
                Modifier.fillMaxWidth().height(50.dp).clip(shape).border(2.dp, White, shape)
                    .pointerInput(Unit) { detectTapGestures { update.action(context) } },
                contentAlignment = Alignment.CenterStart,
            ) {
                if (downloading) Box(Modifier.fillMaxWidth(filled).fillMaxHeight().background(White.copy(alpha = 0.28f)))
                val label = when {
                    downloading -> "Downloading $progress%"
                    update.checking -> "Checking\u2026"
                    update.failed -> "Download failed. Try again"
                    update.file != null -> "Install now"
                    release != null -> "Download and install"
                    else -> "Check again"
                }
                BasicText(label, Modifier.align(Alignment.Center), style = txt(White, 15.sp, FontWeight.SemiBold))
            }
        }
    }

    /** Touch: a tap on an item is "move there and press OK". */
    @Composable
    private fun Tap(select: () -> Unit, content: @Composable () -> Unit) {
        val tap: () -> Unit = {
            select()
            onKey(AndroidKey(AndroidKey.ACTION_DOWN, AndroidKey.KEYCODE_DPAD_CENTER))
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalTap provides tap, content = content)
    }

    @Composable
    private fun Modifier.tappable(): Modifier {
        val tap = androidx.compose.runtime.rememberUpdatedState(LocalTap.current ?: return this)
        return pointerInput(Unit) { detectTapGestures { tap.value() } }
    }

    @Composable
    private fun focusAmount(focused: Boolean) =
        animateFloatAsState(if (focused) 1f else 0f, spring(stiffness = 650f), label = "focus").value

    /** A capsule of liquid glass: round icon on the left, title and status on the right. */
    @Composable
    private fun ModuleTile(t: Tile, focused: Boolean, modifier: Modifier) {
        val clear = LocalClear.current
        val f = focusAmount(focused)
        val fg = lerp(White, Ink, f)
        val shape = RoundedCornerShape(32.dp)
        Row(
            modifier
                .height(TileHeight)
                .tappable().graphicsLayer { scaleX = 1f + 0.05f * f; scaleY = 1f + 0.05f * f }
                .background(lerp(restFill(clear, 0.10f), White.copy(alpha = 0.95f), f), shape)
                .glassEdge(clear, f, shape)
                .padding(start = 10.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(
                    if (t.active) t.accent else lerp(White.copy(alpha = 0.22f), Ink.copy(alpha = 0.08f), f),
                ),
                contentAlignment = Alignment.Center,
            ) {
                Image(rememberVectorPainter(t.icon), null, Modifier.size(17.dp),
                    colorFilter = ColorFilter.tint(if (t.active) White else fg))
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                BasicText(t.title, style = txt(fg, 13.sp, FontWeight.SemiBold).shade(f < 0.5f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(t.status, style = txt(fg.copy(alpha = 0.65f), 11.sp, FontWeight.Medium).shade(f < 0.5f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }

    /**
     * Vertical pill slider (brightness, volume): the white part rises from the bottom, the percent
     * sits at the top and the icon at the bottom. Up / Down change it.
     */
    @Composable
    private fun SmartTile(focused: Boolean, modifier: Modifier) {
        val f = focusAmount(focused)
        val shape = RoundedCornerShape(30.dp)
        val big = txt(White, 14.sp, FontWeight.SemiBold).shade(true)
        val small = txt(White.copy(alpha = 0.8f), 11.sp, FontWeight.Medium).shade(true)
        Column(
            modifier.tappable().graphicsLayer { scaleX = 1f + 0.04f * f; scaleY = 1f + 0.04f * f }
                .clip(shape).background(restFill(true, 0.12f))
                // Glass like the other tiles, lightened a little when focused.
                .glassEdge(true, 0f, shape)
                .background(White.copy(alpha = 0.18f * f), shape)
                .border(2.dp, White.copy(alpha = 0.9f * f), shape).padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            val w = CcBridge.weather
            if (NowPlaying.active) {
                Box(Modifier.size(60.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha = 0.3f)), contentAlignment = Alignment.Center) {
                    val art = NowPlaying.art
                    if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Icon(Icons.Rounded.MusicNote, White, 28)
                }
                Column {
                    BasicText(NowPlaying.title, style = big, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(NowPlaying.artist, style = small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else if (w == null || w.isPlaceholder) {
                BasicText("Weather", style = big)
                BasicText("Not loaded yet", style = small)
            } else {
                val day = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) in 6..17
                BasicText(w.place, style = small, maxLines = 1)
                BasicText("${TempUnit.value(w.tempC)}\u00B0", style = txt(White, 36.sp, FontWeight.SemiBold).shade(true))
                BasicText(weatherDescribe(w.code, day).second, style = big, maxLines = 1)
                BasicText("${w.days.firstOrNull()?.rainPct ?: 0}% chance of rain", style = small, maxLines = 1)
            }
        }
    }

    @Composable
    private fun VerticalLevelSlider(
        icon: ImageVector, tint: Color, percent: Int, note: String?, focused: Boolean, modifier: Modifier,
    ) {
        val clear = LocalClear.current
        val f = focusAmount(focused)
        val fill by animateFloatAsState(percent / 100f, tween(120), label = "levelFill")
        val shape = RoundedCornerShape(30.dp)
        Box(
            modifier
                .fillMaxHeight()
                .tappable().graphicsLayer { scaleX = 1f + 0.04f * f; scaleY = 1f + 0.03f * f }
                .clip(shape)
                .background(lerp(restFill(clear, 0.12f), White.copy(alpha = 0.34f), f))
                .glassEdge(clear, f, shape)
                .border(2.dp, White.copy(alpha = 0.9f * f), shape),
        ) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(fill.coerceIn(0f, 1f))
                    .background(lerp(White.copy(alpha = 0.78f), White, f)),
            )
            if (note != null) BasicText(
                note,
                Modifier.align(Alignment.TopCenter).padding(top = 10.dp),
                style = txt(White, 11.sp, FontWeight.SemiBold)
                    .copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    .shade(clear),
                maxLines = 1,
            )
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp)) { Icon(icon, tint, 30) }
        }
    }

    @Composable
    private fun RoundButton(icon: ImageVector, focused: Boolean, diameter: androidx.compose.ui.unit.Dp = 44.dp, accent: Color? = null,
        press: Float = 1f, custom: (@Composable (Float) -> Unit)? = null,
    ) {
        val clear = LocalClear.current
        val f = focusAmount(focused)
        Box(
            Modifier
                .size(diameter)
                .tappable().graphicsLayer { scaleX = (1f + 0.1f * f) * press; scaleY = (1f + 0.1f * f) * press }
                .clip(CircleShape)
                .background(lerp(accent ?: restFill(clear, 0.12f), White.copy(alpha = 0.95f), f))
                .glassEdge(clear, f, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (custom != null) custom(f)
            else Image(rememberVectorPainter(icon), null, Modifier.size(if (diameter > 44.dp) 24.dp else 20.dp), colorFilter = ColorFilter.tint(lerp(White, Ink, f)))
        }
    }

    // ---- Glass settings page ----

    @Composable
    private fun GlassSettingsPage() {
        val clear = LocalClear.current
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(rememberVectorPainter(Icons.Rounded.ChevronLeft), null, Modifier.size(26.dp), colorFilter = ColorFilter.tint(White.copy(alpha = 0.7f)))
                BasicText("Glass settings", style = txt(White, 24.sp, FontWeight.Bold).shade(clear))
            }
            Spacer(Modifier.height(14.dp))
            Tap({ glassIndex = 0 }) { BigRow(
                Purple, Icons.Rounded.Palette, "Personalization",
                "Wallpaper, icons, clock, widgets, animations", glassIndex == 0,
            ) }
            Spacer(Modifier.height(10.dp))
            Tap({ glassIndex = 1 }) { BigRow(
                WifiBlue, Icons.Rounded.SystemUpdate, "Check for update",
                updateStatus.ifEmpty { "Look on GitHub for a newer version" }, glassIndex == 1,
            ) }
        }
    }

    /** A big rounded row: colored icon circle, title and a short description. */
    @Composable
    private fun BigRow(accent: Color, icon: ImageVector, title: String, subtitle: String, focused: Boolean) {
        val clear = LocalClear.current
        val f = focusAmount(focused)
        val fg = lerp(White, Ink, f)
        val shape = RoundedCornerShape(26.dp)
        Row(
            Modifier
                .fillMaxWidth()
                .tappable().graphicsLayer { scaleX = 1f + 0.03f * f; scaleY = 1f + 0.03f * f }
                .background(lerp(restFill(clear, 0.10f), White.copy(alpha = 0.95f), f), shape)
                .glassEdge(clear, f, shape)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(accent), contentAlignment = Alignment.Center) {
                Icon(icon, White, 22)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                BasicText(title, style = txt(fg, 16.sp, FontWeight.SemiBold), maxLines = 1)
                BasicText(subtitle, style = txt(fg.copy(alpha = 0.6f), 12.sp, FontWeight.Medium), maxLines = 4)
            }
        }
    }

    // ---- Personalization page ----

    /** Settings artwork: the tile stays still while the silver icon on it morphs to the next one. */
    @Composable
    private fun PremiumIcon(index: Int, modifier: Modifier) {
        Box(
            modifier.clip(RoundedCornerShape(38.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF55565C), Color(0xFF232428), Color(0xFF111214)))),
        ) {
            androidx.compose.animation.AnimatedContent(
                index,
                transitionSpec = {
                    (scaleIn(tween(380, delayMillis = 60), initialScale = 0.4f) + fadeIn(tween(260, delayMillis = 60))) togetherWith
                        (scaleOut(tween(260), targetScale = 0.4f) + fadeOut(tween(200)))
                },
                label = "settingsIcon",
            ) { i ->
                val turn by transition.animateFloat({ tween(420) }, label = "turn") {
                    when (it) {
                        androidx.compose.animation.EnterExitState.PreEnter -> -60f
                        androidx.compose.animation.EnterExitState.Visible -> 0f
                        else -> 60f
                    }
                }
                Glyph(i, Modifier.fillMaxSize().graphicsLayer { rotationZ = turn })
            }
        }
    }

    /** One icon per settings section, drawn on a 90 x 90 grid. */
    @Composable
    private fun Glyph(i: Int, modifier: Modifier) {
        androidx.compose.foundation.Canvas(modifier) {
            val u = size.minDimension / 90f
            fun at(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(x * u, y * u)
            val silver = Brush.linearGradient(
                listOf(Color(0xFFFFFFFF), Color(0xFFB9BCC4), Color(0xFFF1F2F5), Color(0xFF80838C)),
                start = at(20f, 15f), end = at(70f, 75f),
            )
            fun line(x1: Float, y1: Float, x2: Float, y2: Float, w: Float = 5f) =
                drawLine(silver, at(x1, y1), at(x2, y2), w * u, androidx.compose.ui.graphics.StrokeCap.Round)
            fun dot(x: Float, y: Float, r: Float) = drawCircle(silver, r * u, at(x, y))
            fun block(x: Float, y: Float, w: Float, h: Float, r: Float, stroke: Float = 0f) = drawRoundRect(
                silver, at(x, y), androidx.compose.ui.geometry.Size(w * u, h * u),
                androidx.compose.ui.geometry.CornerRadius(r * u),
                style = if (stroke > 0f) androidx.compose.ui.graphics.drawscope.Stroke(stroke * u)
                else androidx.compose.ui.graphics.drawscope.Fill,
            )
            when (i) {
                30 -> {
                    line(45f, 20f, 45f, 54f, 6f); line(31f, 41f, 45f, 55f, 6f); line(45f, 55f, 59f, 41f, 6f)
                    line(25f, 62f, 25f, 69f, 6f); line(25f, 69f, 65f, 69f, 6f); line(65f, 69f, 65f, 62f, 6f)
                }
                0 -> {
                    block(19f, 23f, 52f, 44f, 8f, 5f); dot(34f, 37f, 5f)
                    line(27f, 60f, 40f, 49f); line(40f, 49f, 49f, 56f); line(49f, 56f, 57f, 47f); line(57f, 47f, 65f, 60f)
                }
                1 -> { block(21f, 21f, 21f, 21f, 6f); block(48f, 21f, 21f, 21f, 10f); block(21f, 48f, 21f, 21f, 10f); block(48f, 48f, 21f, 21f, 6f) }
                2 -> {
                    drawCircle(silver, 27f * u, at(45f, 45f), style = androidx.compose.ui.graphics.drawscope.Stroke(6f * u))
                    line(45f, 29f, 45f, 45f); line(45f, 45f, 57f, 53f)
                }
                3 -> { block(20f, 20f, 23f, 50f, 6f); block(48f, 20f, 22f, 22f, 6f); block(48f, 48f, 22f, 22f, 6f) }
                4 -> { line(18f, 34f, 42f, 34f, 6f); line(18f, 45f, 34f, 45f, 6f); line(18f, 56f, 42f, 56f, 6f); dot(57f, 45f, 15f) }
                5 -> {
                    block(17f, 51f, 56f, 20f, 8f, 4f); block(34f, 20f, 22f, 22f, 6f)
                    block(23f, 56f, 10f, 10f, 3f); block(40f, 56f, 10f, 10f, 3f); block(57f, 56f, 10f, 10f, 3f)
                }
                6 -> { block(18f, 24f, 54f, 42f, 9f, 5f); line(32f, 45f, 58f, 45f, 7f) }
                7 -> {
                    line(45f, 20f, 45f, 70f); line(20f, 45f, 70f, 45f)
                    line(38f, 27f, 45f, 20f); line(45f, 20f, 52f, 27f); line(38f, 63f, 45f, 70f); line(45f, 70f, 52f, 63f)
                    line(27f, 38f, 20f, 45f); line(20f, 45f, 27f, 52f); line(63f, 38f, 70f, 45f); line(70f, 45f, 63f, 52f)
                }
                8 -> {
                    line(27f, 68f, 45f, 22f, 6f); line(45f, 22f, 63f, 68f, 6f); line(35f, 52f, 55f, 52f, 6f)
                }
                9 -> { block(18f, 22f, 54f, 38f, 12f, 6f); line(32f, 60f, 27f, 72f, 6f); line(27f, 72f, 45f, 60f, 6f); dot(34f, 41f, 4f); dot(45f, 41f, 4f); dot(56f, 41f, 4f) }
                10 -> { dot(45f, 45f, 9f); block(20f, 20f, 50f, 50f, 16f, 5f); dot(32f, 32f, 4f); dot(58f, 58f, 4f) }
                11 -> {
                    dot(45f, 22f, 7f); line(24f, 36f, 66f, 36f, 6f); line(45f, 36f, 45f, 52f, 6f)
                    line(45f, 52f, 34f, 72f, 6f); line(45f, 52f, 56f, 72f, 6f)
                }
                12 -> {
                    dot(45f, 66f, 6f)
                    line(32f, 52f, 45f, 45f); line(45f, 45f, 58f, 52f)
                    line(22f, 40f, 45f, 28f); line(45f, 28f, 68f, 40f)
                }
                13 -> {
                    dot(45f, 45f, 13f)
                    line(45f, 17f, 45f, 24f); line(45f, 66f, 45f, 73f); line(17f, 45f, 24f, 45f); line(66f, 45f, 73f, 45f)
                    line(25f, 25f, 30f, 30f); line(60f, 60f, 65f, 65f); line(25f, 65f, 30f, 60f); line(60f, 30f, 65f, 25f)
                }
                14 -> { block(20f, 20f, 21f, 21f, 7f); block(49f, 20f, 21f, 21f, 7f); block(20f, 49f, 21f, 21f, 7f); block(49f, 49f, 21f, 21f, 7f, 5f) }
                16 -> {
                    drawCircle(silver, 18f * u, at(45f, 45f), style = androidx.compose.ui.graphics.drawscope.Stroke(9f * u))
                    line(45f, 16f, 45f, 22f, 8f); line(45f, 68f, 45f, 74f, 8f); line(16f, 45f, 22f, 45f, 8f); line(68f, 45f, 74f, 45f, 8f)
                    line(25f, 25f, 29f, 29f, 8f); line(61f, 61f, 65f, 65f, 8f); line(25f, 65f, 29f, 61f, 8f); line(61f, 29f, 65f, 25f, 8f)
                }
                17 -> {
                    block(17f, 22f, 56f, 46f, 9f, 5f)
                    line(28f, 36f, 39f, 45f, 6f); line(39f, 45f, 28f, 54f, 6f); line(46f, 56f, 61f, 56f, 6f)
                }
                15 -> {
                    block(17f, 24f, 56f, 28f, 8f, 5f); line(30f, 43f, 52f, 43f, 4f)
                    block(17f, 59f, 16f, 12f, 4f); block(37f, 59f, 16f, 12f, 4f); block(57f, 59f, 16f, 12f, 4f)
                }
                else -> {
                    line(45f, 20f, 45f, 52f, 7f); line(32f, 40f, 45f, 53f, 7f); line(58f, 40f, 45f, 53f, 7f)
                    line(25f, 70f, 65f, 70f, 7f)
                }
            }
        }
    }

    // ---- Settings screen (tvOS style) ----

    /** Full screen: a large icon on the left, and the list (or the chosen page) on the right. */
    @Composable
    fun SettingsScreen(backdrop: Backdrop, reveal: CcReveal) {
        previewBackdrop = backdrop
        val icons = listOf(
            Icons.Rounded.Wallpaper, Icons.Rounded.Palette, Icons.Rounded.Schedule, Icons.Rounded.Widgets,
            Icons.Rounded.Animation, Icons.Rounded.Dock, Icons.Rounded.Photo, Icons.Rounded.OpenWith,
        )
        val widgetsOn = listOf(Features.verse, Features.music, Features.lyrics, Features.weather && !DepthSettings.on, Features.clock).count { it }
        val cats = listOf(
            Triple("Wallpaper", wallpaperStatus(), Purple),
            Triple("Icon pack", iconPackLabel(iconPack), Orange),
            Triple(str(R.string.cc_clock), clockName(repo.clockStyle), WifiBlue),
            Triple("Widgets", "$widgetsOn/5 on", Green),
            Triple(str(R.string.cc_animations), animStatus(), Orange),
            Triple("Dock & icons", DockSettings.summary(), Purple),
            Triple("Simple mode", if (DepthSettings.on) "On" else "Off", WifiBlue),
            Triple("Layout", LayoutSettings.summary(), Green),
            Triple("Font", if (Typo.imported(context).exists()) "Imported" else "Default", Purple),
            Triple("Family chat", if (com.fares.glass.FamilyChat.prefs(context).contains("token")) "Signed in" else "Off", Green),
        )
        CompositionLocalProvider(LocalClear provides true, LocalSolid provides true) {
            Column(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = reveal.progress().coerceIn(0f, 1f) }
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF2C2C2E), Color(0xFF161618))))
                    .padding(horizontal = 40.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BasicText(
                    when {
                        subPage == PAIR_PANE -> "Phone remote"
                        subPage == ABOUT_PANE -> "About"
                        subPage == REMOTE_PANE -> "Remote app"
                        updatePage -> "Software Update"
                        appPage -> "Get app"
                        group < 0 -> "Settings"
                        group == 0 && personalZone == 1 -> cats[personalCat].first
                        else -> groupNames[group]
                    },
                    style = txt(White, 28.sp, FontWeight.SemiBold),
                )
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    Column(
                        Modifier.weight(1f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        PremiumIcon(
                            when {
                                updatePage || appPage || subPage != 0 -> 30
                                group < 0 -> groupGlyphs[frontRow.coerceAtLeast(0)]
                                group == 0 -> personalCat
                                else -> groupGlyphs[group]
                            },
                            Modifier.size(168.dp),
                        )
                        Spacer(Modifier.height(16.dp))
                        val about = listOf(
                            "Choose the picture or video behind your home screen.",
                            "Change how your app icons look.",
                            "Pick a clock style and its options.",
                            "Turn home screen widgets on or off.",
                            "Set how fast the TV animates.",
                            "Arrange the dock, pinned apps and app lock.",
                            "A calmer home screen with fewer extras.",
                            "Move items and show or hide top bar icons.",
                            "Use your own .ttf or .otf file for the text.", "Messages from your family on the TV")
                        BasicText(
                            when {
                                subPage == PAIR_PANE -> "Control the TV from your phone."
                                subPage == ABOUT_PANE -> ""
                                subPage == REMOTE_PANE -> "Get Glass Remote on your Android phone."
                                appPage -> GetApp.detail
                                updatePage -> com.fares.glass.UpdateChecker.release?.let {
                                    "Version ${it.version}" + if (it.apkSize > 0) "\n%.1f MB".format(it.apkSize / 1048576.0) else ""
                                } ?: ""
                                group < 0 -> if (frontRow < 0) "Find a setting by name" else groupHints[frontRow]
                                group == 0 -> about[personalCat]
                                group == 8 -> adbStatus.ifEmpty { if (adbConnected) "Connected" else groupHints[8] }
                                else -> groupHints[group]
                            }, // Always 64 dp in the layout, so the icon never moves; a longer text runs on below.
                            Modifier.widthIn(max = 280.dp).height(64.dp).wrapContentHeight(Alignment.Top, unbounded = true),
                            style = txt(White.copy(alpha = 0.65f), 14.sp, FontWeight.Medium)
                                .copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                        )
                    }
                    // The list morphs into the next page; the icon on the left morphs with it.
                    androidx.compose.animation.AnimatedContent(
                        if (subPage != 0) subPage else if (updatePage) UPDATE_PANE else if (appPage) APP_PANE else group,
                        Modifier.weight(1.2f).fillMaxHeight(),
                        transitionSpec = {
                            val from = if (targetState < 0 || initialState >= REMOTE_PANE) 1.08f else 0.86f
                            val to = if (targetState < 0 || initialState >= REMOTE_PANE) 0.86f else 1.08f
                            (fadeIn(tween(260, delayMillis = 60)) + scaleIn(tween(360), initialScale = from)) togetherWith
                                (fadeOut(tween(160)) + scaleOut(tween(300), targetScale = to))
                        },
                        label = "settingsPage",
                    ) { g ->
                    Box(Modifier.fillMaxSize()) {
                        if (g == PAIR_PANE) {
                            PairPane()
                        } else if (g == REMOTE_PANE) {
                            RemoteAppPane()
                        } else if (g == ABOUT_PANE) {
                            AboutPane()
                        } else if (g == APP_PANE) {
                            GetAppPane()
                        } else if (g == UPDATE_PANE) {
                            UpdatePane()
                        } else if (g != 0) {
                            val scroll = rememberScrollState()
                            val selected = if (g < 0) frontRow else groupRow
                            LaunchedEffect(selected, scroll.maxValue) {
                                // The front page has the search box above the categories.
                                val count = if (g < 0) FRONT_GROUPS + 1 else groupRows(g).size
                                val at = if (g < 0) selected + 1 else selected
                                scroll.animateScrollTo(scroll.maxValue * at / (count - 1).coerceAtLeast(1))
                            }
                            Column(
                                Modifier.fillMaxSize().verticalScroll(scroll).padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val tints = listOf(Purple, Green, WifiBlue, Orange, Purple, Green, Orange, WifiBlue, Orange, Purple)
                                if (g < 0) {
                                    SearchBox(frontRow < 0, "")
                                    groupNames.take(FRONT_GROUPS).forEachIndexed { i, name ->
                                        Tap({ frontRow = i }) { CategoryRow(tints[i], name, groupHints[i], frontRow == i, false) }
                                    }
                                } else {
                                    groupRows(g).forEachIndexed { i, r ->
                                        if (g == SEARCH_GROUP && i == 0) SearchBox(groupRow == 0, query)
                                        else Tap({ groupRow = i }) { CategoryRow(
                                            tints[g], r.title, r.status, groupRow == i, false,
                                            // These two say On but do not flip anything: they open a page or a dialog.
                                            switch = g != 8 && r.title != "Movies & anime (TMDB key)" && r.title != "Gemini API key" && r.title != "About" && r.title != "Pair phone remote" && r.title != "Download remote app",
                                        ) }
                                    }
                                    if (g == SEARCH_GROUP && groupRows(g).size == 1) {
                                        BasicText("No settings found", Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                            style = txt(White.copy(alpha = 0.6f), 13.sp, FontWeight.Medium))
                                    }
                                }
                            }
                        } else if (personalZone == 0) {
                            val scroll = rememberScrollState()
                            LaunchedEffect(personalCat, scroll.maxValue) {
                                scroll.animateScrollTo(scroll.maxValue * personalOrder.indexOf(personalCat) / (cats.size - 1))
                            }
                            Column(
                                Modifier.fillMaxSize().verticalScroll(scroll).padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                personalOrder.forEach { i ->
                                    val c = cats[i]
                                    Tap({ personalCat = i }) { CategoryRow(c.third, c.first, c.second, personalCat == i, false) }
                                }
                            }
                        } else {
                            when (personalCat) {
                                0 -> WallpaperPane()
                                1 -> IconPackPane()
                                2 -> ClockPane()
                                3 -> WidgetsPane()
                                5 -> DockPane()
                                6 -> SimpleModePane()
                                7 -> LayoutPane()
                                8 -> Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Tap({ paneIndex = 0 }) { SettingRow("Import font file", "OK", paneIndex == 0) }
                                    Tap({ paneIndex = 1 }) { SettingRow("Use default font", "OK", paneIndex == 1) }
                                }
                                9 -> Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Tap({ personalZone = 1 }) { SettingRow("Sign in and reply", "OK", personalZone == 1) }
                                }
                                else -> AnimationsPane()
                            }
                        }
                    }
                    }
                }
            }
        }
    }

    @Composable
    private fun CategoryRow(color: Color, title: String, status: String, focused: Boolean, active: Boolean, switch: Boolean = false) {
        val clear = LocalClear.current
        val f = focusAmount(focused)
        val fg = lerp(White, Ink, f)
        val shape = RoundedCornerShape(12.dp)
        Row(
            Modifier
                .fillMaxWidth()
                .height(46.dp)
                .tappable().graphicsLayer { scaleX = 1f + 0.03f * f; scaleY = 1f + 0.03f * f }
                .background(lerp(restFill(clear, if (active) 0.20f else 0.08f, LocalSolid.current), White.copy(alpha = 0.95f), f), shape)
                .glassEdge(clear, f, shape, LocalSolid.current)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(title, Modifier.weight(1f), style = txt(fg, 14.sp, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(8.dp))
            if (switch && (status == "On" || status == "Off")) Switch(status == "On") else {
                BasicText(status, Modifier.widthIn(max = 130.dp), style = txt(fg.copy(alpha = 0.55f), 12.sp, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText("  \u203A", style = txt(fg.copy(alpha = 0.55f), 16.sp, FontWeight.Medium))
            }
        }
    }

    /** Get app: the keypad, or the buttons of the current step. */
    @Composable
    private fun GetAppPane() {
        val field = remember { FocusRequester() }
        val keyboard = LocalSoftwareKeyboardController.current
        LaunchedEffect(GetApp.typing) {
            if (GetApp.typing) {
                field.requestFocus()
                keyboard?.show()
            } else keyboard?.hide()
        }
        @Composable
        fun Key(i: Int, label: String, modifier: Modifier) {
            val f = focusAmount(GetApp.focus == i && !GetApp.typing)
            Box(modifier.height(46.dp)) {
                Tap({ GetApp.focus = i }) {
                    Box(
                        Modifier.fillMaxSize().tappable().graphicsLayer { scaleX = 1f + 0.03f * f; scaleY = 1f + 0.03f * f }
                            .background(lerp(White.copy(alpha = 0.08f), White.copy(alpha = 0.95f), f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) { BasicText(label, style = txt(lerp(White, Ink, f), 14.sp, FontWeight.SemiBold)) }
                }
            }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (GetApp.step == GetApp.Step.Code) {
                BasicText(GetApp.code.ifEmpty { "\u2013" }, style = txt(White, 28.sp, FontWeight.SemiBold))
                GetApp.keys.chunked(3).forEachIndexed { r, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEachIndexed { c, label -> Key(r * 3 + c, label, Modifier.width(104.dp)) }
                    }
                }
                Key(12, "Type a link instead  \u203A", Modifier.fillMaxWidth())
            } else {
                if (GetApp.step == GetApp.Step.Link) BasicTextField(
                    value = GetApp.link,
                    onValueChange = { GetApp.link = it },
                    singleLine = true,
                    textStyle = txt(Ink, 15.sp, FontWeight.Medium),
                    cursorBrush = SolidColor(WifiBlue),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { GetApp.submitLink() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(field)
                        .background(White, RoundedCornerShape(12.dp)).padding(16.dp),
                )
                if (GetApp.step == GetApp.Step.Downloading) Box(Modifier.fillMaxWidth().height(8.dp).background(White.copy(alpha = 0.2f), RoundedCornerShape(4.dp))) {
                    Box(Modifier.fillMaxWidth(GetApp.progress / 100f).fillMaxHeight().background(White, RoundedCornerShape(4.dp)))
                }
                GetApp.buttons().forEachIndexed { i, b -> Key(i, b.first, Modifier.fillMaxWidth()) }
            }
        }
    }

    /** Layout page: pick a part of the home screen to move, put it all back, and show or remove top bar icons. */
    @Composable
    private fun LayoutPane() {
        val clear = LocalClear.current
        val density = LocalDensity.current
        val scrollState = rememberScrollState()
        LaunchedEffect(paneIndex, personalZone) {
            if (personalZone == 1) scrollState.animateScrollTo(with(density) { (paneIndex * 54 - 108).coerceAtLeast(0).dp.roundToPx() })
        }
        Column(Modifier.fillMaxSize().verticalScroll(scrollState).padding(4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (i in 0 until LayoutSettings.COUNT) {
                Tap({ personalZone = 1; paneIndex = i }) { SettingRow(
                    "Move " + LayoutSettings.Names[i].lowercase(),
                    if (LayoutSettings.isMoved(i)) "Moved" else "Default",
                    personalZone == 1 && paneIndex == i,
                ) }
            }
            Tap({ personalZone = 1; paneIndex = LayoutSettings.COUNT }) { SettingRow("Reset layout", "OK", personalZone == 1 && paneIndex == LayoutSettings.COUNT) }
            for (i in 0..2) {
                Tap({ personalZone = 1; paneIndex = LayoutSettings.COUNT + 1 + i }) { SettingRow(
                    LayoutSettings.IconNames[i] + " icon",
                    if (LayoutSettings.isIconHidden(i)) "Removed" else "Shown",
                    personalZone == 1 && paneIndex == LayoutSettings.COUNT + 1 + i,
                ) }
            }
            BasicText(
                "On the home screen: hold OK on the greeting or the weather (or hold a widget with a finger) to move it, " +
                    "and hold OK on a top icon to remove it. Here you can bring it back.",
                Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                style = txt(White.copy(alpha = 0.6f), 12.sp, FontWeight.Medium).shade(clear),
            )
        }
    }

    // -- Wallpaper choices --

    @Composable
    private fun WallpaperPane() {
        val n = wallpaperNames.size
        // The last card is the video, before it "Desk", then "Auto" (living room).
        val current = currentWallpaper()
        val rows = (n + 1) / 2
        // The cards scroll, so the ones at the bottom are never cut in half. The selected row is kept in view.
        val density = LocalDensity.current
        val scrollState = rememberScrollState()
        LaunchedEffect(paneIndex, personalZone) {
            if (personalZone == 1) {
                // One row = a card (98dp) + the gap (8dp). The selected row sits second from the top once the list is long enough.
                val pitch = with(density) { 136.dp.roundToPx() }
                scrollState.animateScrollTo(((paneIndex / 2 - 1) * pitch).coerceAtLeast(0))
            }
        }
        // The padding leaves room for the selected card to grow a little without being clipped.
        Column(
            Modifier.fillMaxSize().verticalScroll(scrollState).padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (r in 0 until rows) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (c in 0 until 2) {
                        val i = r * 2 + c
                        if (i < n) {
                            Tap({ personalZone = 1; paneIndex = i }) { WallpaperCard(
                                i, n - 3, n - 2, n - 1, wallpaperLabel(i, n),
                                i == current, personalZone == 1 && paneIndex == i, Modifier.weight(1f),
                            ) }
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun WallpaperCard(i: Int, autoIdx: Int, deskIdx: Int, videoIdx: Int, label: String, selected: Boolean, focused: Boolean, modifier: Modifier) {
        val clear = LocalClear.current
        val f = focusAmount(focused)
        val fg = lerp(White, Ink, f)
        val shape = RoundedCornerShape(22.dp)
        Column(
            modifier
                .height(128.dp)
                .tappable().graphicsLayer { scaleX = 1f + 0.04f * f; scaleY = 1f + 0.04f * f }
                .background(lerp(restFill(clear, 0.10f, LocalSolid.current), White.copy(alpha = 0.95f), f), shape)
                .glassEdge(clear, f, shape, LocalSolid.current)
                .padding(8.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            WallpaperPreview(i, Modifier.fillMaxWidth().height(86.dp).clip(RoundedCornerShape(14.dp)))
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(label, Modifier.weight(1f).padding(start = 4.dp), style = txt(fg, 13.sp, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (selected) Icon(Icons.Rounded.Check, if (f > 0.5f) Ink else Green, 16)
            }
        }
    }

    private val thumbs = HashMap<String, ImageBitmap>()
    private val thumbLock = Mutex()

    /** A small copy of the real wallpaper [i]: the presets, then Auto, Desk, Video, Minecraft. */
    @Composable
    private fun WallpaperPreview(i: Int, modifier: Modifier) {
        val count = wallpaperNames.size - 5
        val now = System.currentTimeMillis()
        val (rise, set) = WeatherRepository.fallbackTimes()
        val phase = SkyWallpaper.phase(now, rise, set)
        val key = "${i}_${count}_${SlideSettings.files(context).firstOrNull()?.lastModified()}_${phase}_${VideoSettings.customUri}_${DeskPictures.signature()}"
        val image by produceState(thumbs[key], key) {
            value = thumbs[key] ?: thumbLock.withLock {
                withContext(Dispatchers.Default) {
                    runCatching {
                        val full = when (i - count) {
                            0 -> McWallpaper.loadRoom(context, phase, false)
                            1 -> DeskWallpaper.render(phase, false, DeskPictures.load(context))
                            2 -> videoFrame()
                            3 -> McWallpaper.loadValley(context, phase, false)
                            4 -> SlideSettings.files(context).firstOrNull()?.let { android.graphics.BitmapFactory.decodeFile(it.path) }
                            else -> Wallpapers.load(context, i)
                        }
                        full?.let { Bitmap.createScaledBitmap(it, 320, 180, true).asImageBitmap() }
                    }.getOrNull()
                }?.also { thumbs[key] = it }
            }
        }
        Box(modifier.background(Color.Black.copy(alpha = 0.3f))) {
            image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
    }

    /** One frame of the video wallpaper. */
    private fun videoFrame(): Bitmap? {
        val own = VideoSettings.customUri
        val uri = Uri.parse(own ?: return null)
        val reader = MediaMetadataRetriever()
        return try {
            reader.setDataSource(context, uri)
            reader.getFrameAtTime(1_000_000L)
        } finally {
            reader.release()
        }
    }

    /** Two of your apps on the current wallpaper, drawn in the icon style in use. */
    @Composable
    private fun IconStylePreview() {
        Box(Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(22.dp))) {
            WallpaperPreview(currentWallpaper(), Modifier.fillMaxSize())
            Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                repo.apps.take(2).forEach { e ->
                    AppTile(
                        entry = e, visual = repo.visuals[e.pkg], focused = false, pressed = false, jiggling = false,
                        showLabel = false, nudge = Nudge(0, 0, 0), modifier = Modifier, backdrop = previewBackdrop,
                    )
                }
            }
        }
    }

    // -- Icon pack choices --

    @Composable
    private fun IconPackPane() {
        val list = buildList {
            add(Line.Pack(null, "Default", "Each app's own banner or logo", iconPack == null))
            packKeys.forEach { pkg -> add(Line.Pack(pkg, packs[pkg] ?: pkg, pkg, iconPack == pkg)) }
        }
        val clear = LocalClear.current
        val start2 = (paneIndex - 5 - 2).coerceIn(0, (list.size - 3).coerceAtLeast(0))
        // Icon packs sit under the style switches: scroll down to them when one is selected.
        val scrollState = rememberScrollState()
        LaunchedEffect(paneIndex, personalZone, scrollState.maxValue) {
            if (personalZone == 1) scrollState.animateScrollTo(if (paneIndex < 5) 0 else scrollState.maxValue)
        }
        Column(Modifier.verticalScroll(scrollState), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            IconStylePreview()
            listOf("Original", "Glass", "Minecraft", "Cozy Block", "Logo only").forEachIndexed { i, name ->
                Tap({ personalZone = 1; paneIndex = i }) { SettingRow(name, if (DockSettings.iconStyle == i) "On" else "Off", personalZone == 1 && paneIndex == i) }
            }
            list.drop(start2).take(3).forEachIndexed { k, r -> Tap({ personalZone = 1; paneIndex = start2 + k + 5 }) { DetailRow(r, personalZone == 1 && start2 + k + 5 == paneIndex) } }
            if (packKeys.isEmpty()) {
                BasicText(
                    "No icon packs installed. PNG files named <package>.png in /sdcard/Glass/icons/ also work.",
                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = txt(White.copy(alpha = 0.6f), 11.sp, FontWeight.Medium).shade(clear),
                    maxLines = 4,
                )
            }
        }
    }

    // -- Clock choices --

    @Composable
    private fun ClockPane() {
        val clear = LocalClear.current
        val density = LocalDensity.current
        val scrollState = rememberScrollState()
        val styleRows = (ClockStyle.COUNT + 1) / 2
        // Keep the selected item in view: style rows (108dp each) + settings rows (54dp each). The preview stays put.
        LaunchedEffect(paneIndex, personalZone) {
            if (personalZone == 1) {
                val y = if (paneIndex < ClockStyle.COUNT) (paneIndex / 2) * 108
                else styleRows * 108 + (paneIndex - ClockStyle.COUNT) * 54
                scrollState.animateScrollTo(with(density) { (y - 108).coerceAtLeast(0).dp.roundToPx() })
            }
        }
        Column(Modifier.fillMaxSize().padding(4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Live preview with the style and settings in use.
            Box(
                Modifier.fillMaxWidth().height(100.dp)
                    .background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(22.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                val now = rememberNow()
                val (time, date) = rememberClock(now)
                // The preview sits on a solid page, so its plates stay plain.
                CompositionLocalProvider(LocalClockBackdrop provides null) {
                    FitBox(Modifier, maxHeight = 84.dp) { Column { ClockBody(repo.clockStyle, now, time, date) } }
                }
            }
            Column(Modifier.weight(1f).verticalScroll(scrollState).padding(4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (r in 0 until styleRows) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (c in 0 until 2) {
                        val i = r * 2 + c
                        if (i < ClockStyle.COUNT) {
                            Tap({ personalZone = 1; paneIndex = i }) { ClockTile(i, personalZone == 1 && paneIndex == i, repo.clockStyle == i, Modifier.weight(1f)) }
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            ClockSettings.rows().forEachIndexed { i, r ->
                Tap({ personalZone = 1; paneIndex = ClockStyle.COUNT + i }) { SettingRow(r.first, r.second, personalZone == 1 && paneIndex == ClockStyle.COUNT + i, clockLevel(i)?.fraction) }
            }
            BasicText(
                "OK or Right changes a setting. Big clocks shrink to fit next to the TV.",
                Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                style = txt(White.copy(alpha = 0.6f), 12.sp, FontWeight.Medium).shade(clear),
            )
            }
        }
    }

    /** One clock style: a small preview and its name; a green check marks the style that is in use. */
    @Composable
    private fun ClockTile(style: Int, focused: Boolean, selected: Boolean, modifier: Modifier) {
        val clear = LocalClear.current
        val f = focusAmount(focused)
        val fg = lerp(White, Ink, f)
        val shape = RoundedCornerShape(22.dp)
        Column(
            modifier
                .height(100.dp)
                .tappable().graphicsLayer { scaleX = 1f + 0.04f * f; scaleY = 1f + 0.04f * f }
                .background(lerp(restFill(clear, 0.10f, LocalSolid.current), White.copy(alpha = 0.95f), f), shape)
                .glassEdge(clear, f, shape, LocalSolid.current)
                .padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Box(Modifier.weight(1f).height(50.dp), contentAlignment = Alignment.CenterStart) {
                    ClockMini(style, fg)
                }
                if (selected) {
                    Box(
                        Modifier.size(20.dp).clip(CircleShape).background(Green),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Check, White, 13) }
                }
            }
            BasicText(clockName(style), style = txt(fg, 14.sp, FontWeight.SemiBold), maxLines = 1)
        }
    }

    // -- Widgets choices --

    @Composable
    private fun WidgetsPane() {
        val items = widgetItems()
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (r in 0 until (items.size + 1) / 2) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (c in 0 until 2) {
                        val i = r * 2 + c
                        if (i < items.size) {
                            Tap({ personalZone = 1; paneIndex = i }) { WidgetTile(items[i], personalZone == 1 && paneIndex == i, Modifier.weight(1f)) }
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    /** Big on/off tile: the icon circle turns green when the widget is on, grey when it is off. */
    @Composable
    private fun WidgetTile(w: WidgetItem, focused: Boolean, modifier: Modifier) {
        val clear = LocalClear.current
        val f = focusAmount(focused)
        val fg = lerp(White, Ink, f)
        val shape = RoundedCornerShape(26.dp)
        Column(
            modifier
                .height(112.dp)
                .tappable().graphicsLayer { scaleX = 1f + 0.05f * f; scaleY = 1f + 0.05f * f }
                .background(lerp(restFill(clear, 0.10f, LocalSolid.current), White.copy(alpha = 0.95f), f), shape)
                .glassEdge(clear, f, shape, LocalSolid.current)
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(
                    if (w.on) Green else lerp(White.copy(alpha = 0.16f), Ink.copy(alpha = 0.08f), f),
                ),
                contentAlignment = Alignment.Center,
            ) {
                Image(rememberVectorPainter(w.icon), null, Modifier.size(20.dp),
                    colorFilter = ColorFilter.tint(if (w.on) White else fg))
            }
            Column {
                BasicText(w.title, style = txt(fg, 15.sp, FontWeight.SemiBold), maxLines = 1)
                val note = w.note
                if (note == null) Switch(w.on)
                else BasicText(note, style = txt(fg.copy(alpha = 0.6f), 12.sp, FontWeight.Medium), maxLines = 1)
            }
        }
    }

    // -- Dock & icons --

    /** Height of a setting row plus the gap under it (the pane scrolls by this much per row). */
    private val SettingRowPitch = 54.dp

    @Composable
    private fun DockPane() {
        val clear = LocalClear.current
        val density = LocalDensity.current
        val rows = DockSettings.rows().map { it.first to it.second } + ("Expand cover art" to if (PlayerIdle.enabled) "On" else "Off")
        val scrollState = rememberScrollState()
        // Keep the selected row in view: it sits about two rows from the top once the list is long enough.
        LaunchedEffect(paneIndex, personalZone) {
            if (personalZone == 1) {
                val pitch = with(density) { SettingRowPitch.roundToPx() }
                scrollState.animateScrollTo(((paneIndex - 2) * pitch).coerceAtLeast(0))
            }
        }
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DockPreview()
            Column(
                Modifier.weight(1f).verticalScroll(scrollState).padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                rows.forEachIndexed { i, r ->
                    Tap({ personalZone = 1; paneIndex = i }) { SettingRow(r.first, r.second, personalZone == 1 && paneIndex == i, dockLevel(i)?.fraction) }
                }
                BasicText(
                    "Left and Right move a slider, OK changes a setting. Pin and lock apps from the long-press menu.",
                    Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    style = txt(White.copy(alpha = 0.6f), 12.sp, FontWeight.Medium).shade(clear),
                )
            }
        }
    }

    /** A small live dock with your own apps. The first icon shows how the selected one grows. */
    @Composable
    private fun DockPreview() {
        val apps = repo.apps.take(DockSettings.appsInDock)
        val iconWidth = listOf(34, 42, 50)[DockSettings.iconSize].dp
        val inner = listOf(4, 7, 11)[DockSettings.dockSize].dp
        val lift = listOf(6, 20, 34)[DockSettings.dockHeight].dp
        val zoom = listOf(1f, 1.1f, 1.22f)[DockSettings.zoom]
        Box(
            Modifier.fillMaxWidth().height(130.dp)
                .background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(22.dp))
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val bar = if (DockSettings.dockOn) {
                Modifier.background(
                    Color.White.copy(alpha = listOf(0.07f, 0.16f, 0.32f)[DockSettings.glass]),
                    RoundedCornerShape(20.dp),
                )
            } else Modifier
            Row(
                Modifier.padding(bottom = lift).then(bar).padding(inner),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                apps.forEachIndexed { i, app ->
                    Column(
                        Modifier.weight(1f, fill = false).widthIn(max = iconWidth),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val visual = repo.visuals[app.pkg]
                        val grow = if (i == 0) zoom else 1f
                        // Cozy Block and Logo only have their own outline, so they are not clipped.
                        val shape = if (DockSettings.iconStyle < 3) Modifier.clip(TileShape) else Modifier
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(5f / 3f)
                                .graphicsLayer { scaleX = grow; scaleY = grow }
                                .then(shape),
                        ) {
                            if (visual != null) {
                                Image(visual.tile, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                            }
                        }
                        if (DockSettings.label == 2) {
                            BasicText(
                                app.label, style = txt(White, 9.sp, FontWeight.Medium),
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun SettingRow(title: String, value: String, focused: Boolean, level: Float? = null) {
        val clear = LocalClear.current
        val f = focusAmount(focused)
        val fg = lerp(White, Ink, f)
        val shape = RoundedCornerShape(16.dp)
        Row(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .tappable().graphicsLayer { scaleX = 1f + 0.03f * f; scaleY = 1f + 0.03f * f }
                .background(lerp(restFill(clear, 0.08f, LocalSolid.current), White.copy(alpha = 0.95f), f), shape)
                .glassEdge(clear, f, shape, LocalSolid.current)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                title, Modifier.weight(1f),
                style = txt(fg, 14.sp, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (level != null) {
                // The same ink as the text, so it stays clear on the white selected row.
                Box(Modifier.padding(end = 10.dp).width(84.dp).height(5.dp).background(fg.copy(alpha = 0.22f), RoundedCornerShape(3.dp))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(level.coerceIn(0f, 1f)).background(fg, RoundedCornerShape(3.dp)))
                }
            }
            if (value == "On" || value == "Off") Switch(value == "On")
            else BasicText(value, style = txt(fg.copy(alpha = 0.7f), 13.sp, FontWeight.Medium), maxLines = 1)
        }
    }

    // -- Simple mode --

    private fun stepSimple(row: Int, by: Int) {
        when (row) {
            2 -> DepthSettings.stepSize(context, by)
            3 -> DepthSettings.stepGlass(context, by)
            else -> DepthSettings.stepStyle(context, by, ClockStyle.COUNT)
        }
    }

    @Composable
    private fun SimpleModePane() {
        val clear = LocalClear.current
        val density = LocalDensity.current
        val scrollState = rememberScrollState()
        LaunchedEffect(paneIndex, personalZone) {
            if (personalZone == 1) {
                val pitch = with(density) { 52.dp.roundToPx() }
                scrollState.animateScrollTo(((paneIndex - 2) * pitch).coerceAtLeast(0))
            }
        }
        val style = DepthSettings.style
        val classic = (if (style >= 0) style else repo.clockStyle) == ClockStyle.CLASSIC
        val rows = listOf(
            "Simple mode" to if (DepthSettings.on) "On" else "Off",
            "Sun arc" to if (DepthSettings.sunArc) "On" else "Off",
            "Clock size" to DepthSettings.SIZE_NAMES[DepthSettings.size],
            "Clock glass" to if (classic) DepthSettings.GLASS_NAMES[DepthSettings.glass] else "Classic only",
            "Clock style" to if (style < 0) "Same as Clock" else clockName(style),
            "Clock position" to "Move",
            "Choose background" to "Photo",
            "Choose cutout" to "PNG",
        )
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SimplePreview()
            Column(
                Modifier.weight(1f).verticalScroll(scrollState).padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                rows.forEachIndexed { i, r ->
                    Tap({ personalZone = 1; paneIndex = i }) {
                        CategoryRow(WifiBlue, r.first, r.second, personalZone == 1 && paneIndex == i, false, switch = i < 2)
                    }
                }
                BasicText(
                    "Left and Right change the clock. It sits behind the cutout, so pick a new cutout with a new background.",
                    Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    style = txt(White.copy(alpha = 0.6f), 12.sp, FontWeight.Medium).shade(clear),
                )
            }
        }
    }

    /** A small live Simple mode screen: your photo, the clock, the cutout and your apps. */
    @Composable
    private fun SimplePreview() {
        // The pictures are read the same way the home screen reads them.
        val pictures by produceState<Pair<ImageBitmap?, ImageBitmap?>>(null to null, DepthSettings.reload, tick) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val folder = com.fares.glass.gfx.DepthPictures.load(context)
                    val back = ImagePicker.loadSaved(context, ImagePicker.Kind.Background) ?: folder.background
                    val front = ImagePicker.loadSaved(context, ImagePicker.Kind.Cutout) ?: folder.foreground
                    back?.asImageBitmap() to front?.asImageBitmap()
                }.getOrDefault(null to null)
            }
        }
        // Blurred the same way as on the home screen, for the glass clock.
        val blurred by produceState<Pair<ImageBitmap?, ImageBitmap?>>(null to null, pictures.first) {
            val photo = pictures.first
            value = if (photo == null) null to null else withContext(Dispatchers.Default) {
                runCatching {
                    fun blur(radius: Float) = com.fares.glass.gfx.Blur.frosted(
                        photo.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false), 480, radius, 1.1f, 1.0f,
                    ).asImageBitmap()
                    blur(2.5f) to blur(7f)
                }.getOrDefault(null to null)
            }
        }
        val sun = remember { com.fares.glass.data.WeatherRepository.fallbackTimes() }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            BoxWithConstraints(Modifier.height(180.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(18.dp))) {
                // Drawn at TV size (960 x 540 dp) and shrunk, so it has the same proportions.
                val k = maxWidth / 960.dp
                Box(
                    Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(960.dp, 540.dp)
                        .graphicsLayer { scaleX = k; scaleY = k; transformOrigin = TransformOrigin(0f, 0f) },
                ) {
                    val back = pictures.first
                    if (back != null) DepthBackground(back, Modifier.fillMaxSize())
                    else WallpaperPreview(currentWallpaper(), Modifier.fillMaxSize())
                    DepthClock(Modifier.fillMaxSize(), style = DepthSettings.style.takeIf { it >= 0 } ?: repo.clockStyle, sun = sun,
                        soft = blurred.first ?: previewBackdrop?.soft, frosted = blurred.second ?: previewBackdrop?.frosted)
                    pictures.second?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        repo.apps.take(6).forEach { app ->
                            repo.visuals[app.pkg]?.let { Image(it.tile, null, Modifier.size(120.dp, 72.dp), contentScale = ContentScale.Fit) }
                        }
                    }
                }
            }
        }
    }

    // -- Animations choice --

    @Composable
    private fun AnimationsPane() {
        val clear = LocalClear.current
        Column {
            Tap({ personalZone = 1; paneIndex = 0 }) { ModuleTile(
                Tile(Icons.Rounded.Animation, str(R.string.cc_animations), animStatus(), sys.animationScale() < 1f, Orange),
                personalZone == 1 && paneIndex == 0, Modifier.fillMaxWidth(),
            ) }
            Spacer(Modifier.height(8.dp))
            Tap({ personalZone = 1; paneIndex = 1 }) { SettingRow("Rain overlay", RainSettings.label(), personalZone == 1 && paneIndex == 1) }
            Spacer(Modifier.height(8.dp))
            BasicText(
                "OK changes the animation speed, or the rain on the glass (Off, Light, Medium, Full).",
                Modifier.padding(horizontal = 6.dp),
                style = txt(White.copy(alpha = 0.6f), 12.sp, FontWeight.Medium).shade(clear),
            )
        }
    }

    // ---- Detail pages (Wi-Fi, Bluetooth, ADB) ----

    @Composable
    private fun DetailPage(p: CcPage) {
        val clear = LocalClear.current
        val list = rows(p)
        // Scanning waits until the panel has opened, so it doesn't compete with the animation.
        if (p == CcPage.Wifi) LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(500)
            wifi.scan()
            if (wifi.viaAdb) wifi.loadSaved()
        }
        if (p != CcPage.Adb) IosDetail(p, list) else Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(rememberVectorPainter(Icons.Rounded.ChevronLeft), null, Modifier.size(26.dp), colorFilter = ColorFilter.tint(White.copy(alpha = 0.7f)))
                BasicText(
                    when (p) { CcPage.Wifi -> "Wi-Fi"; CcPage.Adb -> "ADB"; else -> "Bluetooth" },
                    style = txt(White, 24.sp, FontWeight.Bold).shade(clear),
                )
            }
            Spacer(Modifier.height(12.dp))
            // Sliding window: the selected row stays visible.
            val window = if (expanded == null) 10 else 9
            val current = rowIndex(list)
            val start = (current - 3).coerceIn(0, (list.size - window).coerceAtLeast(0))
            list.drop(start).take(window).forEachIndexed { k, r -> Tap({ expanded = null; rowKey = r.key }) { DetailRow(r, start + k == current) } }
        }
    }

    @Composable
    private fun IosDetail(p: CcPage, list: List<Line>) {
        val current = list.getOrNull(rowIndex(list))
        val toggle = list.firstOrNull { it is Line.Toggle } as? Line.Toggle
        val link = list.lastOrNull() as? Line.Link
        val body = list.filter { it !is Line.Toggle && it !is Line.Link }
        val start = (body.indexOf(current) - 3).coerceIn(0, (body.size - 5).coerceAtLeast(0))
        val on = toggle?.on == true
        val line = White.copy(alpha = 0.22f)
        val headFocus = current is Line.Toggle
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape)
                        .background(if (headFocus) White else if (on) WifiBlue else White.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(if (p == CcPage.Wifi) IosIcons.Wifi else IosIcons.Bluetooth, if (headFocus) Ink else White, 24) }
                Spacer(Modifier.height(6.dp))
                BasicText((if (p == CcPage.Wifi) "Wi-Fi" else "Bluetooth") + (if (on) "" else " \u00B7 Off"),
                    style = txt(White, 17.sp, FontWeight.SemiBold))
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(line))
            Column(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                body.drop(start).take(7).forEach { IosRow(it, it === current) }
            }
            if (link != null) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(line))
                Box(
                    Modifier.fillMaxWidth().height(50.dp).background(White.copy(alpha = if (current === link) 0.25f else 0f)),
                    contentAlignment = Alignment.Center,
                ) { BasicText(link.title + "\u2026", style = txt(White, 14.sp, FontWeight.Medium), maxLines = 1) }
            }
        }
    }

    @Composable
    private fun IosRow(r: Line, focused: Boolean) {
        if (expanded == r.key || r is Line.Header || r is Line.Note) {
            Box(Modifier.padding(horizontal = 8.dp)) { Tap({ expanded = null; rowKey = r.key }) { DetailRow(r, focused) } }
            return
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp).clip(RoundedCornerShape(14.dp))
                .background(White.copy(alpha = if (focused) 0.25f else 0f))
                .padding(horizontal = 8.dp).height(45.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val checked = (r is Line.Network && r.net.connected) || (r is Line.Device && r.connected)
            Box(Modifier.width(28.dp)) { if (checked) Icon(Icons.Rounded.Check, White, 18) }
            when (r) {
                is Line.Network -> {
                    BasicText(r.net.ssid, Modifier.weight(1f), style = txt(White, 14.sp, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (r.net.secure) Icon(Icons.Rounded.Lock, White, 13)
                    Spacer(Modifier.width(8.dp))
                    SignalBars(r.net.level, White)
                }
                is Line.Device -> {
                    Column(Modifier.weight(1f)) {
                        BasicText(r.name, style = txt(White, 14.sp, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        BasicText(r.subtitle, style = txt(White.copy(alpha = 0.6f), 11.sp, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(r.icon, White, 18)
                }
                is Line.Action -> BasicText(r.title, style = txt(White, 14.sp, FontWeight.Medium), maxLines = 1)
                else -> Unit
            }
        }
        Box(Modifier.fillMaxWidth().padding(start = 44.dp).height(1.dp).background(White.copy(alpha = 0.15f)))
    }

    @Composable
    private fun DetailRow(r: Line, focused: Boolean) {
        val clear = LocalClear.current
        when (r) {
            is Line.Header -> BasicText(r.title.uppercase(Locale.getDefault()), Modifier.padding(start = 12.dp, top = 8.dp, bottom = 4.dp),
                style = txt(White.copy(alpha = 0.55f), 11.sp, FontWeight.SemiBold).shade(clear))
            is Line.Note -> BasicText(r.text, Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                style = txt(White.copy(alpha = 0.6f), 12.sp, FontWeight.Medium).shade(clear), maxLines = 4)
            else -> {
                val f = focusAmount(focused)
                val fg = lerp(White, Ink, f)
                val shape = RoundedCornerShape(16.dp)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                        .tappable().graphicsLayer { scaleX = 1f + 0.025f * f; scaleY = 1f + 0.025f * f }
                        .background(lerp(restFill(clear, 0.08f), White.copy(alpha = 0.95f), f), shape)
                        .glassEdge(clear, f, shape)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    when (r) {
                        is Line.Toggle -> {
                            BasicText(r.title, Modifier.weight(1f), style = txt(fg, 14.sp, FontWeight.SemiBold))
                            Switch(r.on)
                        }
                        is Line.Network -> {
                            SignalBars(r.net.level, fg)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                BasicText(r.net.ssid, style = txt(fg, 14.sp, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val sub = when {
                                    r.net.connected -> wifi.ip?.let { str(R.string.wifi_connected_ip, it) } ?: str(R.string.wifi_connected)
                                    r.net.saved -> str(R.string.wifi_saved)
                                    else -> null
                                }
                                sub?.let { BasicText(it, style = txt(fg.copy(alpha = 0.6f), 11.sp, FontWeight.Medium)) }
                            }
                            if (r.net.secure) Icon(Icons.Rounded.Lock, fg.copy(alpha = 0.6f), 15)
                            if (r.net.connected) { Spacer(Modifier.width(6.dp)); Icon(Icons.Rounded.Check, if (f > 0.5f) Ink else WifiBlue, 18) }
                        }
                        is Line.Device -> {
                            Icon(r.icon, if (r.connected && f < 0.5f) WifiBlue else fg, 20)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                BasicText(r.name, style = txt(fg, 14.sp, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                BasicText(r.subtitle, style = txt(fg.copy(alpha = 0.6f), 11.sp, FontWeight.Medium), maxLines = 1)
                            }
                        }
                        is Line.Action -> {
                            Icon(r.icon, fg, 18)
                            Spacer(Modifier.width(10.dp))
                            BasicText(r.title, style = txt(fg, 14.sp, FontWeight.SemiBold))
                        }
                        is Line.Cmd -> {
                            Icon(Icons.Rounded.Terminal, fg, 18)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                BasicText(r.title, style = txt(fg, 14.sp, FontWeight.SemiBold), maxLines = 1)
                                BasicText(r.subtitle, style = txt(fg.copy(alpha = 0.6f), 11.sp, FontWeight.Medium), maxLines = 1)
                            }
                            if (r.done) Icon(Icons.Rounded.Check, if (f > 0.5f) Ink else Green, 18)
                        }
                        is Line.Pack -> {
                            Icon(Icons.Rounded.Palette, fg, 20)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                BasicText(r.title, style = txt(fg, 14.sp, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                BasicText(r.subtitle, style = txt(fg.copy(alpha = 0.6f), 11.sp, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (r.selected) Icon(Icons.Rounded.Check, if (f > 0.5f) Ink else Green, 18)
                        }
                        is Line.Wall -> {
                            Icon(Icons.Rounded.Wallpaper, fg, 20)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                BasicText(r.title, style = txt(fg, 14.sp, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (r.subtitle.isNotEmpty()) {
                                    BasicText(r.subtitle, style = txt(fg.copy(alpha = 0.6f), 11.sp, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (r.selected) Icon(Icons.Rounded.Check, if (f > 0.5f) Ink else Green, 18)
                        }
                        is Line.Link -> {
                            BasicText(r.title, Modifier.weight(1f), style = txt(fg, 13.sp, FontWeight.Medium), maxLines = 1)
                            Icon(Icons.Rounded.OpenInNew, fg.copy(alpha = 0.6f), 16)
                        }
                        else -> Unit
                    }
                }
                if (expanded == r.key) Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    options(r).forEachIndexed { k, (name, _) ->
                        val on = k == choice
                        val red = name == "Forget" || name == "Unpair" || name.endsWith("forget")
                        BasicText(
                            name,
                            Modifier.weight(1f)
                                .pointerInput(r, k) { detectTapGestures { expanded = null; options(r).getOrNull(k)?.second?.invoke() } }
                                .background(if (on) (if (red) Color(0xFFFF3B30) else WifiBlue) else Ink.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                                .padding(vertical = 7.dp),
                            style = txt(if (on) White else if (red) Color(0xFFD70015) else Ink, 13.sp, FontWeight.SemiBold)
                                .copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                            maxLines = 1,
                        )
                    }
                }
                }
            }
        }
    }

    @Composable
    private fun Icon(icon: ImageVector, tint: Color, size: Int) =
        Image(rememberVectorPainter(icon), null, Modifier.size(size.dp), colorFilter = ColorFilter.tint(tint))

    @Composable
    private fun Switch(on: Boolean) {
        val k by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 500f), label = "switch")
        Canvas(Modifier.size(42.dp, 25.dp)) {
            drawRoundRect(lerp(Color(0xFF787880).copy(alpha = 0.45f), Green, k), cornerRadius = CornerRadius(size.height / 2))
            val d = size.height - 4.dp.toPx()
            drawCircle(White, d / 2, Offset(2.dp.toPx() + d / 2 + (size.width - d - 4.dp.toPx()) * k, size.height / 2))
        }
    }

    @Composable
    private fun SignalBars(level: Int, color: Color) {
        StaticCanvas(Modifier.size(18.dp, 14.dp), key = level to color) {
            val w = size.width / 4.6f
            for (b in 0 until 4) {
                val h = size.height * (b + 1) / 4f
                drawRoundRect(
                    if (b < level.coerceAtLeast(1)) color else color.copy(alpha = 0.25f),
                    topLeft = Offset(b * w * 1.2f, size.height - h), size = Size(w, h), cornerRadius = CornerRadius(w / 3),
                )
            }
        }
    }

    /**
     * Text entry, centered on screen (place it at the root). Used for the Wi-Fi password and,
     * for ADB, the TV's IP address (step 3), the pairing port or the 6-digit code.
     */
    @Composable
    fun PasswordLayer(backdrop: Backdrop, onTypingDone: () -> Unit) {
        val pairing = pairStep != 0
        val net = passwordFor
        if (net == null && !pairing) return
        val field = remember { FocusRequester() }
        val keyboard = LocalSoftwareKeyboardController.current
        LaunchedEffect(net, pairStep) {
            field.requestFocus()
            keyboard?.show()
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
            Glass(backdrop, Modifier.width(440.dp), RoundedCornerShape(32.dp), tint = White.copy(alpha = 0.10f)) {
                Column(Modifier.padding(24.dp)) {
                    BasicText(
                        when {
                            pairStep == 3 -> "TV IP address"
                            pairing -> if (pairStep == 1) "Pairing port" else "Pairing code"
                            else -> str(R.string.wifi_password)
                        },
                        style = txt(White, 22.sp, FontWeight.Bold),
                    )
                    BasicText(
                        when {
                            pairStep == 3 -> "Type this TV's IP, then press Done"
                            pairing -> if (pairStep == 1) "Type the port shown next to the IP address" else "Type the 6-digit code"
                            else -> str(R.string.wifi_password_for, net?.ssid ?: "")
                        },
                        style = txt(White.copy(alpha = 0.7f), 14.sp, FontWeight.Medium),
                    )
                    Spacer(Modifier.height(16.dp))
                    BasicTextField(
                        value = if (pairing) pairText else password,
                        onValueChange = { if (pairing) pairText = it else password = it },
                        singleLine = true,
                        textStyle = txt(Ink, 18.sp, FontWeight.Medium),
                        cursorBrush = SolidColor(WifiBlue),
                        visualTransformation = if (pairing) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = when {
                                pairStep == 3 -> KeyboardType.Uri
                                pairing -> KeyboardType.Number
                                else -> KeyboardType.Password
                            },
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = {
                            keyboard?.hide()
                            if (pairing) submitPair() else submitPassword()
                            onTypingDone()
                        }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(field)
                            .background(White.copy(alpha = 0.95f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    BasicText(
                        when {
                            pairStep == 3 -> "The first time, accept the USB debugging prompt on the TV."
                            pairing -> "Keep the pairing screen on the TV in mind: the code stops working if it closes."
                            else -> str(R.string.wifi_password_hint)
                        },
                        style = txt(White.copy(alpha = 0.6f), 12.sp, FontWeight.Medium),
                    )
                }
            }
        }
    }
}

/** Height of one module tile; the two-row slider block is twice this plus the 8dp gap. */
private val TileHeight = 64.dp
