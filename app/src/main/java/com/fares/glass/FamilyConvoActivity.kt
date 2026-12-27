package com.fares.glass

import android.animation.ValueAnimator
import android.app.Activity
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
    private val green = Color.rgb(31, 143, 63)
    private val blue = Color.rgb(10, 111, 224)
    private val ink = Color.rgb(17, 17, 20)
    private val muted = Color.rgb(95, 95, 102)
    private val paper = Color.rgb(242, 241, 246)
    private val grey = Color.rgb(227, 227, 232)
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
        setTextColor(if (color == paper) blue else Color.WHITE)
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
        background = focusable(Color.WHITE)
        setPadding(px(18), px(10), px(18), px(10))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = FrameLayout(this).apply { setBackgroundColor(paper) }
        setContentView(root)
        if (FamilyChat.prefs(this).getString("token", null) == null) signIn() else chat()
    }

    override fun onStart() {
        super.onStart()
        FamilyChat.live = { m ->
            runOnUiThread {
                if (!isDestroyed && ::talk.isInitialized) {
                    add(FamilyChat.Line(m.id, m.name, m.text, m.mine, m.voice, System.currentTimeMillis()))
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
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(48), px(24), px(48), px(20))
        }
        page.addView(label("Family chat", 32f, blue))
        page.addView(label("To: Family", 14f, muted))
        page.addView(View(this).apply { setBackgroundColor(Color.rgb(212, 212, 218)) },
            LinearLayout.LayoutParams(-1, px(1)).apply { topMargin = px(6) })
        older = button("Load older messages", paper) { load() }
        page.addView(older, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) })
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
        root.addView(page)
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
                older.text = "Load older messages"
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

    private fun add(m: FamilyChat.Line, at: Int = -1): Boolean {
        if (!seen.add(m.id)) return false
        val side = if (m.mine) Gravity.END else Gravity.START
        val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = side }
        val when_ = android.text.format.DateUtils.getRelativeTimeSpanString(this, m.time)
        row.addView(label("${if (m.mine) "You" else m.name} \u00B7 $when_", 11f, muted))
        val voice = m.voice
        val body: View = if (voice != null) FamilyVoiceView(this, voice).apply {
            setOnClickListener { FamilyVoice.toggle(applicationContext, voice.url) {} }
        } else bubble(m.text, m.mine)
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
