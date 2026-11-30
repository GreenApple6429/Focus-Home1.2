package com.example.focushome

import android.app.Activity
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.util.Calendar

class MainActivity : Activity() {

    private var previewHolder: FrameLayout? = null

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Prefs.localized(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(android.R.style.Theme_Material)
        super.onCreate(savedInstanceState)
    }

    override fun onResume() {
        super.onResume()
        // Eerste keer: eerst de keuze van het standaard startscherm, daarna de toegankelijkheidsinstellingen
        when (Prefs.getSetupStage(this)) {
            0 -> {
                Prefs.setSetupStage(this, 1)
                openSafely(Intent(Settings.ACTION_HOME_SETTINGS))
            }
            1 -> {
                Prefs.setSetupStage(this, 2)
                if (!accessibilityOn()) openSafely(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
        setContentView(buildUi())
    }

    private fun openSafely(i: Intent) {
        try {
            startActivity(i)
        } catch (e: Exception) {
            // scherm niet beschikbaar op dit toestel
        }
    }

    private fun isDefaultHome(): Boolean {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val ri = packageManager.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)
        return ri?.activityInfo?.packageName == packageName
    }

    private fun batteryOk(): Boolean =
        (getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName)

    private fun checkRow(text: String, ok: Boolean, btn: String, action: () -> Unit): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val tv = TextView(this)
        tv.text = (if (ok) "✓ " else "✗ ") + text
        tv.textSize = 14f
        tv.setTextColor(if (ok) Color.rgb(102, 187, 106) else Color.rgb(255, 138, 128))
        row.addView(tv, LinearLayout.LayoutParams(0, -2, 1f))
        if (!ok) {
            val b = Button(this)
            b.text = btn
            b.isAllCaps = false
            b.setOnClickListener { action() }
            row.addView(b)
        }
        return row
    }

    private fun t(nl: String, en: String) = Prefs.tr(this, nl, en)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun label(text: String, size: Float = 16f, bold: Boolean = false) =
        TextView(this).apply {
            this.text = text
            textSize = size
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(18), 0, dp(4))
        }

    private fun hint(text: String) = TextView(this).apply {
        this.text = text
        textSize = 13f
        setTextColor(Color.GRAY)
        setPadding(0, 0, 0, dp(4))
    }

