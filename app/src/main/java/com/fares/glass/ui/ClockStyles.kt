package com.fares.glass.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.unit.offset
import androidx.compose.ui.layout.layout
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Paint as ComposePaint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** The clock styles the user can pick in Control Center > Personalization > Clock. The number is what gets saved. */
object ClockStyle {
    const val CLASSIC = 0
    const val STACKED = 1
    const val ANALOG = 2
    const val PILL = 3
    const val FLIP = 4
    const val DIGITAL = 5
    const val WORDS = 6
    const val RINGS = 7
    const val NUMERALS = 8
    const val CALENDAR = 9
    const val NEON = 10
    const val ELEGANT = 11
    const val COUNT = 12
}

private val W = Color.White
private val Lilac = Color(0xFFD9C8FF)
private val LightGlassBrush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.97f), Color.White.copy(alpha = 0.72f)))
/**
 * Shadow and outline for every part of the clock (letters, gradient words, hands, rings, tiles): the content
 * is drawn again in black, shifted, underneath the real one.
 */
private fun Modifier.clockEdges(strength: Int, outline: Boolean): Modifier = drawWithContent {
    val room = 30.dp.toPx()
    val area = androidx.compose.ui.geometry.Rect(-room, -room, size.width + room, size.height + room)
    fun copy(x: Float, y: Float, alpha: Float) {
        val paint = ComposePaint()
        paint.colorFilter = ColorFilter.tint(Color.Black.copy(alpha = alpha), BlendMode.SrcIn)
        drawIntoCanvas { canvas ->
            canvas.saveLayer(area, paint)
            translate(x, y) { this@drawWithContent.drawContent() }
            canvas.restore()
        }
    }
    if (strength > 0) with(ClockMesh) { drawMesh(strength) }
    if (outline) {
        val w = 1.3.dp.toPx()
        for (x in -1..1) for (y in -1..1) if (x != 0 || y != 0) copy(x * w, y * w, 0.8f)
    }
    drawContent()
}

private val FrostShadow = Shadow(Color.White.copy(alpha = 0.6f), Offset.Zero, 30f)
private val AuroraBrush = Brush.linearGradient(listOf(Color(0xFF9CD0FF), Color(0xFFD9C8FF), Color(0xFFFFB5D8)))

/** The look chosen in the clock settings, plus the size factor. Everything in a style is multiplied by [s]. */
private class Th(
    val ink: Color,
    val accent: Color,
    val brush: Brush?,
    val family: FontFamily,
    val weight: FontWeight,
    val s: Float,
    val showDate: Boolean,
    val h24: Boolean,
    val material: Int = 0,
) {
    /** The main color with its alpha lowered by [a] (so it also works for frosted, see-through digits). */
    fun dim(a: Float) = ink.copy(alpha = ink.alpha * a)

    fun sp(v: Float) = (v * s).sp
    fun dp(v: Float) = (v * s).dp

    /** Text in the chosen font, weight and color (the Aurora color is a gradient on the main color). */
    fun style(
        size: Float,
        color: Color = ink,
        w: FontWeight = weight,
        shadowOn: Boolean = true,
        fam: FontFamily = family,
    ): TextStyle {
        var st = TextStyle(color = color, fontSize = sp(size), fontWeight = w, fontFamily = fam)
        // Frosted glass keeps its soft glow; the dark shadow is drawn around the whole clock (clockEdges).
        if (shadowOn && material == 2 && ClockSettings.shadow > 0) st = st.copy(shadow = FrostShadow)
        if (brush != null && color == ink) st = st.copy(brush = brush)
        return st
    }

    fun dateStyle(size: Float = 18f) = style(size, dim(0.9f), FontWeight.Medium)
}

@Composable
private fun rememberTh(scale: Float): Th {
    val material = ClockSettings.material
    return Th(
        // Frosted glass: see-through milky digits with a soft white glow.
        ink = if (material == 2) Color.White.copy(alpha = 0.5f) else ClockSettings.ink(),
        accent = ClockSettings.accent(),
        brush = when {
            ClockSettings.isAurora -> AuroraBrush
            material == 1 -> LightGlassBrush
            else -> null
        },
        material = material,
        family = when (ClockSettings.font) {
            1 -> FontFamily.Serif
            2 -> FontFamily.Monospace
            3 -> Typo.importedFamily ?: Typo.family
            else -> Typo.family
        },
        weight = when (ClockSettings.weight) {
            0 -> FontWeight.Normal
            1 -> FontWeight.Medium
            else -> FontWeight.Bold
        },
        s = scale,
        showDate = ClockSettings.showDate,
        h24 = ClockSettings.use24(LocalContext.current),
    )
}

