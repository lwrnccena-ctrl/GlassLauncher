package com.vclwrnz.tongitstv.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vclwrnz.tongitstv.BuildConfig
import com.vclwrnz.tongitstv.audio.MenuMusic
import com.vclwrnz.tongitstv.audio.SoundFx
import com.vclwrnz.tongitstv.audio.Speech
import com.vclwrnz.tongitstv.game.CloudSave
import com.vclwrnz.tongitstv.game.GameSettings
import com.vclwrnz.tongitstv.game.GraphicsLevel
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val PanelBg = Color(0xFF1A0710)
private val BarBg = Color(0xFF120609)
private val SideBg = Color(0xFF14070C)
private val EdgeGold = Color(0xFF5A400C)
private val RowBg = Color(0xFF260C18)

private val Categories = if (BuildConfig.IS_TV) listOf("SOUND", "GAMEPLAY", "RULES", "DISPLAY", "DOWNLOADS") else listOf("SOUND", "GAMEPLAY", "RULES", "DISPLAY", "DOWNLOADS", "ACCOUNT")
private const val ROW_H = 130f
private const val ROW_STEP = 150f
private const val VIEW_Y = 160f
private const val VIEW_H = 832f

/**
 * The settings page (sidebar layout), full screen. Categories run down the left; the focused category fills the right with its
 * rows, which scroll when they don't fit. D-pad: Up/Down moves, Right goes into the rows, Left comes back to the categories,
 * OK switches (on a slider OK starts adjusting, then Left/Right change it). Everything is saved the moment it changes.
 */
