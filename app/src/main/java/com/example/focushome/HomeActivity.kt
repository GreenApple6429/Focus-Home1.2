package com.example.focushome

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.HapticFeedbackConstants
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

    // ---------- Trigger: wanneer tonen we het minimalistische scherm? ----------

    private fun route() {
        dragMode = 0
        incoming = null
        animating = false
        if (Prefs.getMode(this) == Prefs.MODE_DOUBLE_HOME) {
            routeDouble()
        } else if (Prefs.isMinimalNow(this)) {
            goMinimal()
        } else {
            goReal()
        }
    }

    private fun routeDouble() {
        val now = System.currentTimeMillis()
        val last = Prefs.getLastHome(this)
        Prefs.setLastHome(this, now)
        val isDouble = now - last < 700L
        val showing = current != null
        if (isDouble) {
            if (showing) goReal() else goMinimal()
        } else {
            if (showing) showMinimal() else goReal()
        }
    }

    private fun goReal() {
        if (!launchLauncher(Prefs.getRealLauncher(this))) openSettings()
        finish()
        overridePendingTransition(0, 0)
    }

    private fun goMinimal() {
        val m = Prefs.getMinLauncher(this)
        if (m != null && launchLauncher(m)) {
            finish()
            overridePendingTransition(0, 0)
        } else {
            showMinimal()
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

    // ---------- Hulpfuncties ----------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun lp() = FrameLayout.LayoutParams(-1, -1)

    private fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    private fun initial(label: String): String {
        val ch = label.firstOrNull { it.isLetterOrDigit() } ?: return "#"
        return if (ch.isLetter()) ch.uppercaseChar().toString() else "#"
    }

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

    private fun openAppInfo(pkg: String) {
        val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.fromParts("package", pkg, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(i)
        } catch (e: Exception) {
            // app-info niet beschikbaar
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

    // Tikken en lang drukken met tolerantie: alleen een bewuste tik opent iets
    private fun tappable(v: View, onClick: () -> Unit, onLong: (() -> Unit)? = null) {
        val slop = dp(10)
        var downX = 0f
        var downY = 0f
        var moved = false
        var longDone = false
        val longRun = Runnable {
            if (!moved) {
                longDone = true
                v.alpha = 1f
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                onLong?.invoke()
            }
        }
        v.setOnTouchListener { view, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX
                    downY = ev.rawY
                    moved = false
                    longDone = false
                    view.alpha = 0.5f
                    if (onLong != null) {
                        view.postDelayed(longRun, ViewConfiguration.getLongPressTimeout().toLong())
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!moved && (Math.abs(ev.rawX - downX) > slop || Math.abs(ev.rawY - downY) > slop)) {
                        moved = true
                        view.alpha = 1f
                        view.removeCallbacks(longRun)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    view.removeCallbacks(longRun)
                    view.alpha = 1f
                    if (!moved && !longDone) onClick()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    view.removeCallbacks(longRun)
                    view.alpha = 1f
                    true
                }
                else -> false
            }
        }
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
        val ip = DecelerateInterpolator(1.8f)
        newView.translationX = dir * w
        newView.animate().translationX(0f).setDuration(340).setInterpolator(ip).start()
        old.animate().translationX(-dir * w).setDuration(340).setInterpolator(ip)
            .withEndAction { container.removeView(old) }.start()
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

    // ---------- Slepen met de vinger (pager) ----------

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
                v.translationX = -w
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
                cur.translationX = d
            }
            2 -> {
                val d = dx.coerceIn(0f, w)
                cur.translationX = d
                inc?.translationX = -w + d
            }
            3 -> cur.translationX = dx.coerceAtLeast(0f) * 0.4f
        }
    }

    private fun animDur(remaining: Float, vx: Float): Long {
        val speed = Math.max(Math.abs(vx), 1200f)
        return (remaining / speed * 1000f).toLong().coerceIn(260L, 440L)
    }

    private fun onDragEnd(dx: Float, vx: Float) {
        val cur = current
        val inc = incoming
        val w = container.width.toFloat().coerceAtLeast(1f)
        val ip = DecelerateInterpolator(1.6f)
        if (cur != null) {
            when (dragMode) {
                1 -> if (inc != null) {
                    val complete = -dx > w * 0.3f || vx < -800f
                    animating = true
                    if (complete) {
                        current = inc
                        inDrawer = true
                        val search = incomingSearch
                        val dur = animDur(Math.abs(inc.translationX), vx)
                        cur.animate().translationX(-w).setDuration(dur).setInterpolator(ip)
                            .withEndAction { container.removeView(cur) }.start()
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
                        val dur = animDur(Math.abs(cur.translationX), vx)
                        cur.animate().translationX(0f).setDuration(dur).setInterpolator(ip).start()
                        inc.animate().translationX(w).setDuration(dur).setInterpolator(ip)
                            .withEndAction {
                                container.removeView(inc)
                                animating = false
                            }.start()
                    }
                }
                2 -> if (inc != null) {
                    val complete = dx > w * 0.3f || vx > 800f
                    animating = true
                    if (complete) {
                        current = inc
                        inDrawer = false
                        val dur = animDur(Math.abs(inc.translationX), vx)
                        cur.animate().translationX(w).setDuration(dur).setInterpolator(ip)
                            .withEndAction { container.removeView(cur) }.start()
                        inc.animate().translationX(0f).setDuration(dur).setInterpolator(ip)
                            .withEndAction { animating = false }.start()
                    } else {
                        val dur = animDur(Math.abs(cur.translationX), vx)
                        cur.animate().translationX(0f).setDuration(dur).setInterpolator(ip).start()
                        inc.animate().translationX(-w).setDuration(dur).setInterpolator(ip)
                            .withEndAction {
                                container.removeView(inc)
                                animating = false
                            }.start()
                    }
                }
                3 -> {
                    cur.animate().translationX(0f).setDuration(260).setInterpolator(ip).start()
                    val pkg = Prefs.getSwipeRightApp(this)
                    if (pkg != null && (dx > w * 0.25f || vx > 800f)) launchApp(pkg, true)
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

    private fun appRow(
        text: CharSequence,
        size: Float,
        onClick: () -> Unit,
        onLong: (() -> Unit)? = null
    ): TextView {
        val tv = TextView(this)
        tv.text = text
        Prefs.applyFont(this, tv)
        tv.textSize = size
        tv.setTextColor(Color.WHITE)
        tv.setPadding(0, dp(10), 0, dp(10))
        tappable(tv, onClick, onLong)
        return tv
    }

    private fun clockText(format: String, size: Float) = TextClock(this).apply {
        format24Hour = format
        format12Hour = format
        Prefs.applyFont(this@HomeActivity, this)
        textSize = size
        setTextColor(Color.WHITE)
        includeFontPadding = false
    }

    private fun dateText(size: Float) = TextClock(this).apply {
        format24Hour = "EEEE d MMMM"
        format12Hour = "EEEE d MMMM"
        Prefs.applyFont(this@HomeActivity, this)
        textSize = size
        setTextColor(Color.LTGRAY)
    }

    private fun clockViews(): List<View> = when (Prefs.getClock(this)) {
        0 -> listOf(clockText("HH:mm", 56f))
        1 -> listOf(clockText("HH:mm", 28f))
        2 -> listOf(clockText("HH", 72f), clockText("mm", 72f))
        3 -> listOf(clockText("h:mm a", 44f))
        else -> emptyList()
    }

    private fun buildRingClock(): View {
        val box = FrameLayout(this)
        box.addView(ClockRingView(this), lp())
        val center = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        center.addView(clockText("HH:mm", 52f))
        center.addView(dateText(14f).apply { setPadding(0, dp(4), 0, 0) })
        box.addView(center, lp())
        return box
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

    private fun shortcutView(side: Int): View? {
        val pkg = Prefs.getShortcutApp(this, side) ?: return null
        if (packageManager.getLaunchIntentForPackage(pkg) == null) return null
        val iv = ImageView(this)
        iv.setPadding(dp(12), dp(12), dp(12), dp(12))
        when (Prefs.getShortcutIcon(this, side)) {
            0 -> {
                iv.setImageDrawable(this.getDrawable(android.R.drawable.ic_menu_call))
                iv.setColorFilter(Color.WHITE)
            }
            1 -> {
                iv.setImageDrawable(this.getDrawable(android.R.drawable.ic_menu_camera))
                iv.setColorFilter(Color.WHITE)
            }
            else -> {
                iv.setImageDrawable(packageManager.getApplicationIcon(pkg))
                iv.setColorFilter(ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) }))
            }
        }
        tappable(iv, { launchApp(pkg) }, { openAppInfo(pkg) })
        return iv
    }

    private fun buildHome(): View {
        val ring = Prefs.getClock(this) == 5
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(32), dp(72), dp(32), dp(24))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            if (ring) gravity = Gravity.CENTER_HORIZONTAL
            setOnLongClickListener {
                openSettings()
                true
            }
        }
        if (ring) {
            header.addView(buildRingClock(), LinearLayout.LayoutParams(dp(250), dp(250)))
        } else {
            for (v in clockViews()) header.addView(v)
            header.addView(dateText(15f).apply { setPadding(0, dp(4), 0, 0) })
        }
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
        val size = Prefs.getHomeText(this).toFloat()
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
            list.addView(appRow(ri.loadLabel(pm), size, { launchApp(pkg) }, { openAppInfo(pkg) }))
        }
        content.addView(ScrollView(this).apply {
            addView(list)
            isVerticalScrollBarEnabled = false
        }, LinearLayout.LayoutParams(-1, 0, 1f))

        val left = shortcutView(0)
        val right = shortcutView(1)
        if (left != null || right != null) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(8), 0, 0)
            }
            if (left != null) row.addView(left, LinearLayout.LayoutParams(dp(56), dp(56)))
            row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            if (right != null) row.addView(right, LinearLayout.LayoutParams(dp(56), dp(56)))
            content.addView(row, LinearLayout.LayoutParams(-1, -2))
        }

        return frame(content)
    }

    private fun buildDrawer(): Pair<View, EditText> {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(dp(28), dp(56), dp(8), dp(16))
        }
        val size = Prefs.getDrawerText(this).toFloat()
        val pm = packageManager
        val all = Prefs.launchableApps(this, true).map {
            Pair(it.loadLabel(pm).toString(), it.activityInfo.packageName)
        }

        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply {
            addView(list)
            isVerticalScrollBarEnabled = false
        }
        val index = AlphaIndexView(this)
        val firstRows = HashMap<String, View>()
        var shown: List<Pair<String, String>> = all

        fun open(pkg: String) {
            showMinimal(false)
            launchApp(pkg)
        }

        fun populate(q: String) {
            val nq = norm(q)
            shown = if (nq.isEmpty()) all else all.filter { norm(it.first).contains(nq) }
            list.removeAllViews()
            firstRows.clear()
            val letters = ArrayList<String>()
            for ((label, pkg) in shown) {
                val row = appRow(label, size, { open(pkg) }, { openAppInfo(pkg) })
                list.addView(row)
                val l = initial(label)
                if (!firstRows.containsKey(l)) {
                    firstRows[l] = row
                    letters.add(l)
                }
            }
            index.letters = letters
            index.visibility = if (nq.isEmpty()) View.VISIBLE else View.GONE
            scroll.scrollTo(0, 0)
        }

        index.onLetter = { l -> firstRows[l]?.let { scroll.scrollTo(0, it.top) } }

        val search = EditText(this).apply {
            hint = "Zoek een app"
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            Prefs.applyFont(this@HomeActivity, this)
            textSize = 24f
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_GO
            background = null
            setPadding(0, dp(8), 0, dp(12))
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) {
                    val q = s?.toString() ?: ""
                    populate(q)
                    if (Prefs.getAutoOpen(this@HomeActivity) && norm(q).isNotEmpty() && shown.size == 1) {
                        open(shown[0].second)
                    }
                }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
            setOnEditorActionListener { _, _, _ ->
                if (shown.isNotEmpty()) open(shown[0].second)
                true
            }
        }

        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, dp(20), 0)
        }
        searchRow.addView(search, LinearLayout.LayoutParams(0, -2, 1f))
        searchRow.addView(ImageView(this).apply {
            setImageDrawable(this@HomeActivity.getDrawable(android.R.drawable.ic_menu_search))
            setColorFilter(Color.WHITE)
        }, LinearLayout.LayoutParams(dp(32), dp(32)))
        content.addView(searchRow)
        content.addView(View(this).apply { setBackgroundColor(Color.WHITE) },
            LinearLayout.LayoutParams(-1, dp(2)).apply { setMargins(0, 0, dp(20), dp(12)) })

        val body = FrameLayout(this)
        body.addView(scroll, lp())
        body.addView(index, FrameLayout.LayoutParams(dp(150), -1).apply { gravity = Gravity.END })
        content.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))

        populate("")
        return Pair(content, search)
    }
}