/**
 * Everything under the greeting (time + date) for the chosen style, in the colors, font and size chosen in the
 * clock settings. Called from HomeHeader (and from the big clock of Simple mode, which passes its own scale).
 */
@Composable
internal fun ClockBody(
    style: Int,
    now: Long,
    time: String,
    date: String,
    scale: Float = ClockSettings.scale,
    align: Alignment.Horizontal = Alignment.Start,
) {
    val th = rememberTh(scale)
    // The words are English: in another language the classic clock is shown instead.
    val st = if (style == ClockStyle.WORDS && Locale.getDefault().language != "en") ClockStyle.CLASSIC else style
    // "Blend": the digits are drawn with the Overlay blend mode, so they mix with the wallpaper behind them.
    // Kept as a finished picture on the GPU. Not for "Blend", which has to mix with the live wallpaper.
    val base = if (th.material == 3) Modifier.blendOverlay() else Modifier.cachedPicture()
    val bright = ClockSettings.brightness
    val layered = if (bright < 1f) Modifier.graphicsLayer { alpha = bright }.then(base) else base
    // Not on "Blend", which mixes with the wallpaper.
    val edged = if (th.material == 3) layered else layered.clockEdges(ClockSettings.shadow, ClockSettings.outline)
    Column(edged, horizontalAlignment = align) {
    when (st) {
        ClockStyle.STACKED -> StackedClock(th, time, date)
        ClockStyle.ANALOG -> AnalogClock(th, now, time, date, numerals = false)
        ClockStyle.NUMERALS -> AnalogClock(th, now, time, date, numerals = true)
        ClockStyle.PILL -> PillClock(th, time, date)
        ClockStyle.FLIP -> FlipClock(th, time, date)
        ClockStyle.DIGITAL -> DigitalClock(th, now, time, date)
        ClockStyle.WORDS -> WordsClock(th, now, date)
        ClockStyle.RINGS -> RingsClock(th, now, time, date)
        ClockStyle.CALENDAR -> CalendarClock(th, now, time)
        ClockStyle.NEON -> NeonClock(th, time, date)
        ClockStyle.ELEGANT -> ElegantClock(th, time, date)
        else -> {
            th.TimeText(time, th.style(64f).copy(letterSpacing = (-1).sp))
            if (th.showDate) BasicText(date, style = th.dateStyle())
        }
    }
    }
}

/**
 * Draws the content once into its own offscreen layer. While only the parent fades, scales or moves (opening
 * and closing the app drawer), that picture is reused. It is redrawn when the content itself changes.
 * The layer has a margin around the content, so shadows and glow are not cut off.
 */
private fun Modifier.cachedPicture(): Modifier = layout { measurable, constraints ->
    val m = 32.dp.roundToPx()
    val p = measurable.measure(constraints.offset(2 * m, 2 * m))
    layout((p.width - 2 * m).coerceAtLeast(0), (p.height - 2 * m).coerceAtLeast(0)) { p.place(-m, -m) }
}
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .padding(32.dp)

/** Draws the content into its own layer and mixes that layer into what is behind it with the Overlay blend mode. */
private fun Modifier.blendOverlay(): Modifier = drawWithContent {
    drawIntoCanvas { canvas ->
        val paint = ComposePaint().apply { blendMode = BlendMode.Overlay }
        canvas.saveLayer(Rect(-40f, -40f, size.width + 40f, size.height + 40f), paint)
        drawContent()
        canvas.restore()
    }
}

/**
 * Shrinks its content (never enlarges it) so it fits in [maxWidth] x [maxHeight] (and in the space it is given).
 * A big clock never runs into the TV of the living-room wallpaper or the dock.
 */