@Composable
internal fun SettingsScreen(open: Boolean, onProfile: () -> Unit = {}, onClose: () -> Unit = {}, onOnline: (String, String?) -> Unit = { _, _ -> }) {
    val ctx = LocalContext.current
    val d = LocalDensity.current.density
    val fade by animateFloatAsState(if (open) 1f else 0f, tween(220), label = "settingsFade")
    if (fade <= 0f && !open) return
    val first = remember { FocusRequester() }
    var speechOn by remember { mutableStateOf(Speech.enabled) }
    var cat by remember { mutableStateOf(0) }
    var focusY by remember { mutableStateOf(0f) }
    var backFocus by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    LaunchedEffect(open) {
        if (open) repeat(10) { try { first.requestFocus(); return@LaunchedEffect } catch (_: Exception) { delay(50) } }
    }
    LaunchedEffect(cat) { scroll.scrollTo(0); focusY = 0f }
    // keep the focused row on screen
    LaunchedEffect(focusY, cat) {
        val top = focusY * d
        val bottom = (focusY + ROW_H) * d
        val view = VIEW_H * d
        if (top < scroll.value) scroll.animateScrollTo((top - 20f * d).toInt().coerceAtLeast(0))
        else if (bottom > scroll.value + view) scroll.animateScrollTo((bottom - view + 20f * d).toInt())
    }
    val tv = BuildConfig.IS_TV
    val count = when (cat) { 0 -> 2; 1 -> 2; 2 -> 4; 3 -> 2; 4 -> Packs.LIST.size; else -> 1 }
    val contentH = count * ROW_STEP + 10f
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = fade }.background(PanelBg)
            .pointerInput(Unit) { detectTapGestures { } }   // taps don't reach the main page behind
    ) {
        // top bar, bottom bar and the sidebar behind the categories
        Box(at(0f, 0f, 1920f, 96f).background(BarBg))
        Box(at(0f, 96f, 1920f, 8f).background(EdgeGold))
        Box(at(0f, 104f, 420f, 888f).background(SideBg))
        Box(at(420f, 104f, 6f, 888f).background(EdgeGold))
        Box(at(0f, 992f, 1920f, 8f).background(EdgeGold))
        Box(at(0f, 1000f, 1920f, 80f).background(BarBg))
        Txt("SETTINGS", 48f, Gold, FontWeight.Black, serif = true, spacing = 8f, center = true, modifier = at(560f, 20f, 800f))
        val backShape = RoundedCornerShape(14.dp)
        Box(
            at(40f, 19f, 200f, 58f).clip(backShape)
                .border(if (backFocus) 5.dp else 2.dp, if (backFocus) Color.White else Gold.copy(alpha = 0.6f), backShape)
                .onFocusChanged { backFocus = it.isFocused }
                .clickable { SoundFx.click(); onClose() },
            contentAlignment = Alignment.Center,
        ) { Txt("< BACK", 28f, Gold, FontWeight.Black, center = true) }

        // The categories: focusing one shows its rows
        Categories.forEachIndexed { i, name ->
            CategoryItem(
                name, i == cat, at(24f, 132f + i * 112f, 372f, 96f), if (i == 0) first else null,
                onFocus = { cat = i }, onTap = { cat = i },
            )
        }

        // The rows of the chosen category
        Txt(Categories[cat], 28f, Gold, FontWeight.Black, spacing = 5f, modifier = at(470f, 112f, 600f))
        Box(at(470f, VIEW_Y, 1400f, VIEW_H).clip(RoundedCornerShape(4.dp))) {
            Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
                Box(Modifier.size(1400.dp, contentH.dp)) {
                    when (cat) {
                        0 -> {
                            SliderCell(
                                "Volume", GameSettings.masterVolume, at(0f, 0f, 1400f, ROW_H), 0f, { focusY = it },
                                { GameSettings.updateVolume(it); MenuMusic.applyVolume() }, { SoundFx.click() },
                            )
                            SliderCell(
                                "SFX", GameSettings.sfxVolume, at(0f, ROW_STEP, 1400f, ROW_H), ROW_STEP, { focusY = it },
                                { GameSettings.updateSfx(it) }, { SoundFx.click() },
                            )
                        }
                        1 -> {
                            SettingRow(
                                "Interaction", "Opponents react during play with short lines and reactions", GameSettings.interaction,
                                at(0f, 0f, 1400f, ROW_H), 0f, { focusY = it },
                            ) {
                                GameSettings.updateInteraction(!GameSettings.interaction)
                                if (!GameSettings.interaction) Speech.stop()
                            }
                            SettingRow(
                                "Speech", "Opponents speak their lines out loud (needs Interaction on)", speechOn,
                                at(0f, ROW_STEP, 1400f, ROW_H), ROW_STEP, { focusY = it },
                            ) {
                                speechOn = !speechOn
                                Speech.enabled = speechOn
                                if (!speechOn) Speech.stop()
                                ctx.getSharedPreferences("tongits", android.content.Context.MODE_PRIVATE).edit().putBoolean("voice", speechOn).apply()
                            }
                        }
                        2 -> {
                            SettingRow(
                                "Mandatory sapaw", "A card that fits a meld on the table can't be discarded", GameSettings.mandatorySapaw,
                                at(0f, 0f, 1400f, ROW_H), 0f, { focusY = it },
                            ) { GameSettings.updateMandatorySapaw(!GameSettings.mandatorySapaw) }
                            SettingRow(
                                "Value of ace", "Each ace you keep is paid by every opponent (a tenth of the stake)", GameSettings.aceBonus,
                                at(0f, ROW_STEP, 1400f, ROW_H), ROW_STEP, { focusY = it },
                            ) { GameSettings.updateAceBonus(!GameSettings.aceBonus) }
                            SettingRow(
                                "Value of king", "Each king you keep is paid by every opponent (a twentieth of the stake)", GameSettings.kingBonus,
                                at(0f, ROW_STEP * 2, 1400f, ROW_H), ROW_STEP * 2, { focusY = it },
                            ) { GameSettings.updateKingBonus(!GameSettings.kingBonus) }
                            SettingRow(
                                "Value of 4 of a kind", "Four of a kind kept in hand is paid by every opponent (the stake)", GameSettings.quadBonus,
                                at(0f, ROW_STEP * 3, 1400f, ROW_H), ROW_STEP * 3, { focusY = it },
                            ) { GameSettings.updateQuadBonus(!GameSettings.quadBonus) }
                        }
                        3 -> {
                            SettingRow(
                                "Graphics", "Low: plain table, still menu, lighter shadows. Smoother on a slow TV",
                                !GameSettings.lowGraphics, at(0f, 0f, 1400f, ROW_H), 0f, { focusY = it },
                                pillText = if (GameSettings.lowGraphics) "LOW" else "HIGH",
                            ) { GameSettings.updateGraphics(if (GameSettings.lowGraphics) GraphicsLevel.HIGH else GraphicsLevel.LOW) }
                            Packs.init(ctx)
                            val shown = mascotSet(GameSettings.mascot)
                            val ready = MASCOT_SETS.filter { mascotAvailable(it) }
                            SettingRow(
                                "Mascot",
                                if (ready.size > 1) "Who stands on the menu pages. Press to switch" else "Only Elisabeth is here. Download Rose in DOWNLOADS to switch",
                                ready.size > 1, at(0f, ROW_STEP, 1400f, ROW_H), ROW_STEP, { focusY = it }, pillText = shown.label,
                            ) { if (ready.size > 1) GameSettings.updateMascot(ready[(ready.indexOf(shown) + 1) % ready.size].id) }
                        }
                        4 -> {
                            Packs.init(ctx)
                            Packs.LIST.forEachIndexed { i, p ->
                                val prog = Packs.progress[p.id]
                                val done = Packs.installed(p.id)
                                SettingRow(
                                    p.title,
                                    when {
                                        prog != null -> "Downloading, ${(prog * 100).toInt()}%. Press to cancel"
                                        Packs.message[p.id] != null && !done -> Packs.message[p.id]!!
                                        done -> "On this device. Press to delete it and free about ${p.approxMb} MB"
                                        else -> "About ${p.approxMb} MB, needs internet. ${p.note}"
                                    },
                                    done, at(0f, i * ROW_STEP, 1400f, ROW_H), i * ROW_STEP, { focusY = it },
                                    pillText = when { prog != null -> "${(prog * 100).toInt()}%"; done -> "DELETE"; else -> "DOWNLOAD" },
                                ) { if (prog != null) Packs.cancel(p.id) else if (done) Packs.delete(ctx, p.id) else Packs.start(ctx, p.id) }
                            }
                        }
                        else -> {
                            // The Profile row is gone from here. The TV build has no category at all (no cloud save there).
                            SettingRow(
                                "Google account",
                                CloudSave.message ?: when {
                                    !CloudSave.available -> "Not set up yet: add google-services.json from Firebase (see the README)"
                                    CloudSave.signedIn -> "Saving to ${CloudSave.account ?: "your Google account"}: loads when you sign in"
                                    else -> "Sign in to save your progress and load it on any device"
                                },
                                CloudSave.signedIn, at(0f, 0f, 1400f, ROW_H), 0f, { focusY = it },
                                pillText = if (CloudSave.signedIn) "LINKED" else "SIGN IN",
                            ) { CloudSave.signIn() }
                        }
                    }
                }
            }
        }
        // scroll bar, only when the rows don't fit
        if (scroll.maxValue > 0) {
            val thumb = VIEW_H * (VIEW_H * d) / (VIEW_H * d + scroll.maxValue)
            val off = (VIEW_H - thumb) * scroll.value / scroll.maxValue
            Box(at(1880f, VIEW_Y, 8f, VIEW_H).clip(RoundedCornerShape(4.dp)).background(RowBg))
            Box(at(1880f, VIEW_Y + off, 8f, thumb).clip(RoundedCornerShape(4.dp)).background(Gold))
        }
        Box(at(900f, 1021f, 930f, 40f), contentAlignment = Alignment.CenterEnd) {
            Txt("D-pad: move  ·  OK: switch  ·  Slider: OK, then Left / Right  ·  Back: close", 24f, Cream, FontWeight.Medium)
        }
    }
}

