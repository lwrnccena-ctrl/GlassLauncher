package com.fares.glass.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Rounded, iOS-style icons for the Control Center. All on a 24 x 24 grid and tinted where drawn. */
internal object IosIcons {
    private class Part(val d: String, val stroke: Float = 0f)

    private fun line(d: String, w: Float = 2.2f) = Part(d, w)
    private fun fill(d: String) = Part(d)
    private fun circle(x: Float, y: Float, r: Float) = "M ${x - r} $y a $r $r 0 1 0 ${2 * r} 0 a $r $r 0 1 0 ${-2 * r} 0 Z"
    private fun box(x: Float, y: Float, w: Float, h: Float, r: Float) =
        "M ${x + r} $y h ${w - 2 * r} a $r $r 0 0 1 $r $r v ${h - 2 * r} a $r $r 0 0 1 ${-r} $r " +
            "h ${-(w - 2 * r)} a $r $r 0 0 1 ${-r} ${-r} v ${-(h - 2 * r)} a $r $r 0 0 1 $r ${-r} Z"

    private fun icon(name: String, vararg parts: Part): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        parts.forEach {
            b.addPath(
                addPathNodes(it.d),
                fill = if (it.stroke == 0f) SolidColor(Color.White) else null,
                stroke = if (it.stroke > 0f) SolidColor(Color.White) else null,
                strokeLineWidth = it.stroke, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            )
        }
        return b.build()
    }

    val Wifi = icon("wifi", line("M3 9.5a13 13 0 0 1 18 0"), line("M6.5 13.5a8 8 0 0 1 11 0"), fill("M12 19.5l-3-3.2a4.3 4.3 0 0 1 6 0z"))
    val WifiOff = icon("wifiOff", line("M3 9.5a13 13 0 0 1 18 0"), line("M6.5 13.5a8 8 0 0 1 11 0"), fill("M12 19.5l-3-3.2a4.3 4.3 0 0 1 6 0z"), line("M4 3l16 18"))
    val Bluetooth = icon("bluetooth", line("M7 7.5l10 9-5 4.5V3l5 4.5-10 9"))
    val Cast = icon("cast", line("M7 17H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2h-2"), fill("M12 14l6 7H6z"))
    val Eye = icon("eye", line("M2 12s3.6-6.5 10-6.5S22 12 22 12s-3.6 6.5-10 6.5S2 12 2 12z"), fill(circle(12f, 12f, 3.2f)))
    val Sun = icon("sun", fill(circle(12f, 12f, 5f)), line("M12 2v2M12 20v2M2 12h2M20 12h2M5 5l1.4 1.4M17.6 17.6L19 19M19 5l-1.4 1.4M6.4 17.6L5 19"))
    val Speaker = icon("speaker", fill("M3 9h3.5L12 4v16l-5.5-5H3z"), line("M15.5 8.5a5 5 0 0 1 0 7M18.5 5.5a9.5 9.5 0 0 1 0 13"))
    val SpeakerOff = icon("speakerOff", fill("M3 9h3.5L12 4v16l-5.5-5H3z"), line("M16 9l5 6M21 9l-5 6"))
    val Dim = icon("dim", line(circle(12f, 12f, 9f)), fill("M12 6a6 6 0 0 1 0 12z"))
    val Screenshot = icon("shot", line("M3 8V6a3 3 0 0 1 3-3h2M16 3h2a3 3 0 0 1 3 3v2M21 16v2a3 3 0 0 1-3 3h-2M8 21H6a3 3 0 0 1-3-3v-2"), fill(circle(12f, 12f, 4f)))
    val Moon = icon("moon", fill("M20.5 14.5A9 9 0 0 1 9.5 3.5a9 9 0 1 0 11 11z"))
    val Power = icon("power", line("M12 3v8M7 6a8.5 8.5 0 1 0 10 0"))
    val Tv = icon("tv", fill(box(2f, 4f, 20f, 13f, 3f)), line("M8 21h8"))
    val Sliders = icon("sliders", line("M3 7h9M18 7h3M3 17h3M12 17h9"), line(circle(15f, 7f, 2.8f)), line(circle(9f, 17f, 2.8f)))
    val Grid = icon("grid", fill(box(3f, 3f, 8f, 8f, 2.5f)), fill(box(13f, 3f, 8f, 8f, 2.5f)), fill(box(3f, 13f, 8f, 8f, 2.5f)), fill(box(13f, 13f, 8f, 8f, 2.5f)))
    val Accessibility = icon("access", line(circle(12f, 12f, 10f), 1.8f), fill(circle(12f, 7f, 1.8f)), line("M7 10l5 1 5-1M12 11v3l-2.5 4.5M12 14l2.5 4.5", 1.8f))
    val Gear = icon("gear", line(circle(12f, 12f, 6.5f), 3f), line("M12 2v3M12 19v3M2 12h3M19 12h3M5 5l2 2M17 17l2 2M19 5l-2 2M7 17l-2 2", 2.8f), fill(circle(12f, 12f, 2f)))
}
