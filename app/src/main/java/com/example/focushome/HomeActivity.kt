package com.example.focushome

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import java.io.File

class HomeActivity : Activity() {

    private var inDrawer = false
    private var wpBitmap: Bitmap? = null
    private var wpStamp = 0L
    private lateinit var container: SwipeContainer
    private var current: View? = null

    // Sleep-status
    private var dragMode = 0 // 0 geen, 1 start->lijst, 2 lijst->start, 3 veeg naar rechts (app)
    private var incoming: View? = null
    private var incomingSearch: EditText? = null
    private var animating = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        container = SwipeContainer(this)
        setContentView(container)
        route()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        route()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (inDrawer) showMinimal()
    }

    private fun route() {
        dragMode = 0
        incoming = null
        animating = false
        if (Prefs.isMinimalNow(this)) {
            val m = Prefs.getMinLauncher(this)
            if (m != null && launchLauncher(m)) {
                finish()
                overridePendingTransition(0, 0)
            } else {
                showMinimal()
            }
        } else {
            if (!launchLauncher(Prefs.getRealLauncher(this))) openSettings()
            finish()
            overridePendingTransition(0, 0)
        }
    }

    private fun openSettings() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun launchLauncher(pkg: String?): Boolean {
        if (pkg == null) return false
        val probe = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(pkg)
        val ri = packageManager.resolveActivity(probe, 0) ?: return false
        val launch = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .setClassName(ri.activityInfo.packageName, ri.activityInfo.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(launch)
        return true
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun lp() = FrameLayout.LayoutParams(-1, -1)

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        currentFocus?.let { imm.hideSoftInputFromWindow(it.windowToken, 0) }
    }

    private fun launchApp(pkg: String, slide: Boolean = false) {
        val i = packageManager.getLaunchIntentForPackage(pkg) ?: return
        startActivity(i)
        if (slide) {
            overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right)
        } else {
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        }
    }

    private fun wallpaper(): Bitmap? {
        val f = File(filesDir, "wallpaper.jpg")
        if (!f.exists()) {
            wpBitmap = null
            wpStamp = 0L
            return null
        }
        if (f.lastModified() != wpStamp) {
            wpBitmap = BitmapFactory.decodeFile(f.path)
            wpStamp = f.lastModified()
        }
        return wpBitmap
    }

    // ---------- Schermwissel zonder vinger (Home-knop, Terug) ----------

    private fun swap(newView: View, dir: Int) {
        container.setBackgroundColor(Color.BLACK)
        val old = current
        current = newView
        if (old == null || dir == 0) {
            container.removeAllViews()
            container.addView(newView, lp())
            return
        }
        container.addView(newView, lp())
        val w = container.width.toFloat().coerceAtLeast(1f)
        newView.translationX = dir * w
        newView.animate()
            .translationX(0f)
            .setDuration(260)
            .setInterpolator(DecelerateInterpolator(1.5f))
            .start()
        old.animate()
            .translationX(-dir * w * 0.25f)
            .alpha(0f)
            .setDuration(260)
            .setInterpolator(DecelerateInterpolator(1.5f))
            .withEndAction { container.removeView(old) }
            .start()
    }

    private fun showMinimal(animate: Boolean = true) {
        hideKeyboard()
        val wasDrawer = inDrawer
        inDrawer = false
        animating = false
        dragMode = 0
        incoming = null
        swap(buildHome(), if (animate && wasDrawer) -1 else 0)
    }

    // ---------- Slepen met de vinger ----------

    private fun canStartDrag(dx: Float): Boolean {
        if (animating) return false
        return if (!inDrawer) {
            (dx < 0 && Prefs.getAllowAll(this)) || (dx > 0 && Prefs.getSwipeRightApp(this) != null)
        } else {
            dx > 0
        }
    }

    private fun onDragStart(dx: Float) {
        val w = container.width.toFloat().coerceAtLeast(1f)
        when {
            !inDrawer && dx < 0 -> {
                val (v, s) = buildDrawer()
                incoming = v
                incomingSearch = s
                container.addView(v, lp())
                v.translationX = w
                dragMode = 1
            }
            !inDrawer && dx > 0 -> dragMode = 3
            inDrawer && dx > 0 -> {
                hideKeyboard()
                val v = buildHome()
                incoming = v
                container.addView(v, 0, lp())
                v.translationX = -w * 0.25f
                v.alpha = 0f
                dragMode = 2
            }
        }
        onDragMove(dx)
    }

    private fun onDragMove(dx: Float) {
        val cur = current ?: return
        val inc = incoming
        val w = container.width.toFloat().coerceAtLeast(1f)
        when (dragMode) {
            1 -> {
                val d = dx.coerceIn(-w, 0f)
                inc?.translationX = w + d
                cur.translationX = d * 0.25f
                cur.alpha = 1f + d / w
            }
            2 -> {
                val d = dx.coerceIn(0f, w)
                cur.translationX = d
                inc?.translationX = -w * 0.25f + d * 0.25f
                inc?.alpha = d / w
            }
            3 -> cur.translationX = dx.coerceAtLeast(0f) * 0.4f
        }
    }

    private fun onDragEnd(dx: Float, vx: Float) {
        val cur = current
        val inc = incoming
        val w = container.width.toFloat().coerceAtLeast(1f)
        val ip = DecelerateInterpolator(1.5f)
        val dur = 220L
        if (cur != null) {
            when (dragMode) {
                1 -> if (inc != null) {
                    val complete = -dx > w * 0.3f || vx < -1000f
                    animating = true
                    if (complete) {
                        current = inc
                        inDrawer = true
                        val search = incomingSearch
                        cur.animate().translationX(-w * 0.25f).alpha(0f).setDuration(dur)
                            .setInterpolator(ip).withEndAction { container.removeView(cur) }.start()
                        inc.animate().translationX(0f).setDuration(dur).setInterpolator(ip)
                            .withEndAction {
                                animating = false
                                if (search != null && Prefs.getAutoKeyboard(this)) {
                                    search.requestFocus()
                                    val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                                    imm.showSoftInput(search, 0)
                                }
                            }.start()
                    } else {
                        cur.animate().translationX(0f).alpha(1f).setDuration(dur).setInterpolator(ip).start()
                        inc.animate().translationX(w).setDuration(dur).setInterpolator(ip)
                            .withEndAction {
                                container.removeView(inc)
                                animating = false
                            }.start()
                    }
                }
                2 -> if (inc != null) {
                    val complete = dx > w * 0.3f || vx > 1000f
                    animating = true
                    if (complete) {
                        current = inc
                        inDrawer = false
                        cur.animate().translationX(w).setDuration(dur).setInterpolator(ip)
                            .withEndAction { container.removeView(cur) }.start()
                        inc.animate().translationX(0f).alpha(1f).setDuration(dur).setInterpolator(ip)
                            .withEndAction { animating = false }.start()
                    } else {
                        cur.animate().translationX(0f).setDuration(dur).setInterpolator(ip).start()
                        inc.animate().translationX(-w * 0.25f).alpha(0f).setDuration(dur)
                            .setInterpolator(ip).withEndAction {
                                container.removeView(inc)
                                animating = false
                            }.start()
                    }
                }
                3 -> {
                    cur.animate().translationX(0f).setDuration(dur).setInterpolator(ip).start()
                    val pkg = Prefs.getSwipeRightApp(this)
                    if (pkg != null && (dx > w * 0.25f || vx > 1000f)) launchApp(pkg, true)
                }
            }
        }
        dragMode = 0
        incoming = null
        incomingSearch = null
    }

    private inner class SwipeContainer(ctx: Context) : FrameLayout(ctx) {
        private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var dragging = false
        private var tracker: VelocityTracker? = null

        private fun begin(ev: MotionEvent) {
            downX = ev.x
            downY = ev.y
            dragging = false
            tracker?.recycle()
            tracker = VelocityTracker.obtain()
            tracker?.addMovement(ev)
        }

        private fun maybeStart(ev: MotionEvent): Boolean {
            val dx = ev.x - downX
            val dy = ev.y - downY
            if (!dragging && Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.5f && canStartDrag(dx)) {
                dragging = true
                onDragStart(dx)
            }
            return dragging
        }

        private fun finish() {
            tracker?.recycle()
            tracker = null
            dragging = false
        }

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> begin(ev)
                MotionEvent.ACTION_MOVE -> {
                    tracker?.addMovement(ev)
                    if (maybeStart(ev)) return true
                }
            }
            return false
        }

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) begin(ev)
            tracker?.addMovement(ev)
            when (ev.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    if (maybeStart(ev)) onDragMove(ev.x - downX)
                }
                MotionEvent.ACTION_UP -> {
                    if (dragging) {
                        tracker?.computeCurrentVelocity(1000)
                        onDragEnd(ev.x - downX, tracker?.xVelocity ?: 0f)
                    }
                    finish()
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (dragging) onDragEnd(0f, 0f)
                    finish()
                }
            }
            return true
        }
    }

    // ---------- Schermen bouwen ----------

    private fun appRow(text: CharSequence, size: Float, onClick: () -> Unit) =
        TextView(this).apply {
            this.text = text
            Prefs.applyFont(this@HomeActivity, this)
            textSize = size
            setTextColor(Color.WHITE)
            setPadding(0, dp(10), 0, dp(10))
            setOnClickListener { onClick() }
            setOnTouchListener { v, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> v.alpha = 0.5f
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.alpha = 1f
                }
                false
            }
        }

    private fun clockText(format: String, size: Float) = TextClock(this).apply {
        format24Hour = format
        format12Hour = format
        Prefs.applyFont(this@HomeActivity, this)
        textSize = size
        setTextColor(Color.WHITE)
        includeFontPadding = false
    }

    private fun clockViews(): List<View> = when (Prefs.getClock(this)) {
        0 -> listOf(clockText("HH:mm", 56f))
        1 -> listOf(clockText("HH:mm", 28f))
        2 -> listOf(clockText("HH", 72f), clockText("mm", 72f))
        3 -> listOf(clockText("h:mm a", 44f))
        else -> emptyList()
    }

    private fun frame(content: View): FrameLayout {
        val f = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val bmp = wallpaper()
        if (bmp != null) {
            f.addView(ImageView(this).apply {
                setImageBitmap(bmp)
                scaleType = ImageView.ScaleType.CENTER_CROP
            }, lp())
            val a = Prefs.getDim(this) * 255 / 100
            f.addView(View(this).apply {
                setBackgroundColor(Color.argb(a, 0, 0, 0))
            }, lp())
        }
        f.addView(content, lp())
        return f
    }

    private fun buildHome(): View {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(32), dp(72), dp(32), dp(24))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setOnLongClickListener {
                openSettings()
                true
            }
        }
        for (v in clockViews()) header.addView(v)
        header.addView(TextClock(this).apply {
            format24Hour = "EEEE d MMMM"
            format12Hour = "EEEE d MMMM"
            Prefs.applyFont(this@HomeActivity, this)
            textSize = 15f
            setTextColor(Color.LTGRAY)
            setPadding(0, dp(4), 0, 0)
        })
        val status = Prefs.statusLabel(this)
        if (status.isNotEmpty()) {
            header.addView(TextView(this).apply {
                text = status
                Prefs.applyFont(this@HomeActivity, this)
                textSize = 13f
                setTextColor(Color.GRAY)
                setPadding(0, dp(6), 0, 0)
            })
        }
        content.addView(header)

        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(48), 0, 0)
        }
        val pm = packageManager
        val allowed = Prefs.getAllowed(this)
        val apps = Prefs.launchableApps(this).filter { it.activityInfo.packageName in allowed }
        if (apps.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "Houd de klok of datum ingedrukt om apps te kiezen"
                Prefs.applyFont(this@HomeActivity, this)
                textSize = 16f
                setTextColor(Color.GRAY)
            })
        }
        for (ri in apps) {
            val pkg = ri.activityInfo.packageName
            list.addView(appRow(ri.loadLabel(pm), 28f) { launchApp(pkg) })
        }
        content.addView(ScrollView(this).apply {
            addView(list)
            isVerticalScrollBarEnabled = false
        }, LinearLayout.LayoutParams(-1, 0, 1f))

        return frame(content)
    }

    private fun buildDrawer(): Pair<View, EditText> {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(dp(32), dp(56), dp(32), dp(24))
        }

        val pm = packageManager
        val all = Prefs.launchableApps(this).map {
            Pair(it.loadLabel(pm).toString(), it.activityInfo.packageName)
        }

        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun populate(q: String) {
            list.removeAllViews()
            for ((label, pkg) in all.filter { it.first.contains(q, ignoreCase = true) }) {
                list.addView(appRow(label, 24f) {
                    showMinimal(false)
                    launchApp(pkg)
                })
            }
        }

        val search = EditText(this).apply {
            hint = "zoek een app"
            setHintTextColor(Color.DKGRAY)
            setTextColor(Color.WHITE)
            Prefs.applyFont(this@HomeActivity, this)
            textSize = 22f
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_GO
            background = null
            setPadding(0, 0, 0, dp(16))
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) {
                    populate(s?.toString() ?: "")
                }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
            setOnEditorActionListener { v, _, _ ->
                val q = v.text.toString()
                val hit = all.firstOrNull { it.first.contains(q, ignoreCase = true) }
                if (hit != null) {
                    showMinimal(false)
                    launchApp(hit.second)
                }
                true
            }
        }
        content.addView(search)
        content.addView(ScrollView(this).apply {
            addView(list)
            isVerticalScrollBarEnabled = false
        }, LinearLayout.LayoutParams(-1, 0, 1f))
        populate("")
        return Pair(content, search)
    }
}
