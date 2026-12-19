package dev.plasmadeck

import android.content.SharedPreferences
import android.os.Bundle
import android.preference.PreferenceManager
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText

class SettingsActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        prefs = PreferenceManager.getDefaultSharedPreferences(this)

        val resMode = findViewById<RadioGroup>(R.id.res_mode)
        val scaleRow = findViewById<View>(R.id.scale_row)
        val customRow = findViewById<View>(R.id.custom_row)
        val scale = findViewById<SeekBar>(R.id.scale)
        val scaleLabel = findViewById<TextView>(R.id.scale_label)
        val custom = findViewById<TextInputEditText>(R.id.custom)

        val modes = mapOf(
            R.id.res_auto to "auto",
            R.id.res_native to "native",
            R.id.res_scaled to "scaled",
            R.id.res_custom to "custom"
        )

        fun showRows(mode: String) {
            scaleRow.visibility = if (mode == "scaled") View.VISIBLE else View.GONE
            customRow.visibility = if (mode == "custom") View.VISIBLE else View.GONE
        }

        val currentMode = prefs.getString("displayResolutionMode", "auto") ?: "auto"
        resMode.check(modes.entries.firstOrNull { it.value == currentMode }?.key ?: R.id.res_auto)
        showRows(currentMode)
        resMode.setOnCheckedChangeListener { _, id ->
            val mode = modes[id] ?: "auto"
            prefs.edit().putString("displayResolutionMode", mode).apply()
            showRows(mode)
        }

        fun setScale(value: Int) {
            scaleLabel.text = "Scale $value%, higher makes everything bigger"
        }
        val savedScale = prefs.getInt("displayScale", 100).coerceIn(30, 300)
        scale.progress = savedScale - 30
        setScale(savedScale)
        scale.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                val value = (progress + 30) / 10 * 10
                setScale(value)
                if (fromUser) prefs.edit().putInt("displayScale", value).apply()
            }

            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) {}
        })

        custom.setText(prefs.getString("displayResolutionCustom", "1920x1080"))
        custom.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable) {
                val text = s.toString().trim()
                if (Regex("\\d{3,5}x\\d{3,5}").matches(text)) {
                    prefs.edit().putString("displayResolutionCustom", text).apply()
                }
            }

            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })

        val orientation = findViewById<RadioGroup>(R.id.orientation)
        val orientations = mapOf(
            R.id.or_auto to "auto",
            R.id.or_landscape to "landscape",
            R.id.or_portrait to "portrait"
        )
        val currentOrientation = prefs.getString("forceOrientation", "auto") ?: "auto"
        orientation.check(orientations.entries.firstOrNull { it.value == currentOrientation }?.key ?: R.id.or_auto)
        orientation.setOnCheckedChangeListener { _, id ->
            prefs.edit().putString("forceOrientation", orientations[id] ?: "auto").apply()
        }

        val touch = findViewById<RadioGroup>(R.id.touch)
        val touchModes = mapOf(
            R.id.touch_gestures to "2",
            R.id.touch_direct to "3",
            R.id.touch_pad to "1"
        )
        val currentTouch = prefs.getString("touchMode", "2") ?: "2"
        touch.check(touchModes.entries.firstOrNull { it.value == currentTouch }?.key ?: R.id.touch_gestures)
        touch.setOnCheckedChangeListener { _, id ->
            prefs.edit().putString("touchMode", touchModes[id] ?: "2").apply()
        }

        val capture = findViewById<MaterialSwitch>(R.id.capture)
        capture.isChecked = prefs.getBoolean("pointerCapture", false)
        capture.setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean("pointerCapture", checked).apply()
        }
    }
}
