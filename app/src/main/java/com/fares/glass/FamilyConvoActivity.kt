package com.fares.glass

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import com.fares.glass.ui.Typo
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/** The Family chat tile: signs in on first use, then shows the conversation. */
class FamilyConvoActivity : Activity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(newBase.tvScaled())
    }

    private val green = Color.rgb(31, 143, 63)
    private val blue = Color.rgb(10, 111, 224)
    private val ink = Color.WHITE
    private val muted = Color.rgb(185, 189, 211)
    private val paper = Color.rgb(16, 19, 34)
    private val grey = Color.rgb(44, 49, 77)
    /** Your imported font, or the system one. */
    private val face by lazy {
        runCatching { Typo.imported(this).takeIf { it.exists() }?.let { Typeface.createFromFile(it) } }.getOrNull()
            ?: Typeface.DEFAULT
    }
    private lateinit var root: FrameLayout
    private lateinit var talk: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var older: Button
    private var next: String? = null
    private lateinit var gallery: LinearLayout
    private val shared = ArrayList<FamilyChat.Line>()
    private var loading = false
    private val seen = HashSet<String>()

    private fun px(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun label(value: String, size: Float, color: Int = ink) = TextView(this).apply {
        text = value
        typeface = face
        textSize = size
        setTextColor(color)
    }

    private fun shape(color: Int, ring: Boolean = false) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = px(20).toFloat()
        if (ring) setStroke(px(3), if (color == blue) ink else blue)
    }

    private fun focusable(color: Int) = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), shape(color, true))
        addState(intArrayOf(), shape(color))
    }

    private fun button(title: String, color: Int, action: () -> Unit) = Button(this).apply {
        text = title
        typeface = face
        isAllCaps = false
        setTextColor(Color.WHITE)
        background = focusable(color)
        setOnClickListener { action() }
    }

    private fun field(hintText: String, type: Int) = EditText(this).apply {
        hint = hintText
        inputType = type
        typeface = face
        isSingleLine = true
        textSize = 16f
        setTextColor(ink)
        setHintTextColor(muted)
        background = focusable(grey)
        setPadding(px(18), px(10), px(18), px(10))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = FrameLayout(this).apply { setBackgroundColor(paper) }
        setContentView(root)
        // The area beside a narrow TV keyboard shows the window, not the page: paint it too.
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(paper))
        if (FamilyChat.prefs(this).getString("token", null) == null) signIn() else chat()
    }

    override fun onStart() {
        super.onStart()
        FamilyChat.live = { m ->
            runOnUiThread {
                if (!isDestroyed && ::talk.isInitialized) {
                    add(FamilyChat.Line(m.id, m.name, m.text, m.mine, m.voice, System.currentTimeMillis(), m.media))
                    toBottom()
                }
            }
        }
        FamilyChat.start(this)
    }

    override fun onStop() {
        FamilyChat.live = null
        super.onStop()
    }

    override fun onDestroy() {
        FamilyVoice.stop()
        super.onDestroy()
    }

    private fun signIn() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, px(24), 0, px(24))
        }
        fun put(v: View, width: Int = px(360), height: Int = -2) =
            page.addView(v, LinearLayout.LayoutParams(width, height).apply { topMargin = px(8) })
        put(ImageView(this).apply { setImageResource(R.drawable.ic_family_chat) }, px(72), px(72))
        put(label("Family chat", 26f).apply { gravity = Gravity.CENTER })
        val status = label("Sign in with the TV's account", 14f, muted).apply { gravity = Gravity.CENTER }
        put(status)
        val server = field("Server", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        server.setText("matrix.org")
        val user = field("Username", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        val password = field("Password", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        put(server); put(user); put(password)
        var busy = false
        put(button("Sign in", green) {
            if (!busy) {
                busy = true
                status.text = "Signing in..."
                val s = server.text.toString()
                val u = user.text.toString()
                val p = password.text.toString()
                Thread {
                    val result = runCatching { FamilyChat.login(applicationContext, s, u, p) }
                    runOnUiThread {
                        busy = false
                        if (isDestroyed) return@runOnUiThread
                        result.fold({ chat() }, { status.text = "Didn't work: ${it.message}" })
                    }
                }.start()
            }
        })
        root.removeAllViews()
        root.addView(ScrollView(this).apply { isFillViewport = true; addView(page) })
        user.requestFocus()
    }

    private fun chat() {
        root.removeAllViews()
        val screen = LinearLayout(this).apply { setPadding(px(24), px(24), px(24), px(24)) }
        val side = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(18), px(18), px(18), px(18))
            background = GradientDrawable().apply { setColor(Color.rgb(29, 33, 54)); cornerRadius = px(28).toFloat() }
        }
        side.addView(label("Family", 28f))
        side.addView(label("Shared media", 14f, muted), LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(10) })
        shared.clear()
        gallery = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        side.addView(ScrollView(this).apply { isFocusable = false; addView(gallery) }, LinearLayout.LayoutParams(-1, 0, 1f))
        older = button("Older messages", grey) { load() }
        side.addView(older, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) })
        screen.addView(side, LinearLayout.LayoutParams(px(220), -1).apply { rightMargin = px(20) })
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        talk = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.BOTTOM }
        scroll = ScrollView(this).apply { isFillViewport = true; isFocusable = false; addView(talk) }
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val typed = field("Type a reply", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
        typed.imeOptions = EditorInfo.IME_ACTION_SEND
        fun send() {
            val text = typed.text.toString().trim()
            if (text.isEmpty()) return
            typed.setText("")
            val bubble = fly(typed, text)
            val app = applicationContext
            Thread {
                val result = runCatching { FamilyChat.reply(app, text) }
                runOnUiThread {
                    result.fold({ seen.add(it) }, {
                        bubble.text = "$text\nNot sent: ${it.message}"
                        bubble.background = focusable(Color.rgb(150, 50, 50))
                    })
                }
            }.start()
        }
        typed.setOnEditorActionListener { _, action, _ -> if (action == EditorInfo.IME_ACTION_SEND) send(); true }
        val bar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        bar.addView(typed, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = px(8) })
        bar.addView(button("\u2191", green) { send() }.apply {
            textSize = 22f
            minWidth = 0
            minimumWidth = 0
            setPadding(0, 0, 0, 0)
            contentDescription = "Send"
        }, LinearLayout.LayoutParams(px(48), px(48)))
        page.addView(bar, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) })
        screen.addView(page, LinearLayout.LayoutParams(0, -1, 1f))
        root.addView(screen)
        next = null
        seen.clear()
        load()
        typed.requestFocus()
    }

    /** The newest batch first; every later call adds the batch before it, keeping your place. */
    private fun load() {
        if (loading) return
        loading = true
        older.text = "Loading..."
        val from = next
        val app = applicationContext
        Thread {
            val result = runCatching { FamilyChat.page(app, from) }
            runOnUiThread {
                loading = false
                if (isDestroyed) return@runOnUiThread
                val got = result.getOrNull()
                if (got == null) {
                    older.text = "${result.exceptionOrNull()?.message ?: "Couldn't load"}. Press to try again"
                    return@runOnUiThread
                }
                val before = talk.height
                var at = 0
                for (line in got.first) if (add(line, at)) at++
                next = got.second
                older.text = "Older messages"
                older.visibility = if (next == null) View.GONE else View.VISIBLE
                talk.post {
                    if (from == null) scroll.scrollTo(0, talk.height) else scroll.scrollBy(0, talk.height - before)
                }
            }
        }.start()
    }

    private fun toBottom() = talk.post { scroll.smoothScrollTo(0, talk.height) }

    private fun bubble(text: String, mine: Boolean) = label(text, 16f).apply {
        setTextColor(if (mine) Color.WHITE else ink)
        maxWidth = px(440)
        setPadding(px(14), px(8), px(14), px(8))
        background = focusable(if (mine) blue else grey)
        isFocusable = true
    }

    /** The four newest photos and videos, two to a row. */
    private fun showShared() {
        gallery.removeAllViews()
        shared.sortedByDescending { it.time }.take(4).chunked(2).forEach { pair ->
            val row = LinearLayout(this)
            for (line in pair) {
                val media = line.media ?: continue
                val tile = ImageView(this).apply {
                    background = shape(grey)
                    clipToOutline = true
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    isFocusable = true
                    contentDescription = if (media.video) "Video" else "Photo"
                    setOnFocusChangeListener { v, has -> v.alpha = if (has) 1f else 0.75f }
                    alpha = 0.75f
                    setOnClickListener { open(media, line.name) }
                }
                val still = if (media.video) media.preview else media.url
                if (still != null) FamilyMedia.show(this, still, tile, px(160))
                row.addView(tile, LinearLayout.LayoutParams(px(88), px(76)).apply { rightMargin = px(8) })
            }
            gallery.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) })
        }
    }

    private fun open(media: FamilyChat.Media, name: String) = startActivity(
        if (media.video) Intent(this, FamilyPlayerActivity::class.java).putExtra("name", name).putExtra("media", media.url)
        else Intent(this, FamilyPhotoActivity::class.java).putExtra("media", media.url),
    )

    /** A photo or GIF in the chat; OK opens it. A video shows a play button; OK plays it. */
    private fun mediaBubble(media: FamilyChat.Media, name: String): View {
        val box = FrameLayout(this).apply {
            background = shape(grey)
            clipToOutline = true
            foreground = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_focused), GradientDrawable().apply {
                    cornerRadius = px(20).toFloat()
                    setStroke(px(4), Color.WHITE)
                })
            }
            minimumWidth = px(220)
            minimumHeight = px(140)
            isFocusable = true
        }
        val picture = ImageView(this).apply {
            adjustViewBounds = true
            maxWidth = px(320)
            maxHeight = px(220)
        }
        box.addView(picture, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        val still = if (media.video) media.preview else media.url
        if (still != null) FamilyMedia.show(this, still, picture, px(320)) {
            box.addView(label("Couldn't load", 13f, muted), FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        }
        if (media.video) box.addView(label("\u25B6", 34f, Color.WHITE).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.argb(170, 0, 0, 0)) }
        }, FrameLayout.LayoutParams(px(64), px(64), Gravity.CENTER))
        box.setOnClickListener { open(media, name) }
        return box
    }

    private fun add(m: FamilyChat.Line, at: Int = -1): Boolean {
        if (!seen.add(m.id)) return false
        if (m.media != null) { shared.add(m); showShared() }
        val side = if (m.mine) Gravity.END else Gravity.START
        val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = side }
        val when_ = android.text.format.DateUtils.getRelativeTimeSpanString(this, m.time)
        row.addView(label("${if (m.mine) "You" else m.name} \u00B7 $when_", 11f, muted))
        val voice = m.voice
        val body: View = if (voice != null) FamilyVoiceView(this, voice).apply {
            setOnClickListener { FamilyVoice.toggle(applicationContext, voice.url) {} }
        } else m.media?.let { mediaBubble(it, m.name) } ?: bubble(m.text, m.mine)
        row.addView(body, LinearLayout.LayoutParams(if (voice != null) px(320) else -2, -2))
        talk.addView(row, at, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) })
        return true
    }

    private fun spring(t: Float, damping: Float, speed: Float): Float {
        val d = speed * sqrt(1f - damping * damping)
        return 1f - exp(-damping * speed * t) * (cos(d * t) + damping * speed / d * sin(d * t))
    }

    /** The sent text springs out of the reply box into its bubble. */
    private fun fly(from: View, text: String): TextView {
        val real = bubble(text, true)
        val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END }
        row.addView(real, LinearLayout.LayoutParams(-2, -2))
        talk.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) })
        if (!ValueAnimator.areAnimatorsEnabled()) { toBottom(); return real }
        real.alpha = 0f
        talk.post {
            scroll.scrollTo(0, talk.height)
            scroll.post {
                val start = IntArray(2).also { from.getLocationInWindow(it) }
                val end = IntArray(2).also { real.getLocationInWindow(it) }
                val base = IntArray(2).also { root.getLocationInWindow(it) }
                val ghost = bubble(text, true).apply { isFocusable = false }
                root.addView(ghost, FrameLayout.LayoutParams(real.width, real.height))
                val x = (end[0] - base[0]).toFloat()
                val y = (end[1] - base[1]).toFloat()
                val dx = (start[0] - end[0]).toFloat()
                val dy = (start[1] - end[1]).toFloat()
                val wide = minOf(1.6f, from.width.toFloat() / maxOf(1, real.width))
                ghost.pivotX = 0f
                fun place(t: Float) {
                    val px = spring(t, 0.9f, 17f)
                    ghost.translationX = x + dx * (1 - px)
                    ghost.translationY = y + dy * (1 - spring(t, 0.72f, 13f))
                    ghost.scaleX = 1 + (wide - 1) * (1 - px)
                    // The older messages glide up to make room
                    val lift = real.height * (1 - spring(t, 0.82f, 14f))
                    for (i in 0 until talk.childCount - 1) talk.getChildAt(i).translationY = lift
                }
                place(0f)
                ValueAnimator.ofFloat(0f, 0.75f).apply {
                    duration = 750
                    interpolator = LinearInterpolator()
                    addUpdateListener { place(it.animatedValue as Float) }
                    addListener(object : android.animation.AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: android.animation.Animator) {
                            real.alpha = 1f
                            root.removeView(ghost)
                            for (i in 0 until talk.childCount) talk.getChildAt(i).translationY = 0f
                        }
                    })
                    start()
                }
            }
        }
        return real
    }
}
