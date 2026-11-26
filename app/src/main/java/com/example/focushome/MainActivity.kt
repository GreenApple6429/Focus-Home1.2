package com.example.focushome

import android.app.Activity
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView

class MainActivity : Activity() {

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
            setPadding(0, dp(16), 0, dp(4))
        }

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

        // 2. Je normale launcher
        col.addView(label("2. Je normale launcher (buiten school- en slaaptijd)", 16f, true))
        val launchers = Prefs.homeLaunchers(this)
        val names = launchers.map { it.loadLabel(packageManager).toString() }
        val spin = Spinner(this)
        spin.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item,
            listOf("-- kies je launcher --") + names
        )
        val saved = Prefs.getRealLauncher(this)
        val idx = launchers.indexOfFirst { it.activityInfo.packageName == saved }
        spin.setSelection(idx + 1)
        spin.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                if (pos > 0) Prefs.setRealLauncher(this@MainActivity, launchers[pos - 1].activityInfo.packageName)
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        col.addView(spin)

        // 2b. Minimalistische launcher
        col.addView(label("2b. Minimalistisch scherm (tijdens school- en slaaptijd)", 16f, true))
        val minSpin = Spinner(this)
        minSpin.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item,
            listOf("Ingebouwd scherm van Focus Home") + names
        )
        val savedMin = Prefs.getMinLauncher(this)
        val minIdx = launchers.indexOfFirst { it.activityInfo.packageName == savedMin }
        minSpin.setSelection(minIdx + 1)
        minSpin.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                Prefs.setMinLauncher(
                    this@MainActivity,
                    if (pos == 0) null else launchers[pos - 1].activityInfo.packageName
                )
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        col.addView(minSpin)

        // 3. Modus
        col.addView(label("3. Modus", 16f, true))
        val modeSpin = Spinner(this)
        modeSpin.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item,
            listOf("Automatisch (volgens schema)", "Altijd minimalistisch", "Altijd uit (normale launcher)")
        )
        modeSpin.setSelection(Prefs.getMode(this))
        modeSpin.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                Prefs.setMode(this@MainActivity, pos)
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        col.addView(modeSpin)

        // 4. Tijden
        col.addView(label("4. Tijden", 16f, true))
        col.addView(timeButton("Schooltijd begin (ma-vr)", "schoolStart"))
        col.addView(timeButton("Schooltijd einde (ma-vr)", "schoolEnd"))
        col.addView(timeButton("Slaaptijd begin", "sleepStart"))
        col.addView(timeButton("Slaaptijd einde", "sleepEnd"))

        col.addView(CheckBox(this).apply {
            text = "Zoeken in alle apps toestaan (veeg omhoog in minimalistisch scherm)"
            isChecked = Prefs.getAllowAll(this@MainActivity)
            setOnCheckedChangeListener { _, c -> Prefs.setAllowAll(this@MainActivity, c) }
        })

        // 5. Toegestane apps
        col.addView(label("5. Apps die je in minimalistische modus ziet", 16f, true))
        val allowed = Prefs.getAllowed(this).toMutableSet()
        for (ri in Prefs.launchableApps(this)) {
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
}
