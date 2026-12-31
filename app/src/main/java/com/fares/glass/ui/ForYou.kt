package com.fares.glass.ui

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.widget.EditText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Random
import java.util.concurrent.Executors

/** The "Top Movies" and "Trending Anime" rows, from TMDB. Lists and pictures are saved on disk, replaced once a day. */
object ForYou {
    class Movie(
        val id: String, val title: String, val rating: String, val date: String,
        val length: String, val genres: String, val overview: String, val art: String,
        /** The title as a transparent PNG; empty when TMDB has none. */
        val logo: String,
        val director: String = "", val cast: String = "",
        val age: String = "", val status: String = "", val studio: String = "",
    ) {
        val kind get() = if (id.startsWith("tv/")) "Series" else "Movie"
    }

    private const val LIST = "list.json"
    private const val ANIME = "anime.json"
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    var movies by mutableStateOf(listOf<Movie>()); private set
    var anime by mutableStateOf(listOf<Movie>()); private set
    var hasKey by mutableStateOf(false); private set
    @Volatile private var busy = false
    /** True while the Refresh card is fetching new titles. */
    var refreshing by mutableStateOf(false); private set
    private var lastSeeds = listOf<String>()
    private var lastMax = 10
    private var triedAt = 0L

    private fun prefs(c: Context) = c.getSharedPreferences("for_you", Context.MODE_PRIVATE)
    private fun dir(c: Context) = File(c.filesDir, "foryou").apply { mkdirs() }
    private fun today() = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())

    fun editKey(c: Context) {
        val input = EditText(c).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setSingleLine()
            setText(prefs(c).getString("key", ""))
        }
        android.app.AlertDialog.Builder(c, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("TMDB API key (empty turns the movie and anime rows off)")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                prefs(c).edit().putString("key", input.text.toString().trim()).remove("day_badge").apply()
                triedAt = 0L
                hasKey = input.text.isNotBlank()
                if (!hasKey) { movies = emptyList(); anime = emptyList(); HeroWallpaper.off(c) }
                (c as? Activity)?.let { MediaRows.load(it) }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /** Reads the saved lists, for the movie wallpaper before the rows have loaded them. */
    fun restore(c: Context) {
        if (movies.isEmpty()) movies = read(c.applicationContext)
        if (anime.isEmpty()) anime = read(c.applicationContext, ANIME)
    }

    /** The Refresh card: fetch now and put titles that are not on screen first. */
    fun refresh(c: Context, done: (Boolean) -> Unit) {
        val app = c.applicationContext
        val key = prefs(app).getString("key", "").orEmpty()
        if (key.isEmpty() || busy) return
        busy = true
        refreshing = true
        val seeds = lastSeeds
        val max = lastMax
        io.execute {
            val saved = read(app)
            val savedAnime = read(app, ANIME)
            val seed = System.currentTimeMillis()
            val list = runCatching { fetch(app, key, seeds, max, seed, saved.map { it.id }.toSet()) }.getOrDefault(emptyList())
            val shows = runCatching { fetchAnime(app, key, max, savedAnime.map { it.id }.toSet()) }.getOrDefault(emptyList())
            val ok = list.isNotEmpty() || shows.isNotEmpty()
            if (ok) {
                val newMovies = list.ifEmpty { saved }
                val newAnime = shows.ifEmpty { savedAnime }
                write(app, newMovies)
                write(app, newAnime, ANIME)
                clean(app, newMovies + newAnime)
                main.post { if (hasKey) { movies = newMovies; anime = newAnime } }
            }
            busy = false
            main.post { refreshing = false; done(ok) }
        }
    }

    /** Cheap to call often: it only goes online when the day has changed. */
    fun load(c: Context, seeds: List<String>, max: Int, done: () -> Unit) {
        val app = c.applicationContext
        val p = prefs(app)
        val key = p.getString("key", "").orEmpty()
        hasKey = key.isNotEmpty()
        if (key.isEmpty()) return
        lastSeeds = seeds
        lastMax = max
        val day = today()
        val fresh = p.getString("day_badge", "") == day
        val now = android.os.SystemClock.elapsedRealtime()
        if (busy || (fresh && movies.isNotEmpty() && anime.isNotEmpty())) return
        busy = true
        io.execute {
            // Yesterday's row shows right away (and stays if there is no internet).
            val saved = read(app)
            val savedAnime = read(app, ANIME)
            if (saved.isNotEmpty() || savedAnime.isNotEmpty()) main.post {
                if (movies.isEmpty() && anime.isEmpty()) { movies = saved; anime = savedAnime; done() }
            }
            if (!(fresh && saved.isNotEmpty() && savedAnime.isNotEmpty()) && (triedAt == 0L || now - triedAt > 10 * 60_000)) {
                triedAt = now
                val list = runCatching { fetch(app, key, seeds, max, day.toLong(), saved.map { it.id }.toSet()) }.getOrDefault(emptyList())
                val shows = runCatching { fetchAnime(app, key, max) }.getOrDefault(emptyList())
                if (list.isNotEmpty() || shows.isNotEmpty()) {
                    // A list that failed keeps yesterday's titles.
                    val newMovies = list.ifEmpty { saved }
                    val newAnime = shows.ifEmpty { savedAnime }
                    write(app, newMovies)
                    write(app, newAnime, ANIME)
                    clean(app, newMovies + newAnime)
                    if (list.isNotEmpty() && shows.isNotEmpty()) p.edit().putString("day_badge", day).apply()
                    main.post { if (hasKey) { movies = newMovies; anime = newAnime; done() } }
                }
            }
            busy = false
        }
    }

    private fun get(key: String, path: String): JSONObject {
        // A long key is a "read access token" and goes in a header; a short one goes in the address.
        val bearer = key.length > 40
        var url = "https://api.themoviedb.org/3/$path"
        if (!bearer) url += (if ('?' in url) "&" else "?") + "api_key=" + URLEncoder.encode(key, "UTF-8")
        val link = URL(url).openConnection() as HttpURLConnection
        link.connectTimeout = 10_000
        link.readTimeout = 15_000
        if (bearer) link.setRequestProperty("Authorization", "Bearer $key")
        try {
            return JSONObject(link.inputStream.bufferedReader().use { it.readText() })
        } finally {
            link.disconnect()
        }
    }

    private fun JSONObject.items(name: String = "results"): List<JSONObject> =
        optJSONArray(name)?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()

    /** (type, id) pairs: titles like the ones in Continue watching, then this week's trending ones. */
    private fun fetch(c: Context, key: String, seeds: List<String>, max: Int, seed: Long, old: Set<String>): List<Movie> {
        val random = Random(seed)
        val like = LinkedHashSet<String>()
        for (title in seeds.take(4)) runCatching {
            val hit = get(key, "search/multi?include_adult=false&query=" + URLEncoder.encode(title, "UTF-8"))
                .items().firstOrNull { it.optString("media_type") in listOf("movie", "tv") } ?: return@runCatching
            val type = hit.getString("media_type")
            get(key, "$type/${hit.getInt("id")}/recommendations").items()
                .forEach { like.add("$type/${it.getInt("id")}") }
        }
        val trending = get(key, "trending/all/week").items()
            .filter { it.optString("media_type") in listOf("movie", "tv") }
            .map { "${it.getString("media_type")}/${it.getInt("id")}" }
        val pool = like.toList().shuffled(random) + trending.filter { it !in like }.shuffled(random)
        // Titles that were not shown last time come first, so the row changes every day.
        val ordered = pool.sortedBy { if (it in old) 1 else 0 }
        return details(c, key, ordered, max, trending)
    }

    /** This week's trending Japanese animation, topped up with the most popular when there are too few. */
    private fun fetchAnime(c: Context, key: String, max: Int, old: Set<String> = emptySet()): List<Movie> {
        fun JSONObject.isAnime() = optString("original_language") == "ja" &&
            optJSONArray("genre_ids")?.let { a -> (0 until a.length()).any { a.optInt(it) == 16 } } == true
        val trending = (1..5).flatMap { page ->
            runCatching { get(key, "trending/tv/week?page=$page").items() }.getOrDefault(emptyList())
        }.filter { it.isAnime() }.map { "tv/${it.getInt("id")}" }.distinct()
        val popular = if (old.isEmpty() && trending.size >= max) emptyList() else
            get(key, "discover/tv?include_adult=false&with_genres=16&with_original_language=ja&sort_by=popularity.desc")
                .items().map { "tv/${it.getInt("id")}" }
        return details(c, key, (trending + popular).distinct().sortedBy { if (it in old) 1 else 0 }, max, trending)
    }

    private fun details(c: Context, key: String, ordered: List<String>, max: Int, trending: List<String>): List<Movie> {
        val out = ArrayList<Movie>()
        for (id in ordered) {
            if (out.size >= max) break
            runCatching {
                val d = get(key, "$id?append_to_response=images,credits,release_dates,content_ratings&include_image_language=en,null")
                val backdrop = d.optString("backdrop_path")
                if (backdrop.isEmpty() || backdrop == "null") return@runCatching
                val file = File(dir(c), backdrop.trim('/'))
                if (!file.exists()) {
                    val part = File(file.path + ".part")
                    val link = URL("https://image.tmdb.org/t/p/w1280$backdrop").openConnection()
                    link.connectTimeout = 10_000
                    link.readTimeout = 20_000
                    link.getInputStream().use { input -> part.outputStream().use { input.copyTo(it) } }
                    if (!part.renameTo(file)) return@runCatching
                }
                // The best voted logo, English first. Only PNG: Android can't draw TMDB's SVG ones directly.
                val logoPath = d.optJSONObject("images")?.items("logos").orEmpty()
                    .filter { it.optString("file_path").endsWith(".png") }
                    .sortedWith(compareByDescending<JSONObject> { it.optString("iso_639_1") == "en" }
                        .thenByDescending { it.optDouble("vote_average", 0.0) })
                    .firstOrNull()?.optString("file_path").orEmpty()
                val logo = if (logoPath.isEmpty()) "" else runCatching {
                    val png = File(dir(c), "logo_" + logoPath.trim('/'))
                    if (!png.exists()) {
                        val part = File(png.path + ".part")
                        val link = URL("https://image.tmdb.org/t/p/w500$logoPath").openConnection()
                        link.connectTimeout = 10_000
                        link.readTimeout = 20_000
                        link.getInputStream().use { input -> part.outputStream().use { input.copyTo(it) } }
                        check(part.renameTo(png))
                    }
                    Uri.fromFile(png).toString()
                }.getOrDefault("")
                val date = d.optString("release_date").ifEmpty { d.optString("first_air_date") }
                val shown = runCatching {
                    SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
                        .format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date)!!)
                }.getOrDefault("")
                val minutes = d.optInt("runtime")
                val seasons = d.optInt("number_of_seasons")
                val length = when {
                    minutes > 0 -> (if (minutes >= 60) "${minutes / 60}h " else "") + "${minutes % 60}m"
                    seasons > 0 -> if (seasons == 1) "1 season" else "$seasons seasons"
                    else -> ""
                }
                val score = d.optDouble("vote_average", 0.0)
                out.add(Movie(
                    id, d.optString("title").ifEmpty { d.optString("name") },
                    if (score > 0) String.format(Locale.US, "%.1f", score) else "",
                    shown, length, d.items("genres").take(3).joinToString(", ") { it.optString("name") },
                    d.optString("overview"), Uri.fromFile(file).toString(), logo,
                    // Films list a director; series list their creators.
                    (d.optJSONObject("credits")?.items("crew").orEmpty().filter { it.optString("job") == "Director" } +
                        d.items("created_by")).joinToString(", ") { it.optString("name") },
                    d.optJSONObject("credits")?.items("cast").orEmpty().take(8).joinToString("\n") {
                        // One person per line: the name and role, a tab, then the saved photo (empty if none).
                        it.optString("name") + it.optString("character").let { r -> if (r.isEmpty()) "" else " as $r" } +
                            "\t" + face(c, it.optString("profile_path"))
                    },
                    age(d),
                    when {
                        date >= SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(System.currentTimeMillis() - 60L * 86_400_000)) &&
                            date <= SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) -> "New"
                        id in trending -> "Trending"
                        score >= 7.5 && d.optInt("vote_count") >= 500 -> "Top Rated"
                        else -> ""
                    },
                    // A series shows its network, a film its studio.
                    (d.items("networks") + d.items("production_companies")).map { it.optString("logo_path") }
                        .firstOrNull { it.endsWith(".png") }?.let { face(c, it, "w154") }.orEmpty(),
                ))
                Unit
            }
        }
        return out
    }

    /** Removes pictures that neither row uses, only after both lists are saved. */
    private fun clean(c: Context, all: List<Movie>) {
        val keep = all.flatMap { m -> listOf(m.art, m.logo, m.studio) + m.cast.split("\n").map { it.substringAfter('\t', "") } }
            .map { Uri.parse(it).lastPathSegment }.toSet() + LIST + ANIME
        dir(c).listFiles()?.filter { it.name !in keep }?.forEach { it.delete() }
    }

    /** The age rating in the device's country, else the US one. */
    private fun age(d: JSONObject): String {
        val countries = listOf(Locale.getDefault().country, "US")
        val films = d.optJSONObject("release_dates")?.items().orEmpty()
        val shows = d.optJSONObject("content_ratings")?.items().orEmpty()
        return countries.firstNotNullOfOrNull { country ->
            (films.firstOrNull { it.optString("iso_3166_1") == country }?.items("release_dates")?.map { it.optString("certification") }.orEmpty() +
                shows.filter { it.optString("iso_3166_1") == country }.map { it.optString("rating") })
                .firstOrNull { it.isNotEmpty() }
        }.orEmpty()
    }

    private fun face(c: Context, path: String, size: String = "w185"): String = if (!path.startsWith("/")) "" else runCatching {
        val file = File(dir(c), "face_" + path.trim('/'))
        if (!file.exists()) {
            val part = File(file.path + ".part")
            val link = URL("https://image.tmdb.org/t/p/$size$path").openConnection()
            link.connectTimeout = 10_000
            link.readTimeout = 20_000
            link.getInputStream().use { input -> part.outputStream().use { input.copyTo(it) } }
            check(part.renameTo(file))
        }
        Uri.fromFile(file).toString()
    }.getOrDefault("")

    private fun write(c: Context, list: List<Movie>, name: String = LIST) = runCatching {
        val a = JSONArray()
        list.forEach {
            a.put(JSONObject().put("id", it.id).put("title", it.title).put("rating", it.rating).put("date", it.date)
                .put("length", it.length).put("genres", it.genres).put("overview", it.overview).put("art", it.art).put("logo", it.logo)
                .put("director", it.director).put("cast", it.cast)
                .put("age", it.age).put("status", it.status).put("studio", it.studio))
        }
        File(dir(c), name).writeText(a.toString())
    }

    private fun read(c: Context, name: String = LIST): List<Movie> = runCatching {
        val a = JSONArray(File(dir(c), name).readText())
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Movie(o.getString("id"), o.getString("title"), o.getString("rating"), o.getString("date"),
                o.getString("length"), o.getString("genres"), o.getString("overview"), o.getString("art"), o.optString("logo"), o.optString("director"), o.optString("cast"),
                o.optString("age"), o.optString("status"), o.optString("studio"))
        }
    }.getOrDefault(emptyList())
}
