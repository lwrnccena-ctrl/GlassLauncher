package com.fares.glass.ui

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import android.view.KeyEvent as AndroidKey
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.runtime.snapshotFlow
import com.fares.glass.sys.Screenshots
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.fares.glass.R
import com.fares.glass.data.AppEntry
import com.fares.glass.data.AppRepository
import com.fares.glass.data.Locator
import com.fares.glass.data.Weather
import com.fares.glass.data.WeatherRepository
import com.fares.glass.gfx.Blur
import com.fares.glass.gfx.DepthPictures
import com.fares.glass.gfx.DepthSettings
import com.fares.glass.sys.NowPlaying
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

sealed interface Command {
    data object Settings : Command
    data object Network : Command
    data object Bluetooth : Command
    data object Apps : Command
    data object NextWallpaper : Command
    data class AppInfo(val pkg: String) : Command
}

private const val LONG_PRESS_MS = 450L
private val MenuHeight = 196.dp
private val MenuWidth = 260.dp
/** Space around the icons inside the dock (sides / above); it follows Dock size in the settings. */
private val DockInset: Dp
    get() = when (DockSettings.dockSize) { 0 -> 12.dp; 2 -> 32.dp; else -> 20.dp }
private val DockTop: Dp
    get() = when (DockSettings.dockSize) { 0 -> 10.dp; 2 -> 28.dp; else -> 18.dp }
/** Covers the row and the focus zoom (no names under dock icons). */
private val DockHeight: Dp
    get() = Metrics.TileH + DockTop * 2 + (if (DockSettings.label == 2) 24.dp else 0.dp)

/** Top padding of the greeting column. */
private val HeaderTop = 30.dp

/** The media tile sits this far to the left of the Control Center panel. */
private val MediaTileGap = 14.dp

/** Time curve of the weather panel opening (the edges add their own ease on top of it). */
private val IslandEasing = CubicBezierEasing(0.215f, 0.61f, 0.355f, 1f)

/** A white outline around something that is selected (it does not change the layout). */
private fun Modifier.focusOutline(on: Boolean): Modifier = if (!on) this else drawBehind {
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(-10.dp.toPx(), -6.dp.toPx()),
        size = Size(size.width + 20.dp.toPx(), size.height + 12.dp.toPx()),
        cornerRadius = CornerRadius(16.dp.toPx()),
        style = Stroke(2.dp.toPx()),
    )
}

/** Shrinks its content (it never enlarges it) so that it fits the space it is given. */
@Composable
private fun FitScale(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val placeable = measurables.firstOrNull()?.measure(Constraints())
        if (placeable == null || placeable.width == 0 || placeable.height == 0) {
            layout(0, 0) {}
        } else {
            val s = minOf(
                1f,
                constraints.maxWidth.toFloat() / placeable.width,
                constraints.maxHeight.toFloat() / placeable.height,
            ).coerceAtLeast(0f)
            layout((placeable.width * s).roundToInt(), (placeable.height * s).roundToInt()) {
                placeable.placeWithLayer(0, 0) {
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0f, 0f)
                }
            }
        }
    }
}

