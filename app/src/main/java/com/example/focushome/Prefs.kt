package com.example.focushome

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.BatteryManager
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import java.io.File
import java.util.Calendar
import java.util.Locale

object Prefs {
    const val MODE_AUTO = 0
    const val MODE_ALWAYS_MINIMAL = 1
    const val MODE_ALWAYS_OFF = 2
    const val MODE_CHARGING = 3
    const val MODE_DOUBLE_HOME = 4
    const val CUSTOM_FONT_NAME = "Eigen lettertype (importeren)"
    const val CLOCK_RING = 5
    const val CLOCK_CUSTOM = 6

    private fun sp(c: Context) = c.getSharedPreferences("focus", Context.MODE_PRIVATE)

    // ---------- Taal ----------

    fun getFirstRunDone(c: Context): Boolean = sp(c).getBoolean("firstRunDone", false)
    fun setFirstRunDone(c: Context, v: Boolean) = sp(c).edit().putBoolean("firstRunDone", v).apply()

    // 0 = nog niets gedaan, 1 = startscherm-keuze getoond, 2 = klaar
    fun getSetupStage(c: Context): Int = sp(c).getInt("setupStage", 0)
    fun setSetupStage(c: Context, v: Int) = sp(c).edit().putInt("setupStage", v).apply()

    fun getLang(c: Context): Int = sp(c).getInt("lang", 0)
    fun setLang(c: Context, v: Int) = sp(c).edit().putInt("lang", v).apply()

    fun tr(c: Context, nl: String, en: String): String = if (getLang(c) == 1) en else nl

    fun localized(base: Context): Context {
        val loc = Locale(if (getLang(base) == 1) "en" else "nl")
        Locale.setDefault(loc)
        val cfg = Configuration(base.resources.configuration)
        cfg.setLocale(loc)
        return base.createConfigurationContext(cfg)
    }

    fun modeNames(c: Context) = listOf(
        tr(c, "Schema: school- en slaaptijd", "Schedule: school and sleep time"),
        tr(c, "Altijd minimalistisch", "Always minimalist"),
        tr(c, "Altijd uit (normale launcher)", "Always off (normal launcher)"),
        tr(c, "Aan de lader", "While charging"),
        tr(c, "Dubbel op de Home-knop drukken", "Double-press the Home button")
    )

    fun clockNames(c: Context) = listOf(
        tr(c, "Groot digitaal", "Large digital"),
        tr(c, "Klein digitaal", "Small digital"),
        tr(c, "Gestapeld (uren boven minuten)", "Stacked (hours above minutes)"),
        tr(c, "12-uurs met am/pm", "12-hour with am/pm"),
        tr(c, "Geen klok", "No clock"),
        tr(c, "Gecentreerd met accu-ring", "Centered with battery ring"),
        tr(c, "Eigen klokstijl", "Custom clock style"),
        tr(c, "Extra minimalistisch (alleen een kleine tijd)", "Extra minimalist (just a small time)"),
        tr(c, "Modern (datum boven de tijd)", "Modern (date above the time)"),
        tr(c, "Gestapeld groot, gecentreerd", "Large stacked, centered"),
        tr(c, "Compact, rechts uitgelijnd", "Compact, right-aligned"),
        tr(c, "Als zin (Het is 22:13)", "As a sentence (It is 22:13)")
    )

    // Volgorde in het keuzemenu (de eigen klokstijl staat onderaan)
    val clockOrder = listOf(0, 1, 2, 3, 4, 5, 7, 8, 9, 10, 11, 6)

    private val colorHex = listOf(
        "#FFFFFF", "#BBBBBB", "#FF5252", "#FFA726", "#FFEE58",
        "#66BB6A", "#26C6DA", "#42A5F5", "#AB47BC", "#F06292"
    )

    fun colorNames(c: Context) = listOf(
        tr(c, "Wit", "White"), tr(c, "Lichtgrijs", "Light gray"), tr(c, "Rood", "Red"),
        tr(c, "Oranje", "Orange"), tr(c, "Geel", "Yellow"), tr(c, "Groen", "Green"),
        tr(c, "Cyaan", "Cyan"), tr(c, "Blauw", "Blue"), tr(c, "Paars", "Purple"), tr(c, "Roze", "Pink")
    )

    fun colorOf(i: Int): Int = Color.parseColor(colorHex[i.coerceIn(0, colorHex.size - 1)])

    // ---------- Lettertypes ----------

    data class FontStyle(
        val name: String,
        val family: String,
        val style: Int,
        val caps: Boolean,
        val spacing: Float
    )

    class ResolvedFont(val tf: Typeface, val caps: Boolean, val spacing: Float)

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

