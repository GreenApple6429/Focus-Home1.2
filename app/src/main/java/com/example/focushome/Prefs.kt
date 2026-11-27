package com.example.focushome

import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.Typeface
import android.widget.TextView
import java.io.File
import java.util.Calendar

object Prefs {
    const val MODE_AUTO = 0
    const val MODE_ALWAYS_MINIMAL = 1
    const val MODE_ALWAYS_OFF = 2

    data class FontStyle(
        val name: String,
        val family: String,
        val style: Int,
        val caps: Boolean,
        val spacing: Float
    )

    val fonts = listOf(
        FontStyle("Dun (standaard)", "sans-serif-light", Typeface.NORMAL, false, 0f),
        FontStyle("Dun, wijd", "sans-serif-light", Typeface.NORMAL, false, 0.1f),
        FontStyle("Normaal", "sans-serif", Typeface.NORMAL, false, 0f),
        FontStyle("Medium", "sans-serif-medium", Typeface.NORMAL, false, 0f),
        FontStyle("Vet", "sans-serif-black", Typeface.NORMAL, false, 0f),
        FontStyle("Sci-fi (wijde hoofdletters)", "sans-serif-medium", Typeface.NORMAL, true, 0.18f),
        FontStyle("Arcade (vet, hoofdletters)", "sans-serif-black", Typeface.NORMAL, true, 0.1f),
        FontStyle("Modern (strak, hoofdletters)", "sans-serif-light", Typeface.NORMAL, true, 0.25f),
        FontStyle("Smal", "sans-serif-condensed", Typeface.NORMAL, false, 0f),
        FontStyle("Smal, hoofdletters", "sans-serif-condensed", Typeface.BOLD, true, 0.12f),
        FontStyle("Kleine hoofdletters", "sans-serif-smallcaps", Typeface.NORMAL, false, 0.05f),
        FontStyle("Serif", "serif", Typeface.NORMAL, false, 0f),
        FontStyle("Serif cursief", "serif", Typeface.ITALIC, false, 0f),
        FontStyle("Storybook (serif, vet cursief)", "serif", Typeface.BOLD_ITALIC, false, 0f),
        FontStyle("Epic (serif, hoofdletters)", "serif", Typeface.BOLD, true, 0.15f),
        FontStyle("Terminal (monospace)", "monospace", Typeface.NORMAL, false, 0f),
        FontStyle("Terminal, hoofdletters", "monospace", Typeface.BOLD, true, 0.05f),
        FontStyle("Retro (serif monospace)", "serif-monospace", Typeface.NORMAL, false, 0f),
        FontStyle("Handschrift", "cursive", Typeface.NORMAL, false, 0f),
        FontStyle("Casual", "casual", Typeface.NORMAL, false, 0f),
        FontStyle("Eigen lettertype (importeren)", "", Typeface.NORMAL, false, 0f)
    )

    private var customTf: Typeface? = null
    private var customStamp = 0L

    fun customFontFile(c: Context) = File(c.filesDir, "customfont.ttf")

    private fun typefaceFor(c: Context, f: FontStyle): Typeface {
        if (f.family.isEmpty()) {
            val file = customFontFile(c)
            if (file.exists()) {
                if (customTf == null || file.lastModified() != customStamp) {
                    customTf = try {
                        Typeface.createFromFile(file)
                    } catch (e: Exception) {
                        null
                    }
                    customStamp = file.lastModified()
                }
                customTf?.let { return it }
            }
            return Typeface.create("sans-serif", Typeface.NORMAL)
        }
        return Typeface.create(f.family, f.style)
    }

    fun applyFont(c: Context, tv: TextView) {
        val f = fonts[getFont(c)]
        tv.typeface = typefaceFor(c, f)
        tv.isAllCaps = f.caps
        tv.letterSpacing = f.spacing
    }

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
    fun getFont(c: Context): Int = sp(c).getInt("font", 0).coerceIn(0, fonts.size - 1)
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
