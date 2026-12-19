package dev.plasmadeck

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.DynamicColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator

class MainActivity : AppCompatActivity() {

    private lateinit var list: LinearLayout
    private lateinit var summary: TextView
    private lateinit var status: TextView
    private lateinit var card: View
    private lateinit var bar: LinearProgressIndicator
    private lateinit var main: MaterialButton
    private var blocked = true

    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importDriver(uri)
    }

    private val saver = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) contentResolver.openOutputStream(uri)?.let { Logs.export(this, it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        DynamicColors.applyToActivityIfAvailable(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        list = findViewById(R.id.checks)
        summary = findViewById(R.id.summary)
        status = findViewById(R.id.status)
        card = findViewById(R.id.progress_card)
        bar = findViewById(R.id.bar)
        main = findViewById(R.id.main)

        findViewById<View>(R.id.find_driver).setOnClickListener { findDriver() }
        findViewById<View>(R.id.import_driver).setOnClickListener { picker.launch(arrayOf("*/*")) }
        findViewById<View>(R.id.save_logs).setOnClickListener { saver.launch("plasmadeck-logs.txt") }
        findViewById<View>(R.id.display_settings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<View>(R.id.recheck).setOnClickListener { refresh() }
        main.setOnClickListener { onMain() }

        askBatteryExemption()
        checkForUpdate()
    }

    override fun onResume() {
        super.onResume()
        Status.listener = { runOnUiThread { render() } }
        refresh()
    }

    override fun onPause() {
        Status.listener = null
        super.onPause()
    }

    private fun checkForUpdate() {
        val button = findViewById<com.google.android.material.button.MaterialButton>(R.id.update)
        Thread {
            val update = try { Updater.check(this) } catch (e: Exception) { null } ?: return@Thread
            runOnUiThread {
                button.text = "Update available, tap to install"
                button.visibility = View.VISIBLE
                button.setOnClickListener {
                    if (!packageManager.canRequestPackageInstalls()) {
                        startActivity(
                            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
                        )
                        return@setOnClickListener
                    }
                    button.isEnabled = false
                    Thread {
                        try {
                            Updater.install(this, update) { pct ->
                                runOnUiThread { button.text = "Downloading update $pct%" }
                            }
                        } catch (e: Exception) {
                            Logs.error(this, e)
                            runOnUiThread {
                                button.isEnabled = true
                                button.text = "Update failed, tap to try again"
                            }
                        }
                    }.start()
                }
            }
        }.start()
    }

    private fun askBatteryExemption() {
        val prefs = getSharedPreferences("app", MODE_PRIVATE)
        val pm = getSystemService(PowerManager::class.java)
        if (pm.isIgnoringBatteryOptimizations(packageName) || prefs.getBoolean("asked_battery", false)) return
        prefs.edit().putBoolean("asked_battery", true).apply()
        runCatching { startActivity(Preflight.batteryRequest(this)) }
    }

    private fun findDriver() {
        Status.set("Searching for drivers")
        Thread {
            val model = Preflight.adrenoModel()
            val result = runCatching { DriverSearch.find(model) }
            runOnUiThread {
                Status.set("")
                val list = result.getOrNull()
                when {
                    list == null -> toast("Search failed: ${result.exceptionOrNull()?.message}")
                    list.isEmpty() -> toast("No drivers found")
                    else -> MaterialAlertDialogBuilder(this)
                        .setTitle(if (model != null) "Turnip for Adreno $model" else "Turnip drivers")
                        .setItems(list.map { "${it.name}  (${it.size / (1024 * 1024)} MB)" }.toTypedArray()) { _, i ->
                            fetchDriver(list[i])
                        }
                        .show()
                }
            }
        }.start()
    }

    private fun fetchDriver(c: Candidate) {
        Thread {
            val file = File(cacheDir, c.name)
            val msg = try {
                Rootfs.download(c.url, file) { Status.set("Downloading ${c.name}", it) }
                DriverImport.importFile(this, file)
            } catch (e: Exception) {
                "Failed: ${e.message}"
            } finally {
                file.delete()
            }
            runOnUiThread {
                Status.set("")
                toast(msg)
                refresh()
            }
        }.start()
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    private fun importDriver(uri: Uri) {
        Thread {
            val msg = try { DriverImport.import(this, uri) } catch (e: Exception) { "Failed: ${e.message}" }
            runOnUiThread {
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                refresh()
            }
        }.start()
    }

    private fun refresh() {
        Thread {
            val checks = Preflight.run(this)
            runOnUiThread {
                showChecks(checks)
                blocked = checks.any { it.level == Level.FAIL }
                render()
            }
        }.start()
    }

    private fun showChecks(checks: List<Check>) {
        val failed = checks.count { it.level == Level.FAIL }
        val warned = checks.count { it.level == Level.WARN }
        summary.text = when {
            failed > 0 -> "$failed to fix before installing"
            warned > 0 -> "Ready, $warned suggestion${if (warned > 1) "s" else ""}"
            else -> "Ready"
        }

        list.removeAllViews()
        for (c in checks) {
            val color = when (c.level) {
                Level.OK -> Color.rgb(46, 125, 50)
                Level.WARN -> Color.rgb(249, 168, 37)
                Level.FAIL -> Color.rgb(198, 40, 40)
            }
            val row = layoutInflater.inflate(R.layout.item_check, list, false)
            row.findViewById<TextView>(R.id.name).text = c.name
            row.findViewById<TextView>(R.id.detail).text = c.detail
            row.findViewById<View>(R.id.dot).backgroundTintList = ColorStateList.valueOf(color)
            c.fix?.let { intent ->
                row.findViewById<View>(R.id.fix).visibility = View.VISIBLE
                row.setOnClickListener { runCatching { startActivity(intent) } }
            }
            list.addView(row)
        }
    }

    private fun onMain() {
        if (Status.running) return
        if (Rootfs.provisioned(this, Desktops.current(this))) {
            Desktop.start(this)
        } else {
            startForegroundService(Intent(this, SetupService::class.java))
        }
    }

    private fun render() {
        val de = Desktops.current(this)
        val ready = Rootfs.provisioned(this, de)
        card.visibility = if (Status.running || Status.text.isNotEmpty()) View.VISIBLE else View.GONE
        status.text = Status.text
        if (Status.percent < 0) {
            bar.isIndeterminate = Status.running
        } else {
            bar.isIndeterminate = false
            bar.setProgressCompat(Status.percent, true)
        }
        main.isEnabled = !Status.running && !blocked
        main.text = when {
            blocked -> "Fix the failed checks"
            ready -> "Start desktop"
            else -> "Install ${Desktops.label(de)}"
        }
    }
}