    private val fontNamesEn = mapOf(
        "Dun (standaard)" to "Thin (default)",
        "Dun, wijd" to "Thin, wide",
        "Normaal" to "Normal",
        "Vet" to "Bold",
        "Sci-fi (wijde hoofdletters)" to "Sci-fi (wide capitals)",
        "Arcade (vet, hoofdletters)" to "Arcade (bold, capitals)",
        "Modern (strak, hoofdletters)" to "Modern (sleek, capitals)",
        "Smal" to "Narrow",
        "Smal, hoofdletters" to "Narrow, capitals",
        "Kleine hoofdletters" to "Small caps",
        "Serif cursief" to "Serif italic",
        "Storybook (serif, vet cursief)" to "Storybook (serif, bold italic)",
        "Epic (serif, hoofdletters)" to "Epic (serif, capitals)",
        "Terminal, hoofdletters" to "Terminal, capitals",
        "Handschrift" to "Handwriting",
        CUSTOM_FONT_NAME to "Own font (import)"
    )

    fun fontDisplayName(c: Context, f: FontStyle): String =
        if (getLang(c) == 1) (fontNamesEn[f.name] ?: f.name) else f.name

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

    fun userFontDir(c: Context) = File(c.filesDir, "userfonts")

    private val userCache = HashMap<String, Pair<Long, Typeface?>>()

    private fun userFontList(c: Context): List<FontStyle> {
        val files = userFontDir(c).listFiles() ?: return emptyList()
        return files.filter { it.isFile }
            .sortedBy { it.name.lowercase() }
            .map {
                FontStyle("★ " + it.name.substringBeforeLast('.'), "user:" + it.name, Typeface.NORMAL, false, 0f)
            }
    }

    private fun userTypeface(file: File): Typeface? {
        val hit = userCache[file.path]
        if (hit != null && hit.first == file.lastModified()) return hit.second
        val tf = try {
            Typeface.createFromFile(file)
        } catch (e: Exception) {
            null
        }
        userCache[file.path] = Pair(file.lastModified(), tf)
        return tf
    }

    fun isUserFont(c: Context, name: String): Boolean =
        userFontList(c).any { it.name == name }

    fun deleteUserFont(c: Context, name: String): Boolean {
        val f = userFontList(c).firstOrNull { it.name == name } ?: return false
        val ok = File(userFontDir(c), f.family.removePrefix("user:")).delete()
        if (getFontName(c) == name) setFontName(c, builtinFonts[0].name)
        return ok
    }

    fun allFonts(c: Context): List<FontStyle> =
        builtinFonts + assetFontList(c) + userFontList(c)

    fun customFontFile(c: Context) = File(c.filesDir, "customfont.ttf")

    private fun weightFor(path: String): Int {
        val n = path.substringAfterLast('/').substringBeforeLast('.')
        return when {
            n.endsWith(" Black", true) -> 900
            n.endsWith(" ExtraBold", true) -> 800
            n.endsWith(" Bold", true) -> 700
            n.endsWith(" SemiBold", true) -> 600
            n.endsWith(" Medium", true) -> 500
            n.endsWith(" Light", true) -> 300
            n.endsWith(" Thin", true) -> 200
            else -> 400
        }
    }

