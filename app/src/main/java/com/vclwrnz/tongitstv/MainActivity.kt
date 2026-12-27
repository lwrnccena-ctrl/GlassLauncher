package com.vclwrnz.tongitstv

import android.app.UiModeManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.vclwrnz.tongitstv.audio.MenuMusic
import com.vclwrnz.tongitstv.audio.SoundFx
import com.vclwrnz.tongitstv.game.CloudSave
import com.vclwrnz.tongitstv.game.GameSettings
import com.vclwrnz.tongitstv.audio.Speech
import com.vclwrnz.tongitstv.ui.CardArt
import com.vclwrnz.tongitstv.ui.LoadingScreen
import com.vclwrnz.tongitstv.ui.Startup
import com.vclwrnz.tongitstv.ui.TableScreen
import com.vclwrnz.tongitstv.ui.TableViewModel

class MainActivity : ComponentActivity() {
    private val vm: TableViewModel by viewModels()
    private val handler = Handler(Looper.getMainLooper())
    private var longFired = false
    private val longPress = Runnable { if (vm.fightIfPossible()) longFired = true }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.vclwrnz.tongitstv.ui.Net.start(this)
        com.vclwrnz.tongitstv.ui.Online.wake()   // wake the sleeping online server now, so PLAY ONLINE connects first time
        SoundFx.init(this)
        GameSettings.load(this)
        com.vclwrnz.tongitstv.game.Profile.load(this)
        CardArt.init(this)
        Speech.enabled = getSharedPreferences("tongits", MODE_PRIVATE).getBoolean("voice", true)
        Speech.init(this)
        CloudSave.attach(this, canApply = { vm.mode == null && vm.pendingMode == null }, onApplied = { vm.reloadFromPrefs() })
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        goFullScreen()
        setContent {
            // One screen draws everything: the main page (pick a mode) slides into the bet selection, and PLAY brings the table in.
            // Back on the table or the bet selection returns to the main page; Back on the main page leaves the app.
            // The opening loading screen preloads the photos, fonts and sounds first, then fades into the game (only once per launch).
            var ready by remember { mutableStateOf(Startup.loaded) }
            // Quiet music on the pages outside the game (mode pick, bet selection); silent once a table is open.
            val outsideGame = vm.mode == null
            LaunchedEffect(ready, outsideGame) { if (ready && outsideGame) MenuMusic.start(this@MainActivity) else MenuMusic.stop() }
            Crossfade(ready, animationSpec = tween(350), label = "startup") { r ->
                if (r) TableScreen(vm, onQuit = { if (vm.mode != null || vm.pendingMode != null) vm.exitToMenu() else finish() })
                else LoadingScreen { ready = true }
            }
        }
    }

    /** TV = the TV flavor, or any device that reports the television UI mode. Everything else is treated as a phone or tablet. */
    private val isPhone: Boolean by lazy {
        !BuildConfig.IS_TV && (getSystemService(UI_MODE_SERVICE) as UiModeManager).currentModeType != Configuration.UI_MODE_TYPE_TELEVISION
    }

    /** Full screen: system bars hidden, and on a phone the picture also runs under the camera notch / punch-hole instead of leaving a black strip. */
    private fun goFullScreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (isPhone && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    /** The bars come back after a dialog, the keyboard, a swipe or switching apps, so full screen is applied again every time the window regains focus. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) goFullScreen()
    }

    /** Holding OK for ~0.6s calls FIGHT; the release is swallowed so it doesn't also click. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val k = event.keyCode
        if (k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (event.repeatCount == 0) { longFired = false; handler.postDelayed(longPress, 600) }
                else if (longFired) return true
            } else if (event.action == KeyEvent.ACTION_UP) {
                handler.removeCallbacks(longPress)
                if (longFired) { longFired = false; return true }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onResume() { super.onResume(); MenuMusic.resume(); CloudSave.refresh(); com.vclwrnz.tongitstv.game.Profile.onResume() }

    override fun onPause() { com.vclwrnz.tongitstv.game.Profile.onPause(); MenuMusic.suspend(); super.onPause() }

    override fun onDestroy() { handler.removeCallbacks(longPress); if (isFinishing) { Speech.shutdown(); MenuMusic.release() }; super.onDestroy() }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean =
        if (event.repeatCount == 0 && vm.hotkey(keyCode)) true else super.onKeyDown(keyCode, event)
}