@Composable
internal fun FitBox(
    modifier: Modifier = Modifier,
    maxWidth: Dp = Dp.Unspecified,
    maxHeight: Dp = Dp.Unspecified,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val placeable = measurables.firstOrNull()?.measure(Constraints())
        if (placeable == null || placeable.width == 0 || placeable.height == 0) {
            layout(0, 0) {}
        } else {
            var limitW = if (constraints.hasBoundedWidth) constraints.maxWidth.toFloat() else Float.MAX_VALUE
            var limitH = if (constraints.hasBoundedHeight) constraints.maxHeight.toFloat() else Float.MAX_VALUE
            if (maxWidth != Dp.Unspecified) limitW = minOf(limitW, maxWidth.toPx())
            if (maxHeight != Dp.Unspecified) limitH = minOf(limitH, maxHeight.toPx())
            val k = minOf(1f, limitW / placeable.width, limitH / placeable.height).coerceAtLeast(0.05f)
            layout((placeable.width * k).roundToInt(), (placeable.height * k).roundToInt()) {
                placeable.placeWithLayer(0, 0) {
                    scaleX = k
                    scaleY = k
                    transformOrigin = TransformOrigin(0f, 0f)
                }
            }
        }
    }
}

// ---- Styles ----

/** The wallpaper behind the clock's plates; null where they should stay plain. */
internal val LocalClockBackdrop = compositionLocalOf<Backdrop?> { null }

/**
 * The time itself as glass: the letters are filled with the blurred wallpaper under them, whitened and tinted with
 * the clock colour, with a thin bright rim. Aurora, Light glass, Frosted glass and Blend keep their own look.
 */
@Composable
private fun Th.TimeText(text: String, style: TextStyle, color: Color = ink) {
    val backdrop = LocalClockBackdrop.current
    val liquid = !TileGlass.frosted
    val picture = if (liquid) backdrop?.soft ?: backdrop?.frosted else backdrop?.frosted
    if (backdrop == null || picture == null || material != 0 || brush != null || TileGlass.reduce || VideoSettings.active || TileGlass.clear) {
        BasicText(text, style = style)
        return
    }
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.onGloballyPositioned { origin = it.positionInRoot() }) {
        BasicText(
            text,
            Modifier
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    // SrcIn and SrcAtop paint only where the letters already are.
                    drawImage(
                        picture, dstOffset = IntOffset(-origin.x.roundToInt(), -origin.y.roundToInt()),
                        dstSize = backdrop.screen, blendMode = BlendMode.SrcIn, filterQuality = FilterQuality.Low,
                    )
                    drawRect(Color.White.copy(alpha = if (liquid) 0.38f else 0.55f), blendMode = BlendMode.SrcAtop)
                    drawRect(color.copy(alpha = 0.28f), blendMode = BlendMode.SrcAtop)
                    // Lite leaves out the sheen.
                    if (!TileGlass.lite) drawRect(
                        Brush.verticalGradient(0f to Color.White.copy(alpha = 0.55f), 0.55f to Color.Transparent),
                        blendMode = BlendMode.SrcAtop,
                    )
                },
            style = style.copy(shadow = null),
        )
        // The rim.
        BasicText(text, style = style.copy(shadow = null, color = Color.White.copy(alpha = 0.85f), drawStyle = Stroke(1.dp.value * 1.5f)))
    }
}

/** The plate behind a clock style: the chosen glass (Liquid, Frosted or Lite) with the style's own tint on top. */
@Composable
private fun Th.plate(shape: Shape, tint: Color): Modifier {
    val backdrop = LocalClockBackdrop.current
    // "Blend" digits mix with the live wallpaper, so a glass picture underneath would spoil them.
    return if (backdrop == null || material == 3) Modifier.background(tint, shape)
    else Modifier.glassEdge(true, 0f, shape, source = backdrop).background(tint, shape)
}

@Composable
private fun StackedClock(th: Th, time: String, date: String) {
    val parts = time.split(':')
    val hh = parts[0]
    val mm = parts.getOrElse(1) { "" }
    val ss = parts.getOrNull(2)
    Row(Modifier.padding(top = th.dp(4f)), verticalAlignment = Alignment.CenterVertically) {
        Column {
            th.TimeText(hh, th.style(46f).copy(lineHeight = th.sp(46f)))
            th.TimeText(mm, th.style(46f, th.accent).copy(lineHeight = th.sp(46f)), th.accent)
            if (ss != null) th.TimeText(ss, th.style(20f, th.accent.copy(alpha = 0.8f), FontWeight.Medium), th.accent)
        }
        if (th.showDate) {
            Spacer(Modifier.width(th.dp(16f)))
            Box(Modifier.width(2.dp).height(th.dp(72f)).background(th.ink.copy(alpha = 0.4f)))
            Spacer(Modifier.width(th.dp(16f)))
            BasicText(date, style = th.dateStyle())
        }
    }
}