    private fun spinner(options: List<String>, selected: Int, onSelect: (Int) -> Unit): Spinner =
        Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, options)
            setSelection(selected)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    onSelect(pos)
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        }

    private fun seek(title: String, unit: String, min: Int, max: Int, value: Int, onChange: (Int) -> Unit): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val lab = hint("$title: $value$unit")
        box.addView(lab)
        val bar = SeekBar(this)
        bar.max = max - min
        bar.progress = value - min
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                val v = p + min
                lab.text = "$title: $v$unit"
                onChange(v)
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        box.addView(bar)
        return box
    }

    private fun textField(value: String, hintText: String, onChange: (String) -> Unit): EditText {
        val et = EditText(this)
        et.setText(value)
        et.hint = hintText
        et.setSingleLine(true)
        et.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                onChange(s?.toString() ?: "")
            }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        return et
    }

    private fun check(text: String, value: Boolean, onChange: (Boolean) -> Unit) =
        CheckBox(this).apply {
            this.text = text
            isChecked = value
            setOnCheckedChangeListener { _, c -> onChange(c) }
        }

    private fun wallpaperFile() = File(filesDir, "wallpaper.jpg")

    private fun accessibilityOn(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        return enabled.contains("$packageName/")
    }

    private fun refreshPreview() {
        val h = previewHolder ?: return
        h.removeAllViews()
        h.addView(UiKit.preview(this))
    }

    private fun buildUi(): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(40))
        }
        col.addView(label("Focus Home", 28f, true))

        // Taal
        col.addView(hint(t("Taal", "Language")))
        col.addView(spinner(listOf("Nederlands", "English"), Prefs.getLang(this)) { pos ->
            if (pos != Prefs.getLang(this)) {
                Prefs.setLang(this, pos)
                recreate()
            }
        })

        // 1. Instellen: controlelijst
        col.addView(label(t("1. Instellen", "1. Setup"), 16f, true))
        val accOk = accessibilityOn()
        col.addView(checkRow(
            t("Focus Home is je standaard startscherm", "Focus Home is your default home screen"),
            isDefaultHome(), t("Instellen", "Set up")
        ) { openSafely(Intent(Settings.ACTION_HOME_SETTINGS)) })
        col.addView(checkRow(
            t("Toegankelijkheidsservice aan (voor recents, ontgrendelen en automatisch wisselen)", "Accessibility service on (for recents, unlock and automatic switching)"),
            accOk, t("Aanzetten", "Turn on")
        ) { openSafely(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) })
        if (!accOk) {
            col.addView(hint(t(
                "Staat de schakelaar grijs of krijg je 'Beperkte instelling'? Open de app-info, tik rechtsboven op de drie puntjes en kies Beperkte instellingen toestaan. Die optie verschijnt pas nadat je de schakelaar een keer hebt geprobeerd. Zie je hem niet? Dan is de app waarschijnlijk via een bestandsbeheerder of browser geïnstalleerd. Installeer hem dan opnieuw met een installer-app zoals Obtainium of SAI.",
                "Is the switch grayed out or do you get 'Restricted setting'? Open the app info, tap the three dots at the top right and choose Allow restricted settings. That option only appears after you've tried the switch once. Don't see it? Then the app was probably installed from a file manager or browser. Reinstall it with an installer app such as Obtainium or SAI."
            )))
            col.addView(Button(this).apply {
                text = t("Open app-info van Focus Home", "Open Focus Home app info")
                isAllCaps = false
                setOnClickListener {
                    openSafely(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                            .setData(Uri.fromParts("package", packageName, null))
                    )
                }
            })
        }
        col.addView(checkRow(
            t("Batterij van Focus Home op Onbeperkt", "Focus Home battery set to Unrestricted"),
            batteryOk(), t("Openen", "Open")
        ) { openSafely(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) })

        // 2. Normale launcher
        col.addView(label(
            t("2. Je normale launcher (buiten het minimalistische scherm)", "2. Your normal launcher (outside the minimalist screen)"),
            16f, true
        ))
        col.addView(hint(t(
            "Focus Home zelf staat hier niet in, want dan zou hij zichzelf eindeloos blijven openen.",
            "Focus Home itself isn't listed here, because it would keep opening itself forever."
        )))
        val launchers = Prefs.homeLaunchers(this)
        val names = launchers.map { it.loadLabel(packageManager).toString() }
        val saved = Prefs.getSavedLauncher(this)
        val idx = launchers.indexOfFirst { it.activityInfo.packageName == saved }
        val autoPkg = Prefs.autoLauncher(this)
        val autoName = launchers.firstOrNull { it.activityInfo.packageName == autoPkg }
            ?.loadLabel(packageManager)?.toString()
        val firstLabel = if (autoName != null) {
            t("-- automatisch: $autoName --", "-- automatic: $autoName --")
        } else {
            t("-- kies je launcher --", "-- choose your launcher --")
        }
        col.addView(spinner(listOf(firstLabel) + names, idx + 1) { pos ->
            if (pos > 0) Prefs.setRealLauncher(this, launchers[pos - 1].activityInfo.packageName)
        })

        // 2b. Minimalistisch scherm
        col.addView(label(t("2b. Minimalistisch scherm", "2b. Minimalist screen"), 16f, true))
        val savedMin = Prefs.getMinLauncher(this)
        val minIdx = launchers.indexOfFirst { it.activityInfo.packageName == savedMin }
        col.addView(spinner(
            listOf(t("Focus Home (ingebouwd minimalistisch scherm)", "Focus Home (built-in minimalist screen)")) + names,
            minIdx + 1
        ) { pos ->
            Prefs.setMinLauncher(this, if (pos == 0) null else launchers[pos - 1].activityInfo.packageName)
        })

        // 3. Wanneer
        col.addView(label(
            t("3. Wanneer verschijnt het minimalistische scherm?", "3. When does the minimalist screen appear?"),
            16f, true
        ))
        col.addView(spinner(Prefs.modeNames(this), Prefs.getMode(this)) { pos -> Prefs.setMode(this, pos) })
        col.addView(hint(t(
            "Schema: tijdens de tijden en dagen bij stap 4. Aan de lader: zolang hij oplaadt. Dubbel Home: één keer Home = normaal, twee keer snel = minimalistisch en weer terug.",
            "Schedule: during the times and days in step 4. While charging: as long as it charges. Double Home: one press = normal, two quick presses = minimalist and back again."
        )))

        // 3b. Hoe
        col.addView(label(t("3b. Waarmee wordt het geactiveerd?", "3b. What activates it?"), 16f, true))
        col.addView(hint(t(
            "Stap 3 bepaalt wanneer, deze vinkjes bepalen hoe. Je mag er meerdere aanzetten.",
            "Step 3 decides when, these boxes decide how. You can turn on several."
        )))
        col.addView(check(t("Home-knop", "Home button"), Prefs.getTrigHome(this)) {
            Prefs.setTrigHome(this, it)
        })
        col.addView(check(
            t("Apps sluiten via de recents-knop (links van Home)", "Closing apps via the recents button (left of Home)"),
            Prefs.getTrigRecents(this)
        ) {
            Prefs.setTrigRecents(this, it)
        })
        col.addView(check(
            t("Ontgrendelen / aan-knop (bij het aanzetten van het scherm)", "Unlocking / power button (when the screen turns on)"),
            Prefs.getTrigUnlock(this)
        ) {
            Prefs.setTrigUnlock(this, it)
        })
        col.addView(check(
            t("Automatisch op het begintijdstip van het schema", "Automatically at the start time of the schedule"),
            Prefs.getTrigTime(this)
        ) {
            Prefs.setTrigTime(this, it)
        })
        col.addView(hint(t(
            "Automatisch: staat je scherm aan en sta je op je gewone startscherm als het schema begint, dan wisselt het vanzelf. Zit je in een app, dan word je er niet uit gehaald: de wissel gebeurt zodra je naar Home gaat. Op het eindtijdstip ga je terug naar je normale launcher als je dan op het minimalistische scherm staat. Werkt alleen bij de schema-keuze in stap 3.",
            "Automatic: if your screen is on and you're on your normal home screen when the schedule starts, it switches by itself. If you're in an app you are not pulled out: the switch happens as soon as you go Home. At the end time you go back to your normal launcher if you're on the minimalist screen then. Only works with the schedule choice in step 3."
        )))
        col.addView(hint(t(
            "Recents, ontgrendelen en automatisch werken via de toegankelijkheidsservice (stap 1). Die leest niets mee: hij merkt alleen welk venster opent en wanneer je ontgrendelt. Zonder die service werkt alleen de Home-knop.",
            "Recents, unlock and automatic work through the accessibility service (step 1). It reads nothing: it only notices which window opens and when you unlock. Without that service only the Home button works."
        )))
        if (Prefs.getTrigRecents(this)) {
            val ev = Prefs.getEvents(this)
            col.addView(hint(t(
                "Laatste vensters (voor diagnose, nieuwste bovenaan):",
                "Latest windows (for diagnosis, newest first):"
            )))
            col.addView(TextView(this).apply {
                text = if (ev.isBlank()) t("(nog niets ontvangen)", "(nothing received yet)") else ev
                textSize = 11f
                setTextIsSelectable(true)
                setTextColor(Color.GRAY)
            })
        }

        // 4. Tijden
        col.addView(label(t("4. Tijden en dagen (voor de schema-trigger)", "4. Times and days (for the schedule trigger)"), 16f, true))
        col.addView(hint(t(
            "Wit = aan op die dag. Tik op een dag om hem aan of uit te zetten. Een slaaptijd die over middernacht loopt, hoort bij de dag waarop hij begint.",
            "White = on that day. Tap a day to switch it on or off. A sleep time that runs past midnight belongs to the day it starts on."
        )))
        col.addView(label(t("Schooltijd", "School time"), 15f, true))
        col.addView(timeButton(t("Begin", "Start"), "schoolStart"))
        col.addView(timeButton(t("Einde", "End"), "schoolEnd"))
        col.addView(dayRow("schoolDays"))
        col.addView(label(t("Slaaptijd", "Sleep time"), 15f, true))
        col.addView(timeButton(t("Begin", "Start"), "sleepStart"))
        col.addView(timeButton(t("Einde", "End"), "sleepEnd"))
        col.addView(dayRow("sleepDays"))

        // 5. Uiterlijk
        col.addView(label(t("5. Uiterlijk van het ingebouwde scherm", "5. Look of the built-in screen"), 16f, true))
        col.addView(hint(t("Voorbeeld (verandert direct mee)", "Preview (updates instantly)")))
        val holder = FrameLayout(this)
        previewHolder = holder
        holder.addView(UiKit.preview(this))
        col.addView(holder, LinearLayout.LayoutParams(-1, -2))

        col.addView(hint(t("Klokstijl", "Clock style")))
        col.addView(spinner(Prefs.clockNames(this), Prefs.getClock(this)) { pos ->
            val old = Prefs.getClock(this)
            Prefs.setClock(this, pos)
            if ((old == Prefs.CLOCK_CUSTOM) != (pos == Prefs.CLOCK_CUSTOM)) {
                setContentView(buildUi())
            } else {
                refreshPreview()
            }
        })

        if (Prefs.getClock(this) != Prefs.CLOCK_CUSTOM) {
            col.addView(seek(t("Klokgrootte", "Clock size"), "%", 50, 200, Prefs.getClockScale(this)) {
                Prefs.setClockScale(this, it)
                refreshPreview()
            })
        }

        if (Prefs.getClock(this) == Prefs.CLOCK_CUSTOM) {
            col.addView(label(t("Eigen klokstijl", "Custom clock style"), 15f, true))
            col.addView(hint(t(
                "Tijdformaat (bijv. HH:mm, h:mm a, HH:mm:ss)",
                "Time format (e.g. HH:mm, h:mm a, HH:mm:ss)"
            )))
            col.addView(textField(Prefs.getCFormat(this), "HH:mm") {
                Prefs.setCFormat(this, it)
                refreshPreview()
            })
            col.addView(check(t("Gestapeld (uren boven minuten)", "Stacked (hours above minutes)"), Prefs.getCStacked(this)) {
                Prefs.setCStacked(this, it)
                refreshPreview()
            })
            col.addView(seek(t("Grootte van de klok", "Clock size"), " sp", 20, 140, Prefs.getCSize(this)) {
                Prefs.setCSize(this, it)
                refreshPreview()
            })
            col.addView(hint(t("Uitlijning", "Alignment")))
            col.addView(spinner(
                listOf(t("Links", "Left"), t("Midden", "Center"), t("Rechts", "Right")),
                Prefs.getCAlign(this)
            ) { pos ->
                Prefs.setCAlign(this, pos)
                refreshPreview()
            })
            col.addView(hint(t("Kleur", "Color")))
            col.addView(spinner(Prefs.colorNames(this), Prefs.getCColor(this)) { pos ->
                Prefs.setCColor(this, pos)
                refreshPreview()
            })
            col.addView(check(t("Datum tonen", "Show date"), Prefs.getCDate(this)) {
                Prefs.setCDate(this, it)
                refreshPreview()
            })
            col.addView(hint(t(
                "Datumformaat (bijv. EEEE d MMMM, d/M, EEE)",
                "Date format (e.g. EEEE d MMMM, d/M, EEE)"
            )))
            col.addView(textField(Prefs.getCDateFormat(this), "EEEE d MMMM") {
                Prefs.setCDateFormat(this, it)
                refreshPreview()
            })
            col.addView(check(t("Accu-ring om de klok", "Battery ring around the clock"), Prefs.getCRing(this)) {
                Prefs.setCRing(this, it)
                refreshPreview()
            })
        }

        col.addView(hint(t("Lettertype", "Font")))
        val fonts = Prefs.allFonts(this)
        val fontIdx = fonts.indexOfFirst { it.name == Prefs.getFontName(this) }.coerceAtLeast(0)
        col.addView(spinner(fonts.map { Prefs.fontDisplayName(this, it) }, fontIdx) { pos ->
            Prefs.setFontName(this, fonts[pos].name)
            refreshPreview()
        })
        col.addView(hint(t(
            "Eigen lettertype: kies een .ttf of .otf bestand van je telefoon",
            "Own font: choose a .ttf or .otf file from your phone"
        )))
        col.addView(Button(this).apply {
            text = t("Eigen lettertype kiezen", "Choose own font")
            isAllCaps = false
            setOnClickListener { pickFont() }
        })
        if (Prefs.customFontFile(this).exists()) {
            col.addView(Button(this).apply {
                text = t("Eigen lettertype verwijderen", "Remove own font")
                isAllCaps = false
                setOnClickListener {
                    Prefs.customFontFile(this@MainActivity).delete()
                    if (Prefs.getFontName(this@MainActivity) == Prefs.CUSTOM_FONT_NAME) {
                        Prefs.setFontName(this@MainActivity, fonts[0].name)
                    }
                    setContentView(buildUi())
                }
            })
        }

        col.addView(seek(t("Tekstgrootte apps op het startscherm", "App text size on the home screen"), " sp", 12, 48, Prefs.getHomeText(this)) {
            Prefs.setHomeText(this, it)
            refreshPreview()
        })
        col.addView(seek(t("Tekstgrootte in de app-lijst", "Text size in the app list"), " sp", 12, 48, Prefs.getDrawerText(this)) {
            Prefs.setDrawerText(this, it)
        })

        col.addView(hint(t("Wallpaper", "Wallpaper")))
        col.addView(Button(this).apply {
            text = if (wallpaperFile().exists()) t("Wallpaper wijzigen", "Change wallpaper") else t("Kies wallpaper", "Choose wallpaper")
            isAllCaps = false
            setOnClickListener { pickWallpaper() }
        })
        if (wallpaperFile().exists()) {
            col.addView(Button(this).apply {
                text = t("Wallpaper verwijderen", "Remove wallpaper")
                isAllCaps = false
                setOnClickListener {
                    wallpaperFile().delete()
                    setContentView(buildUi())
                }
            })
            col.addView(seek(t("Donkerder maken", "Dim"), "%", 0, 90, Prefs.getDim(this)) {
                Prefs.setDim(this, it)
                refreshPreview()
            })
        }

        // 6. Gebaren en zoeken
        col.addView(label(t("6. Gebaren en zoeken", "6. Gestures and search"), 16f, true))
        col.addView(check(t("Veeg naar links opent de lijst met alle apps", "Swipe left opens the list of all apps"), Prefs.getAllowAll(this)) {
            Prefs.setAllowAll(this, it)
        })
        col.addView(check(t("Toetsenbord automatisch openen in die lijst", "Open the keyboard automatically in that list"), Prefs.getAutoKeyboard(this)) {
            Prefs.setAutoKeyboard(this, it)
        })
        col.addView(check(
            t("Automatisch de enige overgebleven app openen bij zoeken", "Automatically open the only remaining app when searching"),
            Prefs.getAutoOpen(this)
        ) { Prefs.setAutoOpen(this, it) })
        col.addView(hint(t("Veeg naar rechts opent:", "Swipe right opens:")))
        val apps = AppCache.get(this, true, true)
        val appNames = apps.map { it.label }
        val swipeSaved = Prefs.getSwipeRightApp(this)
        val swipeIdx = apps.indexOfFirst { it.pkg == swipeSaved }
        col.addView(spinner(listOf(t("Niets", "Nothing")) + appNames, swipeIdx + 1) { pos ->
            Prefs.setSwipeRightApp(this, if (pos == 0) null else apps[pos - 1].pkg)
        })
        col.addView(hint(t(
            "Een app lang indrukken op het minimalistische scherm opent het app-info-menu.",
            "Long-pressing an app on the minimalist screen opens its app info menu."
        )))

        // 7. Snelkoppelingen onderaan
        col.addView(label(t("7. Snelkoppelingen onderaan het startscherm", "7. Shortcuts at the bottom of the home screen"), 16f, true))
        val iconNames = listOf(
            t("Telefoon-icoon", "Phone icon"),
            t("Camera-icoon", "Camera icon"),
            t("App-icoon (grijs)", "App icon (gray)")
        )
        for (side in 0..1) {
            col.addView(hint(if (side == 0) t("Linksonder", "Bottom left") else t("Rechtsonder", "Bottom right")))
            val sc = Prefs.getShortcutApp(this, side)
            val scIdx = apps.indexOfFirst { it.pkg == sc }
            col.addView(spinner(listOf(t("Geen", "None")) + appNames, scIdx + 1) { pos ->
                Prefs.setShortcutApp(this, side, if (pos == 0) null else apps[pos - 1].pkg)
            })
            col.addView(spinner(iconNames, Prefs.getShortcutIcon(this, side)) { pos ->
                Prefs.setShortcutIcon(this, side, pos)
            })
        }

        // 8. Toegestane apps
        col.addView(label(t("8. Apps op het minimalistische startscherm", "8. Apps on the minimalist home screen"), 16f, true))
        val allowed = Prefs.getAllowed(this).toMutableSet()
        for (a in apps) {
            val pkg = a.pkg
            col.addView(check(a.label, pkg in allowed) { checked ->
                if (checked) allowed.add(pkg) else allowed.remove(pkg)
                Prefs.setAllowed(this, allowed)
                refreshPreview()
            })
        }

        return ScrollView(this).apply { addView(col) }
    }

    private fun dayRow(key: String): View {
        val names = if (Prefs.getLang(this) == 1) {
            listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        } else {
            listOf("Ma", "Di", "Wo", "Do", "Vr", "Za", "Zo")
        }
        val dows = listOf(
            Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY,
            Calendar.FRIDAY, Calendar.SATURDAY, Calendar.SUNDAY
        )
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, dp(6))
        }
        var mask = Prefs.getDays(this, key)
        for (i in 0 until 7) {
            val bit = dows[i] - 1
            val chip = TextView(this)
            chip.text = names[i]
            chip.gravity = Gravity.CENTER
            chip.textSize = 14f
            fun paint() {
                val on = ((mask shr bit) and 1) == 1
                chip.background = GradientDrawable().apply {
                    setColor(if (on) Color.WHITE else Color.rgb(60, 60, 60))
                    cornerRadius = dp(10).toFloat()
                }
                chip.setTextColor(if (on) Color.BLACK else Color.LTGRAY)
            }
            paint()
            chip.setOnClickListener {
                mask = mask xor (1 shl bit)
                Prefs.setDays(this, key, mask)
                paint()
            }
            val lp = LinearLayout.LayoutParams(0, dp(44), 1f)
            lp.setMargins(dp(2), 0, dp(2), 0)
            row.addView(chip, lp)
        }
        return row
    }

    private fun timeButton(title: String, key: String): Button =
        Button(this).apply {
            val tm = Prefs.getTime(this@MainActivity, key)
            text = "$title: ${Prefs.fmt(tm)}"
            isAllCaps = false
            setOnClickListener {
                TimePickerDialog(this@MainActivity, { _, h, m ->
                    Prefs.setTime(this@MainActivity, key, h * 60 + m)
                    setContentView(buildUi())
                }, tm / 60, tm % 60, true).show()
            }
        }

    private fun pickFont() {
        val i = Intent(Intent.ACTION_GET_CONTENT)
            .setType("*/*")
            .addCategory(Intent.CATEGORY_OPENABLE)
        startActivityForResult(Intent.createChooser(i, t("Kies een lettertypebestand", "Choose a font file")), 2)
    }

    private fun saveFont(uri: Uri): Boolean {
        val file = Prefs.customFontFile(this)
        return try {
            contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { out -> input.copyTo(out) }
            } ?: return false
            android.graphics.Typeface.createFromFile(file)
            true
        } catch (e: Exception) {
            file.delete()
            false
        }
    }

    private fun pickWallpaper() {
        val i = Intent(Intent.ACTION_GET_CONTENT)
            .setType("image/*")
            .addCategory(Intent.CATEGORY_OPENABLE)
        startActivityForResult(Intent.createChooser(i, t("Kies een afbeelding", "Choose an image")), 1)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 2 && resultCode == RESULT_OK) {
            val uri = data?.data
            val ok = uri != null && saveFont(uri)
            if (ok) Prefs.setFontName(this, Prefs.CUSTOM_FONT_NAME)
            Toast.makeText(
                this,
                if (ok) t("Lettertype ingesteld", "Font set") else t("Dit bestand is geen geldig lettertype", "This file is not a valid font"),
                Toast.LENGTH_SHORT
            ).show()
        }
        if (requestCode == 1 && resultCode == RESULT_OK) {
            val uri = data?.data
            val ok = uri != null && saveWallpaper(uri)
            Toast.makeText(
                this,
                if (ok) t("Wallpaper ingesteld", "Wallpaper set") else t("Afbeelding laden mislukt", "Loading the image failed"),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun saveWallpaper(uri: Uri): Boolean {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1800) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return false
            wallpaperFile().outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            true
        } catch (e: Exception) {
            false
        }
    }
}