    private fun assetTypeface(c: Context, path: String): Typeface? {
        if (assetCache.containsKey(path)) return assetCache[path]
        var tf: Typeface? = try {
            Typeface.Builder(c.assets, path).setFontVariationSettings("'wght' " + weightFor(path)).build()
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
        if (f.family.startsWith("user:")) {
            return userTypeface(File(userFontDir(c), f.family.removePrefix("user:")))
                ?: Typeface.create("sans-serif", Typeface.NORMAL)
        }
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

    fun resolveFont(c: Context): ResolvedFont {
        val f = getFont(c)
        return ResolvedFont(typefaceFor(c, f), f.caps, f.spacing)
    }

    fun style(rf: ResolvedFont, tv: TextView) {
        tv.typeface = rf.tf
        tv.isAllCaps = rf.caps
        tv.letterSpacing = rf.spacing
    }

    fun applyFont(c: Context, tv: TextView) = style(resolveFont(c), tv)

    // ---------- Schema ----------

    val defaults = mapOf(
        "schoolStart" to 8 * 60 + 30,
        "schoolEnd" to 15 * 60 + 30,
        "sleepStart" to 23 * 60,
        "sleepEnd" to 7 * 60
    )

    fun getTime(c: Context, key: String): Int = sp(c).getInt(key, defaults.getValue(key))
    fun setTime(c: Context, key: String, minutes: Int) = sp(c).edit().putInt(key, minutes).apply()

    // Dagen per schema als bitmask: bit (Calendar.DAY_OF_WEEK - 1). Zondag = bit 0, maandag = bit 1, ...
    fun getDays(c: Context, key: String): Int =
        sp(c).getInt(key, if (key == "schoolDays") 62 else 127)
    fun setDays(c: Context, key: String, v: Int) = sp(c).edit().putInt(key, v).apply()

    fun getMode(c: Context): Int {
        val m = sp(c).getInt("mode", MODE_AUTO)
        return if (m > MODE_DOUBLE_HOME || m < 0) MODE_AUTO else m
    }
    fun setMode(c: Context, m: Int) = sp(c).edit().putInt("mode", m).apply()

    fun getLastHome(c: Context): Long = sp(c).getLong("lastHome", 0L)
    fun setLastHome(c: Context, v: Long) = sp(c).edit().putLong("lastHome", v).apply()

    fun isCharging(c: Context): Boolean {
        val i = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
    }

    // Eigen keuze, of anders automatisch de systeem-launcher (zodat een verse installatie meteen werkt)
    fun autoLauncher(c: Context): String? {
        val l = homeLaunchers(c)
        val sys = l.firstOrNull { (it.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 }
        return (sys ?: l.firstOrNull())?.activityInfo?.packageName
    }

    fun getSavedLauncher(c: Context): String? = sp(c).getString("realLauncher", null)
    fun getRealLauncher(c: Context): String? = getSavedLauncher(c) ?: autoLauncher(c)
    fun setRealLauncher(c: Context, pkg: String) = sp(c).edit().putString("realLauncher", pkg).apply()

    fun getMinLauncher(c: Context): String? = sp(c).getString("minLauncher", null)
    fun setMinLauncher(c: Context, pkg: String?) = sp(c).edit().putString("minLauncher", pkg).apply()

    // ---------- Uiterlijk ----------

    fun getClock(c: Context): Int = sp(c).getInt("clock", 0).coerceIn(0, 11)
    fun setClock(c: Context, i: Int) = sp(c).edit().putInt("clock", i).apply()

    fun getDim(c: Context): Int = sp(c).getInt("dim", 40)
    fun setDim(c: Context, v: Int) = sp(c).edit().putInt("dim", v).apply()

    fun getHomeText(c: Context): Int = sp(c).getInt("homeText", 28)
    fun setHomeText(c: Context, v: Int) = sp(c).edit().putInt("homeText", v).apply()

    fun getDrawerText(c: Context): Int = sp(c).getInt("drawerText", 24)
    fun setDrawerText(c: Context, v: Int) = sp(c).edit().putInt("drawerText", v).apply()

    fun getClockScale(c: Context): Int = sp(c).getInt("clockScale", 100)
    fun setClockScale(c: Context, v: Int) = sp(c).edit().putInt("clockScale", v).apply()

    // Eigen klokstijl
    fun getCFormat(c: Context): String = sp(c).getString("cFormat", "HH:mm") ?: "HH:mm"
    fun setCFormat(c: Context, v: String) = sp(c).edit().putString("cFormat", v).apply()
    fun getCDateFormat(c: Context): String = sp(c).getString("cDateFormat", "EEEE d MMMM") ?: "EEEE d MMMM"
    fun setCDateFormat(c: Context, v: String) = sp(c).edit().putString("cDateFormat", v).apply()
    fun getCSize(c: Context): Int = sp(c).getInt("cSize", 56)
    fun setCSize(c: Context, v: Int) = sp(c).edit().putInt("cSize", v).apply()
    fun getCAlign(c: Context): Int = sp(c).getInt("cAlign", 0)
    fun setCAlign(c: Context, v: Int) = sp(c).edit().putInt("cAlign", v).apply()
    fun getCColor(c: Context): Int = sp(c).getInt("cColor", 0)
    fun setCColor(c: Context, v: Int) = sp(c).edit().putInt("cColor", v).apply()
    fun getCStacked(c: Context): Boolean = sp(c).getBoolean("cStacked", false)
    fun setCStacked(c: Context, v: Boolean) = sp(c).edit().putBoolean("cStacked", v).apply()
    fun getCRing(c: Context): Boolean = sp(c).getBoolean("cRing", false)
    fun setCRing(c: Context, v: Boolean) = sp(c).edit().putBoolean("cRing", v).apply()
    fun getCDate(c: Context): Boolean = sp(c).getBoolean("cDate", true)
    fun setCDate(c: Context, v: Boolean) = sp(c).edit().putBoolean("cDate", v).apply()

    // ---------- Gebaren en zoeken ----------

    fun getAllowAll(c: Context): Boolean = sp(c).getBoolean("allowAllApps", true)
    fun setAllowAll(c: Context, v: Boolean) = sp(c).edit().putBoolean("allowAllApps", v).apply()

    fun getAutoKeyboard(c: Context): Boolean = sp(c).getBoolean("autoKeyboard", true)
    fun setAutoKeyboard(c: Context, v: Boolean) = sp(c).edit().putBoolean("autoKeyboard", v).apply()

    fun getAutoOpen(c: Context): Boolean = sp(c).getBoolean("autoOpenSingle", false)
    fun setAutoOpen(c: Context, v: Boolean) = sp(c).edit().putBoolean("autoOpenSingle", v).apply()

    fun getSwipeRightApp(c: Context): String? = sp(c).getString("swipeRightApp", null)
    fun setSwipeRightApp(c: Context, pkg: String?) = sp(c).edit().putString("swipeRightApp", pkg).apply()

    // Snelkoppeling rechtsonder ("camera" = de standaard camera-app)
    fun getShortcutApp(c: Context): String? = sp(c).getString("scApp", null)
    fun setShortcutApp(c: Context, pkg: String?) = sp(c).edit().putString("scApp", pkg).apply()
    fun getShortcutIcon(c: Context): Int = sp(c).getInt("scIcon", 0)
    fun setShortcutIcon(c: Context, v: Int) = sp(c).edit().putInt("scIcon", v).apply()

    fun getShortcutSize(c: Context): Int = sp(c).getInt("scSize", 64)
    fun setShortcutSize(c: Context, v: Int) = sp(c).edit().putInt("scSize", v).apply()

    // Positie van de klok: verschuiving in dp ten opzichte van de standaardplek
    fun getClockDx(c: Context): Float = sp(c).getFloat("clockDx", 0f)
    fun getClockDy(c: Context): Float = sp(c).getFloat("clockDy", 0f)
    fun setClockOffset(c: Context, dx: Float, dy: Float) =
        sp(c).edit().putFloat("clockDx", dx).putFloat("clockDy", dy).apply()

    // Waarmee wordt het minimalistische scherm geactiveerd?
    fun getTrigHome(c: Context): Boolean = sp(c).getBoolean("trigHome", true)
    fun setTrigHome(c: Context, v: Boolean) = sp(c).edit().putBoolean("trigHome", v).apply()
    fun getPendingAt(c: Context): Long = sp(c).getLong("pendingAt", 0L)
    fun setPendingAt(c: Context, v: Long) = sp(c).edit().putLong("pendingAt", v).apply()

    fun getHideBars(c: Context): Boolean = sp(c).getBoolean("hideBars", false)
    fun setHideBars(c: Context, v: Boolean) = sp(c).edit().putBoolean("hideBars", v).apply()

    // Bellen tijdens Niet storen: 0 iedereen, 1 contacten, 2 favorieten, 3 niet aanpassen
    fun getDndCalls(c: Context): Int = sp(c).getInt("dndCalls", 0)
    fun setDndCalls(c: Context, v: Int) = sp(c).edit().putInt("dndCalls", v).apply()
    fun getDndPolicy(c: Context): String = sp(c).getString("dndPolicy", "") ?: ""
    fun setDndPolicy(c: Context, v: String) = sp(c).edit().putString("dndPolicy", v).apply()

    // Niet storen
    fun getDndOn(c: Context): Boolean = sp(c).getBoolean("dndOn", false)
    fun setDndOn(c: Context, v: Boolean) = sp(c).edit().putBoolean("dndOn", v).apply()
    fun getDndLevel(c: Context): Int = sp(c).getInt("dndLevel", 0)
    fun setDndLevel(c: Context, v: Int) = sp(c).edit().putInt("dndLevel", v).apply()
    fun getDndActive(c: Context): Boolean = sp(c).getBoolean("dndActive", false)
    fun setDndActive(c: Context, v: Boolean) = sp(c).edit().putBoolean("dndActive", v).apply()
    fun getDndPrev(c: Context): Int = sp(c).getInt("dndPrev", 1)
    fun setDndPrev(c: Context, v: Int) = sp(c).edit().putInt("dndPrev", v).apply()
    fun getDndSet(c: Context): Int = sp(c).getInt("dndSet", 0)
    fun setDndSet(c: Context, v: Int) = sp(c).edit().putInt("dndSet", v).apply()

    // Aan-knop
    fun getTrigPower(c: Context): Boolean = sp(c).getBoolean("trigPower", false)
    fun setTrigPower(c: Context, v: Boolean) = sp(c).edit().putBoolean("trigPower", v).apply()

    fun getAllowed(c: Context): Set<String> =
        HashSet(sp(c).getStringSet("allowed", emptySet()) ?: emptySet())

    fun setAllowed(c: Context, set: Set<String>) =
        sp(c).edit().putStringSet("allowed", HashSet(set)).apply()

    fun fmt(minutes: Int) = "%02d:%02d".format(minutes / 60, minutes % 60)

    private fun inWindow(now: Int, s: Int, e: Int) =
        if (s <= e) now in s until e else (now >= s || now < e)

    // Een venster dat over middernacht loopt, hoort bij de dag waarop het begon.
    private fun windowActive(c: Context, startKey: String, endKey: String, daysKey: String, now: Int, dow: Int): Boolean {
        val s = getTime(c, startKey)
        val e = getTime(c, endKey)
        if (!inWindow(now, s, e)) return false
        val day = if (s > e && now < e) {
            if (dow == Calendar.SUNDAY) Calendar.SATURDAY else dow - 1
        } else {
            dow
        }
        return ((getDays(c, daysKey) shr (day - 1)) and 1) == 1
    }

    fun isMinimalNow(c: Context): Boolean {
        when (getMode(c)) {
            MODE_ALWAYS_MINIMAL -> return true
            MODE_ALWAYS_OFF -> return false
            MODE_CHARGING -> return isCharging(c)
            MODE_DOUBLE_HOME -> return false
        }
        val cal = Calendar.getInstance()
        val now = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val school = windowActive(c, "schoolStart", "schoolEnd", "schoolDays", now, dow)
        val sleep = windowActive(c, "sleepStart", "sleepEnd", "sleepDays", now, dow)
        return school || sleep
    }

    fun statusLabel(c: Context): String {
        when (getMode(c)) {
            MODE_ALWAYS_MINIMAL -> return tr(c, "Focusmodus aan", "Focus mode on")
            MODE_CHARGING -> return tr(c, "Aan de lader", "Charging")
            MODE_DOUBLE_HOME -> return tr(c, "Dubbel op Home om terug te gaan", "Double-press Home to go back")
        }
        return ""
    }

    fun homeLaunchers(c: Context): List<ResolveInfo> {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return c.packageManager.queryIntentActivities(i, 0)
            .filter { it.activityInfo.packageName != c.packageName }
    }
}

// ---------- App-lijst met labels in het geheugen (sorteren met loadLabel was traag) ----------

data class AppEntry(val label: String, val pkg: String)

object AppCache {
    private var list: List<AppEntry>? = null
    private var stamp = 0L

    fun get(c: Context, includeSelf: Boolean, force: Boolean = false): List<AppEntry> {
        val now = System.currentTimeMillis()
        var l = list
        if (l == null || force || now - stamp > 30000L) {
            l = load(c)
            list = l
            stamp = now
        }
        return l.filter { includeSelf || it.pkg != c.packageName }
    }

    private fun load(c: Context): List<AppEntry> {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val pm = c.packageManager
        return pm.queryIntentActivities(i, 0)
            .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .distinctBy { it.pkg }
            .sortedBy { it.label.lowercase() }
    }
}

// ---------- Gedeelde bouwstenen voor het startscherm en de voorvertoning ----------

object UiKit {
    private var wpBitmap: Bitmap? = null
    private var wpStamp = 0L

    fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()

    fun wallpaper(c: Context): Bitmap? {
        val f = File(c.filesDir, "wallpaper.jpg")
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

    private fun clockText(c: Context, rf: Prefs.ResolvedFont, format: String, size: Float, color: Int) =
        TextClock(c).apply {
            format24Hour = format
            format12Hour = format
            Prefs.style(rf, this)
            textSize = size
            setTextColor(color)
            includeFontPadding = false
        }

    private fun dateText(c: Context, rf: Prefs.ResolvedFont, format: String, size: Float, color: Int) =
        TextClock(c).apply {
            format24Hour = format
            format12Hour = format
            Prefs.style(rf, this)
            textSize = size
            setTextColor(color)
            setPadding(0, dp(c, 4), 0, 0)
        }

    private fun ringBox(c: Context, color: Int, inner: List<View>): FrameLayout {
        val box = FrameLayout(c)
        box.clipChildren = false
        val ring = ClockRingView(c)
        ring.setColor(color)
        box.addView(ring, FrameLayout.LayoutParams(-1, -1))
        val center = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        for (v in inner) center.addView(v, LinearLayout.LayoutParams(-2, -2))
        box.addView(center, FrameLayout.LayoutParams(-1, -1))
        return box
    }

    fun textGravity(c: Context): Int = when (Prefs.getClock(c)) {
        Prefs.CLOCK_RING -> Gravity.CENTER_HORIZONTAL
        Prefs.CLOCK_CUSTOM -> when (Prefs.getCAlign(c)) {
            1 -> Gravity.CENTER_HORIZONTAL
            2 -> Gravity.END
            else -> Gravity.START
        }
        9 -> Gravity.CENTER_HORIZONTAL
        10 -> Gravity.END
        else -> Gravity.START
    }

    fun clockHeader(c: Context, rf: Prefs.ResolvedFont): LinearLayout {
        val h = LinearLayout(c)
        h.orientation = LinearLayout.VERTICAL
        h.gravity = textGravity(c)
        h.setPadding(dp(c, 12), dp(c, 12), dp(c, 12), dp(c, 12))
        h.clipChildren = false
        h.clipToPadding = false
        val date = "EEEE d MMMM"
        val white = Color.WHITE
        val k = Prefs.getClockScale(c) / 100f
        fun add(v: View) = h.addView(v, LinearLayout.LayoutParams(-2, -2))
        when (Prefs.getClock(c)) {
            0 -> {
                add(clockText(c, rf, "HH:mm", 56f * k, white))
                add(dateText(c, rf, date, 15f, Color.LTGRAY))
            }
            1 -> {
                add(clockText(c, rf, "HH:mm", 28f * k, white))
                add(dateText(c, rf, date, 15f, Color.LTGRAY))
            }
            2 -> {
                add(clockText(c, rf, "HH", 72f * k, white))
                add(clockText(c, rf, "mm", 72f * k, white))
                add(dateText(c, rf, date, 15f, Color.LTGRAY))
            }
            3 -> {
                add(clockText(c, rf, "h:mm a", 44f * k, white))
                add(dateText(c, rf, date, 15f, Color.LTGRAY))
            }
            4 -> add(dateText(c, rf, date, 15f, Color.LTGRAY))
            Prefs.CLOCK_RING -> {
                val box = ringBox(
                    c, white, listOf(
                        clockText(c, rf, "HH:mm", 52f * k, white),
                        dateText(c, rf, date, 14f * k.coerceIn(0.8f, 1.4f), Color.LTGRAY)
                    )
                )
                val rd = dp(c, (250 * k).toInt().coerceIn(150, 400))
                h.addView(box, LinearLayout.LayoutParams(rd, rd))
            }
            7 -> add(clockText(c, rf, "HH:mm", 22f * k, white))
            8 -> {
                val d = dateText(c, rf, date, 12f, Color.LTGRAY)
                d.isAllCaps = true
                d.letterSpacing = 0.3f
                add(d)
                add(clockText(c, rf, "HH:mm", 64f * k, white))
            }
            9 -> {
                add(clockText(c, rf, "HH", 96f * k, white))
                add(clockText(c, rf, "mm", 96f * k, white))
                add(dateText(c, rf, date, 14f, Color.LTGRAY))
            }
            10 -> {
                add(clockText(c, rf, "HH:mm", 36f * k, white))
                add(dateText(c, rf, date, 13f, Color.LTGRAY))
            }
            11 -> add(clockText(c, rf, "'" + Prefs.tr(c, "Het is", "It is") + "' HH:mm", 30f * k, white))
            else -> {
                val size = Prefs.getCSize(c).toFloat()
                val color = Prefs.colorOf(Prefs.getCColor(c))
                val fmt = Prefs.getCFormat(c).ifBlank { "HH:mm" }
                val dateFmt = Prefs.getCDateFormat(c).ifBlank { date }
                val dateSize = Math.max(12f, size * 0.28f)
                val timeViews: List<View> = if (Prefs.getCStacked(c)) {
                    listOf(clockText(c, rf, "HH", size, color), clockText(c, rf, "mm", size, color))
                } else {
                    listOf(clockText(c, rf, fmt, size, color))
                }
                val dateView: View? =
                    if (Prefs.getCDate(c)) dateText(c, rf, dateFmt, dateSize, Color.LTGRAY) else null
                if (Prefs.getCRing(c)) {
                    val inner = ArrayList<View>(timeViews)
                    if (dateView != null) inner.add(dateView)
                    val d = dp(c, (size * 4.5f).toInt().coerceIn(200, 330))
                    h.addView(ringBox(c, color, inner), LinearLayout.LayoutParams(d, d))
                } else {
                    for (v in timeViews) add(v)
                    if (dateView != null) add(dateView)
                }
            }
        }
        return h
    }

    // De klokgroep is net zo breed als de klok zelf; de negatieve marge compenseert de padding,
    // zodat de klok op dezelfde plek staat en toch een ruim aanraakvlak heeft.
    fun clockLayoutParams(c: Context): LinearLayout.LayoutParams {
        val lp = LinearLayout.LayoutParams(-2, -2)
        lp.gravity = textGravity(c)
        val m = -dp(c, 12)
        lp.setMargins(m, m, m, m)
        return lp
    }

    fun clampInParent(v: View) {
        val p = v.parent as? View ?: return
        val minX = -v.left.toFloat()
        val maxX = Math.max(minX, (p.width - v.right).toFloat())
        val minY = -v.top.toFloat()
        val maxY = Math.max(minY, (p.height - v.bottom).toFloat())
        v.translationX = v.translationX.coerceIn(minX, maxX)
        v.translationY = v.translationY.coerceIn(minY, maxY)
    }

    fun applyClockOffset(c: Context, v: View) {
        val d = c.resources.displayMetrics.density
        v.translationX = Prefs.getClockDx(c) * d
        v.translationY = Prefs.getClockDy(c) * d
        v.translationZ = 8f
        v.post { clampInParent(v) }
    }

    private fun enableDrag(c: Context, v: View) {
        var sx = 0f
        var sy = 0f
        var bx = 0f
        var by = 0f
        v.setOnTouchListener { view, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    sx = ev.rawX
                    sy = ev.rawY
                    bx = view.translationX
                    by = view.translationY
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    view.translationX = bx + (ev.rawX - sx)
                    view.translationY = by + (ev.rawY - sy)
                    clampInParent(view)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.parent?.requestDisallowInterceptTouchEvent(false)
                    val d = c.resources.displayMetrics.density
                    Prefs.setClockOffset(c, view.translationX / d, view.translationY / d)
                    true
                }
                else -> false
            }
        }
    }

    fun statusView(c: Context, rf: Prefs.ResolvedFont, text: String) = TextView(c).apply {
        this.text = text
        Prefs.style(rf, this)
        textSize = 13f
        setTextColor(Color.GRAY)
        setPadding(0, dp(c, 6), 0, 0)
    }

    // Voorvertoning in de instellingen: zelfde bouwstenen als het echte scherm
    fun preview(c: Context): View {
        val rf = Prefs.resolveFont(c)
        val frame = FrameLayout(c)
        frame.setBackgroundColor(Color.BLACK)
        val bmp = wallpaper(c)
        if (bmp != null) {
            frame.addView(ImageView(c).apply {
                setImageBitmap(bmp)
                scaleType = ImageView.ScaleType.CENTER_CROP
            }, FrameLayout.LayoutParams(-1, -1))
            val a = Prefs.getDim(c) * 255 / 100
            frame.addView(View(c).apply { setBackgroundColor(Color.argb(a, 0, 0, 0)) },
                FrameLayout.LayoutParams(-1, -1))
        }
        val content = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(c, 24), dp(c, 24), dp(c, 24), dp(c, 16))
            clipChildren = false
            clipToPadding = false
        }
        val header = clockHeader(c, rf)
        content.addView(header, clockLayoutParams(c))
        applyClockOffset(c, header)
        val allowed = Prefs.getAllowed(c)
        var names = AppCache.get(c, true).filter { it.pkg in allowed }.take(3).map { it.label }
        if (names.isEmpty()) names = listOf("WhatsApp", "Spotify", "Camera")
        val list = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(c, 24), 0, 0)
        }
        for (n in names) {
            list.addView(TextView(c).apply {
                text = n
                Prefs.style(rf, this)
                textSize = Prefs.getHomeText(c).toFloat()
                setTextColor(Color.WHITE)
                setPadding(0, dp(c, 8), 0, dp(c, 8))
            })
        }
        content.addView(list, LinearLayout.LayoutParams(-1, -2))
        frame.addView(content, FrameLayout.LayoutParams(-1, -1))
        return frame
    }

    // Statusbalk en navigatieknoppen tonen of verbergen (veeg vanaf de rand om ze even te zien)
    fun applyBars(window: Window, hide: Boolean) {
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

    // Volledig-scherm editor: sleep de klok waar je hem wilt hebben
    fun editor(c: Context, onDone: () -> Unit): View {
        val rf = Prefs.resolveFont(c)
        val frame = FrameLayout(c)
        frame.setBackgroundColor(Color.BLACK)
        frame.clipChildren = false
        val bmp = wallpaper(c)
        if (bmp != null) {
            frame.addView(ImageView(c).apply {
                setImageBitmap(bmp)
                scaleType = ImageView.ScaleType.CENTER_CROP
            }, FrameLayout.LayoutParams(-1, -1))
            val a = Prefs.getDim(c) * 255 / 100
            frame.addView(View(c).apply { setBackgroundColor(Color.argb(a, 0, 0, 0)) },
                FrameLayout.LayoutParams(-1, -1))
        }
        val content = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(c, 32), dp(c, 72), dp(c, 32), dp(c, 24))
            clipChildren = false
            clipToPadding = false
        }
        val header = clockHeader(c, rf)
        content.addView(header, clockLayoutParams(c))
        applyClockOffset(c, header)
        enableDrag(c, header)
        val allowed = Prefs.getAllowed(c)
        var names = AppCache.get(c, true).filter { it.pkg in allowed }.take(6).map { it.label }
        if (names.isEmpty()) names = listOf("WhatsApp", "Spotify", "Camera")
        val list = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(c, 48), 0, 0)
        }
        for (n in names) {
            list.addView(TextView(c).apply {
                text = n
                Prefs.style(rf, this)
                textSize = Prefs.getHomeText(c).toFloat()
                setTextColor(Color.WHITE)
                setPadding(0, dp(c, 10), 0, dp(c, 10))
            })
        }
        content.addView(list, LinearLayout.LayoutParams(-1, -2))
        frame.addView(content, FrameLayout.LayoutParams(-1, -1))

        val bar = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(c, 16), dp(c, 8), dp(c, 16), dp(c, 24))
            setBackgroundColor(Color.argb(190, 0, 0, 0))
            translationZ = 16f
        }
        bar.addView(TextView(c).apply {
            text = Prefs.tr(c, "Sleep de klok waar je hem wilt hebben", "Drag the clock where you want it")
            textSize = 14f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(c, 8))
        }, LinearLayout.LayoutParams(-1, -2))
        val btnRow = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        btnRow.addView(Button(c).apply {
            text = Prefs.tr(c, "Resetten", "Reset")
            isAllCaps = false
            setOnClickListener {
                Prefs.setClockOffset(c, 0f, 0f)
                applyClockOffset(c, header)
            }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        btnRow.addView(Button(c).apply {
            text = Prefs.tr(c, "Klaar", "Done")
            isAllCaps = false
            setOnClickListener { onDone() }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(btnRow, LinearLayout.LayoutParams(-1, -2))
        frame.addView(bar, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        return frame
    }
}

// ---------- Niet storen: aan zolang het minimalistische scherm actief is ----------

object Dnd {
    private fun nm(c: Context) = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun granted(c: Context): Boolean = nm(c).isNotificationPolicyAccessGranted

    private fun levelFilter(i: Int): Int = when (i) {
        1 -> NotificationManager.INTERRUPTION_FILTER_ALARMS
        2 -> NotificationManager.INTERRUPTION_FILTER_NONE
        else -> NotificationManager.INTERRUPTION_FILTER_PRIORITY
    }

    private fun buildPolicy(
        cats: Int, callSenders: Int, msgSenders: Int, visual: Int, conv: Int
    ): NotificationManager.Policy =
        if (Build.VERSION.SDK_INT >= 30) {
            NotificationManager.Policy(cats, callSenders, msgSenders, visual, conv)
        } else {
            NotificationManager.Policy(cats, callSenders, msgSenders, visual)
        }

    private fun encode(o: NotificationManager.Policy): String {
        val conv = if (Build.VERSION.SDK_INT >= 30) o.priorityConversationSenders else 0
        return "${o.priorityCategories},${o.priorityCallSenders},${o.priorityMessageSenders},${o.suppressedVisualEffects},$conv"
    }

    private fun decode(s: String): NotificationManager.Policy? {
        val v = s.split(",").mapNotNull { it.toIntOrNull() }
        if (v.size < 5) return null
        return buildPolicy(v[0], v[1], v[2], v[3], v[4])
    }

    fun turnOn(c: Context) {
        if (!Prefs.getDndOn(c) || Prefs.getDndActive(c) || !granted(c)) return
        val n = nm(c)
        val target = levelFilter(Prefs.getDndLevel(c))
        Prefs.setDndPrev(c, n.currentInterruptionFilter)
        Prefs.setDndSet(c, target)
        val calls = Prefs.getDndCalls(c)
        // Bellen kan alleen bij "Alleen prioriteit"; alarmen en totale stilte blokkeren gesprekken altijd
        if (target == NotificationManager.INTERRUPTION_FILTER_PRIORITY && calls != 3) {
            val old = n.notificationPolicy
            Prefs.setDndPolicy(c, encode(old))
            val senders = when (calls) {
                1 -> NotificationManager.Policy.PRIORITY_SENDERS_CONTACTS
                2 -> NotificationManager.Policy.PRIORITY_SENDERS_STARRED
                else -> NotificationManager.Policy.PRIORITY_SENDERS_ANY
            }
            val cats = old.priorityCategories or
                NotificationManager.Policy.PRIORITY_CATEGORY_CALLS or
                NotificationManager.Policy.PRIORITY_CATEGORY_REPEAT_CALLERS
            val conv = if (Build.VERSION.SDK_INT >= 30) old.priorityConversationSenders else 0
            n.notificationPolicy = buildPolicy(cats, senders, old.priorityMessageSenders, old.suppressedVisualEffects, conv)
        } else {
            Prefs.setDndPolicy(c, "")
        }
        n.setInterruptionFilter(target)
        Prefs.setDndActive(c, true)
    }

    // Zet jouw eigen regels terug; de stand van Niet storen alleen als jij die niet zelf hebt veranderd
    fun restore(c: Context) {
        if (!Prefs.getDndActive(c)) return
        Prefs.setDndActive(c, false)
        if (!granted(c)) return
        val n = nm(c)
        val saved = Prefs.getDndPolicy(c)
        if (saved.isNotEmpty()) {
            decode(saved)?.let { n.notificationPolicy = it }
            Prefs.setDndPolicy(c, "")
        }
        if (n.currentInterruptionFilter == Prefs.getDndSet(c)) {
            val prev = Prefs.getDndPrev(c)
            n.setInterruptionFilter(if (prev <= 0) NotificationManager.INTERRUPTION_FILTER_ALL else prev)
        }
    }
}