@Composable
private fun AnalogClock(th: Th, now: Long, time: String, date: String, numerals: Boolean) {
    val cal = Calendar.getInstance().apply { timeInMillis = now }
    val hours = cal.get(Calendar.HOUR) + cal.get(Calendar.MINUTE) / 60f
    val minutes = cal.get(Calendar.MINUTE) + cal.get(Calendar.SECOND) / 60f
    val secs = if (ClockSettings.seconds) cal.get(Calendar.SECOND).toFloat() else null
    Row(Modifier.padding(top = th.dp(6f)), verticalAlignment = Alignment.CenterVertically) {
        AnalogFace(hours, minutes, Modifier.size(th.dp(if (numerals) 100f else 88f)), th.ink, th.accent, secs, numerals)
        Spacer(Modifier.width(th.dp(16f)))
        Column {
            th.TimeText(time, th.style(30f))
            if (th.showDate) BasicText(date, style = th.dateStyle())
        }
    }
}

/**
 * Round dial. [hours] is 0..12 (with the fraction), [minutes] is 0..60 (with the fraction), [seconds] 0..60 or null (no
 * second hand). The dial (circle, ticks, numerals) never changes, so it is painted once into a bitmap; only the hands
 * are drawn live.
 */
@Composable
internal fun AnalogFace(
    hours: Float,
    minutes: Float,
    modifier: Modifier,
    color: Color = W,
    accent: Color = Lilac,
    seconds: Float? = null,
    numerals: Boolean = false,
) {
    Box(modifier) {
        StaticCanvas(Modifier.fillMaxSize(), key = Triple(color, accent, numerals)) { drawDial(color, numerals) }
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val r = size.minDimension / 2f
            fun hand(deg: Float, len: Float, width: Float, col: Color) {
                val a = Math.toRadians(deg - 90.0)
                drawLine(col, c, Offset(c.x + len * cos(a).toFloat(), c.y + len * sin(a).toFloat()), width, StrokeCap.Round)
            }
            hand(hours * 30f, r * 0.5f, 3.5.dp.toPx(), color)
            hand(minutes * 6f, r * 0.75f, 2.5.dp.toPx(), accent)
            if (seconds != null) hand(seconds * 6f, r * 0.82f, 1.2.dp.toPx(), Color(0xFFFF7A59))
            drawCircle(color, 3.dp.toPx())
        }
    }
}

