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
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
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
    private lateinit var detector: GestureDetector
    private var wpBitmap: Bitmap? = null
    private var wpStamp = 0L
    private lateinit var container: FrameLayout
    private var current: View? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        detector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (Math.abs(vx) < 1200f || Math.abs(vx) < Math.abs(vy) * 1.5f) return false
                if (inDrawer) {
                    if (vx > 0) {
                        showMinimal()
                        return true
                    }
                    return false
                }
                if (vx < 0) {
                    if (Prefs.getAllowAll(this@HomeActivity)) {
                        showDrawer()
                        return true
                    }
                } else {
                    val pkg = Prefs.getSwipeRightApp(this@HomeActivity)
                    if (pkg != null) {
                        launchApp(pkg, true)
                        return true
                    }
                }
                return false
            }
        })
        container = FrameLayout(this)
        setContentView(container)
        route()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        detector.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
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

    private fun tf(): Typeface =
        Typeface.create(Prefs.fontFamilies[Prefs.getFont(this)], Typeface.NORMAL)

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

    private fun swap(newView: View, dir: Int) {
        container.setBackgroundColor(Color.BLACK)
        val old = current
        current = newView
        if (old == null || dir == 0) {
            container.removeAllViews()
            container.addView(newView, FrameLayout.LayoutParams(-1, -1))
            return
        }
        container.addView(newView, FrameLayout.LayoutParams(-1, -1))
        val w = resources.displayMetrics.widthPixels.toFloat()
        newView.translationX = dir * w
        newView.animate()
            .translationX(0f)
            .setDuration(280)
            .setInterpolator(DecelerateInterpolator(1.5f))
            .start()
        old.animate()
            .translationX(-dir * w * 0.25f)
            .alpha(0f)
            .setDuration(280)
            .setInterpolator(DecelerateInterpolator(1.5f))
            .withEndAction { container.removeView(old) }
            .start()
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

    private fun appRow(text: CharSequence, size: Float, tf: Typeface, onClick: () -> Unit) =
        TextView(this).apply {
            this.text = text
            typeface = tf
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

    private fun clockText(format: String, size: Float, tf: Typeface) = TextClock(this).apply {
        format24Hour = format
        format12Hour = format
        typeface = tf
        textSize = size
        setTextColor(Color.WHITE)
        includeFontPadding = false
    }

    private fun clockViews(tf: Typeface): List<View> = when (Prefs.getClock(this)) {
        0 -> listOf(clockText("HH:mm", 56f, tf))
        1 -> listOf(clockText("HH:mm", 28f, tf))
        2 -> listOf(clockText("HH", 72f, tf), clockText("mm", 72f, tf))
        3 -> listOf(clockText("h:mm a", 44f, tf))
        else -> emptyList()
    }

    private fun frame(content: View): FrameLayout {
        val f = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val bmp = wallpaper()
        if (bmp != null) {
            f.addView(ImageView(this).apply {
                setImageBitmap(bmp)
                scaleType = ImageView.ScaleType.CENTER_CROP
            }, FrameLayout.LayoutParams(-1, -1))
            val a = Prefs.getDim(this) * 255 / 100
            f.addView(View(this).apply {
                setBackgroundColor(Color.argb(a, 0, 0, 0))
            }, FrameLayout.LayoutParams(-1, -1))
        }
        f.addView(content, FrameLayout.LayoutParams(-1, -1))
        return f
    }

    private fun showMinimal(animate: Boolean = true) {
        hideKeyboard()
        val wasDrawer = inDrawer
        inDrawer = false
        val tf = tf()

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
        for (v in clockViews(tf)) header.addView(v)
        header.addView(TextClock(this).apply {
            format24Hour = "EEEE d MMMM"
            format12Hour = "EEEE d MMMM"
            typeface = tf
            textSize = 15f
            setTextColor(Color.LTGRAY)
            setPadding(0, dp(4), 0, 0)
        })
        val status = Prefs.statusLabel(this)
        if (status.isNotEmpty()) {
            header.addView(TextView(this).apply {
                text = status
                typeface = tf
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
                typeface = tf
                textSize = 16f
                setTextColor(Color.GRAY)
            })
        }
        for (ri in apps) {
            val pkg = ri.activityInfo.packageName
            list.addView(appRow(ri.loadLabel(pm), 28f, tf) { launchApp(pkg) })
        }
        content.addView(ScrollView(this).apply {
            addView(list)
            isVerticalScrollBarEnabled = false
        }, LinearLayout.LayoutParams(-1, 0, 1f))

        swap(frame(content), if (animate && wasDrawer) -1 else 0)
    }

    private fun showDrawer() {
        inDrawer = true
        val tf = tf()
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
                list.addView(appRow(label, 24f, tf) {
                    showMinimal(false)
                    launchApp(pkg)
                })
            }
        }

        val search = EditText(this).apply {
            hint = "zoek een app"
            setHintTextColor(Color.DKGRAY)
            setTextColor(Color.WHITE)
            typeface = tf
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
        swap(content, 1)

        if (Prefs.getAutoKeyboard(this)) {
            search.requestFocus()
            search.post {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showSoftInput(search, 0)
            }
        }
    }
}
