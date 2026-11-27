package com.example.focushome

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ResolveInfo
import android.graphics.Typeface
import android.os.BatteryManager
import android.widget.TextView
import java.io.File
import java.util.Calendar

object Prefs {
    const val MODE_AUTO = 0
    const val MODE_ALWAYS_MINIMAL = 1
    const val MODE_ALWAYS_OFF = 2
    const val MODE_CHARGING = 3
    const val MODE_DOUBLE_HOME = 4
    const val MODE_AUTOMATION = 5

    val modeNames = listOf(
        "Schema: school- en slaaptijd (Home-knop)",
        "Altijd minimalistisch (Home-knop)",
        "Altijd uit (normale launcher)",
        "Aan de lader (Home-knop)",
        "Dubbel op de Home-knop drukken",
        "Automatisering (MacroDroid/Tasker)"
    )
    const val CUSTOM_FONT_NAME = "Eigen lettertype (importeren)"

    data class FontStyle(
        val name: String,
        val family: String,
        val style: Int,
        val caps: Boolean,
        val spacing: Float
    )

    private val builtinFonts = listOf(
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
        FontStyle("Casual", "casual", Typeface.NORMAL, false, 0f)
    )

    val clockNames = listOf(
        "Groot digitaal", "Klein digitaal", "Gestapeld (uren boven minuten)",
        "12-uurs met am/pm", "Geen klok", "Gecentreerd met accu-ring"
    )

    // ---------- Lettertypes ----------

    private var assetFontsCache: List<FontStyle>? = null
    private val assetCache = HashMap<String, Typeface?>()
    private var customTf: Typeface? = null
    private var customStamp = 0L

    private fun assetFontList(c: Context): List<FontStyle> {
        assetFontsCache?.let { return it }
        val list = try {
            (c.assets.list("fonts") ?: emptyArray())
                .filter { it.endsWith(".ttf", true) || it.endsWith(".otf", true) }
                .sorted()
                .map {
                    FontStyle(it.substringBeforeLast('.'), "asset:fonts/$it", Typeface.NORMAL, false, 0f)
                }
        } catch (e: Exception) {
            emptyList()
        }
        assetFontsCache = list
        return list
    }

    fun allFonts(c: Context): List<FontStyle> =
        builtinFonts + assetFontList(c) +
            FontStyle(CUSTOM_FONT_NAME, "", Typeface.NORMAL, false, 0f)

    fun customFontFile(c: Context) = File(c.filesDir, "customfont.ttf")

    private fun assetTypeface(c: Context, path: String): Typeface? {
        if (assetCache.containsKey(path)) return assetCache[path]
        var tf: Typeface? = try {
            Typeface.Builder(c.assets, path).setFontVariationSettings("'wght' 400").build()
        } catch (e: Exception) {
            null
        }
        if (tf == null) {
            tf = try {
                Typeface.createFromAsset(c.assets, path)
            } catch (e: Exception) {
                null
            }
        }
        assetCache[path] = tf
        return tf
    }