private fun DrawScope.drawDial(color: Color, numerals: Boolean) {
    val c = center
    val r = size.minDimension / 2f
    drawCircle(color.copy(alpha = 0.14f), r)
    drawCircle(color.copy(alpha = 0.55f), r - 0.75.dp.toPx(), style = Stroke(1.5.dp.toPx()))
    for (i in 0 until 12) {
        val a = Math.toRadians(i * 30.0 - 90.0)
        val outer = r * (if (numerals) 0.95f else 0.86f)
        val inner = outer - if (numerals) r * 0.05f else if (i % 3 == 0) r * 0.14f else r * 0.07f
        drawLine(
            color.copy(alpha = 0.8f),
            Offset(c.x + inner * cos(a).toFloat(), c.y + inner * sin(a).toFloat()),
            Offset(c.x + outer * cos(a).toFloat(), c.y + outer * sin(a).toFloat()),
            1.5.dp.toPx(), StrokeCap.Round,
        )
    }
    if (numerals) {
        val paint = Paint().apply {
            isAntiAlias = true
            this.color = color.toArgb()
            textAlign = Paint.Align.CENTER
            textSize = r * 0.27f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val fm = paint.fontMetrics
        for (n in 1..12) {
            val a = Math.toRadians(n * 30.0 - 90.0)
            val rr = r * 0.74f
            val x = c.x + rr * cos(a).toFloat()
            val y = c.y + rr * sin(a).toFloat() - (fm.ascent + fm.descent) / 2f
            drawContext.canvas.nativeCanvas.drawText(n.toString(), x, y, paint)
        }
    }
}

@Composable
private fun PillClock(th: Th, time: String, date: String) {
    Row(
        Modifier
            .padding(top = th.dp(8f))
            .then(th.plate(RoundedCornerShape(50), th.ink.copy(alpha = 0.16f)))
            .padding(horizontal = th.dp(22f), vertical = th.dp(8f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(time, style = th.style(34f))
        if (th.showDate) {
            Spacer(Modifier.width(th.dp(14f)))
            Box(Modifier.width(1.dp).height(th.dp(26f)).background(th.ink.copy(alpha = 0.45f)))
            Spacer(Modifier.width(th.dp(14f)))
            BasicText(date, style = th.style(17f, th.dim(0.92f), FontWeight.Medium))
        }
    }
}

@Composable
private fun FlipClock(th: Th, time: String, date: String) {
    Row(
        Modifier.padding(top = th.dp(4f)),
        horizontalArrangement = Arrangement.spacedBy(th.dp(5f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        time.forEach { ch ->
            if (ch == ':') {
                BasicText(":", style = th.style(40f))
            } else {
                BasicText(
                    ch.toString(),
                    Modifier
                        .then(th.plate(RoundedCornerShape(th.dp(10f)), th.ink.copy(alpha = 0.16f)))
                        .drawBehind {
                            // The thin "flip" line across the middle of the tile.
                            drawLine(Color.Black.copy(alpha = 0.3f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.dp.toPx())
                        }
                        .padding(horizontal = th.dp(10f), vertical = th.dp(2f)),
                    style = th.style(40f, shadowOn = false),
                )
            }
        }
    }
    if (th.showDate) BasicText(date, Modifier.padding(top = th.dp(4f)), style = th.dateStyle(17f))
}

/** Dark LCD plate with a blinking colon, AM/PM and the date in capitals. */
@Composable
private fun DigitalClock(th: Th, now: Long, time: String, date: String) {
    val parts = time.split(':')
    val colon = if ((now / 1000L) % 2L == 0L) th.ink else th.ink.copy(alpha = 0.25f)
    val ampm = amPmOf(now)
    val shape = RoundedCornerShape(th.dp(16f))
    val mono = FontFamily.Monospace
    Column {
        Row(
            Modifier
                .padding(top = th.dp(6f))
                .then(th.plate(shape, Color.Black.copy(alpha = 0.38f)))
                .border(1.dp, th.accent.copy(alpha = 0.55f), shape)
                .padding(horizontal = th.dp(20f), vertical = th.dp(8f)),
            verticalAlignment = Alignment.Bottom,
        ) {
            BasicText(parts[0], style = th.style(48f, shadowOn = false, fam = mono))
            BasicText(":", style = th.style(48f, colon, shadowOn = false, fam = mono))
            BasicText(parts.getOrElse(1) { "" }, style = th.style(48f, shadowOn = false, fam = mono))
            parts.getOrNull(2)?.let {
                BasicText(":$it", Modifier.padding(start = th.dp(4f), bottom = th.dp(4f)), style = th.style(22f, th.accent, shadowOn = false, fam = mono))
            }
            if (!th.h24) {
                BasicText(ampm, Modifier.padding(start = th.dp(8f), bottom = th.dp(6f)), style = th.style(16f, th.accent, FontWeight.Medium, false, mono))
            }
        }
        if (th.showDate) {
            BasicText(
                date.uppercase(Locale.getDefault()), Modifier.padding(top = th.dp(6f)),
                style = th.style(13f, th.dim(0.85f), FontWeight.Medium, true, mono).copy(letterSpacing = 2.sp),
            )
        }
    }
}

private fun amPmOf(now: Long): String =
    if (Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.AM_PM) == Calendar.AM) "AM" else "PM"

private val Ones = arrayOf(
    "Zero", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten", "Eleven", "Twelve",
    "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen",
)
private val Tens = arrayOf("", "", "Twenty", "Thirty", "Forty", "Fifty")

private fun numberWord(n: Int): String =
    if (n < 20) Ones[n] else Tens[n / 10] + (if (n % 10 == 0) "" else "-" + Ones[n % 10].lowercase())

/** "Eleven / Fifty-three": the time in words (English). */
@Composable
private fun WordsClock(th: Th, now: Long, date: String) {
    val cal = Calendar.getInstance().apply { timeInMillis = now }
    val h = cal.get(Calendar.HOUR).let { if (it == 0) 12 else it }
    val m = cal.get(Calendar.MINUTE)
    val minutes = when {
        m == 0 -> "O'clock"
        m < 10 -> "Oh " + numberWord(m).lowercase()
        else -> numberWord(m)
    }
    Column(Modifier.padding(top = th.dp(4f))) {
        th.TimeText(numberWord(h), th.style(40f).copy(lineHeight = th.sp(42f)))
        th.TimeText(minutes, th.style(40f, th.accent).copy(lineHeight = th.sp(42f)), th.accent)
        if (th.showDate) BasicText(date, Modifier.padding(top = th.dp(6f)), style = th.dateStyle(17f))
    }
}

/** Two activity-style rings (minutes outside, hours inside) next to the time. */
@Composable
private fun RingsClock(th: Th, now: Long, time: String, date: String) {
    val cal = Calendar.getInstance().apply { timeInMillis = now }
    val hours = cal.get(Calendar.HOUR) + cal.get(Calendar.MINUTE) / 60f
    val minutes = cal.get(Calendar.MINUTE) + cal.get(Calendar.SECOND) / 60f
    Row(Modifier.padding(top = th.dp(6f)), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(th.dp(92f))) {
            val sw = size.minDimension * 0.085f
            fun ring(inset: Float, progress: Float, col: Color) {
                val d = size.minDimension - inset * 2f - sw
                val tl = Offset(inset + sw / 2f, inset + sw / 2f)
                drawArc(col.copy(alpha = 0.18f), 0f, 360f, false, tl, Size(d, d), style = Stroke(sw))
                drawArc(col, -90f, 360f * progress.coerceIn(0f, 1f), false, tl, Size(d, d), style = Stroke(sw, cap = StrokeCap.Round))
            }
            ring(0f, minutes / 60f, th.accent)
            ring(sw * 1.5f, hours / 12f, th.ink)
        }
        Spacer(Modifier.width(th.dp(16f)))
        Column {
            th.TimeText(time, th.style(34f))
            if (th.showDate) BasicText(date, style = th.dateStyle())
        }
    }
}

/** A calendar page (month and day number) next to the weekday and the time. */
@Composable
private fun CalendarClock(th: Th, now: Long, time: String) {
    val locale = Locale.getDefault()
    val day = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.DAY_OF_MONTH)
    val month = SimpleDateFormat("MMM", locale).format(Date(now)).uppercase(locale)
    val weekday = SimpleDateFormat("EEEE", locale).format(Date(now)).replaceFirstChar { it.titlecase(locale) }
    Row(Modifier.padding(top = th.dp(6f)), verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier
                .then(th.plate(RoundedCornerShape(th.dp(18f)), th.ink.copy(alpha = 0.16f)))
                .padding(horizontal = th.dp(18f), vertical = th.dp(8f)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BasicText(month, style = th.style(13f, th.accent, FontWeight.Bold, false).copy(letterSpacing = 2.sp))
            BasicText("$day", style = th.style(44f).copy(lineHeight = th.sp(46f)))
        }
        Spacer(Modifier.width(th.dp(16f)))
        Column {
            BasicText(weekday, style = th.style(22f, th.ink, FontWeight.SemiBold))
            BasicText(time, style = th.style(34f))
        }
    }
}

/** Monospace digits with a glow in the second color. */
@Composable
private fun NeonClock(th: Th, time: String, date: String) {
    val glow = Shadow(th.accent.copy(alpha = 0.95f), Offset.Zero, 36f * th.s)
    val mono = FontFamily.Monospace
    th.TimeText(time, th.style(60f, shadowOn = false, fam = mono).copy(shadow = glow))
    if (th.showDate) {
        BasicText(
            date.uppercase(Locale.getDefault()),
            style = th.style(15f, th.accent, FontWeight.Medium, false, mono).copy(shadow = glow, letterSpacing = 3.sp),
        )
    }
}

/** Light serif digits, a thin line and the date in spaced capitals. */
@Composable
private fun ElegantClock(th: Th, time: String, date: String) {
    th.TimeText(time, th.style(58f, w = FontWeight.Normal, fam = FontFamily.Serif).copy(letterSpacing = (-0.5).sp))
    if (th.showDate) {
        Box(Modifier.padding(vertical = th.dp(6f)).width(th.dp(56f)).height(1.dp).background(th.accent))
        BasicText(
            date.uppercase(Locale.getDefault()),
            style = th.style(14f, th.dim(0.9f), FontWeight.Medium, true, FontFamily.SansSerif).copy(letterSpacing = 4.sp),
        )
    }
}

/** Small static preview (always 12:51) for the tiles of the Clock page in Control Center. */
@Composable
internal fun ClockMini(style: Int, color: Color) {
    when (style) {
        ClockStyle.STACKED -> Column {
            BasicText("12", style = txt(color, 20.sp, FontWeight.Bold).copy(lineHeight = 20.sp))
            BasicText("51", style = txt(color.copy(alpha = 0.65f), 20.sp, FontWeight.Bold).copy(lineHeight = 20.sp))
        }
        ClockStyle.ANALOG -> AnalogFace(0.85f, 51f, Modifier.size(46.dp), color)
        ClockStyle.NUMERALS -> AnalogFace(0.85f, 51f, Modifier.size(48.dp), color, numerals = true)
        ClockStyle.PILL -> BasicText(
            "12:51",
            Modifier.background(color.copy(alpha = 0.18f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
            style = txt(color, 16.sp, FontWeight.Bold),
        )
        ClockStyle.FLIP -> Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            "12:51".forEach { ch ->
                if (ch == ':') BasicText(":", style = txt(color, 15.sp, FontWeight.Bold))
                else BasicText(
                    ch.toString(),
                    Modifier.background(color.copy(alpha = 0.18f), RoundedCornerShape(4.dp)).padding(horizontal = 3.dp, vertical = 1.dp),
                    style = txt(color, 15.sp, FontWeight.Bold),
                )
            }
        }
        ClockStyle.DIGITAL -> BasicText(
            "12:51",
            Modifier.background(color.copy(alpha = 0.18f), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
            style = txt(color, 16.sp, FontWeight.Bold).copy(fontFamily = FontFamily.Monospace),
        )
        ClockStyle.WORDS -> Column {
            BasicText("Twelve", style = txt(color, 14.sp, FontWeight.Bold).copy(lineHeight = 15.sp))
            BasicText("Fifty-one", style = txt(color.copy(alpha = 0.65f), 14.sp, FontWeight.Bold).copy(lineHeight = 15.sp))
        }
        ClockStyle.RINGS -> StaticCanvas(Modifier.size(44.dp), key = color) {
            val sw = size.minDimension * 0.11f
            fun ring(inset: Float, progress: Float, alpha: Float) {
                val d = size.minDimension - inset * 2f - sw
                val tl = Offset(inset + sw / 2f, inset + sw / 2f)
                drawArc(color.copy(alpha = 0.2f), 0f, 360f, false, tl, Size(d, d), style = Stroke(sw))
                drawArc(color.copy(alpha = alpha), -90f, 360f * progress, false, tl, Size(d, d), style = Stroke(sw, cap = StrokeCap.Round))
            }
            ring(0f, 0.85f, 0.65f)
            ring(sw * 1.5f, 0.07f, 1f)
        }
        ClockStyle.CALENDAR -> Column(
            Modifier.background(color.copy(alpha = 0.18f), RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BasicText("DEC", style = txt(color.copy(alpha = 0.7f), 8.sp, FontWeight.Bold))
            BasicText("20", style = txt(color, 18.sp, FontWeight.Bold).copy(lineHeight = 19.sp))
        }
        ClockStyle.NEON -> BasicText(
            "12:51",
            style = txt(color, 20.sp, FontWeight.Bold).copy(
                fontFamily = FontFamily.Monospace,
                shadow = Shadow(color.copy(alpha = 0.9f), Offset.Zero, 14f),
            ),
        )
        ClockStyle.ELEGANT -> BasicText("12:51", style = txt(color, 24.sp, FontWeight.Normal).copy(fontFamily = FontFamily.Serif))
        else -> BasicText("12:51", style = txt(color, 26.sp, FontWeight.Bold))
    }
}
