package com.fares.glass

import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import android.Manifest
import android.app.ActivityOptions
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.lifecycleScope
import com.fares.glass.data.AppEntry
import com.fares.glass.data.AppRepository
import com.fares.glass.data.Locator
import com.fares.glass.data.WifiLocator
import com.fares.glass.data.Weather
import com.fares.glass.data.WeatherRepository
import com.fares.glass.gfx.Blur
import com.fares.glass.gfx.CustomIcons
import com.fares.glass.gfx.DeskPictures
import com.fares.glass.gfx.DeskSettings
import com.fares.glass.gfx.DeskWallpaper
import com.fares.glass.gfx.McSettings
import com.fares.glass.gfx.McWallpaper
import com.fares.glass.gfx.SkyWallpaper
import com.fares.glass.gfx.WallpaperCache
import com.fares.glass.gfx.Wallpapers
import com.fares.glass.sys.BluetoothController
import com.fares.glass.sys.SettingsShortcuts
import com.fares.glass.sys.SystemInfo
import com.fares.glass.sys.WifiController
import com.fares.glass.ui.Backdrop
import com.fares.glass.ui.Command
import com.fares.glass.ui.ControlCenter
import com.fares.glass.ui.FirstRunName
import com.fares.glass.ui.HomeScreen
import com.fares.glass.ui.HomeState
import com.fares.glass.ui.Mode
import com.fares.glass.ui.Recents
import com.fares.glass.ui.RecentsMotion
import com.fares.glass.ui.Typo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.TimeZone

class MainActivity : ComponentActivity() {

    companion object {
        /** True while the launcher is on screen. The overlay service uses it to stay out of the way. */
        @Volatile var isForeground = false
    }

    fun isLivingRoom() = skyWallpaper.value

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean =
        FamilyBanner.onKey(this, event) || super.dispatchKeyEvent(event)

