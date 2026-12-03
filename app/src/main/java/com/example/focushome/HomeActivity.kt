package com.example.focushome

import android.app.Activity
import android.app.AlertDialog
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.net.Uri
import android.os.BatteryManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Choreographer
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class HomeActivity : Activity() {

    private var inDrawer = false
    private lateinit var container: SwipeContainer
    private var current: View? = null

    // Slepen met de vinger: een kritisch gedempte veer, zodat een snelle veeg ook één vloeiende beweging is
    private var dragMode = 0 // 0 geen, 1 start->lijst, 2 lijst->start, 3 veeg naar rechts (app)
    private var incoming: View? = null
    private var incomingSearch: EditText? = null
    private var animating = false
    private var dragPos = 0f
    private var dragVel = 0f
    private var dragTarget = 0f
    private var dragReleased = false
    private var dragComplete = false
    private var dragRunning = false
    private var lastFrameNs = 0L
    private val frameCb = Choreographer.FrameCallback { ns -> dragFrame(ns) }

    private var prebuilt: Pair<View, EditText>? = null
    private var needsRefresh = false
    private var menuView: View? = null
    private val prebuildRunnable = Runnable { prebuild() }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Prefs.localized(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        container = SwipeContainer(this)
        setContentView(container)
        if (Prefs.getTrigPower(this)) startFocusService(this)
        route()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        route()
    }

    override fun onResume() {
        super.onResume()
        if (needsRefresh) {
            needsRefresh = false
            if (current != null && !inDrawer) showMinimal(false)
        }
        applyBars()
        checkEnd()
        container.removeCallbacks(tickRunnable)
        container.postDelayed(tickRunnable, 20000)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyBars()
    }

    // Statusbalk en navigatieknoppen verbergen op het minimalistische scherm (veeg vanaf de rand om ze even te zien)
    private fun applyBars() {
        val hide = Prefs.getHideBars(this)
        if (Build.VERSION.SDK_INT >= 30) {
            val ctrl = window.insetsController ?: return
            if (hide) {
                ctrl.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                ctrl.hide(WindowInsets.Type.systemBars())
            } else {
                ctrl.show(WindowInsets.Type.systemBars())
            }
        } else {
            window.decorView.systemUiVisibility = if (hide) {
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            } else {
                0
            }
        }
    }

    override fun onPause() {
        container.removeCallbacks(tickRunnable)
        abortDrag()
        super.onPause()
    }

    private val tickRunnable = object : Runnable {
        override fun run() {
            checkEnd()
            container.postDelayed(this, 20000)
        }
    }

    // Is het schema voorbij terwijl je op het minimalistische scherm staat? Dan ga je vanzelf terug.
    private fun checkEnd() {
        if (current == null || dragMode != 0 || animating || isFinishing) return
        val mode = Prefs.getMode(this)
        if (mode == Prefs.MODE_DOUBLE_HOME || mode == Prefs.MODE_ALWAYS_MINIMAL) return
        if (!Prefs.isMinimalNow(this)) goReal()
    }

    override fun onDestroy() {
        container.removeCallbacks(prebuildRunnable)
        abortDrag()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (menuView != null) {
            dismissMenu()
            return
        }
        if (inDrawer) showMinimal()
    }

    // ---------- Trigger: wanneer tonen we het minimalistische scherm? ----------

    private fun route() {
        abortDrag()
        val pending = System.currentTimeMillis() - Prefs.getPendingAt(this) < 4000L
        if (pending) Prefs.setPendingAt(this, 0L)
        if (Prefs.getMode(this) == Prefs.MODE_DOUBLE_HOME) {
            routeDouble()
        } else if (Prefs.isMinimalNow(this) && (Prefs.getTrigHome(this) || pending)) {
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
        Dnd.restore(this)
        if (!launchLauncher(Prefs.getRealLauncher(this))) openSettings()
        finish()
        overridePendingTransition(0, 0)
    }

    private fun goMinimal() {
        val m = Prefs.getMinLauncher(this)
        if (m != null) Dnd.turnOn(this)
        if (m != null && launchLauncher(m)) {
            finish()
            overridePendingTransition(0, 0)
        } else {
            showMinimal()
        }
    }

    // Menu bij lang indrukken van de klok: altijd bereikbaar, ook als de app-lijst bij het vegen is uitgezet.
    // Zelfde stijl als de rest: zwart, jouw lettertype, alleen tekst.
    private fun showEscapeMenu() {
        if (menuView != null) return
        val rf = Prefs.resolveFont(this)
        val overlay = FrameLayout(this)
        overlay.setBackgroundColor(Color.argb(235, 0, 0, 0))
        overlay.setOnClickListener { dismissMenu() }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        fun item(text: String, action: () -> Unit) {
            val tv = TextView(this)
            tv.text = text
            Prefs.style(rf, tv)
            tv.textSize = 28f
            tv.setTextColor(Color.WHITE)
            tv.setPadding(dp(32), dp(16), dp(32), dp(16))
            tappable(tv, {
                dismissMenu()
                action()
            })
            col.addView(tv, LinearLayout.LayoutParams(-2, -2))
        }
        item(Prefs.tr(this, "Instellingen", "Settings")) { openSettings() }
        item(Prefs.tr(this, "Alle apps", "All apps")) { openDrawerNow() }
        overlay.addView(col, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        container.addView(overlay, lp())
        menuView = overlay
    }

    private fun dismissMenu() {
        menuView?.let { container.removeView(it) }
        menuView = null
    }

    private fun openDrawerNow() {
        if (inDrawer || animating) return
        val b = buildDrawer()
        prebuilt?.let { container.removeView(it.first) }
        prebuilt = null
        swap(b.first, 1)
        inDrawer = true
        if (Prefs.getAutoKeyboard(this)) {
            b.second.postDelayed({
                b.second.requestFocus()
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showSoftInput(b.second, 0)
            }, 360)
        }
    }

    private fun openSettings() {
        needsRefresh = true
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

    private fun layer(v: View?, on: Boolean) {
        v?.setLayerType(if (on) View.LAYER_TYPE_HARDWARE else View.LAYER_TYPE_NONE, null)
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
        layer(newView, true)
        layer(old, true)
        newView.translationX = dir * w
        newView.animate().translationX(0f).setDuration(340).setInterpolator(ip)
            .withEndAction { layer(newView, false) }.start()
        old.animate().translationX(-dir * w).setDuration(340).setInterpolator(ip)
            .withEndAction { container.removeView(old) }.start()
    }

    private fun showMinimal(animate: Boolean = true) {
        dismissMenu()
        Dnd.turnOn(this)
        hideKeyboard()
        val wasDrawer = inDrawer
        abortDrag()
        inDrawer = false
        prebuilt = null
        swap(buildHome(), if (animate && wasDrawer) -1 else 0)
        schedulePrebuild()
    }

    // De app-lijst wordt alvast gebouwd als het startscherm rustig staat,
    // zodat het vegen zelf geen werk meer hoeft te doen.
    private fun schedulePrebuild() {
        container.removeCallbacks(prebuildRunnable)
        container.postDelayed(prebuildRunnable, 400)
    }

    private fun prebuild() {
        if (inDrawer || prebuilt != null || dragMode != 0 || animating || current == null) return
        if (!Prefs.getAllowAll(this)) return
        val b = buildDrawer()
        val w = container.width.toFloat().coerceAtLeast(1f)
        b.first.visibility = View.INVISIBLE
        b.first.translationX = w
        container.addView(b.first, lp())
        prebuilt = b
    }

    // ---------- Slepen met de vinger ----------

    private fun canStartDrag(dx: Float): Boolean {
        if (animating || menuView != null) return false
        return if (!inDrawer) {
            (dx < 0 && Prefs.getAllowAll(this)) || (dx > 0 && Prefs.getSwipeRightApp(this) != null)
        } else {
            dx > 0
        }
    }

    private fun width(): Float = container.width.toFloat().coerceAtLeast(1f)

    private fun clampTarget(dx: Float): Float = when (dragMode) {
        1 -> dx.coerceIn(-width(), 0f)
        2 -> dx.coerceIn(0f, width())
        else -> dx.coerceAtLeast(0f)
    }

    private fun applyDrag(d: Float) {
        val cur = current ?: return
        val inc = incoming
        val w = width()
        when (dragMode) {
            1 -> {
                val dd = d.coerceIn(-w, 0f)
                inc?.translationX = w + dd
                cur.translationX = dd
            }
            2 -> {
                val dd = d.coerceIn(0f, w)
                cur.translationX = dd
                inc?.translationX = -w + dd
            }
            3 -> cur.translationX = d.coerceAtLeast(0f) * 0.4f
        }
    }

    private fun onDragStart(dx: Float) {
        val w = width()
        dragReleased = false
        dragVel = 0f
        when {
            !inDrawer && dx < 0 -> {
                val pb = prebuilt ?: buildDrawer().also { container.addView(it.first, lp()) }
                prebuilt = null
                val v = pb.first
                v.visibility = View.VISIBLE
                v.translationX = w
                incoming = v
                incomingSearch = pb.second
                layer(current, true)
                layer(v, true)
                dragMode = 1
            }
            !inDrawer && dx > 0 -> dragMode = 3
            inDrawer && dx > 0 -> {
                hideKeyboard()
                val v = buildHome()
                incoming = v
                container.addView(v, 0, lp())
                v.translationX = -w
                layer(current, true)
                layer(v, true)
                dragMode = 2
            }
        }
        dragTarget = clampTarget(dx)
        dragPos = dragTarget
        applyDrag(dragPos)
        startFrames()
    }

    private fun onDragMove(dx: Float) {
        if (dragMode == 0 || dragReleased) return
        dragTarget = clampTarget(dx)
        startFrames()
    }

    private fun onDragEnd(dx: Float, vx: Float) {
        if (dragMode == 0 || dragReleased) return
        val w = width()
        dragComplete = when (dragMode) {
            1 -> -dx > w * 0.3f || vx < -800f
            2 -> dx > w * 0.3f || vx > 800f
            else -> false
        }
        if (dragMode == 3) {
            val pkg = Prefs.getSwipeRightApp(this)
            if (pkg != null && (dx > w * 0.25f || vx > 800f)) launchApp(pkg, true)
        }
        dragTarget = when (dragMode) {
            1 -> if (dragComplete) -w else 0f
            2 -> if (dragComplete) w else 0f
            else -> 0f
        }
        dragVel = if (dragMode == 3) 0f else vx.coerceIn(-9000f, 9000f)
        dragReleased = true
        animating = true
        startFrames()
    }

    private fun startFrames() {
        if (!dragRunning) {
            dragRunning = true
            lastFrameNs = 0L
            Choreographer.getInstance().postFrameCallback(frameCb)
        }
    }

    // Kritisch gedempte veer (smooth damp): volgt je vinger met een beetje vertraging en
    // loopt na het loslaten door met de snelheid van je veeg.
    private fun dragFrame(now: Long) {
        if (!dragRunning) return
        if (dragMode == 0) {
            dragRunning = false
            return
        }
        val dt = if (lastFrameNs == 0L) 0.016f else ((now - lastFrameNs) / 1e9f).coerceIn(0.001f, 0.05f)
        lastFrameNs = now
        val smooth = if (dragReleased) 0.10f else 0.05f
        val omega = 2f / smooth
        val x = omega * dt
        val ex = 1f / (1f + x + 0.48f * x * x + 0.235f * x * x * x)
        val change = dragPos - dragTarget
        val temp = (dragVel + omega * change) * dt
        dragVel = (dragVel - omega * temp) * ex
        dragPos = dragTarget + (change + temp) * ex
        applyDrag(dragPos)
        if (dragReleased && Math.abs(dragPos - dragTarget) < 1.5f && Math.abs(dragVel) < 40f) {
            dragRunning = false
            applyDrag(dragTarget)
            finishDrag()
        } else {
            Choreographer.getInstance().postFrameCallback(frameCb)
        }
    }

    private fun finishDrag() {
        val cur = current
        val inc = incoming
        val search = incomingSearch
        if (cur != null && inc != null) {
            when (dragMode) {
                1 -> if (dragComplete) {
                    current = inc
                    inDrawer = true
                    layer(cur, false)
                    container.removeView(cur)
                    layer(inc, false)
                    if (search != null && Prefs.getAutoKeyboard(this)) {
                        search.requestFocus()
                        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                        imm.showSoftInput(search, 0)
                    }
                } else {
                    layer(cur, false)
                    layer(inc, false)
                    inc.visibility = View.INVISIBLE
                    if (search != null) prebuilt = Pair(inc, search)
                }
                2 -> if (dragComplete) {
                    current = inc
                    inDrawer = false
                    layer(cur, false)
                    container.removeView(cur)
                    layer(inc, false)
                    schedulePrebuild()
                } else {
                    layer(cur, false)
                    layer(inc, false)
                    container.removeView(inc)
                }
            }
        } else if (cur != null) {
            layer(cur, false)
        }
        dragMode = 0
        incoming = null
        incomingSearch = null
        animating = false
        dragReleased = false
        dragRunning = false
    }

    private fun abortDrag() {
        Choreographer.getInstance().removeFrameCallback(frameCb)
        if (dragMode != 0) {
            current?.translationX = 0f
            layer(current, false)
            val inc = incoming
            if (inc != null && inc.parent === container) container.removeView(inc)
        }
        dragRunning = false
        dragReleased = false
        dragMode = 0
        incoming = null
        incomingSearch = null
        animating = false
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
        rf: Prefs.ResolvedFont,
        onClick: () -> Unit,
        onLong: (() -> Unit)? = null
    ): TextView {
        val tv = TextView(this)
        tv.text = text
        Prefs.style(rf, tv)
        tv.textSize = size
        tv.setTextColor(Color.WHITE)
        tv.setPadding(0, dp(10), 0, dp(10))
        tappable(tv, onClick, onLong)
        return tv
    }

    private fun frame(content: View): FrameLayout {
        val f = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            clipChildren = false
        }
        val bmp = UiKit.wallpaper(this)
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

    private fun launchShortcut(pkg: String) {
        if (pkg == "camera") {
            try {
                startActivity(
                    Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
            } catch (e: Exception) {
                // geen camera-app gevonden
            }
        } else {
            launchApp(pkg)
        }
    }

    private fun shortcutView(): View? {
        val pkg = Prefs.getShortcutApp(this) ?: return null
        val isCamera = pkg == "camera"
        if (!isCamera && packageManager.getLaunchIntentForPackage(pkg) == null) return null
        val box = FrameLayout(this)
        val glyph = isCamera || Prefs.getShortcutIcon(this) == 0
        val inner: View = if (glyph) {
            GlyphView(this)
        } else {
            ImageView(this).apply {
                val pad = (dp(Prefs.getShortcutSize(this@HomeActivity)) * 0.22f).toInt()
                setPadding(pad, pad, pad, pad)
                setImageDrawable(packageManager.getApplicationIcon(pkg))
                setColorFilter(ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) }))
            }
        }
        box.addView(inner, lp())
        tappable(box, { launchShortcut(pkg) }, { if (!isCamera) openAppInfo(pkg) })
        return box
    }

    private fun buildHome(): View {
        val rf = Prefs.resolveFont(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(32), dp(72), dp(32), dp(24))
            clipChildren = false
            clipToPadding = false
        }

        val header = UiKit.clockHeader(this, rf)
        header.setOnLongClickListener {
            showEscapeMenu()
            true
        }
        val status = Prefs.statusLabel(this)
        if (status.isNotEmpty()) {
            header.addView(UiKit.statusView(this, rf, status), LinearLayout.LayoutParams(-2, -2))
        }
        content.addView(header, UiKit.clockLayoutParams(this))
        UiKit.applyClockOffset(this, header)

        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(48), 0, 0)
        }
        val size = Prefs.getHomeText(this).toFloat()
        val allowed = Prefs.getAllowed(this)
        val apps = AppCache.get(this, true).filter { it.pkg in allowed }
        if (apps.isEmpty()) {
            list.addView(TextView(this).apply {
                text = Prefs.tr(
                    this@HomeActivity,
                    "Houd de klok of datum ingedrukt voor het menu",
                    "Long-press the clock or date for the menu"
                )
                Prefs.style(rf, this)
                textSize = 16f
                setTextColor(Color.GRAY)
            })
        }
        for (a in apps) {
            val pkg = a.pkg
            list.addView(appRow(a.label, size, rf, { launchApp(pkg) }, { openAppInfo(pkg) }))
        }
        content.addView(ScrollView(this).apply {
            addView(list)
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }, LinearLayout.LayoutParams(-1, 0, 1f))

        val shortcut = shortcutView()
        if (shortcut != null) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(8), 0, 0)
            }
            row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            val sz = dp(Prefs.getShortcutSize(this))
            row.addView(shortcut, LinearLayout.LayoutParams(sz, sz))
            content.addView(row, LinearLayout.LayoutParams(-1, -2))
        }

        return frame(content)
    }

    private fun buildDrawer(): Pair<View, EditText> {
        val rf = Prefs.resolveFont(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(dp(28), dp(56), dp(8), dp(16))
        }
        val size = Prefs.getDrawerText(this).toFloat()
        val all = AppCache.get(this, true)

        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, dp(52), 0)
        }
        val scroll = ScrollView(this).apply {
            addView(list)
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val index = AlphaIndexView(this)
        val firstRows = HashMap<String, View>()
        var shown: List<AppEntry> = all

        fun open(pkg: String) {
            showMinimal(false)
            launchApp(pkg)
        }

        fun populate(q: String) {
            val nq = norm(q)
            shown = if (nq.isEmpty()) all else all.filter { norm(it.label).contains(nq) }
            list.removeAllViews()
            firstRows.clear()
            val letters = ArrayList<String>()
            for (a in shown) {
                val pkg = a.pkg
                val row = appRow(a.label, size, rf, { open(pkg) }, { openAppInfo(pkg) })
                list.addView(row)
                val l = initial(a.label)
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
            hint = Prefs.tr(this@HomeActivity, "Zoek een app", "Search for an app")
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            Prefs.style(rf, this)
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
                        open(shown[0].pkg)
                    }
                }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
            setOnEditorActionListener { _, _, _ ->
                if (shown.isNotEmpty()) open(shown[0].pkg)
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

    fun setColor(col: Int) {
        arc.color = col
        track.color = Color.argb(35, Color.red(col), Color.green(col), Color.blue(col))
        invalidate()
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

// ---------- Camera-icoon (wit, met gat voor de lens) ----------

class GlyphView(ctx: Context) : View(ctx) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val s = Math.min(w, h) * 0.6f
        val cx = w / 2f
        val cy = h / 2f
        val bodyW = s
        val bodyH = s * 0.72f
        val left = cx - bodyW / 2f
        val top = cy - bodyH / 2f + s * 0.06f
        val path = Path()
        path.fillType = Path.FillType.EVEN_ODD
        path.addRoundRect(RectF(left, top, left + bodyW, top + bodyH), s * 0.14f, s * 0.14f, Path.Direction.CW)
        path.addCircle(cx, top + bodyH / 2f, bodyH * 0.28f, Path.Direction.CW)
        canvas.drawPath(path, paint)
        val bump = RectF(cx - bodyW * 0.22f, top - s * 0.12f, cx + bodyW * 0.22f, top + s * 0.02f)
        canvas.drawRoundRect(bump, s * 0.05f, s * 0.05f, paint)
    }
}

// ---------- Aan-knop: kleine service die merkt dat het scherm aangaat ----------

fun startFocusService(c: Context) {
    try {
        c.startForegroundService(Intent(c, FocusService::class.java))
    } catch (e: Exception) {
        // starten niet toegestaan op dit moment
    }
}

class FocusService : Service() {
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action != Intent.ACTION_SCREEN_ON) return
            if (Prefs.getMode(c) == Prefs.MODE_DOUBLE_HOME) return
            // Schema voorbij? Dan gaat Niet storen weer uit
            if (!Prefs.isMinimalNow(c)) Dnd.restore(c)
            if (!Prefs.getTrigPower(c)) return
            if (!Prefs.isMinimalNow(c)) return
            Prefs.setPendingAt(c, System.currentTimeMillis())
            try {
                c.startActivity(Intent(c, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) {
                // zonder Weergeven over andere apps staat Android dit niet toe
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel("focus", "Focus Home", NotificationManager.IMPORTANCE_MIN))
        val n = Notification.Builder(this, "focus")
            .setContentTitle("Focus Home")
            .setContentText(Prefs.tr(this, "Let op de aan-knop", "Watching the power button"))
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
        registerReceiver(receiver, IntentFilter(Intent.ACTION_SCREEN_ON))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Prefs.getTrigPower(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        try {
            unregisterReceiver(receiver)
        } catch (e: Exception) {
            // al afgemeld
        }
        super.onDestroy()
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED && Prefs.getTrigPower(context)) {
            startFocusService(context)
        }
    }
}