    private fun typefaceFor(c: Context, f: FontStyle): Typeface {
        if (f.family.startsWith("asset:")) {
            return assetTypeface(c, f.family.removePrefix("asset:"))
                ?: Typeface.create("sans-serif", Typeface.NORMAL)
        }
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

    fun getFontName(c: Context): String {
        val s = sp(c).getString("fontName", null)
        if (s != null) return s
        val idx = sp(c).getInt("font", 0)
        return if (idx >= builtinFonts.size) CUSTOM_FONT_NAME else builtinFonts[idx.coerceAtLeast(0)].name
    }

    fun setFontName(c: Context, name: String) = sp(c).edit().putString("fontName", name).apply()

    fun getFont(c: Context): FontStyle {
        val name = getFontName(c)
        return allFonts(c).firstOrNull { it.name == name } ?: builtinFonts[0]
    }

    fun applyFont(c: Context, tv: TextView) {
        val f = getFont(c)
        tv.typeface = typefaceFor(c, f)
        tv.isAllCaps = f.caps
        tv.letterSpacing = f.spacing
    }

    // ---------- Schema ----------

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

    fun getForced(c: Context): Boolean = sp(c).getBoolean("forced", false)
    fun setForced(c: Context, v: Boolean) = sp(c).edit().putBoolean("forced", v).apply()

    fun getLastHome(c: Context): Long = sp(c).getLong("lastHome", 0L)
    fun setLastHome(c: Context, v: Long) = sp(c).edit().putLong("lastHome", v).apply()

    fun isCharging(c: Context): Boolean {
        val i = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
    }

    fun getRealLauncher(c: Context): String? = sp(c).getString("realLauncher", null)
    fun setRealLauncher(c: Context, pkg: String) = sp(c).edit().putString("realLauncher", pkg).apply()

    fun getMinLauncher(c: Context): String? = sp(c).getString("minLauncher", null)
    fun setMinLauncher(c: Context, pkg: String?) = sp(c).edit().putString("minLauncher", pkg).apply()

    // ---------- Uiterlijk ----------

    fun getClock(c: Context): Int = sp(c).getInt("clock", 0).coerceIn(0, clockNames.size - 1)
    fun setClock(c: Context, i: Int) = sp(c).edit().putInt("clock", i).apply()

    fun getDim(c: Context): Int = sp(c).getInt("dim", 40)
    fun setDim(c: Context, v: Int) = sp(c).edit().putInt("dim", v).apply()

    fun getHomeText(c: Context): Int = sp(c).getInt("homeText", 28)
    fun setHomeText(c: Context, v: Int) = sp(c).edit().putInt("homeText", v).apply()

    fun getDrawerText(c: Context): Int = sp(c).getInt("drawerText", 24)
    fun setDrawerText(c: Context, v: Int) = sp(c).edit().putInt("drawerText", v).apply()

    // ---------- Gebaren en zoeken ----------

    fun getAllowAll(c: Context): Boolean = sp(c).getBoolean("allowAllApps", true)
    fun setAllowAll(c: Context, v: Boolean) = sp(c).edit().putBoolean("allowAllApps", v).apply()

    fun getAutoKeyboard(c: Context): Boolean = sp(c).getBoolean("autoKeyboard", true)
    fun setAutoKeyboard(c: Context, v: Boolean) = sp(c).edit().putBoolean("autoKeyboard", v).apply()

    fun getAutoOpen(c: Context): Boolean = sp(c).getBoolean("autoOpenSingle", false)
    fun setAutoOpen(c: Context, v: Boolean) = sp(c).edit().putBoolean("autoOpenSingle", v).apply()

    fun getSwipeRightApp(c: Context): String? = sp(c).getString("swipeRightApp", null)
    fun setSwipeRightApp(c: Context, pkg: String?) = sp(c).edit().putString("swipeRightApp", pkg).apply()

    // ---------- Snelkoppelingen onderaan (0 = links, 1 = rechts) ----------

    fun getShortcutApp(c: Context, side: Int): String? = sp(c).getString("shortcutApp$side", null)
    fun setShortcutApp(c: Context, side: Int, pkg: String?) =
        sp(c).edit().putString("shortcutApp$side", pkg).apply()

    fun getShortcutIcon(c: Context, side: Int): Int = sp(c).getInt("shortcutIcon$side", side)
    fun setShortcutIcon(c: Context, side: Int, v: Int) =
        sp(c).edit().putInt("shortcutIcon$side", v).apply()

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
            MODE_CHARGING -> return isCharging(c)
            MODE_AUTOMATION -> return getForced(c)
            MODE_DOUBLE_HOME -> return false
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
        when (getMode(c)) {
            MODE_ALWAYS_MINIMAL -> return "Focusmodus aan"
            MODE_CHARGING -> return "Aan de lader"
            MODE_AUTOMATION -> return "Focus actief"
            MODE_DOUBLE_HOME -> return "Dubbel op Home om terug te gaan"
        }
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

    fun launchableApps(c: Context, includeSelf: Boolean = false): List<ResolveInfo> {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val pm = c.packageManager
        return pm.queryIntentActivities(i, 0)
            .filter { includeSelf || it.activityInfo.packageName != c.packageName }
            .sortedBy { it.loadLabel(pm).toString().lowercase() }
    }
}
