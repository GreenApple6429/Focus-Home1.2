package com.example.focushome

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView

class HomeActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        route()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        route()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Op een launcher doet Terug niets
    }

    private fun route() {
        if (Prefs.isMinimalNow(this)) {
            showMinimal()
        } else {
            launchRealLauncher()
            finish()
            overridePendingTransition(0, 0)
        }
    }

    private fun launchRealLauncher() {
        val pkg = Prefs.getRealLauncher(this)
        if (pkg == null) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        val probe = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(pkg)
        val ri = packageManager.resolveActivity(probe, 0)
        if (ri == null) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        val launch = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .setClassName(ri.activityInfo.packageName, ri.activityInfo.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(launch)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun showMinimal() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(dp(32), dp(96), dp(32), dp(32))
        }

        val clock = TextClock(this).apply {
            format24Hour = "HH:mm"
            format12Hour = "HH:mm"
            textSize = 64f
            setTextColor(Color.WHITE)
            setOnLongClickListener {
                startActivity(Intent(this@HomeActivity, MainActivity::class.java))
                true
            }
        }
        val date = TextClock(this).apply {
            format24Hour = "EEEE d MMMM"
            format12Hour = "EEEE d MMMM"
            textSize = 16f
            setTextColor(Color.GRAY)
        }
        root.addView(clock)
        root.addView(date)

        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(48), 0, 0)
        }

        val pm = packageManager
        val allowed = Prefs.getAllowed(this)
        val apps = Prefs.launchableApps(this)
            .filter { it.activityInfo.packageName in allowed }

        if (apps.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "Houd de klok ingedrukt om apps te kiezen"
                setTextColor(Color.GRAY)
                textSize = 16f
            })
        }
        for (ri in apps) {
            val pkg = ri.activityInfo.packageName
            list.addView(TextView(this).apply {
                text = ri.loadLabel(pm)
                setTextColor(Color.WHITE)
                textSize = 26f
                setPadding(0, dp(12), 0, dp(12))
                gravity = Gravity.START
                setOnClickListener {
                    pm.getLaunchIntentForPackage(pkg)?.let { startActivity(it) }
                }
            })
        }

        val scroll = ScrollView(this).apply { addView(list) }
        root.addView(scroll)
        setContentView(root)
        root.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }
}
