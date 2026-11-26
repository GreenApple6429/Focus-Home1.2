package com.example.focushome

import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import java.util.Calendar

object Prefs {
    const val MODE_AUTO = 0
    const val MODE_ALWAYS_MINIMAL = 1
    const val MODE_ALWAYS_OFF = 2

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

    fun getAllowAll(c: Context): Boolean = sp(c).getBoolean("allowAll", false)
    fun setAllowAll(c: Context, v: Boolean) = sp(c).edit().putBoolean("allowAll", v).apply()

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
