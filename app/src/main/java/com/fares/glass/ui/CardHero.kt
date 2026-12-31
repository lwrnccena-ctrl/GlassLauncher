package com.fares.glass.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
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
internal object HeroPictures {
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

/** A quick start and a soft stop, shared with the card row that leaves while Overview opens. */
internal val OverviewCurve = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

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
        if (movie != null) {
            MovieDetails(movie, AppPicker.expanded, fade)
        } else {
            // Other rows: the name sits at the top left, in the same place as a For you title.
            Box(Modifier.padding(start = Metrics.RowStart, top = 36.dp).width(600.dp).height(104.dp)) {
                Column(Modifier.align(androidx.compose.ui.Alignment.BottomStart).then(fade)) {
                    BasicText(shown.label, style = text(36, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    BasicText(shown.source, style = text(16))
                }
            }
        }
    }
}

/** Logo, badges and synopsis of one title: on the selected card, and on the movie wallpaper. */
@Composable
internal fun MovieDetails(movie: ForYou.Movie, open: Boolean, modifier: Modifier) {
    // Kept with its path, so one title's logo is never shown for the next.
    val logo by produceState<Pair<String, ImageBitmap?>?>(null, movie?.logo) {
        val from = movie?.logo.orEmpty()
        value = if (from.isEmpty()) null else from to withContext(Dispatchers.IO) { loadLogo(from) }
    }
            Column(Modifier.padding(start = Metrics.RowStart, top = 36.dp).width(470.dp).then(modifier)) {
                val ready = logo?.takeIf { it.first == movie.logo }
                val image = ready?.second
                // Every block has a fixed height, so the details stay put from title to title.
                Box(Modifier.width(470.dp).height(104.dp), contentAlignment = androidx.compose.ui.Alignment.BottomStart) {
                    if (image != null) Image(image, movie.title, Modifier.width(340.dp).height(104.dp),
                        contentScale = ContentScale.Fit, alignment = androidx.compose.ui.Alignment.BottomStart)
                    else if (movie.logo.isEmpty() || ready != null)
                        BasicText(movie.title, style = text(34, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                val studio by produceState<Pair<String, ImageBitmap?>?>(null, movie.studio) {
                    value = if (movie.studio.isEmpty()) null else movie.studio to withContext(Dispatchers.IO) { loadLogo(movie.studio) }
                }
                Row(Modifier.padding(top = 6.dp).height(24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    val chip = androidx.compose.foundation.shape.RoundedCornerShape(5.dp)
                    @Composable fun badge(words: String, fill: Color, ink: Color = Color.White) {
                        if (words.isNotEmpty()) BasicText(words, Modifier.background(fill, chip).padding(horizontal = 8.dp, vertical = 2.dp),
                            style = text(13, FontWeight.Bold, ink))
                    }
                    if (movie.rating.isNotEmpty()) badge("TMDB " + movie.rating, Color(0xFF0D253F), Color(0xFF90CEA1))
                    badge(movie.age, Color(0x66000000))
                    badge(movie.kind, Color(0x33FFFFFF))
                    badge(movie.status, Color(0xFFB3261E))
                    // On white, because many studio logos are black.
                    studio?.takeIf { it.first == movie.studio }?.second?.let {
                        Image(it, null, Modifier.width(64.dp).height(24.dp).background(Color.White, chip).padding(horizontal = 6.dp, vertical = 3.dp),
                            contentScale = ContentScale.Fit)
                    }
                }
                BasicText(listOf(movie.date, movie.length, movie.genres).filter { it.isNotEmpty() }.joinToString("  \u00b7  "),
                    Modifier.padding(top = 6.dp).height(22.dp), style = text(15), maxLines = 1, overflow = TextOverflow.Ellipsis)
                // Overview opens up right here: the rest of the synopsis, then the director and the cast.
                val more by animateFloatAsState(if (open) 1f else 0f, tween(550, easing = OverviewCurve), label = "overview")
                BasicText(movie.overview, Modifier.padding(top = 8.dp).animateContentSize(tween(550, easing = OverviewCurve)).heightIn(min = 66.dp),
                    style = text(14), maxLines = if (open) 10 else 3, overflow = TextOverflow.Ellipsis)
                if (more > 0.001f) Column(Modifier.graphicsLayer { alpha = more; translationY = (1f - more) * 16.dp.toPx() }) {
                    fun line(label: String, value: String) = buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("$label  ") }
                        append(value)
                    }
                    if (movie.director.isNotEmpty()) BasicText(line("Director", movie.director), Modifier.padding(top = 12.dp), style = text(14))
                    val names = movie.cast.split("\n").map { it.substringBefore('\t').substringBefore(" as ") }
                        .filter { it.isNotBlank() }.joinToString(", ")
                    if (names.isNotEmpty()) BasicText(line("Cast", names), Modifier.padding(top = 6.dp), style = text(14).copy(lineHeight = 21.sp))
                }
            }
}
