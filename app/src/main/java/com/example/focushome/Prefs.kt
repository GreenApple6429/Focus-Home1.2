package com.example.focushome

import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import java.util.Calendar

object Prefs {
    const val MODE_AUTO = 0
    const val MODE_ALWAYS_MINIMAL = 1
    const val MODE_ALWAYS_OFF = 2

    val fontNames = listOf(
        "Dun (standaard)", "Normaal", "Medium", "Serif",
        "Monospace", "Smal", "Casual", "Handschrift"
    )
    val fontFamilies = listOf(
        "sans-serif-light", "sans-serif", "sans-serif-medium", "serif",
        "monospace", "sans-serif-condensed", "casual", "cursive"
    )
    val clockNames = listOf(
        "Groot digitaal", "Klein digitaal", "Gestapeld (uren boven minuten)",
        "12-uurs met am/pm", "Geen klok"
    )

    // Standaardtijden in minuten sinds middernacht
    val defaults = mapOf(
        "schoolStart" to 8 * 60 + 30,
        "schoolEnd" to 15 * 60 + 30,
        "sleepStart" to 23 * 60,
        "sleepEnd" to 7 * 60
    )

    private fun sp(c: Context) = c.getSharedPreferences("focus", Context.MODE_PRIVATE)

    fun getTime(c: Context, key: String): Int = sp(c).getInt(key, defaults.getValue(key))
    fun setTime(c: Context, key: String, minutes: Int) = sp(c).edit().putInt(key, minutes).apply()

    fun getMode(c: Context): Int = sp(c).getInt("mode", MODE_AUTO)
    fun setMode(c: Context, m: Int) = sp(c).edit().putInt("mode", m).apply()

    fun getRealLauncher(c: Context): String? = sp(c).getString("realLauncher", null)
    fun setRealLauncher(c: Context, pkg: String) = sp(c).edit().putString("realLauncher", pkg).apply()

    fun getMinLauncher(c: Context): String? = sp(c).getString("minLauncher", null)
    fun setMinLauncher(c: Context, pkg: String?) = sp(c).edit().putString("minLauncher", pkg).apply()

    // Uiterlijk
    fun getFont(c: Context): Int = sp(c).getInt("font", 0).coerceIn(0, fontFamilies.size - 1)
    fun setFont(c: Context, i: Int) = sp(c).edit().putInt("font", i).apply()

    fun getClock(c: Context): Int = sp(c).getInt("clock", 0).coerceIn(0, clockNames.size - 1)
    fun setClock(c: Context, i: Int) = sp(c).edit().putInt("clock", i).apply()

    fun getDim(c: Context): Int = sp(c).getInt("dim", 40)
    fun setDim(c: Context, v: Int) = sp(c).edit().putInt("dim", v).apply()

    // Gebaren
    fun getAllowAll(c: Context): Boolean = sp(c).getBoolean("allowAllApps", true)
    fun setAllowAll(c: Context, v: Boolean) = sp(c).edit().putBoolean("allowAllApps", v).apply()

    fun getAutoKeyboard(c: Context): Boolean = sp(c).getBoolean("autoKeyboard", true)
    fun setAutoKeyboard(c: Context, v: Boolean) = sp(c).edit().putBoolean("autoKeyboard", v).apply()

    fun getSwipeRightApp(c: Context): String? = sp(c).getString("swipeRightApp", null)
    fun setSwipeRightApp(c: Context, pkg: String?) = sp(c).edit().putString("swipeRightApp", pkg).apply()

    fun getAllowed(c: Context): Set<String> =
        HashSet(sp(c).getStringSet("allowed", emptySet()) ?: emptySet())

    fun setAllowed(c: Context, set: Set<String>) =
        sp(c).edit().putStringSet("allowed", HashSet(set)).apply()

    fun fmt(minutes: Int) = "%02d:%02d".format(minutes / 60, minutes % 60)

    private fun inWindow(now: Int, s: Int, e: Int) =
        if (s <= e) now in s until e else (now >= s || now < e)

    fun isMinimalNow(c: Context): Boolean {
        when (getMode(c)) {
            MODE_ALWAYS_MINIMAL -> return true
            MODE_ALWAYS_OFF -> return false
        }
        val cal = Calendar.getInstance()
        val now = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val weekday = dow in Calendar.MONDAY..Calendar.FRIDAY
        val school = weekday && inWindow(now, getTime(c, "schoolStart"), getTime(c, "schoolEnd"))
        val sleep = inWindow(now, getTime(c, "sleepStart"), getTime(c, "sleepEnd"))
        return school || sleep
    }

    fun statusLabel(c: Context): String {
        if (getMode(c) == MODE_ALWAYS_MINIMAL) return "Focusmodus aan"
        val cal = Calendar.getInstance()
        val now = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val weekday = dow in Calendar.MONDAY..Calendar.FRIDAY
        if (weekday && inWindow(now, getTime(c, "schoolStart"), getTime(c, "schoolEnd")))
            return "Schooltijd · tot " + fmt(getTime(c, "schoolEnd"))
        if (inWindow(now, getTime(c, "sleepStart"), getTime(c, "sleepEnd")))
            return "Slaaptijd · tot " + fmt(getTime(c, "sleepEnd"))
        return ""
    }

    fun homeLaunchers(c: Context): List<ResolveInfo> {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return c.packageManager.queryIntentActivities(i, 0)
            .filter { it.activityInfo.packageName != c.packageName }
    }

    fun launchableApps(c: Context): List<ResolveInfo> {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val pm = c.packageManager
        return pm.queryIntentActivities(i, 0)
            .filter { it.activityInfo.packageName != c.packageName }
            .sortedBy { it.loadLabel(pm).toString().lowercase() }
    }
}