// ---------- A-Z balk met bol, zoals in Minimalist Phone ----------

class AlphaIndexView(ctx: Context) : View(ctx) {
    var letters: List<String> = emptyList()
        set(value) {
            field = value
            invalidate()
        }
    var onLetter: ((String) -> Unit)? = null

    private val d = resources.displayMetrics.density
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.LTGRAY
        textAlign = Paint.Align.CENTER
    }
    private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(70, 70, 70) }
    private val bubbleText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
    }
    private var touching = false
    private var touchY = 0f
    private var lastIdx = -1

    private fun step(): Float = if (letters.isEmpty()) 1f else height.toFloat() / letters.size

    private fun update(y: Float) {
        touchY = y.coerceIn(0f, height.toFloat())
        val idx = (touchY / step()).toInt().coerceIn(0, letters.size - 1)
        if (idx != lastIdx) {
            lastIdx = idx
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onLetter?.invoke(letters[idx])
        }
        invalidate()
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (letters.isEmpty() || ev.x < width - 48f * d) return false
                touching = true
                parent?.requestDisallowInterceptTouchEvent(true)
                update(ev.y)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (touching) {
                    update(ev.y)
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (touching) {
                    touching = false
                    lastIdx = -1
                    invalidate()
                    return true
                }
            }
        }
        return touching
    }

    override fun onDraw(canvas: Canvas) {
        if (letters.isEmpty()) return
        val st = step()
        val size = Math.min(13f * d, st * 0.75f)
        textPaint.textSize = size
        bubbleText.textSize = 20f * d
        val baseX = width - 22f * d
        for (i in letters.indices) {
            val cy = st * (i + 0.5f)
            var shift = 0f
            if (touching) {
                val r = Math.abs(cy - touchY) / (60f * d)
                shift = 80f * d * Math.exp(-(r * r).toDouble()).toFloat()
            }
            val x = baseX - shift
            if (touching && i == lastIdx) {
                canvas.drawCircle(x, cy, 20f * d, bubblePaint)
                canvas.drawText(letters[i], x, cy + bubbleText.textSize * 0.35f, bubbleText)
            } else {
                canvas.drawText(letters[i], x, cy + size * 0.35f, textPaint)
            }
        }
    }
}