    private lateinit var repo: AppRepository
    private val home = HomeState()
    private val backdrop = Backdrop()
    private val wallpaper = mutableStateOf<ImageBitmap?>(null)
    private val wallpaperName = mutableStateOf("")
    private val raining = mutableStateOf(false)
    // True while the "Auto" living-room wallpaper (the one with the TV) is selected: lyrics go on its TV screen.
    // The desk wallpaper has no TV screen, so this is false for it.
    private val skyWallpaper = mutableStateOf(false)
    // Starts as a placeholder so the text shows "--°C" until the first real answer arrives.
    private val weatherState = mutableStateOf<Weather?>(Weather.Placeholder)
    // True while the first-run screen (Hello + name) is showing.
    private val needsName = mutableStateOf(false)
    private lateinit var cc: ControlCenter
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        cc.onPermissionsResult()
        // The desk pictures need storage access: draw the wallpaper again once the answer is in.
        if (isAutoSelected()) applySky(force = true)
    }
    private var askedStorage = false

    // Weather and location (defaults: Haligue Silangan; override with --es lat / --es lon over ADB).
    private var weather: Weather? = null
    private var lat = WeatherRepository.DEFAULT_LAT
    private var lon = WeatherRepository.DEFAULT_LON
    // The location is found automatically: first from the Wi-Fi networks around (data/WifiLocator.kt), then from
    // the TV's internet address (data/Locator.kt). A city chosen by hand in the city picker wins over both.
    // detectedAt = when it was last found (0 = not found yet).
    private var detectedAt = 0L
    private var manualLocation = false
    // Name and time zone of the detected place.
    private var city = ""
    private var zoneId = "Asia/Manila"
    private var skyKey = ""
    // When Home was last pressed: two presses close together open the recent apps.

    private val packages = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            intent.data?.schemeSpecificPart?.let(repo::invalidate)
            lifecycleScope.launch { repo.refresh() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FamilyChat.start(this)
        UpdateChecker.watch(this)
        FamilyBanner.attach(this)
        // Custom icons: load the icon pack the user picked (if any) before any tile is built.
        CustomIcons.selectPack(
            this,
            getSharedPreferences("glass_icons", Context.MODE_PRIVATE).getString("icon_pack", null),
        )
        repo = AppRepository(this)
        Typo.load(this)
        Recents.load(this)
        intent.getStringExtra("name")?.let(repo::setName)
        loadLocation()
        cc = ControlCenter(
            this, repo, WifiController(this), BluetoothController(this), SystemInfo(this), SettingsShortcuts(this),
            onOpen = ::startSafely,
            onRequestPermissions = { permissions.launch(it) },
            onNextWallpaper = { run(Command.NextWallpaper) },
            onClose = { home.mode = Mode.Browse },
        )
        // A home screen never closes on Back.
        // On a phone the Back gesture / button arrives here: it is handled like the Back key of the remote.
        onBackPressedDispatcher.addCallback(this) {
            if (!backGuard) {
                backGuard = true
                try {
                    home.sendBack?.invoke()
                } finally {
                    backGuard = false
                }
            }
        }
        registerReceiver(packages, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        })

        // First run: only a brand-new install shows the Hello screen and asks for a name.
        // Someone who already had Glass and just updated it is marked as done, so they never see it.
        // A name passed over ADB (--es name) also skips it.
        val firstRun = getSharedPreferences("glass_first_run", Context.MODE_PRIVATE)
        if (!firstRun.contains("named")) {
            val isUpdate = runCatching {
                val info = packageManager.getPackageInfo(packageName, 0)
                info.lastUpdateTime - info.firstInstallTime > 60_000L
            }.getOrDefault(false)
            if (isUpdate || intent.getStringExtra("name") != null) {
                firstRun.edit().putBoolean("named", true).apply()
            }
        }
        needsName.value = !firstRun.getBoolean("named", false)

        showUpdatePage(intent)
        val phone = isPhone()
        setContent {
            // The layout is designed for a 960 x 540 dp screen (a 1080p Fire TV). TVs report all kinds of
            // densities, so scale it to fill the screen whatever the resolution and dpi.
            // A phone is usually wider (or taller) than 16:9: the 960 x 540 screen is then fitted inside it and
            // the rest shows the blurred wallpaper, so nothing is cut off.
            val font = LocalDensity.current.fontScale
            BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
                val scale = minOf(constraints.maxWidth / 960f, constraints.maxHeight / 540f)
                val fitted = constraints.maxWidth / 960f > scale * 1.01f || constraints.maxHeight / 540f > scale * 1.01f
                if (fitted) {
                    backdrop.frosted?.let {
                        Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = 0.6f)
                    }
                }
                CompositionLocalProvider(
                    LocalDensity provides Density(scale, font),
                    com.fares.glass.ui.LocalClockBackdrop provides backdrop,
                ) {
                    // A phone fills its whole screen (wider canvas, same size UI); elsewhere it stays 960 x 540.
                    val canvasW = if (phone) constraints.maxWidth / scale else 960f
                    val canvasH = if (phone) constraints.maxHeight / scale else 540f
                    com.fares.glass.ui.Metrics.ScreenW = canvasW.dp
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Box(Modifier.requiredSize(canvasW.dp, canvasH.dp)) {
                            HomeScreen(
                                repo, home, backdrop, wallpaper.value, wallpaperName.value, cc,
                                onLaunch = ::launch, onCommand = ::run,
                                raining = raining.value,
                                weather = weatherState.value,
                                tvWallpaper = skyWallpaper.value,
                                onSetLocation = ::setManualLocation,
                            )
                            if (needsName.value) {
                                FirstRunName(
                                    onSave = { n ->
                                        repo.setName(n)
                                        firstRun.edit().putBoolean("named", true).apply()
                                    },
                                    onFinished = {
                                        needsName.value = false
                                        // Only a brand-new install gets here: offer to make Glass the default home app.
                                        lifecycleScope.launch {
                                            delay(600)
                                            askDefaultHome()
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        loadWallpaper()

        // Looks on GitHub for a newer version of Glass and offers to install it.

        // Refresh the weather every 10 minutes. If a request fails (for example the Wi-Fi is not up yet
        // after boot), try again after 30 seconds instead of waiting the full 10 minutes.
        lifecycleScope.launch {
            while (true) {
                detectLocation()
                val ok = refreshWeather()
                // Without internet try again soon; if only the location is missing, wait a little longer.
                delay(if (!ok) 30_000L else if (detectedAt == 0L) 5 * 60_000L else 10 * 60_000L)
            }
        }

        // Check the time of day every minute, so the sky wallpaper switches close to the exact moment
        // (the weather itself is only refreshed every 10 minutes).
        lifecycleScope.launch {
            while (true) {
                delay(60_000L)
                if (isAutoSelected()) applySky(force = false)
            }
        }
    }

    // Stops a Back key that nobody handled from coming back here through the system and looping.
    private var backGuard = false

    /** The update card's red button lands here. */
    private fun showUpdatePage(intent: Intent) {
        if (!intent.getBooleanExtra("openUpdate", false)) return
        intent.removeExtra("openUpdate")
        Recents.open = false
        cc.open(com.fares.glass.ui.CcPage.Main)
        cc.openUpdate()
        home.mode = com.fares.glass.ui.Mode.Control
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) window.phoneFullScreen()
    }

    override fun onResume() {
        super.onResume()
        isForeground = true
        // Tells the recent apps / home screen that we are back: the opened card shrinks back and the
        // home screen zooms in.
        Recents.closeAfterLaunch()
        RecentsMotion.onResume()
        // Closes the overlay over other apps when the launcher comes back (for example Home pressed).
        GlassOverlayService.dismiss()
        lifecycleScope.launch { repo.refresh() }
    }

    override fun onPause() {
        super.onPause()
        isForeground = false
        RecentsMotion.onPause()
        if (home.mode == Mode.Control && !cc.holdsUpdate) cc.close()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra("name")?.let(repo::setName)
        showUpdatePage(intent)
        // Home always lands on the home screen, never on the recent apps.
        // (Glass's Home button override sends the "screensaver" extra instead of the Home category.)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            Recents.open = false
            home.goHome()
        } else if (intent.hasExtra("screensaver")) {
            Recents.open = false
        }
    }

    override fun onStop() {
        super.onStop()
        // The app opened from the recent apps now covers the screen.
        Recents.closeAfterLaunch()
    }

    override fun onDestroy() {
        unregisterReceiver(packages)
        super.onDestroy()
    }

    // ---- Wallpaper ----

    /** The last entry in the wallpaper list is "Auto": by time of day, plus rain (living room, or the desk room). */
    private fun isAutoSelected(): Boolean {
        val count = Wallpapers.count(this)
        return repo.wallpaperIndex % (count + 1) == count
    }

    private fun loadWallpaper() {
        // The living room (with the TV that shows the lyrics) is the Auto wallpaper; the desk and the valley have no TV.
        skyWallpaper.value = isAutoSelected() && !DeskSettings.on && !McSettings.valley
        if (isAutoSelected()) {
            applySky(force = true)
            return
        }
        raining.value = false
        skyKey = ""
        val index = repo.wallpaperIndex % (Wallpapers.count(this) + 1)
        lifecycleScope.launch {
            val (sharp, frosted) = withContext(Dispatchers.Default) {
                val src = Wallpapers.load(this@MainActivity, index)
                // ~480 px wide with sigma 10: like a 40 px blur at 1080p, and very cheap.
                // The icon tiles get a much lighter blur than the panels.
                val soft = Blur.frosted(src, 480, 3.5f, 1.3f, 1.0f).asImageBitmap()
                withContext(Dispatchers.Main) { backdrop.soft = soft }
                src to Blur.frosted(src, 480, 10f, 1.45f, 1.0f)
            }
            wallpaper.value = sharp.asImageBitmap()
            backdrop.frosted = frosted.asImageBitmap()
            wallpaperName.value = Wallpapers.name(this@MainActivity, index)
        }
    }

    private fun applySky(force: Boolean) {
        val w = weather
        val now = System.currentTimeMillis()
        // SkyWallpaper counts the day in Manila time. Moving every time by the difference between Manila
        // and the TV's location makes it see the local day, wherever the TV is (0 in the Philippines).
        val skew = WeatherRepository.skewMs(w?.zone ?: zoneId, now)
        val shiftedNow = now + skew
        val (fallbackRise, fallbackSet) = WeatherRepository.fallbackTimes(shiftedNow)
        val phase = (if (McSettings.valley && !DeskSettings.on) SkyWallpaper::valleyPhase else SkyWallpaper::phase)(
            shiftedNow, w?.sunrise?.plus(skew) ?: fallbackRise, w?.sunset?.plus(skew) ?: fallbackSet,
        )
        val rain = w?.isRaining == true
        // Overcast or fog (partly cloudy keeps the clear picture).
        val cloudy = w != null && !w.isPlaceholder && (w.code == 3 || w.code == 45 || w.code == 48)
        val desk = DeskSettings.on
        val valley = McSettings.valley && !desk
        // The desk pictures (Glass/desk) can only be read with storage access: ask once.
        if (desk && !askedStorage &&
            checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            askedStorage = true
            permissions.launch(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE))
        }
        wallpaperName.value = when {
            desk -> "Desk (time & weather)"
            valley -> "Ambient Minecraft"
            else -> "Auto (sky & weather)"
        }

        val key = "$phase-$rain-$cloudy-$desk-$valley-${if (desk) DeskPictures.signature() else 0L}"
        if (!force && key == skyKey) return
        skyKey = key
        raining.value = rain

        lifecycleScope.launch {
            val (sharp, frosted) = withContext(Dispatchers.Default) {
                val src = if (desk) {
                    // Drawn once, then kept as a .jpg. The key changes when a desk picture changes.
                    val perm = checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
                    WallpaperCache.get(this@MainActivity, "desk", "${phase}_${rain}_${perm}_${DeskPictures.signature()}") {
                        DeskWallpaper.render(phase, rain, DeskPictures.load(this@MainActivity))
                    }
                } else if (valley) {
                    McWallpaper.loadValley(this@MainActivity, phase, rain, cloudy)
                } else {
                    // Auto: the living room, now built from Minecraft blocks with a realism shader.
                    McWallpaper.loadRoom(this@MainActivity, phase, rain)
                }
                // The icon tiles get a much lighter blur than the panels.
                val soft = Blur.frosted(src, 480, 3.5f, 1.3f, 1.0f).asImageBitmap()
                withContext(Dispatchers.Main) { backdrop.soft = soft }
                src to Blur.frosted(src, 480, 10f, 1.45f, 1.0f)
            }
            if (!isAutoSelected()) return@launch // the user switched wallpaper meanwhile
            wallpaper.value = sharp.asImageBitmap()
            McSettings.shown = if (valley) wallpaper.value else null
            McSettings.raining = rain
            backdrop.frosted = frosted.asImageBitmap()
        }
    }

    // ---- Weather ----

    /** Returns true if the weather was fetched successfully. */
    private suspend fun refreshWeather(): Boolean {
        val result = WeatherRepository.fetch(lat, lon)?.copy(place = placeName())
        if (result != null) {
            weather = result
            weatherState.value = result
            zoneId = result.zone
        }
        if (isAutoSelected()) applySky(force = false)
        return result != null
    }

    /**
     * The name shown above the weather: the detected city. Empty = unknown, and the widget then says
     * "Location unavailable".
     */
    private suspend fun placeName(): String {
        // Not found yet: the weather is for the default place, so no name is shown.
        if (detectedAt == 0L) return ""
        if (city.isNotBlank()) return city
        // The internet address gave coordinates but no city name: look the name up from the coordinates.
        val name = Locator.cityFor(lat, lon).orEmpty()
        if (name.isNotBlank()) {
            city = name
            getSharedPreferences("glass_location", Context.MODE_PRIVATE).edit().putString("auto_city", name).apply()
        }
        return name
    }

    /** Takes the last place that was found or chosen (saved on the TV), so the weather is right straight after start-up. */
    private fun loadLocation() {
        val prefs = getSharedPreferences("glass_location", Context.MODE_PRIVATE)
        manualLocation = prefs.getBoolean("manual", false)
        val k = if (manualLocation) "manual" else "auto"
        prefs.getString("${k}_lat", null)?.toDoubleOrNull()?.let { lat = it }
        prefs.getString("${k}_lon", null)?.toDoubleOrNull()?.let { lon = it }
        detectedAt = if (manualLocation) 1L else prefs.getLong("auto_at", 0L)
        city = prefs.getString("${k}_city", "").orEmpty()
        zoneId = prefs.getString("${k}_zone", "Asia/Manila") ?: "Asia/Manila"
    }

    /**
     * Finds the TV's location (at most every 6 hours unless forced): first Android's Wi-Fi location,
     * which is the most exact, then the TV's internet address. Does nothing when a city was chosen by hand.
     */
    private suspend fun detectLocation(force: Boolean = false) {
        if (manualLocation) return
        val now = System.currentTimeMillis()
        if (!force && detectedAt != 0L && now - detectedAt < 6 * 60 * 60_000L) return
        val fix = WifiLocator.find(this)
        val place = if (fix != null) {
            Locator.Place(fix.lat, fix.lon, Locator.cityFor(fix.lat, fix.lon).orEmpty(), TimeZone.getDefault().id)
        } else {
            Locator.detect()
        } ?: return
        lat = place.lat
        lon = place.lon
        detectedAt = now
        city = place.city
        zoneId = place.zone
        getSharedPreferences("glass_location", Context.MODE_PRIVATE).edit()
            .putString("auto_lat", place.lat.toString())
            .putString("auto_lon", place.lon.toString())
            .putString("auto_city", place.city)
            .putString("auto_zone", place.zone)
            .putLong("auto_at", now)
            .apply()
    }

    /** A city was chosen in the city picker (null = go back to the automatic location). */
    private fun setManualLocation(place: Locator.Place?) {
        val prefs = getSharedPreferences("glass_location", Context.MODE_PRIVATE)
        if (place == null) {
            manualLocation = false
            detectedAt = 0L
            city = ""
            prefs.edit().putBoolean("manual", false).apply()
        } else {
            manualLocation = true
            lat = place.lat
            lon = place.lon
            city = place.city
            zoneId = place.zone
            detectedAt = 1L
            prefs.edit()
                .putBoolean("manual", true)
                .putString("manual_lat", place.lat.toString())
                .putString("manual_lon", place.lon.toString())
                .putString("manual_city", place.city)
                .putString("manual_zone", place.zone)
                .apply()
        }
        lifecycleScope.launch {
            detectLocation(force = true)
            refreshWeather()
        }
    }

    // ---- Default home app ----

    private val homeRoleRequest =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { }

    /** True when Glass is already the home app the TV opens on the Home button. */
    private fun isDefaultHome(): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val info = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return info?.activityInfo?.packageName == packageName
    }

    /**
     * Asks once, right after the first-run screen, to make Glass the default home app.
     * Android 10+ shows its own small system dialog; older systems open the "Home app" settings
     * screen when the TV has one. If the TV has neither, nothing happens.
     */
    private fun askDefaultHome() {
        val prefs = getSharedPreferences("glass_first_run", Context.MODE_PRIVATE)
        if (prefs.getBoolean("asked_home", false)) return
        prefs.edit().putBoolean("asked_home", true).apply()
        if (isDefaultHome()) return
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                val roles = getSystemService(RoleManager::class.java)
                if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME) &&
                    !roles.isRoleHeld(RoleManager.ROLE_HOME)
                ) {
                    homeRoleRequest.launch(roles.createRequestRoleIntent(RoleManager.ROLE_HOME))
                    return
                }
            }
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        } catch (e: Exception) {
            Log.w("Glass", "Can't ask for the default home app", e)
        }
    }

    // ---- Launching ----

    /**
     * from = where the system animation starts. null or an empty rectangle = no system animation
     * (the launcher drew its own, like the recent apps card growing to full screen).
     */
    private fun launch(entry: AppEntry, from: Rect?) {
        if (entry.pkg.substringBefore('#') != packageName) Recents.push(entry.pkg)
        val options = if (from != null && from.width() > 0) {
            ActivityOptions.makeScaleUpAnimation(window.decorView, from.left, from.top, from.width(), from.height())
        } else {
            ActivityOptions.makeCustomAnimation(this, 0, 0)
        }
        try {
            startActivity(entry.launchIntent(), options.toBundle())
        } catch (e: Exception) {
            Log.w("Glass", "Can't launch ${entry.pkg}", e)
            packageManager.getLaunchIntentForPackage(entry.pkg)?.let { startSafely(it) }
        }
    }

    private fun run(command: Command) {
        when (command) {
            Command.Settings -> startSafely(Intent(Settings.ACTION_SETTINGS))
            Command.Network -> startSafely(Intent(Settings.ACTION_WIFI_SETTINGS))
            Command.Bluetooth -> startSafely(Intent("android.settings.CONTROLLERS_SETTINGS"))
            Command.Apps -> startSafely(Intent(Settings.ACTION_APPLICATION_SETTINGS))
            is Command.AppInfo -> startSafely(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", command.pkg, null)),
            )
            Command.NextWallpaper -> {
                com.fares.glass.ui.HeroWallpaper.off(this)
                repo.setWallpaper((repo.wallpaperIndex + 1) % (Wallpapers.count(this) + 1))
                loadWallpaper()
            }
        }
    }

    private fun startSafely(intent: Intent) {
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Log.w("Glass", "No activity for $intent", e)
            if (intent.action != Settings.ACTION_SETTINGS) startSafely(Intent(Settings.ACTION_SETTINGS))
        }
    }
}
