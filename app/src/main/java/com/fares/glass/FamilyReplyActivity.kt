package com.fares.glass

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.view.KeyEvent
import android.widget.ScrollView
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.PathInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** The message card, unfolded into a reply box. It starts as an exact copy of the card. */
class FamilyReplyActivity : Activity() {
    private var close: () -> Unit = { finish() }

    private var toggle: () -> Unit = {}
    /** Up and Down between the voice messages and the reply box. */
    private var navigate: (Int) -> Boolean = { false }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (event.action == KeyEvent.ACTION_DOWN && (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN)) {
            if (navigate(code)) return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode != KeyEvent.KEYCODE_PROG_RED || event.repeatCount > 0) return super.onKeyDown(keyCode, event)
        toggle()
        return true
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = close()

    private var receive: (FamilyChat.Message) -> Unit = {}

    override fun onStart() {
        super.onStart()
        FamilyChat.live = { receive(it) }
    }

    override fun onStop() {
        FamilyChat.live = null
        super.onStop()
    }

    override fun onDestroy() {
        FamilyVoice.stop()
        super.onDestroy()
    }

    override fun finish() {
        super.finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
        val d = resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val message = intent.getStringExtra("message").orEmpty()

        // Same sizes and spacing as FamilyBanner, so the swap can't be seen.
        fun line(value: String, size: Float, color: Int, max: Int) = TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            maxLines = max
            ellipsize = TextUtils.TruncateAt.END
        }
        fun shape(color: Int, radius: Int, ring: Boolean = false) = GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius * d
            if (ring) setStroke(px(2), Color.WHITE)
        }
        fun focusable(color: Int) = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), shape(color, 22, true))
            addState(intArrayOf(), shape(color, 22))
        }

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(18), px(12), px(18), px(14))
            background = shape(Color.argb(235, 30, 30, 40), 18)
            clipToOutline = true
        }
        // The newest message; it folds away when the conversation (which includes it) opens.
        val latest = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        latest.addView(line(message.substringBefore(": "), 14f, Color.rgb(190, 170, 255), 1))
        val spoken = FamilyBanner.audio
        if (spoken != null) {
            val player = FamilyVoiceView(this, spoken).apply {
                setOnClickListener { FamilyVoice.toggle(applicationContext, spoken.url) {} }
            }
            latest.addView(player, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(6) })
        } else {
            latest.addView(line(message.substringAfter(": "), 17f, Color.WHITE, 3))
        }
        box.addView(latest, LinearLayout.LayoutParams(-1, -2))
        FamilyBanner.picture?.let { image ->
            val view = ImageView(this).apply {
                setImageBitmap(image)
                adjustViewBounds = true
                maxHeight = px(190)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            latest.addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) })
        }
        val tip = line("Press the red button to reply", 12f, Color.LTGRAY, 1)
        val reply = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(tip, LinearLayout.LayoutParams(-1, -2))
        box.addView(reply, LinearLayout.LayoutParams(-1, 0))

        val typed = EditText(this).apply {
            hint = "Type a reply"
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEND
            textSize = 16f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            background = focusable(Color.argb(40, 255, 255, 255))
            setPadding(px(16), px(8), px(16), px(8))
        }
        var sent: (String, String) -> Unit = { _, _ -> }
        fun send() {
            val text = typed.text.toString().trim()
            if (text.isEmpty()) return
            val app = applicationContext
            Thread {
                val result = runCatching { FamilyChat.reply(app, text) }
                runOnUiThread {
                    Toast.makeText(app, result.fold({ "Sent" }, { "Not sent: ${it.message}" }), Toast.LENGTH_SHORT).show()
                    result.onSuccess { id ->
                        typed.setText("")
                        sent(id, text)
                    }
                }
            }.start()
        }
        typed.setOnEditorActionListener { _, action, _ -> if (action == EditorInfo.IME_ACTION_SEND) send(); true }
        val button = Button(this).apply {
            text = "Send"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = focusable(Color.rgb(124, 98, 214))
            setOnClickListener { send() }
        }
        reply.addView(typed, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(10) })
        reply.addView(button, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) })

        val talk = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply {
            addView(talk)
            // Only the voice messages inside take the remote, never the list itself.
            isFocusable = false
        }
        box.addView(scroll, 0, LinearLayout.LayoutParams(-1, 0))
        val more = Button(this).apply {
            text = "Show conversation"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = focusable(Color.argb(40, 255, 255, 255))
        }
        reply.addView(more, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) })
        var open = false
        var loading = false
        var latestHeight = 0
        var mover: ValueAnimator? = null
        // OK on the reply field brings the keyboard back.
        typed.setOnClickListener { getSystemService(InputMethodManager::class.java).showSoftInput(typed, 0) }
        navigate = navigate@{ code ->
            val focused = currentFocus
            val players = (0 until talk.childCount).map { talk.getChildAt(it) }.filter { it.isFocusable }
            val at = players.indexOf(focused)
            val up = code == KeyEvent.KEYCODE_DPAD_UP
            val next: View? = when {
                !open || players.isEmpty() -> null
                at >= 0 && up -> players.getOrNull(at - 1) ?: focused
                at >= 0 -> players.getOrNull(at + 1) ?: typed
                focused === typed && up -> players.last()
                else -> null
            }
            if (next == null) return@navigate false
            next.requestFocus()
            true
        }
        fun slide(to: Boolean) {
            open = to
            // The folded away message must not catch the remote.
            latest.descendantFocusability =
                if (to) ViewGroup.FOCUS_BLOCK_DESCENDANTS else ViewGroup.FOCUS_BEFORE_DESCENDANTS
            if (to && latest.hasFocus()) typed.requestFocus()
            more.text = if (to) "Hide conversation" else "Show conversation"
            if (to && latestHeight == 0) latestHeight = latest.height
            talk.measure(
                View.MeasureSpec.makeMeasureSpec(px(304), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            val tall = minOf(talk.measuredHeight.takeIf { it > 0 } ?: px(200), px(200))
            val start = scroll.layoutParams.height.toFloat() / tall
            mover?.cancel()
            mover = ValueAnimator.ofFloat(start.coerceIn(0f, 1f), if (to) 1f else 0f).apply {
                duration = if (to) 620 else 380
                interpolator = if (to) PathInterpolator(0.22f, 1.25f, 0.36f, 1f) else PathInterpolator(0.32f, 0.72f, 0f, 1f)
                addUpdateListener {
                    val t = it.animatedValue as Float
                    scroll.layoutParams = scroll.layoutParams.apply { height = Math.round(tall * t).coerceAtLeast(0) }
                    scroll.alpha = ((t - 0.2f) / 0.6f).coerceIn(0f, 1f)
                    latest.layoutParams = latest.layoutParams.apply { height = Math.round(latestHeight * (1 - t)).coerceAtLeast(0) }
                    latest.alpha = (1 - t * 3f).coerceIn(0f, 1f)
                    scroll.scrollTo(0, talk.height)
                }
                start()
            }
        }
        val seen = HashSet<String>()
        val waiting = ArrayList<FamilyChat.Message>()
        fun add(m: FamilyChat.Message) {
            if (!seen.add(m.id)) return
            val app = applicationContext
            // Others on the left with their name, this TV's messages on the right.
            val side = if (m.mine) Gravity.END else Gravity.START
            val color = if (m.mine) Color.rgb(124, 98, 214) else Color.argb(45, 255, 255, 255)
            if (!m.mine) talk.addView(line(m.name, 12f, Color.rgb(190, 170, 255), 1))
            val voice = m.voice
            val bubble: View = if (voice != null) {
                FamilyVoiceView(this@FamilyReplyActivity, voice).apply {
                    setOnClickListener { FamilyVoice.toggle(app, voice.url) {} }
                }
            } else {
                line(m.text, 15f, Color.WHITE, 4).apply {
                    maxWidth = px(240)
                    setPadding(px(12), px(7), px(12), px(7))
                    background = shape(color, 16)
                }
            }
            talk.addView(bubble, LinearLayout.LayoutParams(-2, -2).apply { gravity = side; bottomMargin = px(6) })
        }
        /** Grows the open conversation to fit a new bubble and shows the bottom. */
        fun follow() {
            talk.post {
                if (!open || mover?.isRunning == true) return@post
                scroll.layoutParams = scroll.layoutParams.apply { height = minOf(talk.height, px(200)) }
                scroll.post { scroll.scrollTo(0, talk.height) }
            }
        }
        toggle = {
            if (open) {
                slide(false)
            } else if (!loading) {
                loading = true
                more.text = "Loading..."
                val app = applicationContext
                Thread {
                    val result = runCatching { FamilyChat.history(app) }
                    runOnUiThread {
                        loading = false
                        if (isDestroyed) return@runOnUiThread
                        val list = result.getOrNull()
                        if (list == null) {
                            more.text = "Couldn't load. Try again"
                        } else {
                            talk.removeAllViews()
                            seen.clear()
                            list.forEach(::add)
                            // Ones that arrived while this was loading.
                            waiting.forEach(::add)
                            waiting.clear()
                            // Measure first, so it opens to the right height.
                            talk.measure(
                                View.MeasureSpec.makeMeasureSpec(px(304), View.MeasureSpec.EXACTLY),
                                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                            )
                            talk.layout(0, 0, talk.measuredWidth, talk.measuredHeight)
                            slide(true)
                        }
                    }
                }.start()
            }
        }
        more.setOnClickListener { toggle() }

        fun arrived(m: FamilyChat.Message) {
            when {
                open -> { add(m); follow() }
                else -> {
                    waiting.add(m)
                    if (!loading) toggle()
                }
            }
        }
        sent = { id, text -> arrived(FamilyChat.Message(id, "TV", text, true, null)) }
        receive = { m -> runOnUiThread { if (!isDestroyed) arrived(m) } }

        // One fixed, see-through window; only the card grows inside it, and the keyboard never shifts it.
        box.pivotX = px(340).toFloat()
        box.pivotY = 0f
        setContentView(FrameLayout(this).apply {
            clipChildren = false
            addView(
                box,
                FrameLayout.LayoutParams(px(340), -2, Gravity.TOP or Gravity.END).apply { topMargin = px(84); rightMargin = px(40) },
            )
        })
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setWindowAnimations(0)
        window.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING or WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN,
        )
        window.setLayout(px(404), px(534))
        window.setGravity(Gravity.TOP or Gravity.END)
        window.attributes = window.attributes.apply { x = 0; y = 0 }

        val width = View.MeasureSpec.makeMeasureSpec(px(304), View.MeasureSpec.EXACTLY)
        val free = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        reply.measure(width, free)
        tip.measure(width, free)
        val replyHeight = reply.measuredHeight
        val hintHeight = tip.measuredHeight
        var shown = 0f
        fun unfold(t: Float) {
            shown = t
            reply.layoutParams = reply.layoutParams.apply { height = Math.round(replyHeight * t).coerceAtLeast(0) }
            tip.layoutParams = tip.layoutParams.apply { height = Math.round(hintHeight * (1 - t)).coerceAtLeast(0) }
            tip.alpha = (1 - t * 2.5f).coerceIn(0f, 1f)
            // The new controls fade in a little behind the growing card.
            val appear = ((t - 0.25f) / 0.75f).coerceIn(0f, 1f)
            reply.alpha = appear
            reply.translationY = -px(10) * (1 - appear)
        }
        fun run(from: Float, to: Float, time: Long, ease: android.animation.TimeInterpolator, step: (Float) -> Unit, after: () -> Unit) =
            ValueAnimator.ofFloat(from, to).apply {
                duration = time
                interpolator = ease
                addUpdateListener { step(it.animatedValue as Float) }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) = after()
                })
                start()
            }
        var closing = false
        close = {
            if (!closing) {
                closing = true
                getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(box.windowToken, 0)
                val from = shown
                if (open) slide(false)
                // Folds back into the small card, then lifts away.
                run(0f, 1f, 640, android.view.animation.LinearInterpolator(), { t ->
                    val fold = (t / 0.55f).coerceAtMost(1f)
                    unfold(from * (1 - fold) * (1 - fold))
                    val leave = ((t - 0.5f) / 0.5f).coerceIn(0f, 1f).let { it * it * it }
                    box.translationY = -px(80) * leave
                    box.scaleX = 1 - 0.3f * leave
                    box.scaleY = 1 - 0.3f * leave
                    box.alpha = 1 - leave
                }) { finish() }
            }
        }
        unfold(0f)
        // Wait until this copy is really on screen, then take the old card away and unfold.
        box.postDelayed({
            FamilyBanner.handOff()
            if (!closing) {
                run(0f, 1f, 620, PathInterpolator(0.22f, 1.25f, 0.36f, 1f), ::unfold) {
                    if (!closing && typed.requestFocus()) {
                        getSystemService(InputMethodManager::class.java).showSoftInput(typed, 0)
                    }
                }
            }
        }, 80)
    }
}
