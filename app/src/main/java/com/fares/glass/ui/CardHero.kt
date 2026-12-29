package com.fares.glass.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL
import java.security.MessageDigest

/** The focused card's picture, full screen. Pictures are kept in memory and on disk for the day. */
private object HeroPictures {
    val memory = object : android.util.LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 2
    }

    fun load(c: Context, path: String): ImageBitmap? = runCatching {
        val uri = Uri.parse(path)
        val bytes = if (uri.scheme == "file") {
            File(uri.path!!).readBytes()
        } else {
            val folder = File(c.filesDir, "hero").apply { mkdirs() }
            val name = MessageDigest.getInstance("SHA-1").digest(path.toByteArray()).joinToString("") { "%02x".format(it) }
            val file = File(folder, name)
            val day = 86_400_000L
            val zone = java.util.TimeZone.getDefault()
            fun dayOf(t: Long) = (t + zone.getOffset(t)) / day
            val today = dayOf(System.currentTimeMillis())
            if (file.exists() && dayOf(file.lastModified()) == today) file.readBytes() else {
                folder.listFiles()?.filter { dayOf(it.lastModified()) < today - 1 }?.forEach { it.delete() }
                runCatching {
                    val data = if (uri.scheme?.startsWith("http") == true) {
                        val link = URL(path).openConnection()
                        link.connectTimeout = 10_000
                        link.readTimeout = 20_000
                        link.getInputStream().use { it.readBytes() }
                    } else c.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                    file.writeBytes(data)
                    data
                }.getOrElse { file.readBytes() }
            }
        }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        var sample = 1
        while (o.outWidth / (sample * 2) >= 1280) sample *= 2
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        })?.also { it.prepareToDraw() }?.asImageBitmap()
    }.getOrNull()
}

private fun loadLogo(path: String): ImageBitmap? = runCatching {
    BitmapFactory.decodeFile(Uri.parse(path).path)?.also { it.prepareToDraw() }?.asImageBitmap()
}.getOrNull()

private fun text(size: Int, weight: FontWeight = FontWeight.Normal, color: Color = Color.White) =
    TextStyle(color, size.sp, weight, fontFamily = Typo.family, shadow = Shadow(Color.Black, blurRadius = 8f))

@Composable
fun CardHero(mix: State<Float>) {
    val context = LocalContext.current.applicationContext
    val card = MediaRows.focusedCard
    // Kept while fading out after leaving the cards.
    var last by remember { mutableStateOf<MediaRows.Card?>(null) }
    if (card != null) last = card
    val visible by remember { derivedStateOf { mix.value > 0.001f } }
    val shown = card ?: last.takeIf { visible } ?: return
    // Live TV channels only have logos, so the wallpaper stays for them.
    val path = shown.art.takeIf { shown.channel == null }

    val picture by produceState<Pair<String, ImageBitmap>?>(null, path) {
        if (path == null) { value = null; return@produceState }
        var image = HeroPictures.memory.get(path)
        if (image == null) {
            delay(120) // Don't decode every card that is only scrolled past.
            image = withContext(Dispatchers.IO) { HeroPictures.load(context, path) }
            image?.let { HeroPictures.memory.put(path, it) }
        }
        value = image?.let { path to it }
    }

    // The picture comes in as soon as a card is selected; the app rows leave a moment later.
    val entered = remember { Animatable(0f) }
    val inCards = card != null
    LaunchedEffect(inCards) { entered.animateTo(if (inCards) 1f else 0f, tween(if (inCards) 450 else 300)) }

    Box(Modifier.fillMaxSize().graphicsLayer { alpha = entered.value }) {
        Crossfade(picture, animationSpec = tween(550, easing = FastOutSlowInEasing), label = "hero") { p ->
            if (p != null) {
                val zoom = remember { Animatable(1.07f) }
                LaunchedEffect(Unit) { zoom.animateTo(1f, tween(1400, easing = LinearOutSlowInEasing)) }
                Image(p.second, null, Modifier.fillMaxSize().graphicsLayer { scaleX = zoom.value; scaleY = zoom.value },
                    contentScale = ContentScale.Crop)
            }
        }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.72f), 0.65f to Color.Transparent)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f))))

        val words = remember { Animatable(0f) }
        LaunchedEffect(shown.title, shown.movie?.id) {
            words.snapTo(0f)
            delay(if (mix.value < 0.99f) 350L else 80L)
            words.animateTo(1f, tween(350))
        }
        val fade = Modifier.graphicsLayer { alpha = words.value * mix.value; translationY = (1f - words.value) * 14.dp.toPx() }
        val movie = shown.movie
        // Kept with its path, so one title's logo is never shown for the next.
        val logo by produceState<Pair<String, ImageBitmap?>?>(null, movie?.logo) {
            val from = movie?.logo.orEmpty()
            value = if (from.isEmpty()) null else from to withContext(Dispatchers.IO) { loadLogo(from) }
        }
        if (movie != null) {
            Column(Modifier.padding(start = Metrics.RowStart, top = 36.dp).width(470.dp).then(fade)) {
                val ready = logo?.takeIf { it.first == movie.logo }
                val image = ready?.second
                // Every block has a fixed height, so the details stay put from title to title.
                Box(Modifier.width(470.dp).height(104.dp), contentAlignment = androidx.compose.ui.Alignment.BottomStart) {
                    if (image != null) Image(image, movie.title, Modifier.width(340.dp).height(104.dp),
                        contentScale = ContentScale.Fit, alignment = androidx.compose.ui.Alignment.BottomStart)
                    else if (movie.logo.isEmpty() || ready != null)
                        BasicText(movie.title, style = text(34, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Row(Modifier.padding(top = 6.dp).height(24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    if (movie.rating.isNotEmpty()) BasicText("TMDB " + movie.rating,
                        Modifier.background(Color(0xFF0D253F), androidx.compose.foundation.shape.RoundedCornerShape(5.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp), style = text(13, FontWeight.Bold, Color(0xFF90CEA1)))
                    if (movie.date.isNotEmpty()) BasicText(movie.date, style = text(16))
                    if (movie.length.isNotEmpty()) BasicText(movie.length, style = text(16))
                }
                BasicText(movie.genres, Modifier.padding(top = 6.dp).height(22.dp), style = text(15), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(movie.overview, Modifier.padding(top = 8.dp).height(66.dp), style = text(14), maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        } else {
            // Other rows: the name at the bottom left, just above the card row.
            Box(Modifier.fillMaxSize().padding(start = Metrics.RowStart, bottom = Metrics.TileH + 112.dp)) {
                Column(Modifier.align(androidx.compose.ui.Alignment.BottomStart).width(600.dp).then(fade)) {
                    BasicText(shown.title, style = text(36, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    BasicText(shown.source, style = text(16))
                }
            }
        }
    }
}
