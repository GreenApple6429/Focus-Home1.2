package com.example.focushome

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView

class HomeActivity : Activity() {

    private var inDrawer = false
    private lateinit var detector: GestureDetector
    private val light: Typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        detector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent?, vx: Float, vy: Float): Boolean {
                if (!inDrawer && Prefs.getAllowAll(this@HomeActivity) &&
                    vy < -1500 && Math.abs(vy) > Math.abs(vx)
                ) {
                    showDrawer()
                    return true
                }
                return false
            }
        })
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

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        currentFocus?.let { imm.hideSoftInputFromWindow(it.windowToken, 0) }
    }

    private fun launchApp(pkg: String) {
        packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it) }
    }

    private fun appRow(text: CharSequence, size: Float, onClick: () -> Unit) = TextView(this).apply {
        this.text = text
        typeface = light
        textSize = size
        setTextColor(Color.WHITE)
        setPadding(0, dp(10), 0, dp(10))
        setOnClickListener { onClick() }
    }

    private fun rootView() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(Color.BLACK)
        setPadding(dp(32), dp(72), dp(32), dp(24))
    }

    private fun showMinimal() {
        hideKeyboard()
        inDrawer = false
        val root = rootView()

        root.addView(TextClock(this).apply {
            format24Hour = "HH:mm"
            format12Hour = "HH:mm"
            typeface = light
            textSize = 52f
            setTextColor(Color.WHITE)
            setOnLongClickListener { openSettings(); true }
        })
        root.addView(TextClock(this).apply {
            format24Hour = "EEEE d MMMM"
            format12Hour = "EEEE d MMMM"
            typeface = light
            textSize = 15f
            setTextColor(Color.GRAY)
        })
        val status = Prefs.statusLabel(this)
        if (status.isNotEmpty()) {
            root.addView(TextView(this).apply {
                text = status
                typeface = light
                textSize = 13f
                setTextColor(Color.DKGRAY)
                setPadding(0, dp(6), 0, 0)
            })
        }

        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(56), 0, 0)
        }
        val pm = packageManager
        val allowed = Prefs.getAllowed(this)
        val apps = Prefs.launchableApps(this).filter { it.activityInfo.packageName in allowed }
        if (apps.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "Houd de klok ingedrukt om apps te kiezen"
                typeface = light
                textSize = 16f
                setTextColor(Color.GRAY)
            })
        }
        for (ri in apps) {
            val pkg = ri.activityInfo.packageName
            list.addView(appRow(ri.loadLabel(pm), 28f) { launchApp(pkg) })
        }
        root.addView(ScrollView(this).apply {
            addView(list)
            isVerticalScrollBarEnabled = false
        }, LinearLayout.LayoutParams(-1, 0, 1f))

        if (Prefs.getAllowAll(this)) {
            root.addView(TextView(this).apply {
                text = "zoeken  ↑"
                typeface = light
                textSize = 14f
                setTextColor(Color.GRAY)
                setPadding(0, dp(12), 0, 0)
                setOnClickListener { showDrawer() }
            })
        }
        setContentView(root)
    }

    private fun showDrawer() {
        inDrawer = true
        val root = rootView()
        root.setPadding(dp(32), dp(56), dp(32), dp(24))

        val pm = packageManager
        val all = Prefs.launchableApps(this).map {
            Pair(it.loadLabel(pm).toString(), it.activityInfo.packageName)
        }

        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun populate(q: String) {
            list.removeAllViews()
            for ((label, pkg) in all.filter { it.first.contains(q, ignoreCase = true) }) {
                list.addView(appRow(label, 24f) { showMinimal(); launchApp(pkg) })
            }
        }

        val search = EditText(this).apply {
            hint = "zoek een app"
            setHintTextColor(Color.DKGRAY)
            setTextColor(Color.WHITE)
            typeface = light
            textSize = 22f
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_GO
            background = null
            setPadding(0, 0, 0, dp(16))
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { populate(s?.toString() ?: "") }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
            setOnEditorActionListener { v, _, _ ->
                val q = v.text.toString()
                all.firstOrNull { it.first.contains(q, ignoreCase = true) }?.let { hit ->
                    showMinimal()
                    launchApp(hit.second)
                }
                true
            }
        }
        root.addView(search)
        root.addView(ScrollView(this).apply {
            addView(list)
            isVerticalScrollBarEnabled = false
        }, LinearLayout.LayoutParams(-1, 0, 1f))
        populate("")
        setContentView(root)

        search.requestFocus()
        search.post {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(search, 0)
        }
    }
}
