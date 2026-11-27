package com.example.focushome

import android.app.Activity
import android.app.TimePickerDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.io.File

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(android.R.style.Theme_Material)
        super.onCreate(savedInstanceState)
    }

    override fun onResume() {
        super.onResume()
        setContentView(buildUi())
    }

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

    private fun wallpaperFile() = File(filesDir, "wallpaper.jpg")

    private fun buildUi(): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(40))
        }
        col.addView(label("Focus Home", 28f, true))

        // 1. Standaard startscherm
        col.addView(label("1. Maak deze app je standaard startscherm", 16f, true))
        col.addView(Button(this).apply {
            text = "Open instellingen"
            setOnClickListener { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
        })

        // 2. Normale launcher
        col.addView(label("2. Je normale launcher (buiten het minimalistische scherm)", 16f, true))
        val launchers = Prefs.homeLaunchers(this)
        val names = launchers.map { it.loadLabel(packageManager).toString() }
        val saved = Prefs.getRealLauncher(this)
        val idx = launchers.indexOfFirst { it.activityInfo.packageName == saved }
        col.addView(spinner(listOf("-- kies je launcher --") + names, idx + 1) { pos ->
            if (pos > 0) Prefs.setRealLauncher(this, launchers[pos - 1].activityInfo.packageName)
        })

        // 2b. Minimalistisch scherm
        col.addView(label("2b. Minimalistisch scherm", 16f, true))
        val savedMin = Prefs.getMinLauncher(this)
        val minIdx = launchers.indexOfFirst { it.activityInfo.packageName == savedMin }
        col.addView(spinner(listOf("Ingebouwd scherm van Focus Home") + names, minIdx + 1) { pos ->
            Prefs.setMinLauncher(this, if (pos == 0) null else launchers[pos - 1].activityInfo.packageName)
        })

        // 3. Trigger
        col.addView(label("3. Trigger: wanneer verschijnt het minimalistische scherm?", 16f, true))
        col.addView(spinner(Prefs.modeNames, Prefs.getMode(this)) { pos -> Prefs.setMode(this, pos) })
        col.addView(hint(
            "Schema: tijdens de tijden hieronder. Aan de lader: zolang hij oplaadt. " +
                "Dubbel Home: één keer Home = normaal, twee keer snel = minimalistisch en weer terug. " +
                "Automatisering: stuur een broadcast vanuit MacroDroid of Tasker."
        ))
        col.addView(hint(
            "Broadcast-acties (pakket com.example.focushome): " +
                "com.example.focushome.ACTIVATE, .DEACTIVATE of .TOGGLE"
        ))

        // 4. Tijden
        col.addView(label("4. Tijden (voor de schema-trigger)", 16f, true))
        col.addView(timeButton("Schooltijd begin (ma-vr)", "schoolStart"))
        col.addView(timeButton("Schooltijd einde (ma-vr)", "schoolEnd"))
        col.addView(timeButton("Slaaptijd begin", "sleepStart"))
        col.addView(timeButton("Slaaptijd einde", "sleepEnd"))

        // 5. Uiterlijk
        col.addView(label("5. Uiterlijk van het ingebouwde scherm", 16f, true))
        col.addView(hint("Klokstijl"))
        col.addView(spinner(Prefs.clockNames, Prefs.getClock(this)) { pos -> Prefs.setClock(this, pos) })

        col.addView(hint("Lettertype"))
        val fonts = Prefs.allFonts(this)
        val preview = TextView(this).apply {
            text = "12:34\nVoorbeeld Abc 123"
            textSize = 26f
            setPadding(0, dp(8), 0, dp(8))
            Prefs.applyFont(this@MainActivity, this)
        }
        val fontIdx = fonts.indexOfFirst { it.name == Prefs.getFontName(this) }.coerceAtLeast(0)
        col.addView(spinner(fonts.map { it.name }, fontIdx) { pos ->
            Prefs.setFontName(this, fonts[pos].name)
            Prefs.applyFont(this, preview)
        })
        col.addView(preview)
        col.addView(hint("Eigen lettertype: kies een .ttf of .otf bestand van je telefoon"))
        col.addView(Button(this).apply {
            text = "Eigen lettertype kiezen"
            isAllCaps = false
            setOnClickListener { pickFont() }
        })
        if (Prefs.customFontFile(this).exists()) {
            col.addView(Button(this).apply {
                text = "Eigen lettertype verwijderen"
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

        col.addView(seek("Tekstgrootte apps op het startscherm", " sp", 12, 48, Prefs.getHomeText(this)) {
            Prefs.setHomeText(this, it)
        })
        col.addView(seek("Tekstgrootte in de app-lijst", " sp", 12, 48, Prefs.getDrawerText(this)) {
            Prefs.setDrawerText(this, it)
        })

        col.addView(hint("Wallpaper"))
        col.addView(Button(this).apply {
            text = if (wallpaperFile().exists()) "Wallpaper wijzigen" else "Kies wallpaper"
            isAllCaps = false
            setOnClickListener { pickWallpaper() }
        })
        if (wallpaperFile().exists()) {
            col.addView(Button(this).apply {
                text = "Wallpaper verwijderen"
                isAllCaps = false
                setOnClickListener {
                    wallpaperFile().delete()
                    setContentView(buildUi())
                }
            })
            col.addView(seek("Donkerder maken", "%", 0, 90, Prefs.getDim(this)) {
                Prefs.setDim(this, it)
            })
        }

        // 6. Gebaren en zoeken
        col.addView(label("6. Gebaren en zoeken", 16f, true))
        col.addView(CheckBox(this).apply {
            text = "Veeg naar links opent de lijst met alle apps"
            isChecked = Prefs.getAllowAll(this@MainActivity)
            setOnCheckedChangeListener { _, c -> Prefs.setAllowAll(this@MainActivity, c) }
        })
        col.addView(CheckBox(this).apply {
            text = "Toetsenbord automatisch openen in die lijst"
            isChecked = Prefs.getAutoKeyboard(this@MainActivity)
            setOnCheckedChangeListener { _, c -> Prefs.setAutoKeyboard(this@MainActivity, c) }
        })
        col.addView(CheckBox(this).apply {
            text = "Automatisch de enige overgebleven app openen bij zoeken"
            isChecked = Prefs.getAutoOpen(this@MainActivity)
            setOnCheckedChangeListener { _, c -> Prefs.setAutoOpen(this@MainActivity, c) }
        })
        col.addView(hint("Veeg naar rechts opent:"))
        val apps = Prefs.launchableApps(this)
        val appNames = apps.map { it.loadLabel(packageManager).toString() }
        val swipeSaved = Prefs.getSwipeRightApp(this)
        val swipeIdx = apps.indexOfFirst { it.activityInfo.packageName == swipeSaved }
        col.addView(spinner(listOf("Niets") + appNames, swipeIdx + 1) { pos ->
            Prefs.setSwipeRightApp(this, if (pos == 0) null else apps[pos - 1].activityInfo.packageName)
        })
        col.addView(hint("Een app lang indrukken op het minimalistische scherm opent het app-info-menu."))

        // 7. Snelkoppelingen onderaan
        col.addView(label("7. Snelkoppelingen onderaan het startscherm", 16f, true))
        val iconNames = listOf("Telefoon-icoon", "Camera-icoon", "App-icoon (grijs)")
        for (side in 0..1) {
            col.addView(hint(if (side == 0) "Linksonder" else "Rechtsonder"))
            val sc = Prefs.getShortcutApp(this, side)
            val scIdx = apps.indexOfFirst { it.activityInfo.packageName == sc }
            col.addView(spinner(listOf("Geen") + appNames, scIdx + 1) { pos ->
                Prefs.setShortcutApp(this, side, if (pos == 0) null else apps[pos - 1].activityInfo.packageName)
            })
            col.addView(spinner(iconNames, Prefs.getShortcutIcon(this, side)) { pos ->
                Prefs.setShortcutIcon(this, side, pos)
            })
        }

        // 8. Toegestane apps
        col.addView(label("8. Apps op het minimalistische startscherm", 16f, true))
        val allowed = Prefs.getAllowed(this).toMutableSet()
        for (ri in apps) {
            val pkg = ri.activityInfo.packageName
            col.addView(CheckBox(this).apply {
                text = ri.loadLabel(packageManager)
                isChecked = pkg in allowed
                setOnCheckedChangeListener { _, checked ->
                    if (checked) allowed.add(pkg) else allowed.remove(pkg)
                    Prefs.setAllowed(this@MainActivity, allowed)
                }
            })
        }

        return ScrollView(this).apply { addView(col) }
    }

    private fun timeButton(title: String, key: String): Button =
        Button(this).apply {
            val t = Prefs.getTime(this@MainActivity, key)
            text = "$title: ${Prefs.fmt(t)}"
            isAllCaps = false
            setOnClickListener {
                TimePickerDialog(this@MainActivity, { _, h, m ->
                    Prefs.setTime(this@MainActivity, key, h * 60 + m)
                    setContentView(buildUi())
                }, t / 60, t % 60, true).show()
            }
        }

    private fun pickFont() {
        val i = Intent(Intent.ACTION_GET_CONTENT)
            .setType("*/*")
            .addCategory(Intent.CATEGORY_OPENABLE)
        startActivityForResult(Intent.createChooser(i, "Kies een lettertypebestand"), 2)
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
        startActivityForResult(Intent.createChooser(i, "Kies een afbeelding"), 1)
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
                if (ok) "Lettertype ingesteld" else "Dit bestand is geen geldig lettertype",
                Toast.LENGTH_SHORT
            ).show()
        }
        if (requestCode == 1 && resultCode == RESULT_OK) {
            val uri = data?.data
            val ok = uri != null && saveWallpaper(uri)
            Toast.makeText(
                this,
                if (ok) "Wallpaper ingesteld" else "Afbeelding laden mislukt",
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