@Composable
private fun CategoryItem(name: String, selected: Boolean, modifier: Modifier, requester: FocusRequester?, onFocus: () -> Unit, onTap: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier.clip(shape).background(if (selected) Gold else Color.Transparent)
            .border(if (focused) 6.dp else 2.dp, if (focused) Color.White else if (selected) Gold else Gold.copy(alpha = 0.25f), shape)
            .then(if (requester != null) Modifier.focusRequester(requester) else Modifier)
            .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocus() }
            .clickable { SoundFx.click(); onTap() },
    ) {
        Txt(name, 34f, if (selected) Color(0xFF1B1B1B) else Cream.copy(alpha = 0.85f), FontWeight.Black, spacing = 3f, modifier = at(36f, 22f, 300f))
    }
}

@Composable
private fun SettingRow(
    title: String, note: String, on: Boolean, modifier: Modifier, y: Float, onFocus: (Float) -> Unit,
    pillText: String? = null, onToggle: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier.clip(shape).background(RowBg)
            .border(if (focused) 6.dp else 2.dp, if (focused) Color.White else Gold.copy(alpha = 0.4f), shape)
            .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocus(y) }
            .clickable { SoundFx.click(); onToggle() },
    ) {
        Txt(title, 42f, Cream, FontWeight.Black, modifier = at(36f, 18f, 1000f))
        Txt(note, 25f, Cream.copy(alpha = 0.75f), FontWeight.Medium, modifier = at(36f, 78f, 1040f))
        if (pillText != null) {
            val pill = RoundedCornerShape(32.dp)
            Box(
                at(1150f, 33f, 210f, 64f).clip(pill).background(if (on) Gold else PanelBg).border(3.dp, Gold, pill),
                contentAlignment = Alignment.Center,
            ) { Txt(pillText, 30f, if (on) Color(0xFF1B1B1B) else Gold, FontWeight.Black, center = true) }
        } else {
            val track = RoundedCornerShape(32.dp)
            Box(at(1240f, 33f, 120f, 64f).clip(track).background(if (on) Gold else PanelBg).border(3.dp, Gold, track)) {
                Box(at(if (on) 62f else 8f, 8f, 44f, 44f).clip(RoundedCornerShape(22.dp)).background(if (on) Color(0xFF1B1B1B) else Gold))
            }
        }
    }
}