@Composable
fun HomeScreen(
    repo: AppRepository,
    state: HomeState,
    backdrop: Backdrop,
    wallpaper: ImageBitmap?,
    wallpaperName: String,
    cc: ControlCenter,
    onLaunch: (AppEntry, Rect) -> Unit,
    onCommand: (Command) -> Unit,
    raining: Boolean = false,
    weather: Weather? = null,
    /** True while the sky wallpaper (the one with the TV) is showing: lyrics go on its TV screen. */
    tvWallpaper: Boolean = false,
    /** A city was chosen in the city picker (null = back to the automatic location). */
    onSetLocation: (Locator.Place?) -> Unit = {},
) {
    androidx.compose.runtime.LaunchedEffect(DockSettings.iconStyle) { repo.rebuildTiles() }
    // The video wallpaper. Simple mode (depth wallpaper) wins over it.
    val videoOn = VideoSettings.on && !DepthSettings.on
    val photosContext = LocalContext.current
    remember { SlideSettings.load(photosContext); true }
    val photosOn = SlideSettings.on && !DepthSettings.on && !videoOn
    // The living-room layout (verse column, lyrics on the TV) is not used with the video or the depth wallpaper.
    val heroOn = HeroWallpaper.on
    val tvWallpaper = tvWallpaper && !DepthSettings.on && !videoOn && !photosOn && !heroOn
    // Simple mode shows the weather under its big clock, so the weather pill at the top is switched off there.
    val weatherOn = Features.weather && !DepthSettings.on
    // With Favorites row on, the apps pinned from the long-press menu come first, so they fill the dock.
    val shown: List<AppEntry> = if (DockSettings.favorites && DockSettings.pinned.isNotEmpty()) {
        val byPkg = repo.apps.associateBy { it.pkg }
        val front = DockSettings.pinned.mapNotNull { byPkg[it] }.take(Metrics.COLS * 2)
        front + repo.apps.filter { a -> front.none { it.pkg == a.pkg } }
    } else repo.apps
    // Folders: their apps are replaced by one folder tile, at the place of the first one.
    val folderContext = LocalContext.current
    remember { Folders.load(folderContext); true }
    val apps = Folders.collapse(shown)
    Folders.Tiles(repo)
    val density = LocalDensity.current
    val context = LocalContext.current
    val focusRequester = remember { FocusRequester() }
    // Selected button on the now playing card: -1 = none, 0 = previous, 1 = play/pause, 2 = next.
    var mediaFocus by remember { mutableIntStateOf(-1) }
    // Top buttons (icons only): 0 Wi-Fi, 1 Bluetooth, 2 TV input, 3 Settings.
    val topCount = 4
    // Up from the top buttons selects the greeting; OK then lets you type the name that follows it.
    var nameFocus by remember { mutableStateOf(false) }
    var editingName by remember { mutableStateOf(false) }
    val askContext = LocalContext.current
    remember { AskAi.load(askContext); com.fares.glass.sys.RemoteServer.load(askContext); true }
    // TV input picker (HDMI 1, HDMI 2...) under the top buttons.
    var inputOpen by remember { mutableStateOf(false) }
    var inputIndex by remember { mutableIntStateOf(0) }
    var inputs by remember { mutableStateOf<List<InputSources.Source>>(emptyList()) }
    // Weather: Up to the greeting, then Right selects the weather text; OK opens the weather panel.
    var weatherFocus by remember { mutableStateOf(false) }
    var forecastOpen by remember { mutableStateOf(false) }
    // Selected day in the weather panel; one past the last day is the "Change location" row.
    var forecastDay by remember { mutableIntStateOf(0) }
    // Widgets page: Left on the first app opens it, Back closes it.
    var widgetsOpen by remember { mutableStateOf(false) }
    // 0 = closed, 1 = open. The home screen and the widgets page move as one strip with this value, and both are
    // blurred while it moves. It is only read while drawing, so animating it never recomposes this screen.
    val widgetsAnim = animateFloatAsState(
        if (widgetsOpen) 1f else 0f,
        tween(WidgetsMotion.DurationMs, easing = WidgetsMotion.Easing),
        label = "widgets",
    )
    val widgetsShown by remember { derivedStateOf { widgetsAnim.value > 0.001f } }
    // Where the small weather text sits on the screen: the weather panel grows out of it.
    var weatherBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    // Where the now playing card sits on the home screen: it flies from here to the Control Center tile.
    var cardBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    // Width of the screen in pixels (the media tile is placed from the right edge).
    var screenWpx by remember { mutableIntStateOf(0) }
    val forecastDays = weather
        ?.takeIf { !it.isPlaceholder && it.place.isNotBlank() && weatherOn }
        ?.days.orEmpty()
    // City picker: type a place, choose it from the matches (or "Detect automatically").
    val scope = rememberCoroutineScope()
    var locOpen by remember { mutableStateOf(false) }
    var locTyping by remember { mutableStateOf(true) }
    var locResults by remember { mutableStateOf<List<Locator.Place>>(emptyList()) }
    var locIndex by remember { mutableIntStateOf(0) }
    var locStatus by remember { mutableStateOf<String?>(null) }
    fun openLocation() {
        locResults = emptyList()
        locStatus = null
        locIndex = 0
        locTyping = true
        locOpen = true
    }
    fun startSearch(query: String) {
        if (query.isBlank()) return
        locTyping = false
        locStatus = "Searching\u2026"
        locResults = emptyList()
        locIndex = 0
        scope.launch {
            val found = Locator.search(query)
            locResults = found
            locStatus = if (found.isEmpty()) "No places found" else null
            locIndex = if (found.isEmpty()) 0 else 1
        }
    }
    // The Control Center switch for the music card (and its remote control).
    val cardShown = NowPlaying.active && Features.music
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    // Lets the now playing card see which media is playing.
    LaunchedEffect(Unit) { NowPlaying.ensureListener(context) }
    // Leaving the top row also leaves the card.
    LaunchedEffect(state.mode) {
        if (state.mode != Mode.Top) {
            mediaFocus = -1
            nameFocus = false
            weatherFocus = false
        }
    }
    // The name keyboard was closed: the remote drives the home screen again.
    LaunchedEffect(AskAi.open) { if (!AskAi.open) focusRequester.requestFocus() }
    LaunchedEffect(editingName) { if (!editingName) focusRequester.requestFocus() }
    LaunchedEffect(Folders.renaming) { if (Folders.renaming == null) focusRequester.requestFocus() }
    // The city picker is closed, or showing its list: the remote drives it (or the home screen) again.
    LaunchedEffect(locOpen, locTyping) { if (!locOpen || !locTyping) focusRequester.requestFocus() }
    // The card disappeared while it was selected: go back to the apps.
    LaunchedEffect(cardShown) {
        if (!cardShown && mediaFocus >= 0) {
            mediaFocus = -1
            state.mode = Mode.Browse
        }
    }
    // Wi-Fi password entry finished: the remote drives the home screen again.
    LaunchedEffect(cc.typing) { if (!cc.typing) focusRequester.requestFocus() }
    LaunchedEffect(apps.size) {
        if (apps.isNotEmpty() && state.focus > apps.lastIndex) state.focus = apps.lastIndex
    }

    // Recent apps: the app switcher, opened by holding Back.
    var recentIndex by remember { mutableIntStateOf(0) }
    // When Back was first pressed here, so a Back still held from an app doesn't open the switcher.
    val backDownHere = remember { longArrayOf(-1L) }
    // The newest pictures are read ahead of time, so the switcher opens without a stutter.
    LaunchedEffect(Unit) {
        snapshotFlow { Screenshots.version to Recents.list }.collect { (_, list) ->
            list.take(4).forEach { Screenshots.load(it) }
        }
    }
    val recentApps = Recents.list.mapNotNull { pkg -> apps.firstOrNull { it.pkg == pkg } }
    LaunchedEffect(Recents.open) {
        if (Recents.open) {
            recentIndex = 0
            mediaFocus = -1
            widgetsOpen = false
            if (state.mode == Mode.Control) cc.close() else state.mode = Mode.Browse
        }
    }

    // Control Center open / close progress (0 = closed, 1 = open). It is only read while drawing
    // (inside graphicsLayer blocks), so animating it never recomposes this big screen.
    val ccOpen = state.mode == Mode.Control
    LaunchedEffect(weather) { CcBridge.weather = weather }
    cc.onWeather = { cc.close(); state.mode = Mode.Browse; forecastDay = 0; forecastOpen = true }
    LaunchedEffect(CcBridge.openWeather, forecastDays.size) {
        if (CcBridge.openWeather && forecastDays.isNotEmpty()) {
            CcBridge.openWeather = false
            state.mode = Mode.Browse; forecastDay = 0; forecastOpen = true
        }
    }
    val ccAnim = animateFloatAsState(
        if (ccOpen) 1f else 0f,
        if (ccOpen) tween(CcOpenMs, easing = LinearEasing) else tween(CcCloseMs, easing = LinearEasing),
        label = "ccReveal",
    )
    val ccShown by remember { derivedStateOf { ccAnim.value > 0.001f } }
    val ccReveal = remember { CcReveal({ ccAnim.value }, { state.mode == Mode.Control }) }

    // Progress of the now playing card turning into the Control Center tile (0 = card, 1 = tile).
    // It is a spring: it overshoots a little (the bounce) and, if the key is pressed again halfway,
    // it keeps its speed and turns around smoothly.
    val mediaSpring = animateFloatAsState(
        if (ccOpen) 1f else 0f,
        GlassSpring.cardSpec(),
        label = "mediaSpring",
    )
    val mediaMorph: () -> Float = { mediaSpring.value }
    // The flying card stays on screen until the spring has completely settled (it can outlast the
    // panel's fast closing animation).
    val mediaShown by remember { derivedStateOf { ccAnim.value > 0.001f || mediaSpring.value != 0f } }
    // The tile is hidden on the wide Personalization page, where the panel would cover it.
    val tilePageAlpha by animateFloatAsState(
        if (cc.page == CcPage.Personalization) 0f else 1f, tween(200), label = "tilePage",
    )
    // Which button of the tile is selected (-1 = the tile is not selected).
    val tileFocus = if (ccOpen && cc.page == CcPage.Main && cc.index == CcMediaTile) cc.mediaSub else -1

    // Blur behind the recent apps, the Control Center AND while the widgets page slides.
    // Android 12+: the whole home screen (wallpaper, greeting, clock, weather, dock, apps) is blurred live.
    // Android 7-11 can't do that, so one snapshot of the home screen is taken when recents / Control Center /
    // the widgets page opens, blurred once with Glass's own Blur, and faded in on top.
    val sceneLayer = rememberGraphicsLayer()
    var frozen by remember { mutableStateOf<ImageBitmap?>(null) }
    val popupBlur = TileGlass.wallpaperBlur
    val blurWanted = Recents.open || widgetsOpen || (popupBlur && (state.mode == Mode.Control || state.mode == Mode.Menu))
    val frozenAlpha by animateFloatAsState(
        if (blurWanted && frozen != null) 1f else 0f, tween(if (Recents.hidden) 0 else 300), label = "frozen",
    )
    LaunchedEffect(blurWanted) {
        if (Build.VERSION.SDK_INT >= 31) return@LaunchedEffect
        if (blurWanted) {
            try {
                val shot = sceneLayer.toImageBitmap()
                frozen = withContext(Dispatchers.Default) {
                    val soft = shot.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
                    Blur.frosted(soft, 480, 7f, 1.1f, 1.0f).asImageBitmap()
                }
            } catch (ex: Exception) {
                frozen = null
            }
        } else {
            delay(400)
            frozen = null
        }
    }
    val recentsMix by animateFloatAsState(if (Recents.open) 1f else 0f, tween(if (Recents.hidden) 0 else 350), label = "recentsMix")
    // Long-press menu: everything is blurred except the selected app and the menu (they are drawn after the scene).
    val menuMix by animateFloatAsState(if (state.mode == Mode.Menu) 1f else 0f, tween(260), label = "menuMix")

    // The dock sits low enough that the second row of apps stays below the bottom edge of the screen.
    var screenHeightDp by remember { mutableFloatStateOf(540f) }
    val dockDrop = run {
        val rowOneTop = Metrics.TopRowY.value + Metrics.Pitch.value
        val dockBottom = Metrics.TopRowY.value - DockTop.value + DockHeight.value
        val room = screenHeightDp - 12f - dockBottom   // how far the dock can go down and still fit on screen
        val wanted = screenHeightDp - rowOneTop + 4f   // how far it must go to hide the second row
        wanted.coerceIn(0f, room.coerceAtLeast(0f))
    }.dp
    // Dock height in the settings: the dock (and the first row) sits higher on the screen.
    val dockLift = when (DockSettings.dockHeight) { 1 -> 28f; 2 -> 56f; else -> 0f }
    val topRowY = Metrics.TopRowY + dockDrop - dockLift.dp

    val row = state.row
    val mediaContext = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(row) { if (row == 0) MediaRows.load(mediaContext) }
    // Continue watching and Recommended sit under the last app row and share the grid's scroll.
    // The first two app rows are the favorites. The media rows follow them, then "More apps".
    val split = Metrics.COLS * 2
    val moreApps = apps.size > split
    val mediaTop = (topRowY + Metrics.Pitch * minOf(2, (apps.size + Metrics.COLS - 1) / Metrics.COLS)).value
    val mediaHeight = (Metrics.TileH.value + 84f) * MediaRows.rowCount
    fun gridY(r: Int): Float = (topRowY + Metrics.Pitch * r).value + if (r >= 2) mediaHeight + 40f else 0f
    val gridTarget = if (row == 0) 0f else gridY(row) - Metrics.GridRowY.value
    val scrollTarget = gridTarget
    // 0 = apps in place, 1 = browsing the cards: the app rows have slid away and the card row is at the bottom.
    // It waits 0.2 s on the way in; on the way back it starts at once.
    val inCards = MediaRows.row >= 0
    val cardMix = animateFloatAsState(
        if (inCards) 1f else 0f,
        // A curve, not a steady speed: going up it starts gently, sweeps fast, then settles softly.
        tween(
            if (inCards) 650 else 480, delayMillis = if (inCards) 200 else 0,
            easing = if (inCards) CubicBezierEasing(0.7f, 0f, 0.2f, 1f) else CubicBezierEasing(0.22f, 1f, 0.36f, 1f),
        ),
        label = "cards",
    )
    // Which card row is held at the bottom, in pixels inside the panel. It glides when you change rows.
    var lastBottom by remember { mutableFloatStateOf(0f) }
    (MediaRows.selectedBottom ?: MediaRows.firstBottom?.takeIf { lastBottom == 0f })?.let { lastBottom = it }
    val cardBottom = animateFloatAsState(lastBottom, spring(dampingRatio = 1f, stiffness = 210f), label = "cardRow")
    val scroll = animateFloatAsState(scrollTarget, spring(dampingRatio = 1f, stiffness = 210f), label = "scroll")
    // 0 = home screen, 1 = the app drawer (grid) has scrolled up one row. The clock block and the top bar follow the
    // grid's own spring with it, so they sink under the apps (and rise again) instead of fading on their own timer.
    val gridRange = (topRowY + Metrics.Pitch - Metrics.GridRowY).value.coerceAtLeast(1f)
    val drawerP: () -> Float = { (scroll.value / gridRange).coerceIn(0f, 1f) }
    val slideOn = ClockSettings.drawerAnim == 0
    // Long press on an app (the Move / Hide / App info menu) blurs the background like the grid and the Control Center do.
    // The lyrics on the TV follow the same value, so they blur with it.
    val inGrid = row > 0 || (popupBlur && (state.mode == Mode.Control || state.mode == Mode.Menu))
    // The background blurs quickly while the Control Center opens, so the panel grows over an already soft wallpaper.
    val blurMs = when {
        state.mode == Mode.Control -> 320
        row == 0 -> 260
        else -> 450
    }
    val blur by animateFloatAsState(if (inGrid) 1f else 0f, tween(blurMs), label = "blur")
    // The lyrics are only shown on the first row (like the greeting and the clock).
    // They are hidden on the widgets page too (and then not composed at all, so nothing runs behind it).
    val lyricsAlpha by animateFloatAsState(if (row == 0 && !widgetsOpen) 1f else 0f, tween(250), label = "lyricsAlpha")
    // The big clock of the depth wallpaper is only shown on the first row too.
    val depthClockAlpha by animateFloatAsState(if (row == 0) 1f else 0f, tween(300), label = "depthClock")
    // The rows under the dock stay hidden until you move down (matters when the dock is raised).
    val lowerRows by animateFloatAsState(if (row == 0) 0f else 1f, tween(250), label = "lowerRows")
    val dim by animateFloatAsState(
        if (state.mode == Mode.Control || state.mode == Mode.Menu) 0.3f else 0f, tween(250), label = "dim",
    )

    // Weather panel open / close progress (0 = the small pill, 1 = the whole screen). Like the Control
    // Center, it is only read while drawing, so the animation never recomposes this big screen.
    val islandOpen = forecastOpen && forecastDays.isNotEmpty()
    val islandAnim = animateFloatAsState(
        if (islandOpen) 1f else 0f,
        tween(if (islandOpen) 1600 else 700, easing = IslandEasing),
        label = "island",
    )
    val islandShown by remember { derivedStateOf { islandAnim.value > 0.001f } }

    val realWeather = weather?.takeIf { !it.isPlaceholder }
    // Real sunrise and sunset of the place (or the usual Philippines times while the weather is not loaded yet).
    val roomSun: Pair<Long, Long> = realWeather?.takeIf { it.sunrise > 0L && it.sunset > 0L }
        ?.let { it.sunrise + WeatherRepository.skewMs(it.zone) to it.sunset + WeatherRepository.skewMs(it.zone) }
        ?: WeatherRepository.fallbackTimes()

    // Depth wallpaper: your own photo (Glass/depth/background.jpg) with the clock behind the foreground
    // cutout (Glass/depth/foreground.png). A blurred copy of the photo is used for the grid and the glass tiles.
    var depthBack by remember { mutableStateOf<ImageBitmap?>(null) }
    var depthFront by remember { mutableStateOf<ImageBitmap?>(null) }
    var depthFrosted by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(DepthSettings.on, DepthSettings.reload) {
        if (!DepthSettings.on) {
            depthBack = null
            depthFront = null
            depthFrosted = null
            return@LaunchedEffect
        }
        val pics = withContext(Dispatchers.Default) { DepthPictures.load(context) }
        // Pictures chosen in the in-app picker win over the ones in the Glass/depth folder.
        val ownBack = withContext(Dispatchers.IO) { ImagePicker.loadSaved(context, ImagePicker.Kind.Background) }
        val ownFront = withContext(Dispatchers.IO) { ImagePicker.loadSaved(context, ImagePicker.Kind.Cutout) }
        val back = ownBack ?: pics.background
        val front = ownFront ?: pics.foreground
        // Upload to the GPU ahead of time, so the first frame that shows them does not hitch.
        back?.prepareToDraw()
        front?.prepareToDraw()
        depthBack = back?.asImageBitmap()
        depthFront = front?.asImageBitmap()
        back?.let { bmp ->
            backdrop.soft = withContext(Dispatchers.Default) {
                Blur.frosted(bmp.copy(Bitmap.Config.ARGB_8888, false), 480, 2.5f, 1.1f, 1.0f).asImageBitmap()
            }
        }
        depthFrosted = back?.let { bmp ->
            withContext(Dispatchers.Default) {
                Blur.frosted(bmp.copy(Bitmap.Config.ARGB_8888, false), 480, 7f, 1.1f, 1.0f).asImageBitmap()
            }
        }
    }
    // The glass tiles blur the depth photo too (MainActivity puts the normal wallpaper there whenever it changes).
    LaunchedEffect(DepthSettings.on, depthFrosted, wallpaper) {
        if (DepthSettings.on) depthFrosted?.let { backdrop.frosted = it }
    }

    // Auto-hide dock: after a few seconds without a key the dock slides away; any key brings it back.
    var dockHidden by remember { mutableStateOf(false) }
    var activity by remember { mutableIntStateOf(0) }
    LaunchedEffect(activity, DockSettings.autoHide, state.mode, row, Recents.open, forecastOpen) {
        val secs = when (DockSettings.autoHide) { 1 -> 5; 2 -> 10; else -> 0 }
        if (secs == 0 || state.mode != Mode.Browse || row != 0 || Recents.open || forecastOpen) {
            dockHidden = false
            return@LaunchedEffect
        }
        delay(secs * 1000L)
        dockHidden = true
    }
    val hideSlide by animateFloatAsState(
        if (dockHidden) 1f else 0f, androidx.compose.animation.core.tween(PlayerIdle.DURATION, easing = PlayerIdle.curve), label = "dockHide",
    )

    val focused = apps.getOrNull(state.focus)
    val ambience = if (repo.topShelf && row == 0 && state.mode == Mode.Browse) {
        focused?.let { repo.visuals[it.pkg]?.ambience }
    } else null

    // The long-press menu. With pinned apps in the dock the order is fixed by the pins, so Move is left out.
    val canMove = !(DockSettings.favorites && DockSettings.pinned.isNotEmpty())
    val menuKeys = buildList<String> {
        if (canMove) add("move")
        if (Folders.isFolder(focused)) {
            add("rename")
            add("delete")
        } else {
            add("folder")
            add("hide")
            add("info")
            if (DockSettings.favorites) add("pin")
            add("lock")
        }
    }
    val menu = menuItemsFor(menuKeys, DockSettings.isPinned(focused?.pkg), DockSettings.isLocked(focused?.pkg))

    fun tileX(i: Int) = Metrics.RowStart + (Metrics.TileW + Metrics.Gap) * (i % Metrics.COLS)
    fun tileY(i: Int) = gridY(i / Metrics.COLS) - scrollTarget

    // ---- PIN dialog (app lock) ----
    var pinMode by remember { mutableStateOf<PinMode?>(null) }
    val pinDigits = remember { mutableStateListOf(0, 0, 0, 0) }
    var pinPos by remember { mutableIntStateOf(0) }
    var pinFirst by remember { mutableStateOf("") }
    var pinMessage by remember { mutableStateOf("") }
    var pinAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun resetPinDigits() {
        for (i in 0..3) pinDigits[i] = 0
        pinPos = 0
    }

    fun openPin(mode: PinMode, message: String, action: () -> Unit) {
        pinMode = mode
        pinAction = action
        pinMessage = message
        pinFirst = ""
        resetPinDigits()
    }

    /** Runs [action] after the right PIN was typed (at once when no PIN has been set). */
    fun requirePin(message: String, action: () -> Unit) {
        if (DockSettings.pin.isBlank()) action() else openPin(PinMode.Enter, message, action)
    }

    fun submitPin() {
        val code = pinDigits.joinToString("")
        when (pinMode) {
            PinMode.Enter -> if (code == DockSettings.pin) {
                val action = pinAction
                pinMode = null
                action?.invoke()
            } else {
                pinMessage = "Wrong PIN, try again"
                resetPinDigits()
            }
            PinMode.SetNew -> {
                pinFirst = code
                pinMode = PinMode.Confirm
                pinMessage = "Enter it once more"
                resetPinDigits()
            }
            PinMode.Confirm -> if (code == pinFirst) {
                DockSettings.savePin(code)
                val action = pinAction
                pinMode = null
                action?.invoke()
            } else {
                pinMode = PinMode.SetNew
                pinMessage = "The PINs did not match, start again"
                resetPinDigits()
            }
            null -> Unit
        }
    }

    fun pinKey(e: AndroidKey): Boolean {
        val down = e.action == AndroidKey.ACTION_DOWN
        val first = down && e.repeatCount == 0
        if (e.keyCode in AndroidKey.KEYCODE_0..AndroidKey.KEYCODE_9) {
            if (first) {
                pinDigits[pinPos] = e.keyCode - AndroidKey.KEYCODE_0
                if (pinPos < 3) pinPos++ else submitPin()
            }
            return true
        }
        when (e.keyCode) {
            AndroidKey.KEYCODE_DPAD_UP -> if (down) pinDigits[pinPos] = (pinDigits[pinPos] + 1) % 10
            AndroidKey.KEYCODE_DPAD_DOWN -> if (down) pinDigits[pinPos] = (pinDigits[pinPos] + 9) % 10
            AndroidKey.KEYCODE_DPAD_RIGHT -> if (first && pinPos < 3) pinPos++
            AndroidKey.KEYCODE_DPAD_LEFT -> if (first && pinPos > 0) pinPos--
            AndroidKey.KEYCODE_DPAD_CENTER, AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_NUMPAD_ENTER,
            AndroidKey.KEYCODE_BUTTON_A -> if (first) { if (pinPos < 3) pinPos++ else submitPin() }
            AndroidKey.KEYCODE_BACK -> if (first) pinMode = null
        }
        return true
    }

    /** Opens an app; a locked one asks for the PIN first. */
    fun launchApp(entry: AppEntry, r: Rect) {
        if (Folders.isFolder(entry)) {
            Folders.open(entry, with(density) { r.exactCenterX().toDp().value }, with(density) { r.exactCenterY().toDp().value })
        } else if (DockSettings.isLocked(entry.pkg)) {
            requirePin("This app is locked") { onLaunch(entry, r) }
        } else {
            onLaunch(entry, r)
        }
    }

    /** Lock / unlock from the long-press menu. Locking the first app asks you to choose a PIN. */
    fun toggleLock(pkg: String) {
        when {
            DockSettings.isLocked(pkg) ->
                requirePin("Enter your PIN to unlock this app") { DockSettings.setLocked(pkg, false) }
            DockSettings.pin.isBlank() ->
                openPin(PinMode.SetNew, "Choose a PIN for locked apps") { DockSettings.setLocked(pkg, true) }
            else -> DockSettings.setLocked(pkg, true)
        }
    }

    fun launchFocused() {
        val entry = focused ?: return
        val r = with(density) {
            val x = tileX(state.focus).roundToPx()
            val y = tileY(state.focus).dp.roundToPx()
            Rect(x, y, x + Metrics.TileW.roundToPx(), y + Metrics.TileH.roundToPx())
        }
        launchApp(entry, r)
    }

    fun move(dx: Int, dy: Int) {
        when (state.mode) {
            Mode.Browse -> {
                // Left on the very first app opens the widgets page (it slides in from the left).
                if (dx < 0 && state.focus == 0) {
                    widgetsOpen = true
                    return
                }
                if (dy < 0 && row == 0) {
                    // Above the dock: the now playing card if it is showing (play/pause is selected first),
                    // from any app in the row. Up again goes on to the glass buttons at the top right.
                    state.topIndex = topCount - 1
                    state.mode = Mode.Top
                    if (cardShown) mediaFocus = 1
                    return
                }
                HomeState.target(state.focus, dx, dy, apps.size)?.let { state.focus = it }
                state.bump(dx, dy)
            }
            Mode.Top -> when {
                // The weather is selected: Down goes back to the top buttons, Left to the greeting.
                weatherFocus -> when {
                    dy > 0 -> weatherFocus = false
                    dx > 0 -> { weatherFocus = false; state.topIndex = LayoutSettings.firstIcon() }
                    dx < 0 -> if (!heroOn) { weatherFocus = false; nameFocus = true }
                }
                // The greeting is selected: Down goes back to the top buttons, Right to the weather.
                nameFocus -> when {
                    dy > 0 -> nameFocus = false
                    dx > 0 && weather != null && weatherOn -> { nameFocus = false; weatherFocus = true }
                }
                // Up from the top buttons: the greeting (and its name). The depth wallpaper has no greeting.
                dy < 0 -> if (!DepthSettings.on && !heroOn) nameFocus = true
                // Down from the top buttons: the now playing card if it is showing, otherwise the apps.
                dy > 0 -> if (cardShown) mediaFocus = 1 else state.mode = Mode.Browse
                // Left from the Wi-Fi button: the weather pill.
                dx < 0 && state.topIndex == LayoutSettings.firstIcon() && weather != null && weatherOn -> weatherFocus = true
                dx != 0 -> state.topIndex = LayoutSettings.nextIcon(state.topIndex, dx)
            }
            Mode.Jiggle -> HomeState.target(state.focus, dx, dy, apps.size)?.let {
                repo.moveBlock(Folders.keys(apps.getOrNull(state.focus)), Folders.keys(apps.getOrNull(it)))
                state.focus = it
            }
            Mode.Menu -> state.menuIndex = (state.menuIndex + dy).coerceIn(0, menu.lastIndex)
            Mode.Control -> Unit // handled by the Control Center
        }
    }

    fun select() {
        when (state.mode) {
            Mode.Browse -> launchFocused()
            Mode.Top -> when {
                weatherFocus -> {
                    if (forecastDays.isNotEmpty()) {
                        // The weather panel grows out of the weather text (its last row changes the location).
                        forecastDay = 0
                        forecastOpen = true
                    } else {
                        // No forecast (location unavailable): go straight to the city picker.
                        openLocation()
                    }
                }
                nameFocus -> editingName = true
                state.topIndex == 4 -> AskAi.open = true
                state.topIndex == 2 -> {
                    // TV input: a short list of the TV's inputs.
                    inputs = InputSources.list(context)
                    inputIndex = 0
                    inputOpen = true
                }
                else -> {
                    // The other buttons open the Control Center straight on the matching page.
                    cc.open(when (state.topIndex) { 0 -> CcPage.Wifi; 1 -> CcPage.Bluetooth; else -> CcPage.Main })
                    state.mode = Mode.Control
                }
            }
            Mode.Jiggle -> {
                repo.saveOrder()
                state.mode = Mode.Browse
            }
            Mode.Menu -> {
                val entry = focused
                state.mode = Mode.Browse
                if (entry != null) when (menuKeys.getOrNull(state.menuIndex)) {
                    "move" -> state.mode = Mode.Jiggle
                    "folder" -> Folders.choose(entry.pkg)
                    "rename" -> Folders.rename(entry)
                    "delete" -> Folders.delete(entry)
                    "hide" -> repo.hide(entry.pkg)
                    "info" -> onCommand(Command.AppInfo(entry.pkg))
                    "pin" -> DockSettings.togglePinned(entry.pkg)
                    "lock" -> toggleLock(entry.pkg)
                }
            }
            Mode.Control -> Unit
        }
    }

    /** Edit the layout right here on the home screen (long press on a part, like on a phone). */
    fun enterLayoutEdit(i: Int) {
        if (row != 0 || state.mode == Mode.Control || state.mode == Mode.Menu || state.mode == Mode.Jiggle) return
        if (pinMode != null || ImagePicker.visible || VideoPicker.visible || Recents.open || editingName || locOpen || inputOpen || widgetsOpen) return
        if (forecastOpen && forecastDays.isNotEmpty()) return
        nameFocus = false
        weatherFocus = false
        mediaFocus = -1
        state.mode = Mode.Browse
        LayoutSettings.begin(i)
    }

    /** Removes a top button (it comes back in Control Center > Personalization > Layout). The Settings button stays. */
    fun hideTopIcon(i: Int) {
        if (i == 4) {
            AskAi.toggle(context)
            state.topIndex = 3
            android.widget.Toast.makeText(context, "Ask AI removed. Bring it back in Settings > Toggle features.", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        if (i == 3) {
            enterLayoutEdit(1)
            return
        }
        LayoutSettings.setIconHidden(i, true)
        state.topIndex = LayoutSettings.nextIcon(i, 1)
        android.widget.Toast.makeText(
            context,
            LayoutSettings.IconNames[i] + " removed. Bring it back in Control Center > Personalization > Layout.",
            android.widget.Toast.LENGTH_LONG,
        ).show()
    }

    fun longPress() {
        if (state.mode == Mode.Browse && focused != null) {
            state.menuIndex = 0
            state.mode = Mode.Menu
        } else if (state.mode == Mode.Top) {
            when {
                nameFocus -> enterLayoutEdit(0) // hold OK on the greeting / clock: move it
                weatherFocus -> enterLayoutEdit(1) // on the weather: move the top bar
                else -> hideTopIcon(state.topIndex) // on a top button: remove it (Settings: move the top bar)
            }
        }
    }

    fun back() {
        when (state.mode) {
            Mode.Menu, Mode.Control, Mode.Top -> state.mode = Mode.Browse
            Mode.Jiggle -> { repo.saveOrder(); state.mode = Mode.Browse }
            Mode.Browse -> if (row > 0) state.focus %= Metrics.COLS
        }
    }

    fun menuKey() {
        state.mode = when (state.mode) {
            Mode.Browse, Mode.Top -> { cc.open(CcPage.Main); Mode.Control }
            Mode.Jiggle -> { repo.saveOrder(); Mode.Browse }
            else -> Mode.Browse
        }
    }

    /** Yellow button: opens the Control Center, and closes it again when it is already open. */
    fun yellowKey() {
        when (state.mode) {
            Mode.Control -> {
                // Close it (also while a Control Center sub-page is showing).
                state.mode = Mode.Browse
            }
            Mode.Browse, Mode.Top -> {
                mediaFocus = -1
                cc.open(CcPage.Main)
                state.mode = Mode.Control
            }
            Mode.Jiggle -> { repo.saveOrder(); state.mode = Mode.Browse }
            Mode.Menu -> state.mode = Mode.Browse
        }
    }

    /** Keys while the recent apps screen is showing. Older apps are to the left, newer to the right. */
    fun recentsKey(e: AndroidKey): Boolean {
        val down = e.action == AndroidKey.ACTION_DOWN
        val first = down && e.repeatCount == 0
        val last = (recentApps.size - 1).coerceAtLeast(0)
        // While a card is opening or flying away, the keys do nothing.
        if (RecentsMotion.opening != null || Recents.closing != null) return true
        when (e.keyCode) {
            AndroidKey.KEYCODE_DPAD_LEFT -> if (down) recentIndex = (recentIndex + 1).coerceAtMost(last)
            AndroidKey.KEYCODE_DPAD_RIGHT -> if (down) recentIndex = (recentIndex - 1).coerceAtLeast(0)
            // Up closes the app, as swiping a card up does on an iPhone.
            AndroidKey.KEYCODE_DPAD_UP -> if (first) Recents.closing = recentApps.getOrNull(recentIndex)?.pkg
            AndroidKey.KEYCODE_DPAD_DOWN, AndroidKey.KEYCODE_BACK, AndroidKey.KEYCODE_MENU,
            AndroidKey.KEYCODE_APP_SWITCH -> if (first) Recents.open = false
            AndroidKey.KEYCODE_DPAD_CENTER, AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_NUMPAD_ENTER,
            AndroidKey.KEYCODE_BUTTON_A -> if (first) {
                val entry = recentApps.getOrNull(recentIndex)
                if (entry == null) {
                    Recents.open = false
                } else if (DockSettings.isLocked(entry.pkg)) {
                    // A locked app asks for the PIN first, on the home screen.
                    Recents.open = false
                    val dm = context.resources.displayMetrics
                    val w = dm.widthPixels
                    val h = dm.heightPixels
                    launchApp(entry, Rect(w / 2 - w / 8, h / 2 - h / 8, w / 2 + w / 8, h / 2 + h / 8))
                } else {
                    // The card grows to full screen, then the app starts with no system animation (empty Rect).
                    scope.launch {
                        var ticket = 0
                        RecentsMotion.openThen(entry.pkg) {
                            // Home pressed while the card was growing: don't open the app.
                            if (Recents.open) {
                                ticket = Recents.beginLaunch()
                                onLaunch(entry, Rect())
                            }
                        }
                        delay(5000)
                        Recents.giveUp(ticket)
                    }
                }
            }
        }
        return true
    }

    /** Keys while the weather panel is showing: Up / Down pick a day, OK on the last row changes the location. */
    fun forecastKey(e: AndroidKey): Boolean {
        val down = e.action == AndroidKey.ACTION_DOWN
        val first = down && e.repeatCount == 0
        when (e.keyCode) {
            AndroidKey.KEYCODE_DPAD_UP -> if (down) forecastDay = (forecastDay - 1).coerceAtLeast(0)
            // The last row is "Change location".
            AndroidKey.KEYCODE_DPAD_DOWN -> if (down) forecastDay = (forecastDay + 1).coerceAtMost(forecastDays.size)
            AndroidKey.KEYCODE_DPAD_CENTER, AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_NUMPAD_ENTER,
            AndroidKey.KEYCODE_BUTTON_A -> if (first && forecastDay >= forecastDays.size) {
                forecastOpen = false
                openLocation()
            }
            AndroidKey.KEYCODE_BACK, AndroidKey.KEYCODE_DPAD_LEFT, AndroidKey.KEYCODE_DPAD_RIGHT,
            AndroidKey.KEYCODE_MENU, AndroidKey.KEYCODE_PROG_BLUE -> if (first) forecastOpen = false
        }
        return true
    }

    /** Keys while the city picker is showing. */
    fun locationKey(e: AndroidKey): Boolean {
        if (locTyping) {
            // The text field and the on-screen keyboard handle the keys; Back closes the picker.
            if (e.keyCode == AndroidKey.KEYCODE_BACK) {
                if (e.action == AndroidKey.ACTION_UP) locOpen = false
                return true
            }
            return false
        }
        val down = e.action == AndroidKey.ACTION_DOWN
        val first = down && e.repeatCount == 0
        when (e.keyCode) {
            AndroidKey.KEYCODE_DPAD_UP -> if (down) locIndex = (locIndex - 1).coerceAtLeast(0)
            AndroidKey.KEYCODE_DPAD_DOWN -> if (down) locIndex = (locIndex + 1).coerceAtMost(locResults.size)
            AndroidKey.KEYCODE_DPAD_CENTER, AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_NUMPAD_ENTER,
            AndroidKey.KEYCODE_BUTTON_A -> if (first) {
                // Row 0 is "Detect automatically"; the others are the matches.
                val chosen = locResults.getOrNull(locIndex - 1)
                locOpen = false
                onSetLocation(chosen)
            }
            AndroidKey.KEYCODE_BACK, AndroidKey.KEYCODE_DPAD_LEFT, AndroidKey.KEYCODE_MENU ->
                if (first) locTyping = true
        }
        return true
    }

    /** Keys while the list of TV inputs is showing. */
    fun inputKey(e: AndroidKey): Boolean {
        val down = e.action == AndroidKey.ACTION_DOWN
        val first = down && e.repeatCount == 0
        when (e.keyCode) {
            AndroidKey.KEYCODE_DPAD_UP -> if (down) inputIndex = (inputIndex - 1).coerceAtLeast(0)
            AndroidKey.KEYCODE_DPAD_DOWN ->
                if (down) inputIndex = (inputIndex + 1).coerceAtMost((inputs.size - 1).coerceAtLeast(0))
            AndroidKey.KEYCODE_DPAD_CENTER, AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_NUMPAD_ENTER,
            AndroidKey.KEYCODE_BUTTON_A -> if (first) {
                val source = inputs.getOrNull(inputIndex)
                inputOpen = false
                if (source != null) InputSources.open(context, source)
            }
            AndroidKey.KEYCODE_DPAD_LEFT, AndroidKey.KEYCODE_DPAD_RIGHT, AndroidKey.KEYCODE_BACK,
            AndroidKey.KEYCODE_MENU -> if (first) inputOpen = false
        }
        return true
    }

    /** Keys while the widgets page is open. Back or Menu closes it. Arrows and OK go on to the page itself. */
    fun widgetsKey(e: AndroidKey): Boolean {
        val first = e.action == AndroidKey.ACTION_DOWN && e.repeatCount == 0
        // While a widget is open full screen, Back is for the page: it closes the card first.
        if (WidgetsExpansion.widget >= 0 && e.keyCode == AndroidKey.KEYCODE_BACK) return false
        return when (e.keyCode) {
            AndroidKey.KEYCODE_BACK, AndroidKey.KEYCODE_MENU -> {
                if (first) widgetsOpen = false
                true
            }
            // Everything else (arrows, OK) is not used here: it reaches WidgetsPage, which has the focus.
            else -> false
        }
    }

    fun onKey(event: KeyEvent): Boolean {
        val e = event.nativeKeyEvent
        activity++
        // Ask AI: the text field and the keyboard take the keys; Back closes it.
        if (AskAi.open) {
            if (e.keyCode != AndroidKey.KEYCODE_BACK) return false
            if (e.action == AndroidKey.ACTION_UP) AskAi.open = false
            return true
        }
        if (dockHidden && !widgetsOpen) {
            // The first key only brings the dock back.
            dockHidden = false
            return true
        }
        if (pinMode != null) return pinKey(e)
        if (AppPicker.open) return AppPicker.onKey(mediaContext, e)
        if (Folders.renaming != null) {
            // The keyboard handles the keys; Back cancels.
            if (e.keyCode != AndroidKey.KEYCODE_BACK) return false
            if (e.action == AndroidKey.ACTION_UP) Folders.cancel()
            return true
        }
        if (Folders.busy) {
            return Folders.onKey(e, repo) { entry ->
                Folders.dismiss()
                launchApp(entry, Rect(Folders.selected))
            }
        }
        if (ImagePicker.visible) return ImagePicker.onKey(e, context)
        if (VideoPicker.visible) return VideoPicker.onKey(e)
        if (Recents.open) return recentsKey(e)
        if (editingName) {
            // The text field and the on-screen keyboard handle the keys; Back cancels.
            if (e.keyCode == AndroidKey.KEYCODE_BACK) {
                if (e.action == AndroidKey.ACTION_UP) editingName = false
                return true
            }
            return false
        }
        if (DepthSettings.moving) {
            val down = e.action == AndroidKey.ACTION_DOWN
            // Holding an arrow moves faster.
            val step = if (e.repeatCount > 3) 16f else 6f
            when (e.keyCode) {
                AndroidKey.KEYCODE_DPAD_LEFT -> if (down) DepthSettings.move(-step, 0f)
                AndroidKey.KEYCODE_DPAD_RIGHT -> if (down) DepthSettings.move(step, 0f)
                AndroidKey.KEYCODE_DPAD_UP -> if (down) DepthSettings.move(0f, -step)
                AndroidKey.KEYCODE_DPAD_DOWN -> if (down) DepthSettings.move(0f, step)
                AndroidKey.KEYCODE_MENU -> if (down) DepthSettings.resetPosition()
                // Acted on when released, so the release can't open an app afterwards.
                AndroidKey.KEYCODE_DPAD_CENTER, AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_NUMPAD_ENTER,
                AndroidKey.KEYCODE_BUTTON_A -> if (!down) DepthSettings.endMove(folderContext, true)
                AndroidKey.KEYCODE_BACK -> if (!down) DepthSettings.endMove(folderContext, false)
            }
            return true
        }
        if (LayoutSettings.editing >= 0) {
            val down = e.action == AndroidKey.ACTION_DOWN
            val step = if (e.repeatCount > 3) 16f else 8f
            when (e.keyCode) {
                AndroidKey.KEYCODE_DPAD_LEFT -> if (down) LayoutSettings.move(-step, 0f)
                AndroidKey.KEYCODE_DPAD_RIGHT -> if (down) LayoutSettings.move(step, 0f)
                AndroidKey.KEYCODE_DPAD_UP -> if (down) LayoutSettings.move(0f, -step)
                AndroidKey.KEYCODE_DPAD_DOWN -> if (down) LayoutSettings.move(0f, step)
                // OK: the next part. Back (or Menu): done, the positions are saved.
                AndroidKey.KEYCODE_DPAD_CENTER, AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_NUMPAD_ENTER,
                AndroidKey.KEYCODE_BUTTON_A -> if (down && e.repeatCount == 0) LayoutSettings.selectNext()
                AndroidKey.KEYCODE_BACK, AndroidKey.KEYCODE_MENU -> if (down && e.repeatCount == 0) LayoutSettings.finish()
            }
            return true
        }
        if (locOpen) return locationKey(e)
        if (inputOpen) return inputKey(e)
        if (forecastOpen && forecastDays.isNotEmpty()) return forecastKey(e)
        if (widgetsOpen) return widgetsKey(e)

        // Yellow button: toggles the Control Center. This sits before the Control Center's own key
        // handler, otherwise that handler would swallow the key while the panel is open.
        if (e.keyCode == AndroidKey.KEYCODE_PROG_YELLOW) {
            // Not while the Wi-Fi password is being typed.
            if (cc.typing) return false
            if (e.action == AndroidKey.ACTION_DOWN && e.repeatCount == 0) yellowKey()
            return true
        }

        if (state.mode == Mode.Control) return cc.onKey(e)
        val down = e.action == AndroidKey.ACTION_DOWN

        // Opens the app that is playing (through the app list, so its PIN lock still applies).
        fun openPlayer() {
            val pkg = NowPlaying.appPackage ?: return
            val entry = repo.apps.firstOrNull { it.pkg == pkg }
            if (entry != null) launchApp(entry, Rect(80, 700, 440, 916))
            else if (!DockSettings.isLocked(pkg)) NowPlaying.openApp(folderContext)
        }
        // A button on the now playing card is selected: the remote drives the card.
        if (mediaFocus >= 0) {
            var handled = true
            when (e.keyCode) {
                AndroidKey.KEYCODE_DPAD_LEFT -> if (down) mediaFocus = when (mediaFocus) {
                    0, 3 -> 3
                    4 -> 2
                    else -> mediaFocus - 1
                }
                AndroidKey.KEYCODE_DPAD_RIGHT -> if (down) mediaFocus = when (mediaFocus) {
                    3 -> 0
                    // The lyrics button is only on the bare player, not on the living room card.
                    2, 4 -> if (tvWallpaper) 2 else 4
                    else -> mediaFocus + 1
                }
                // Up goes back to the top buttons (the mode stays Top).
                AndroidKey.KEYCODE_DPAD_UP -> if (down) mediaFocus = -1
                // Down goes on to the apps.
                AndroidKey.KEYCODE_DPAD_DOWN -> if (down) {
                    mediaFocus = -1
                    state.mode = Mode.Browse
                }
                AndroidKey.KEYCODE_DPAD_CENTER, AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_NUMPAD_ENTER,
                AndroidKey.KEYCODE_BUTTON_A -> if (down && e.repeatCount == 0) {
                    when (mediaFocus) {
                        0 -> NowPlaying.previous()
                        1 -> NowPlaying.togglePlayPause()
                        3 -> {
                            mediaFocus = -1
                            openPlayer()
                        }
                        4 -> SideLyrics.toggle(folderContext)
                        else -> NowPlaying.next()
                    }
                }
                AndroidKey.KEYCODE_BACK -> if (down && e.repeatCount == 0) {
                    mediaFocus = -1
                    state.mode = Mode.Browse
                }
                else -> handled = false
            }
            if (handled) return true
        }

        if (state.mode == Mode.Browse && MediaRows.onKey(mediaContext, e, state, apps.size)) return true
        when (e.keyCode) {
            AndroidKey.KEYCODE_DPAD_CENTER, AndroidKey.KEYCODE_ENTER, AndroidKey.KEYCODE_NUMPAD_ENTER,
            AndroidKey.KEYCODE_BUTTON_A -> {
                if (down) {
                    if (e.repeatCount == 0) {
                        state.centerDownAt = e.eventTime
                        state.longFired = false
                        state.pressed = state.mode == Mode.Browse
                    } else if (!state.longFired && state.centerDownAt >= 0 && e.eventTime - state.centerDownAt > LONG_PRESS_MS) {
                        state.longFired = true
                        state.pressed = false
                        longPress()
                    }
                } else {
                    state.pressed = false
                    // A release without a press (OK held in the app we just left) is ignored.
                    if (state.centerDownAt >= 0 && !state.longFired) select()
                    state.centerDownAt = -1
                }
                return true
            }
            AndroidKey.KEYCODE_DPAD_LEFT -> if (down) move(-1, 0)
            AndroidKey.KEYCODE_DPAD_RIGHT -> if (down) move(1, 0)
            AndroidKey.KEYCODE_DPAD_UP -> if (down) move(0, -1)
            AndroidKey.KEYCODE_DPAD_DOWN -> if (down) move(0, 1)
            AndroidKey.KEYCODE_BACK -> if (down) {
                if (e.repeatCount == 0) {
                    backDownHere[0] = e.downTime
                    back()
                } else if (state.mode == Mode.Browse && e.downTime == backDownHere[0] && e.eventTime - e.downTime > 700) {
                    // Holding Back on the home screen opens the recent apps.
                    Recents.open = true
                }
            }
            AndroidKey.KEYCODE_MENU -> if (down && e.repeatCount == 0) menuKey()
            AndroidKey.KEYCODE_APP_SWITCH -> if (down && e.repeatCount == 0) Recents.open = true
            AndroidKey.KEYCODE_MEDIA_PLAY_PAUSE -> if (down) {
                if (state.mode == Mode.Jiggle) {
                    state.menuIndex = 0
                    state.mode = Mode.Menu
                } else if (!NowPlaying.togglePlayPause()) {
                    return false
                }
            }
            AndroidKey.KEYCODE_MEDIA_NEXT -> if (down && !NowPlaying.next()) return false
            AndroidKey.KEYCODE_MEDIA_PREVIOUS -> if (down && !NowPlaying.previous()) return false
            // Blue button: opens the weather panel (from the home screen and the top row).
            AndroidKey.KEYCODE_PROG_BLUE -> {
                if (forecastDays.isEmpty() || (state.mode != Mode.Browse && state.mode != Mode.Top)) return false
                if (down && e.repeatCount == 0) {
                    forecastDay = 0
                    forecastOpen = true
                }
            }
            else -> return false
        }
        return true
    }

    // ---------------- Touch (phones) ----------------
    // A finger does what the remote does: see ui/TouchNav.kt. Keys are sent through the real view so that
    // every page and panel (Control Center, recents, widgets, pickers) reacts exactly as to the remote.
    val view = LocalView.current

    fun sendKey(code: Int) {
        val t = SystemClock.uptimeMillis()
        view.dispatchKeyEvent(AndroidKey(t, t, AndroidKey.ACTION_DOWN, code, 0))
        view.dispatchKeyEvent(AndroidKey(t, t + 30, AndroidKey.ACTION_UP, code, 0))
    }

    /** True while something sits over the home screen and the remote drives it (not the app tiles). */
    fun overlayOpen(): Boolean =
        pinMode != null || AppPicker.open || ImagePicker.visible || VideoPicker.visible || Recents.open || editingName || Folders.busy || Folders.renaming != null ||
            locOpen || inputOpen || AskAi.open || (forecastOpen && forecastDays.isNotEmpty()) || widgetsOpen

    fun launchAt(i: Int) {
        val entry = apps.getOrNull(i) ?: return
        val r = with(density) {
            val x = tileX(i).roundToPx()
            val y = tileY(i).dp.roundToPx()
            Rect(x, y, x + Metrics.TileW.roundToPx(), y + Metrics.TileH.roundToPx())
        }
        launchApp(entry, r)
    }

    /** Tap on an app tile: it opens (in the move mode the tile you tap swaps places with the moving one). */
    fun touchTile(i: Int) {
        activity++
        when (state.mode) {
            Mode.Menu -> state.mode = Mode.Browse
            Mode.Jiggle -> if (i == state.focus) select() else {
                repo.moveBlock(Folders.keys(apps.getOrNull(state.focus)), Folders.keys(apps.getOrNull(i)))
                state.focus = i
            }
            else -> {
                mediaFocus = -1
                nameFocus = false
                weatherFocus = false
                state.mode = Mode.Browse
                state.focus = i
                launchAt(i)
            }
        }
    }

    /** Long press on an app tile: the same menu as holding OK. */
    fun touchTileHold(i: Int) {
        activity++
        if (state.mode == Mode.Browse || state.mode == Mode.Top) {
            if (apps.getOrNull(i) == null) return
            mediaFocus = -1
            nameFocus = false
            weatherFocus = false
            state.focus = i
            state.menuIndex = 0
            state.mode = Mode.Menu
        }
    }

    /** Tap on one of the round buttons at the top (0 Wi-Fi, 1 Bluetooth, 2 TV input, 3 Settings). */
    fun touchTopButton(index: Int) {
        activity++
        if (state.mode == Mode.Control || overlayOpen()) return
        mediaFocus = -1
        nameFocus = false
        weatherFocus = false
        state.topIndex = index
        state.mode = Mode.Top
        select()
    }

    /** Tap on the weather pill. */
    fun touchWeather() {
        activity++
        if (state.mode == Mode.Control || overlayOpen()) return
        mediaFocus = -1
        nameFocus = false
        state.mode = Mode.Top
        weatherFocus = true
        select()
    }

    /** Tap on a row of the long-press menu. */
    fun touchMenuRow(i: Int) {
        activity++
        if (state.mode != Mode.Menu) return
        state.menuIndex = i.coerceIn(0, menu.lastIndex)
        select()
    }

    /** A swipe: dx / dy are the arrow key to press (-1 Left / Up, +1 Right / Down). */
    fun touchStep(dx: Int, dy: Int) {
        activity++
        // Swiping down while on the dock (or the top row of icons) pulls the Control Center down.
        if (dy < 0 && !overlayOpen() && state.mode == Mode.Browse && row == 0 && mediaFocus < 0) {
            yellowKey()
            return
        }
        sendKey(
            when {
                dx < 0 -> AndroidKey.KEYCODE_DPAD_LEFT
                dx > 0 -> AndroidKey.KEYCODE_DPAD_RIGHT
                dy < 0 -> AndroidKey.KEYCODE_DPAD_UP
                else -> AndroidKey.KEYCODE_DPAD_DOWN
            },
        )
    }

    /** A tap on empty space (no tile or button took it). */
    fun touchEmptyTap(at: Offset) {
        activity++
        when {
            overlayOpen() -> sendKey(AndroidKey.KEYCODE_DPAD_CENTER)
            state.mode == Mode.Control -> {
                // Tap on the dimmed part outside the panel closes it, a tap on the panel is OK on the selection.
                val panelW = if (cc.page == CcPage.Personalization) PersonalWidth else PanelWidth
                val left = screenWpx - with(density) { (PanelEnd + panelW).toPx() }
                if (cc.page != CcPage.Personalization && at.x < left) state.mode = Mode.Browse else sendKey(AndroidKey.KEYCODE_DPAD_CENTER)
            }
            state.mode == Mode.Menu -> state.mode = Mode.Browse
            state.mode == Mode.Jiggle -> select()
            state.mode == Mode.Top -> sendKey(AndroidKey.KEYCODE_BACK)
            else -> Unit
        }
    }

    // Always the newest versions of the functions above (the gesture code lives longer than one composition).
    val tileTap by rememberUpdatedState<(Int) -> Unit>({ i -> touchTile(i) })
    val tileHold by rememberUpdatedState<(Int) -> Unit>({ i -> touchTileHold(i) })
    val topTap by rememberUpdatedState<(Int) -> Unit>({ i -> touchTopButton(i) })
    val weatherTap by rememberUpdatedState<() -> Unit>({ touchWeather() })
    val menuTap by rememberUpdatedState<(Int) -> Unit>({ i -> touchMenuRow(i) })
    val swipe by rememberUpdatedState<(Int, Int) -> Unit>({ dx, dy -> touchStep(dx, dy) })
    val emptyTap by rememberUpdatedState<(Offset) -> Unit>({ p -> touchEmptyTap(p) })
    // The system Back gesture / button of a phone (MainActivity sends it here).
    DisposableEffect(state) {
        state.sendBack = { sendKey(AndroidKey.KEYCODE_BACK) }
        onDispose { state.sendBack = null }
    }

    // Control Center > Dock & icons > App lock: removing the PIN and every lock needs the PIN first.
    LaunchedEffect(DockSettings.resetLocksRequested) {
        if (DockSettings.resetLocksRequested) {
            DockSettings.consumeResetRequest()
            requirePin("Enter your PIN to remove all app locks") { DockSettings.clearLocks() }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            // When Glass comes back from an app, everything above the black zooms in and fades up.
            .glassReturnReveal().tvShutter()
            .onSizeChanged {
                backdrop.screen = it
                screenWpx = it.width
                screenHeightDp = with(density) { it.height.toDp().value }
            }
            .touchDpad(
                stepXPx = with(density) { 64.dp.toPx() },
                stepYPx = with(density) { 56.dp.toPx() },
                onStep = { dx, dy -> swipe(dx, dy) },
                onTap = { p -> emptyTap(p) },
            )
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent(::onKey),
    ) {
        // The video wallpaper sits BEHIND the scene. A video cannot be drawn
        // reliably inside the recorded / blurred scene layer, so it is not part of it. It loops, is muted,
        // and pauses by itself while an app is open.
        if (videoOn) {
            // key(): choosing another video rebuilds the view with the new one.
            key(VideoSettings.customUri, VideoSettings.smoothLoop) {
                AndroidView(
                    factory = { ctx -> VideoWallpaperView(ctx).also { it.start(VideoSettings.customUri, VideoSettings.smoothLoop) } },
                    modifier = Modifier.fillMaxSize(),
                    // Focus mode holds the picture still.
                    update = { it.focusChanged(FocusMode.on) },
                    onRelease = { it.release() },
                )
            }
        }
        // ---- The whole home screen (wallpaper, clock, dock, apps, panels) is one "scene". ----
        // It is recorded so a snapshot can be taken, and it is blurred while the recent apps, the
        // Control Center or the widgets page slide are open. It also grows a little while the weather panel
        // opens over it, and it is pushed out to the right while the widgets page comes in from the left.
        // The Control Center panel itself is drawn OUTSIDE this scene, so it stays sharp.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val s = 1f + 0.04f * islandAnim.value
                    scaleX = s
                    scaleY = s
                    // One strip with the widgets page: the home screen leaves to the right (0 -> one screen width).
                    translationX = widgetsAnim.value * size.width
                    if (Build.VERSION.SDK_INT >= 31) {
                        // Live blur of everything in the scene (Android 12+). The widgets blur is strongest
                        // in the middle of the slide and gone when the slide is finished.
                        val mix = maxOf(
                            recentsMix,
                            if (popupBlur) menuMix else 0f,
                            if (popupBlur) (ccAnim.value * 1.6f).coerceAtMost(1f) else 0f,
                            WidgetsMotion.blurMix(widgetsAnim.value),
                        )
                        val px = 24.dp.toPx() * mix
                        renderEffect = if (px > 0.5f) BlurEffect(px, px) else null
                    }
                }
                .drawWithContent {
                    sceneLayer.record { this@drawWithContent.drawContent() }
                    drawLayer(sceneLayer)
                },
        ) {
            // Background: sharp at the top of the home screen, blurred and dimmed once you move into the grid.
            if (heroOn) {
                HeroWallpaperScene { (1f - (drawerP() / 0.8f).coerceAtMost(1f)) * (1f - cardMix.value) }
            } else if (HeroWallpaper.still != null) {
                androidx.compose.foundation.Image(HeroWallpaper.still!!, null, Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            } else if (DepthSettings.on) {
                // The depth wallpaper: your photo (or, without one, the wallpaper picked in the image picker),
                // then the big clock (with the weather under it), then the foreground cutout on top of the clock.
                if (depthBack != null) {
                    // Not drawn once the blurred copy fully covers it.
                    DepthBackground(depthBack, Modifier.fillMaxSize().drawWithContent { if (blur < 1f || depthFrosted == null) drawContent() })
                } else {
                    // No depth photo: use the wallpaper picked in the image picker, or the built-in default.
                    Crossfade(wallpaper, animationSpec = tween(700), label = "wallpaperSimple") { img ->
                        if (img != null) {
                            Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.Low)
                        } else {
                            DepthBackground(null, Modifier.fillMaxSize())
                        }
                    }
                }
                (depthFrosted ?: backdrop.frosted)?.let {
                    Image(
                        it, null, Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = blur },
                        contentScale = ContentScale.Crop, filterQuality = FilterQuality.Low,
                    )
                }
                DepthClock(
                    Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = depthClockAlpha },
                    style = DepthSettings.style.takeIf { it >= 0 } ?: repo.clockStyle,
                    sun = roomSun,
                    soft = backdrop.soft,
                    frosted = depthFrosted ?: backdrop.frosted,
                    weather = realWeather?.let { w ->
                        // Simple mode: the weather is plain text, no pill behind it.
                        @Composable { WeatherPill(backdrop, w, false, Modifier, visible = true, plain = true) }
                    },
                )
                depthFront?.let {
                    Image(
                        it, null, Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = 1f - blur },
                        contentScale = ContentScale.Crop, filterQuality = FilterQuality.Low,
                    )
                }
            } else if (videoOn) {
                // The video wallpaper is drawn behind the scene (see above), so nothing is drawn here.
            } else if (photosOn) {
                SlideSettings.Wallpaper(backdrop, Modifier.fillMaxSize())
                // Blurred behind the apps and Control Center, like the other wallpapers.
                backdrop.frosted?.let {
                    Image(
                        it, null, Modifier.fillMaxSize().graphicsLayer { alpha = blur },
                        contentScale = ContentScale.Crop, filterQuality = FilterQuality.Low,
                    )
                }
            } else {
                if (wallpaper != null && wallpaper === com.fares.glass.gfx.McSettings.shown) {
                    SceneWipe(wallpaper, com.fares.glass.gfx.McSettings.raining, Modifier.fillMaxSize())
                } else {
                    Crossfade(wallpaper, animationSpec = tween(700), label = "wallpaper") { img ->
                        if (img != null) {
                            Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.Low)
                        }
                    }
                }
                AlbumHero(Features.music && !tvWallpaper && !DepthSettings.on)
                if (Features.music && !tvWallpaper && !DepthSettings.on) {
                    HeroBackdrop()
                    if (!FocusMode.on) SideLyrics.Panel(backdrop)
                }
                backdrop.frosted?.let {
                    Image(
                        it, null, Modifier.fillMaxSize().graphicsLayer { alpha = blur },
                        contentScale = ContentScale.Crop, filterQuality = FilterQuality.Low,
                    )
                }
            }
            Crossfade(ambience.takeUnless { heroOn }, animationSpec = tween(600), label = "topShelf") { img ->
                if (img != null) {
                    Image(img, null, Modifier.fillMaxSize().graphicsLayer { alpha = (1f - PlayerIdle.progress).coerceIn(0f, 1f) }, contentScale = ContentScale.Crop, filterQuality = FilterQuality.Low)
                }
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0f to Color.Transparent, 0.45f to Color.Black.copy(alpha = 0.05f), 1f to Color.Black.copy(alpha = 0.5f)),
                ),
            )
            Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = blur }.background(Color.Black.copy(alpha = 0.22f)))

            CardHero(cardMix)

            // Glass dock under the first row; it fades out when you move into the grid.
            val dockAlpha by animateFloatAsState(if (row == 0) 1f else 0f, tween(300), label = "dock")
            // The header stays built while the grid is open (it is invisible then, so it is not drawn). Building it
            // again on the first frame of closing the drawer made that animation hitch.
            run {
                // On the sky wallpaper the left column must stay left of the TV and above the dock.
                val tvLeft = (TvScreen.LEFT * 960f).dp
                val columnHeight = maxOf(0.dp, topRowY - DockTop - HeaderTop - 10.dp)

                // Header (greeting, clock, date) with the weather text right next to it,
                // the verse of the moment under the date, and (sky wallpaper) the now playing card under the verse.
                // The depth wallpaper is the simple mode: it has its own big clock instead.
                if (!DepthSettings.on && !heroOn) {
                    ClockMesh.Follow(backdrop)
                    Column(
                        Modifier.graphicsLayer { alpha = (1f - PlayerIdle.progress).coerceIn(0f, 1f) }
                            .padding(start = Metrics.Margin, top = HeaderTop)
                            .then(if (tvWallpaper) Modifier.height(columnHeight) else Modifier)
                            .graphicsLayer {
                                // Alpha on each drawn part, not on an offscreen copy the size of the box: that copy cut off
                                // everything that sticks out of the box (the end of the clock text, a selected app's label).
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                                val p = drawerP()
                                alpha = (1f - (p / 0.8f).coerceAtMost(1f)) * (1f - cardMix.value)
                                if (slideOn) {
                                    // Stays where it is: it just sinks back, smaller, as the apps stack over it.
                                    val k = 1f - 0.14f * p
                                    scaleX = k
                                    scaleY = k
                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                }
                            },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // The greeting is outlined while it is selected (Up from the top buttons).
                            // The clock under it follows the style chosen in Control Center > Clock.
                            Box(Modifier.layoutSlot(0).focusOutline(nameFocus).pointerInput(Unit) { detectTapGestures(onLongPress = { enterLayoutEdit(0) }) }) {
                                HomeHeader(
                                    repo.userName, Modifier, repo.clockStyle, Features.clock,
                                    maxWidth = if (tvWallpaper) maxOf(160.dp, tvLeft - Metrics.Margin - 14.dp) else 560.dp,
                                    maxHeight = 190.dp,
                                )
                            }
                        }
                        if (Features.verse) {
                            VerseText(
                                backdrop, Modifier.padding(top = 8.dp).layoutSlot(2).pointerInput(Unit) { detectTapGestures(onLongPress = { enterLayoutEdit(2) }) },
                                maxWidth = if (tvWallpaper) maxOf(160.dp, tvLeft - Metrics.Margin - 14.dp) else 420.dp,
                            )
                        }
                        if (tvWallpaper && Features.music) {
                            // The card stays in the layout while the Control Center is open (just invisible),
                            // because the flying copy of it takes over from here and lands back here.
                            FitScale(Modifier.weight(1f).padding(top = 10.dp).layoutSlot(3).pointerInput(Unit) { detectTapGestures(onLongPress = { enterLayoutEdit(3) }) }) {
                                NowPlayingCard(
                                    backdrop, mediaFocus,
                                    Modifier
                                )
                            }
                        }
                    }
                }
                // The icon bar always stays composed, so its icons can shrink away when the Control Center
                // opens and grow back when it closes.
                Row(
                    Modifier.align(Alignment.TopEnd).padding(top = 34.dp, end = Metrics.Margin).layoutSlot(1).graphicsLayer {
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        val p = drawerP()
                        alpha = (1f - (p / 0.8f).coerceAtMost(1f)) * (1f - hideSlide).coerceIn(0f, 1f) * (1f - cardMix.value)
                        if (slideOn) translationY = -p * 60.dp.toPx()
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (weather != null && weatherOn) {
                        // The weather pill: selected with Left from the Wi-Fi button. It shrinks away with the icons
                        // while the Control Center opens, and hides while the weather panel is open (the panel
                        // draws it itself). Simple mode has no pill here: its weather sits under the big clock.
                        WeatherPill(
                            backdrop, weather, weatherFocus,
                            Modifier
                                .graphicsLayer { alpha = if (islandAnim.value > 0.001f) 0f else 1f }
                                .onGloballyPositioned { if (!islandShown) weatherBounds = it.boundsInRoot() }
                                .pointerInput(Unit) { detectTapGestures(onLongPress = { enterLayoutEdit(1) }, onTap = { weatherTap() }) },
                            visible = state.mode != Mode.Control,
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    IconBar(
                        backdrop,
                        if (state.mode == Mode.Top && mediaFocus < 0 && !nameFocus && !weatherFocus) state.topIndex else -1,
                        Modifier,
                        visible = state.mode != Mode.Control,
                        // Simple mode: just the icons, no glass circles behind them.
                        plain = DepthSettings.on,
                        onTap = { i -> topTap(i) },
                        onLongPress = { i -> hideTopIcon(i) },
                    )
                }
                // Now playing: visible while a music app is running (playing or paused).
                // With the sky wallpaper it sits under the verse instead (see above).
            }
            // Playback controls: above the dock's top-left corner, sliding down when the dock hides.
            if (!tvWallpaper && Features.music && NowPlaying.active) {
                val screenH = screenHeightDp.dp
                // Cover art switch off: cover and singer glide to the corner when the dock hides.
                val rest = if (!DepthSettings.on && !PlayerIdle.enabled && PlayerIdle.live) hideSlide else 0f
                androidx.compose.runtime.SideEffect { PlayerIdle.rest = rest }
                BarePlayer(
                    mediaFocus,
                    Modifier
                        .offset {
                            val up = topRowY - DockTop - 108.dp
                            val down = screenH - 124.dp
                            val corner = screenH - 80.dp
                            val y = up + (down - up) * (if (DepthSettings.on || !PlayerIdle.live) hideSlide else 0f)
                            IntOffset(
                                (Metrics.RowStart + (40.dp - Metrics.RowStart) * rest).roundToPx(),
                                (y + (corner - y) * rest - scroll.value.dp).roundToPx(),
                            )
                        }
                        .layoutSlot(3)
                        .pointerInput(Unit) { detectTapGestures(onLongPress = { enterLayoutEdit(3) }) }
                        .graphicsLayer {
                            val p = drawerP()
                            alpha = (1f - (p / 0.8f).coerceAtMost(1f)) * (if (DepthSettings.on || !PlayerIdle.live) (1f - hideSlide).coerceIn(0f, 1f) else 1f) * (1f - cardMix.value)
                        }
                )
            }

            // The expanded player goes with the auto-hide dock: dock away = big cover, dock back = small player.
            NowPlayingHero(
                expanded = !FocusMode.on && dockHidden && !tvWallpaper && !DepthSettings.on && Features.music &&
                    LayoutSettings.editing < 0 && drawerP() < 0.01f && scroll.value < 1f,
            )

            if (DockSettings.dockOn && dockAlpha > 0f) {
                Glass(
                    backdrop,
                    Modifier
                        .offset {
                            IntOffset(
                                (Metrics.RowStart - DockInset).roundToPx(),
                                (topRowY - DockTop - scroll.value.dp).roundToPx() + (hideSlide * 240.dp.toPx()).roundToInt() -
                                    (cardMix.value * screenHeightDp.dp.toPx()).roundToInt(),
                            )
                        }
                        .size(Metrics.RowWidth + DockInset * 2, DockHeight)
                        .graphicsLayer { alpha = dockAlpha * (1f - cardMix.value) },
                    shape = RoundedCornerShape(36.dp),
                    tint = Color.White.copy(alpha = when (DockSettings.glass) { 0 -> 0.02f; 2 -> 0.18f; else -> 0.06f }),
                    source = ambience.takeUnless { heroOn },
                )
            }

            // Grid: only rows near the selection are composed.
            val tilesTouchable = !ccOpen && !overlayOpen() && !ccShown
            val visibleRows = (row - 2)..(row + 3)
            // In the same layer as the apps, so folders, menus and panels draw (and blur) over the rows.
            // Kept composed on the first row too (just invisible), so entering the drawer builds nothing.
            val folderFade = animateFloatAsState(if (Folders.busy) 0f else 1f, tween(280), label = "folderFade")
            // Overview opens on the hero, so the card row slides down and out of its way.
            val overview = animateFloatAsState(if (AppPicker.expanded) 1f else 0f, tween(550, easing = OverviewCurve), label = "overviewRow")
            if (!widgetsOpen) {
                MediaRows.Panel(Modifier
                    .offset {
                        val rest = (mediaTop - scroll.value).dp.toPx()
                        val held = (screenHeightDp - 8f).dp.toPx() - cardBottom.value
                        androidx.compose.ui.unit.IntOffset(0, (rest + (held - rest) * cardMix.value).roundToInt())
                    }
                    .graphicsLayer {
                        alpha = folderFade.value * (if (MediaRows.row >= 0) 1f else lowerRows) * (1f - overview.value)
                        translationY = overview.value * 90.dp.toPx()
                    })
            }
            if (moreApps && !widgetsOpen) {
                androidx.compose.foundation.text.BasicText("More apps",
                    Modifier.offset { androidx.compose.ui.unit.IntOffset(Metrics.RowStart.roundToPx(), (mediaTop + mediaHeight - scroll.value).dp.roundToPx()) }
                        .graphicsLayer { alpha = folderFade.value * lowerRows * (1f - cardMix.value) },
                    style = androidx.compose.ui.text.TextStyle(androidx.compose.ui.graphics.Color.White, 22.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, fontFamily = Typo.family))
            }
            apps.forEachIndexed { i, entry ->
                if (i / Metrics.COLS in visibleRows) key(entry.pkg) {
                    // When an app is moved or hidden, the others slide to their new place.
                    val slide = spring<Float>(dampingRatio = 0.85f, stiffness = 320f)
                    val x by animateFloatAsState(tileX(i).value, slide, label = "x")
                    val baseY by animateFloatAsState(gridY(i / Metrics.COLS), slide, label = "y")
                    AppTile(
                        entry = entry,
                        visual = repo.visuals[entry.pkg],
                        focused = i == state.focus && MediaRows.row < 0 && state.mode != Mode.Control && state.mode != Mode.Top,
                        pressed = i == state.focus && state.pressed,
                        jiggling = state.mode == Mode.Jiggle && i == state.focus,
                        showLabel = when (DockSettings.label) { 0 -> false; 1 -> i >= Metrics.COLS; else -> true },
                        labelAlways = DockSettings.label == 2,
                        locked = DockSettings.isLocked(entry.pkg),
                        nudge = state.nudge,
                        backdrop = backdrop,
                        modifier = Modifier
                            // The selected app (it is scaled up, with its label) is drawn above the apps next to it.
                            .zIndex(if (i == state.focus) 1f else 0f)
                            .graphicsLayer { alpha = if (Folders.hides(entry)) 0f else 1f }
                            .offset {
                                IntOffset(
                                    x.dp.roundToPx(),
                                    (baseY - scroll.value).dp.roundToPx() +
                                        (if (i < Metrics.COLS) (hideSlide * 240.dp.toPx()).roundToInt() else 0) -
                                        // The first two rows fly up and out while you browse the cards.
                                        (if (i < Metrics.COLS * 2) (cardMix.value * (gridY(1) - scroll.value + Metrics.Pitch.value).dp.toPx()).roundToInt() else 0),
                                )
                            }
                            .graphicsLayer {
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                                // Rows scrolling off the top fade out, as on tvOS.
                                val y = baseY - scroll.value
                                alpha = ((y + 60f) / 100f).coerceIn(0f, 1f) * (if (i >= Metrics.COLS) lowerRows else 1f) *
                                    (1f - cardMix.value)
                            }
                            // Touch: tap opens the app, long press opens the menu. Off while a panel is open over the tiles.
                            .pointerInput(i, entry.pkg, tilesTouchable) {
                                if (tilesTouchable) detectTapGestures(onTap = { tileTap(i) }, onLongPress = { tileHold(i) })
                            },
                    )
                }
            }

            // Sky and desk wallpapers: rain on glass. Streaks hit the top of the dock (or of the app tiles once you
            // scroll into the grid), splash, and leave drops that sit, merge, run down and drip off.
            if (raining && !videoOn && !heroOn && RainSettings.level > 0 && !FocusMode.on) {
                RainGlass(Modifier.fillMaxSize()) { d ->
                    with(d) {
                        val out = ArrayList<RainSurface>()
                        val slide = hideSlide * 240.dp.toPx()
                        if (DockSettings.dockOn && row == 0 && dockAlpha > 0.5f) {
                            val l = (Metrics.RowStart - DockInset).toPx()
                            val t = (topRowY - DockTop - scroll.value.dp).toPx() + slide
                            out.add(
                                RainSurface(
                                    -1,
                                    androidx.compose.ui.geometry.Rect(
                                        l, t, l + (Metrics.RowWidth + DockInset * 2).toPx(), t + DockHeight.toPx(),
                                    ),
                                    36.dp.toPx(),
                                ),
                            )
                        } else {
                            apps.forEachIndexed { i, _ ->
                                val r = i / Metrics.COLS
                                if (!inCards && r in (row - 1)..(row + 3)) {
                                    val x = tileX(i).toPx()
                                    val y = (gridY(r) - scroll.value).dp.toPx() +
                                        (if (r == 0) slide else 0f)
                                    out.add(
                                        RainSurface(
                                            i,
                                            androidx.compose.ui.geometry.Rect(
                                                x, y, x + Metrics.TileW.toPx(), y + Metrics.TileH.toPx(),
                                            ),
                                            12.dp.toPx(),
                                        ),
                                    )
                                }
                            }
                        }
                        out
                    }
                }
            }

            // The picker belongs to the card rows: it closes if they are left some other way (the Home button).
            LaunchedEffect(inCards) { if (!inCards) AppPicker.close() }
            AppPicker.Layer(backdrop)

            Box(Modifier.fillMaxSize().graphicsLayer { alpha = dim }.background(Color.Black))

            AnimatedVisibility(
                state.mode == Mode.Jiggle, Modifier.align(Alignment.TopCenter).padding(top = 32.dp),
                enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut() + scaleOut(targetScale = 0.9f),
            ) {
                HintPill(backdrop, stringResource(R.string.hint_move, focused?.label.orEmpty()), Modifier)
            }

        }
        // ---- End of the scene. ----

        // Android 7-11: the blurred snapshot of the scene, faded in. It slides with the scene when the
        // widgets page comes in, and is also faded in by the widgets blur curve.
        frozen?.let {
            Image(
                it, null,
                Modifier.fillMaxSize().graphicsLayer {
                    alpha = maxOf(frozenAlpha, WidgetsMotion.blurMix(widgetsAnim.value))
                    translationX = widgetsAnim.value * size.width
                },
                contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.Low,
            )
        }

        // The selected app stays sharp: a second copy of its tile is drawn above the blurred scene, with the menu.
        if (focused != null && menuMix > 0.01f) {
            AppTile(
                entry = focused,
                visual = repo.visuals[focused.pkg],
                focused = true,
                pressed = false,
                jiggling = false,
                showLabel = when (DockSettings.label) { 0 -> false; 1 -> state.focus >= Metrics.COLS; else -> true },
                labelAlways = DockSettings.label == 2,
                locked = DockSettings.isLocked(focused.pkg),
                nudge = state.nudge,
                backdrop = backdrop,
                modifier = Modifier
                    .offset(tileX(state.focus), tileY(state.focus).dp)
                    .graphicsLayer { alpha = menuMix },
            )
        }
        if (focused != null) {
            val tx = tileX(state.focus).value
            val ty = tileY(state.focus)
            val menuHeight = 46f + 50f * menu.size
            val above = ty - menuHeight - 14f > 16f
            val mx = (tx + Metrics.TileW.value / 2 - MenuWidth.value / 2)
                .coerceIn(Metrics.Margin.value, Metrics.ScreenW.value - Metrics.Margin.value - MenuWidth.value)
            val my = if (above) ty - menuHeight - 14f else ty + Metrics.TileH.value + 40f
            AnimatedVisibility(
                state.mode == Mode.Menu, Modifier.offset(mx.dp, my.dp),
                enter = fadeIn(tween(180)) + scaleIn(
                    spring(dampingRatio = 0.75f, stiffness = 600f), 0.9f, TransformOrigin(0.5f, if (above) 1f else 0f),
                ),
                exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.94f),
            ) {
                ContextMenu(backdrop, focused.label, menu, state.menuIndex, Modifier, onPick = { i -> menuTap(i) })
            }
        }

        // Moving the parts of the home screen: arrow keys / OK, or a finger (touch a part and drag it).
        if (DepthSettings.moving) {
            // A finger can drag the clock too.
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        DepthSettings.move(drag.x / density.density, drag.y / density.density)
                    }
                },
            )
            HintPill(
                backdrop,
                "Arrows move the clock \u00B7 OK saves \u00B7 Back cancels \u00B7 Menu resets",
                Modifier.align(Alignment.TopCenter).padding(top = 32.dp)
                    .pointerInput(Unit) { detectTapGestures { DepthSettings.endMove(folderContext, true) } },
            )
        }
        if (LayoutSettings.editing >= 0) {
            LaunchedEffect(Unit) {
                while (true) withFrameNanos { LayoutSettings.wiggle = it / 1_000_000_000f * 16f }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { pos -> LayoutSettings.hit(pos).let { if (it >= 0) LayoutSettings.select(it) } }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { pos -> LayoutSettings.hit(pos).let { if (it >= 0) LayoutSettings.select(it) } },
                        ) { change, drag ->
                            change.consume()
                            LayoutSettings.move(drag.x / density.density, drag.y / density.density)
                        }
                    },
            )
            HintPill(
                backdrop,
                "Drag a widget, or arrows + OK for the next one \u00B7 tap here when done",
                Modifier.align(Alignment.TopCenter).padding(top = 32.dp).pointerInput(Unit) { detectTapGestures { LayoutSettings.finish() } },
            )
        }

        // Lyrics of the song that is playing, on the TV screen of the sky wallpaper. They are drawn outside
        // the blurred scene (the scene is one recorded layer, which can hide them) and blur themselves.
        // They sit UNDER the widgets page, slide out to the right with the home screen and fade away, so
        // they never show on the widgets page.
        if (lyricsAlpha > 0f && tvWallpaper && Features.lyrics && !FocusMode.on) {
            TvLyrics(
                Modifier.fillMaxSize().graphicsLayer {
                    alpha = lyricsAlpha
                    translationX = widgetsAnim.value * size.width
                },
                blurAmount = maxOf(blur, recentsMix),
            )
        }
        // No lyrics on the TV: it shows the notifications and the update message instead (inside the TV screen only).
        if (lyricsAlpha > 0f && tvWallpaper && Features.tvNotices) {
            TvNotices(
                Modifier.fillMaxSize().graphicsLayer {
                    alpha = lyricsAlpha
                    translationX = widgetsAnim.value * size.width
                },
                blurAmount = maxOf(blur, recentsMix),
            )
        }

        // The widgets page: it slides in from the left edge, blurred while it moves (the blur and the slide
        // are inside WidgetsPage and read the same progress as the scene above).
        if (widgetsShown) {
            WidgetsPage(backdrop, weather, { widgetsAnim.value })
        }

        // Control Center: the panel grows out of the top-right corner, then its tiles spread out
        // one after another. It sits above the blurred scene, so it stays sharp. It stays composed
        // until the (faster) closing animation has finished.
        if (ccShown && cc.page == CcPage.Personalization) {
            cc.SettingsScreen(backdrop, ccReveal)
        } else if (ccShown) {
            Box(Modifier.align(Alignment.TopEnd).padding(top = PanelTop, end = PanelEnd)) {
                cc.Panel(backdrop, wallpaperName, ccReveal, Modifier)
            }
        }

        // Recent apps: a stack of cards like the iPhone app switcher (hold Back on the home screen).
        val recentsAnim = animateFloatAsState(
            if (Recents.open) 1f else 0f,
            if (DockSettings.anim == 0) snap() else tween(if (Recents.hidden) 0 else 420, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0.9f, 0.2f, 1f)),
            label = "recents",
        )
        val recentsShown by remember { derivedStateOf { recentsAnim.value > 0.001f } }
        LaunchedEffect(Recents.hidden) {
            if (Recents.hidden) {
                delay(600)
                Recents.settle()
            }
        }
        if (!Recents.hidden && (Recents.open || recentsShown)) {
            RecentsSwitcher(
                items = recentApps,
                selected = recentIndex,
                progress = { recentsAnim.value },
                onClosed = { entry ->
                    Recents.remove(entry.pkg)
                    Recents.closing = null
                    val left = Recents.list.count { pkg -> apps.any { it.pkg == pkg } }
                    recentIndex = recentIndex.coerceAtMost((left - 1).coerceAtLeast(0))
                    // Off the UI thread, so the other cards glide without a hitch.
                    val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                    Thread {
                        // If this fails the app keeps running; it is only removed from the list.
                        runCatching { manager.killBackgroundProcesses(entry.pkg) }
                    }.start()
                },
            ) { entry ->
                AppTile(
                    entry = entry,
                    visual = repo.visuals[entry.pkg],
                    focused = false,
                    pressed = false,
                    jiggling = false,
                    showLabel = false,
                    nudge = state.nudge,
                    backdrop = backdrop,
                    modifier = Modifier,
                )
            }
        }
        // TV inputs (HDMI 1, HDMI 2...) under the top buttons.
        if (inputOpen) {
            InputPicker(
                backdrop, inputs.map { it.label }, inputIndex,
                Modifier.align(Alignment.TopEnd).padding(top = 84.dp, end = Metrics.Margin),
            )
        }
        // The weather panel: it grows out of the small weather text and fills the screen.
        // It stays composed until the closing animation has finished.
        if (islandShown && weather != null && forecastDays.isNotEmpty()) {
            WeatherIsland(
                weather, forecastDays, forecastDay, weatherBounds,
                progress = { islandAnim.value },
            )
        }
        // The city picker.
        if (locOpen) {
            LocationDialog(backdrop, locTyping, locResults.map { it.label }, locIndex, locStatus) { query ->
                startSearch(query)
            }
        }
        // The name after the greeting.
        if (AskAi.open) AskAi.Overlay(repo) { entry -> launchApp(entry, Rect()) }
        if (editingName) {
            NameDialog(backdrop, repo.userName) { name ->
                repo.setName(name)
                editingName = false
            }
        }
        Folders.Overlay(backdrop, repo)
        // The PIN dialog (app lock). It is drawn above everything, Control Center included.
        if (pinMode != null) {
            PinDialog(
                backdrop,
                when (pinMode) {
                    PinMode.SetNew -> "Set a PIN"
                    PinMode.Confirm -> "Confirm your PIN"
                    else -> "Enter PIN"
                },
                pinMessage, pinDigits, pinPos,
            )
        }
        // The in-app picture picker (Simple mode background / cutout). It is drawn above everything.
        if (ImagePicker.visible) ImagePickerOverlay(backdrop)
        // The video wallpaper list.
        if (VideoPicker.visible) VideoPickerOverlay(backdrop)
        cc.PasswordLayer(backdrop) { focusRequester.requestFocus() }

    }

}