// ---------- Klok met accu-ring (boog vanaf boven, met de klok mee) ----------

class ClockRingView(ctx: Context) : View(ctx) {
    private val d = resources.displayMetrics.density
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 3f * d
    }
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(35, 255, 255, 255)
        strokeWidth = 1.5f * d
    }
    private val rect = RectF()
    private var fraction = 0f

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            readBattery(i)
        }
    }

    private fun readBattery(i: Intent?) {
        val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        if (level >= 0 && scale > 0) {
            fraction = level.toFloat() / scale
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val sticky = context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        readBattery(sticky)
    }

    override fun onDetachedFromWindow() {
        try {
            context.unregisterReceiver(receiver)
        } catch (e: Exception) {
            // al afgemeld
        }
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val pad = 4f * d
        rect.set(pad, pad, width - pad, height - pad)
        canvas.drawArc(rect, 0f, 360f, false, track)
        canvas.drawArc(rect, -90f, 360f * fraction, false, arc)
    }
}

// ---------- Trigger vanuit MacroDroid/Tasker ----------

class TriggerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            "com.example.focushome.ACTIVATE" -> Prefs.setForced(context, true)
            "com.example.focushome.DEACTIVATE" -> Prefs.setForced(context, false)
            "com.example.focushome.TOGGLE" -> Prefs.setForced(context, !Prefs.getForced(context))
            else -> return
        }
        if (Prefs.getMode(context) == Prefs.MODE_AUTOMATION) {
            try {
                context.startActivity(
                    Intent(context, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (e: Exception) {
                // starten vanuit de achtergrond is niet toegestaan zonder overlay-toestemming
            }
        }
    }
}