/**
 * A volume slider. OK starts adjusting (the bar lights up), then D-pad Left/Right moves it 5% at a time; Up/Down leaves it.
 * Not adjusting, Left/Right move focus as usual (Left goes back to the categories). Touch taps or drags the bar.
 */
@Composable
private fun SliderCell(
    title: String, value: Float, modifier: Modifier, y: Float, onFocus: (Float) -> Unit, onChange: (Float) -> Unit, onTest: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    var adjusting by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(22.dp)
    val track = RoundedCornerShape(14.dp)
    Box(
        modifier.clip(shape).background(RowBg)
            .border(if (focused) 6.dp else 2.dp, if (adjusting) Gold else if (focused) Color.White else Gold.copy(alpha = 0.4f), shape)
            .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocus(y) else adjusting = false }
            .onKeyEvent { e ->
                if (adjusting && e.type == KeyEventType.KeyDown && (e.key == Key.DirectionLeft || e.key == Key.DirectionRight)) {
                    val step = if (e.key == Key.DirectionLeft) -0.05f else 0.05f
                    onChange((((value + step) * 20f).roundToInt() / 20f).coerceIn(0f, 1f))
                    onTest()
                    true
                } else false
            }
            .clickable { onTest(); adjusting = !adjusting },
    ) {
        Txt(title, 40f, Cream, FontWeight.Black, modifier = at(36f, 14f, 600f))
        Txt(if (adjusting) "Left / Right to change" else "OK to adjust", 22f, Cream.copy(alpha = 0.6f), FontWeight.Medium, modifier = at(500f, 24f, 500f))
        Txt("${(value * 100f).roundToInt()}%", 40f, Gold, FontWeight.Black, center = true, modifier = at(1180f, 14f, 184f))
        Box(
            at(36f, 82f, 1328f, 28f).clip(track).background(PanelBg).border(2.dp, Gold, track)
                .pointerInput(Unit) { detectTapGestures { o -> onChange((o.x / size.width).coerceIn(0f, 1f)); onTest() } }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(onDragEnd = { onTest() }) { change, _ ->
                        change.consume()
                        onChange((change.position.x / size.width).coerceIn(0f, 1f))
                    }
                },
        ) {
            Box(Modifier.fillMaxHeight().width((1328f * value).dp).background(Gold))
        }
    }
}
