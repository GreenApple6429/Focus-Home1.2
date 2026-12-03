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
import android.provider.OpenableColumns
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
    private var mainScroll: ScrollView? = null
    private var editing = false

    // Bouwt het scherm opnieuw op maar houdt je plek in de lijst vast, zodat het niet omhoog of omlaag springt
    private fun rebuildUi() {
        val y = mainScroll?.scrollY ?: 0
        setContentView(buildUi())
        mainScroll?.post { mainScroll?.scrollTo(0, y) }
    }

    private fun openClockEditor() {
        editing = true
        actionBar?.hide()
        UiKit.applyBars(window, Prefs.getHideBars(this))
        setContentView(UiKit.editor(this) { closeClockEditor() })
    }

    private fun closeClockEditor() {
        editing = false
        actionBar?.show()
        UiKit.applyBars(window, false)
        rebuildUi()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (editing) closeClockEditor() else super.onBackPressed()
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Prefs.localized(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(android.R.style.Theme_Material)
        super.onCreate(savedInstanceState)
    }

    override fun onResume() {
        super.onResume()
        if (editing) return
        // Eerste keer: meteen naar de keuze van het standaard startscherm
        if (Prefs.getSetupStage(this) == 0) {
            Prefs.setSetupStage(this, 1)
            openSafely(Intent(Settings.ACTION_HOME_SETTINGS))
        }
        rebuildUi()
    }

    private fun openSafely(i: Intent) {
        try {
            startActivity(i)
        } catch (e: Exception) {
            // scherm niet beschikbaar op dit toestel
        }
    }

    private fun requestBatteryExemption() {
        try {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
            )
        } catch (e: Exception) {
            openSafely(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.fromParts("package", packageName, null))
            )
        }
    }

    private fun batteryOk(): Boolean =
        (getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName)

    private fun isDefaultHome(): Boolean {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val ri = packageManager.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)
        return ri?.activityInfo?.packageName == packageName
    }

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

    private fun refreshPreview() {
        val h = previewHolder ?: return
        h.addView(UiKit.preview(this), FrameLayout.LayoutParams(-1, UiKit.dp(this, 460)))
        if (h.childCount > 1) h.removeViewAt(0)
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

        // 1. Instellen
        col.addView(label(t("1. Instellen", "1. Setup"), 16f, true))
        col.addView(checkRow(
            t("Focus Home is je standaard startscherm", "Focus Home is your default home screen"),
            isDefaultHome(), t("Instellen", "Set up")
        ) { openSafely(Intent(Settings.ACTION_HOME_SETTINGS)) })
        if (Prefs.getDndOn(this)) {
            col.addView(checkRow(
                t("Toegang tot Niet storen", "Do Not Disturb access"),
                Dnd.granted(this), t("Toestaan", "Allow")
            ) { openSafely(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) })
        }
        if (Prefs.getTrigPower(this)) {
            col.addView(checkRow(
                t("Weergeven over andere apps", "Display over other apps"),
                Settings.canDrawOverlays(this), t("Toestaan", "Allow")
            ) {
                openSafely(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            })
            col.addView(checkRow(
                t("Batterij van Focus Home op Onbeperkt", "Focus Home battery set to Unrestricted"),
                batteryOk(), t("Openen", "Open")
            ) { requestBatteryExemption() })
            if (!batteryOk()) {
                col.addView(hint(t(
                    "Tik op Toestaan in het venster dat opent. Opent het niet, ga dan naar App-info > Accuverbruik van Focus Home en kies Onbeperkt.",
                    "Tap Allow in the window that opens. If it doesn't open, go to Focus Home's App info > Battery usage and choose Unrestricted."
                )))
            }
        }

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

        // 3b. Waarmee wordt het geactiveerd?
        col.addView(label(t("3b. Waarmee wordt het geactiveerd?", "3b. What activates it?"), 16f, true))
        col.addView(hint(t(
            "Stap 3 bepaalt wanneer, deze vinkjes bepalen hoe. Je mag er meerdere aanzetten. Bij Dubbel op de Home-knop gelden ze niet.",
            "Step 3 decides when, these boxes decide how. You can turn on several. They don't apply to Double-press Home."
        )))
        col.addView(check(t("Home-knop", "Home button"), Prefs.getTrigHome(this)) {
            Prefs.setTrigHome(this, it)
        })
        col.addView(check(
            t("Aan-knop: zodra het scherm aangaat", "Power button: as soon as the screen turns on"),
            Prefs.getTrigPower(this)
        ) {
            Prefs.setTrigPower(this, it)
            if (it) startFocusService(this) else stopService(Intent(this, FocusService::class.java))
            rebuildUi()
        })
        col.addView(hint(t(
            "De aan-knop werkt via een kleine service met een vaste melding en heeft Weergeven over andere apps nodig (zie stap 1).",
            "The power button works through a small service with a persistent notification and needs Display over other apps (see step 1)."
        )))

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
        holder.addView(UiKit.preview(this), FrameLayout.LayoutParams(-1, UiKit.dp(this, 460)))
        col.addView(holder, LinearLayout.LayoutParams(-1, -2))
        col.addView(Button(this).apply {
            text = t("Klok verplaatsen (volledig scherm)", "Move the clock (full screen)")
            isAllCaps = false
            setOnClickListener { openClockEditor() }
        })
        col.addView(Button(this).apply {
            text = t("Klokpositie resetten", "Reset clock position")
            isAllCaps = false
            setOnClickListener {
                Prefs.setClockOffset(this@MainActivity, 0f, 0f)
                refreshPreview()
            }
        })

        col.addView(hint(t("Klokstijl", "Clock style")))
        val clockNames = Prefs.clockNames(this)
        val clockOrder = Prefs.clockOrder
        col.addView(spinner(
            clockOrder.map { clockNames[it] },
            clockOrder.indexOf(Prefs.getClock(this)).coerceAtLeast(0)
        ) { pos ->
            val id = clockOrder[pos]
            val old = Prefs.getClock(this)
            Prefs.setClock(this, id)
            if ((old == Prefs.CLOCK_CUSTOM) != (id == Prefs.CLOCK_CUSTOM)) {
                rebuildUi()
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
            "Eigen lettertypes: kies .ttf of .otf bestanden van je telefoon (bijvoorbeeld van fontshare.com). Je kunt er meer dan één toevoegen; ze staan met een ster in de lijst.",
            "Own fonts: choose .ttf or .otf files from your phone (for example from fontshare.com). You can add more than one; they show up with a star in the list."
        )))
        col.addView(Button(this).apply {
            text = t("Eigen lettertype toevoegen", "Add own font")
            isAllCaps = false
            setOnClickListener { pickFont() }
        })
        if (Prefs.isUserFont(this, Prefs.getFontName(this))) {
            col.addView(Button(this).apply {
                text = t("Dit eigen lettertype verwijderen", "Remove this own font")
                isAllCaps = false
                setOnClickListener {
                    Prefs.deleteUserFont(this@MainActivity, Prefs.getFontName(this@MainActivity))
                    rebuildUi()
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
                    rebuildUi()
                }
            })
            col.addView(seek(t("Donkerder maken", "Dim"), "%", 0, 90, Prefs.getDim(this)) {
                Prefs.setDim(this, it)
                refreshPreview()
            })
        }

        col.addView(check(
            t("Statusbalk en navigatieknoppen verbergen op het minimalistische scherm", "Hide the status bar and navigation buttons on the minimalist screen"),
            Prefs.getHideBars(this)
        ) { Prefs.setHideBars(this, it) })
        col.addView(hint(t(
            "Veeg vanaf de rand van het scherm om ze even terug te halen.",
            "Swipe from the edge of the screen to bring them back briefly."
        )))
        col.addView(hint(t(
            "De OnePlus-zijbalk (het streepje aan de rand) is een systeemfunctie die Focus Home niet kan verbergen. Zet hem uit via Instellingen > Toegankelijkheid en gemak > Slimme zijbalk, of zoek in Instellingen op 'zijbalk'.",
            "The OnePlus sidebar (the little handle at the edge) is a system feature Focus Home can't hide. Turn it off in Settings > Accessibility & convenience > Smart sidebar, or search Settings for 'sidebar'."
        )))

        // 6. Gebaren en zoeken
        col.addView(label(t("6. Gebaren en zoeken", "6. Gestures and search"), 16f, true))
        col.addView(check(t("Veeg naar links opent de lijst met alle apps", "Swipe left opens the list of all apps"), Prefs.getAllowAll(this)) {
            Prefs.setAllowAll(this, it)
        })
        col.addView(hint(t(
            "Staat dit uit? Je komt dan altijd nog bij alle apps en je normale launcher via het menu dat opent als je de klok of datum lang indrukt.",
            "Turned off? You can still reach all apps and your normal launcher through the menu that opens when you long-press the clock or date."
        )))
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

        // 7. Snelkoppeling rechtsonder
        col.addView(label(t("7. Snelkoppeling rechtsonder", "7. Shortcut at the bottom right"), 16f, true))
        val scSaved = Prefs.getShortcutApp(this)
        val scFound = apps.indexOfFirst { it.pkg == scSaved }
        val scIdx = when {
            scSaved == null -> 0
            scSaved == "camera" -> 1
            scFound >= 0 -> scFound + 2
            else -> 0
        }
        col.addView(spinner(
            listOf(t("Geen", "None"), t("Camera (standaard camera-app)", "Camera (default camera app)")) + appNames,
            scIdx
        ) { pos ->
            Prefs.setShortcutApp(this, when (pos) {
                0 -> null
                1 -> "camera"
                else -> apps[pos - 2].pkg
            })
        })
        col.addView(hint(t("Icoon", "Icon")))
        col.addView(spinner(
            listOf(t("Camera-icoon", "Camera icon"), t("App-icoon (grijs)", "App icon (gray)")),
            Prefs.getShortcutIcon(this)
        ) { pos -> Prefs.setShortcutIcon(this, pos) })
        col.addView(seek(t("Grootte van het icoon", "Icon size"), " dp", 32, 128, Prefs.getShortcutSize(this)) {
            Prefs.setShortcutSize(this, it)
        })

        // 8. Niet storen en aan-knop
        col.addView(label(t("8. Niet storen", "8. Do Not Disturb"), 16f, true))
        col.addView(check(
            t("Niet storen aanzetten zolang het minimalistische scherm actief is", "Turn on Do Not Disturb while the minimalist screen is active"),
            Prefs.getDndOn(this)
        ) {
            Prefs.setDndOn(this, it)
            if (!it) Dnd.restore(this)
            rebuildUi()
        })
        col.addView(hint(t("Niveau", "Level")))
        col.addView(spinner(
            listOf(t("Alleen prioriteit", "Priority only"), t("Alleen alarmen", "Alarms only"), t("Totale stilte", "Total silence")),
            Prefs.getDndLevel(this)
        ) { pos -> Prefs.setDndLevel(this, pos) })
        col.addView(hint(t("Bellen tijdens Niet storen (alleen bij Alleen prioriteit)", "Calls during Do Not Disturb (only with Priority only)")))
        col.addView(spinner(
            listOf(
                t("Iedereen mag bellen", "Anyone can call"),
                t("Alleen contacten", "Contacts only"),
                t("Alleen favoriete contacten", "Starred contacts only"),
                t("Niet aanpassen (mijn eigen Niet-storen-instellingen)", "Don't change (my own Do Not Disturb settings)")
            ),
            Prefs.getDndCalls(this)
        ) { pos -> Prefs.setDndCalls(this, pos) })
        col.addView(hint(t(
            "Bij Alleen alarmen en Totale stilte blokkeert Android altijd ook gesprekken. Een tweede oproep binnen 15 minuten gaat altijd door.",
            "With Alarms only and Total silence Android always blocks calls too. A second call within 15 minutes always goes through."
        )))
        col.addView(hint(t(
            "Heeft toegang tot Niet storen nodig (zie stap 1). Het gaat weer uit zodra je terug bent bij je normale launcher, ook vanzelf als het schema afloopt terwijl je op het minimalistische scherm staat.",
            "Needs Do Not Disturb access (see step 1). It turns off again when you're back on your normal launcher, also by itself when the schedule ends while you're on the minimalist screen."
        )))

        // 8. Toegestane apps
        col.addView(label(t("9. Apps op het minimalistische startscherm", "9. Apps on the minimalist home screen"), 16f, true))
        val allowed = Prefs.getAllowed(this).toMutableSet()
        for (a in apps) {
            val pkg = a.pkg
            col.addView(check(a.label, pkg in allowed) { checked ->
                if (checked) allowed.add(pkg) else allowed.remove(pkg)
                Prefs.setAllowed(this, allowed)
                refreshPreview()
            })
        }

        val sv = ScrollView(this)
        sv.addView(col)
        mainScroll = sv
        return sv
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
                    rebuildUi()
                }, tm / 60, tm % 60, true).show()
            }
        }

    private fun pickFont() {
        val i = Intent(Intent.ACTION_GET_CONTENT)
            .setType("*/*")
            .addCategory(Intent.CATEGORY_OPENABLE)
        startActivityForResult(Intent.createChooser(i, t("Kies een lettertypebestand", "Choose a font file")), 2)
    }

    private fun displayNameOf(uri: Uri): String? {
        return try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cur ->
                if (cur.moveToFirst()) cur.getString(0) else null
            }
        } catch (e: Exception) {
            null
        }
    }

    // Bewaart het lettertype onder zijn eigen naam en geeft de naam in de lijst terug (of null bij een fout)
    private fun saveFont(uri: Uri): String? {
        val raw = displayNameOf(uri) ?: "font"
        val base = raw.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9 _-]"), " ").trim().ifEmpty { "font" }
        val dir = Prefs.userFontDir(this)
        dir.mkdirs()
        val file = File(dir, "$base.ttf")
        return try {
            contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { out -> input.copyTo(out) }
            } ?: return null
            android.graphics.Typeface.createFromFile(file)
            "★ $base"
        } catch (e: Exception) {
            file.delete()
            null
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
            val saved = if (uri != null) saveFont(uri) else null
            val ok = saved != null
            if (saved != null) Prefs.setFontName(this, saved)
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
