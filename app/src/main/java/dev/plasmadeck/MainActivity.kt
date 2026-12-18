package dev.plasmadeck

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private val pickDriver = 1

    private lateinit var list: LinearLayout
    private lateinit var label: TextView
    private lateinit var bar: ProgressBar
    private lateinit var main: Button
    private var blocked = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        label = TextView(this).apply { textSize = 15f; gravity = Gravity.CENTER; setPadding(0, 24, 0, 8) }
        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        main = Button(this).apply { setOnClickListener { onMain() } }

        val driver = Button(this).apply {
            text = "Import GPU driver"
            setOnClickListener {
                startActivityForResult(
                    Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),
                    pickDriver
                )
            }
        }
        val recheck = Button(this).apply { text = "Check again"; setOnClickListener { refresh() } }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
            addView(list)
            addView(label)
            addView(bar)
            addView(driver)
            addView(recheck)
            addView(main)
        }
        setContentView(ScrollView(this).apply { addView(column) })

        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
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

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == pickDriver && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            Thread {
                val msg = try { DriverImport.import(this, uri) } catch (e: Exception) { "Failed: ${e.message}" }
                runOnUiThread {
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                    refresh()
                }
            }.start()
        }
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
        list.removeAllViews()
        for (c in checks) {
            val color = when (c.level) {
                Level.OK -> Color.rgb(60, 160, 80)
                Level.WARN -> Color.rgb(210, 150, 20)
                Level.FAIL -> Color.rgb(210, 60, 60)
            }
            list.addView(TextView(this).apply {
                text = "${c.level}  ${c.name}: ${c.detail}"
                setTextColor(color)
                textSize = 14f
                setPadding(0, 12, 0, 12)
                c.fix?.let { intent ->
                    setOnClickListener { runCatching { startActivity(intent) } }
                }
            })
        }
    }

    private fun onMain() {
        if (Status.running) return
        if (Rootfs.provisioned(this)) {
            Thread {
                Proot(this).start("start-plasma.sh") { Status.set(it.take(80)) }
            }.start()
        } else {
            startForegroundService(Intent(this, SetupService::class.java))
        }
    }

    private fun render() {
        val ready = Rootfs.provisioned(this)
        label.text = Status.text
        bar.isIndeterminate = Status.running && Status.percent < 0
        bar.progress = maxOf(Status.percent, 0)
        main.isEnabled = !Status.running && !blocked
        main.text = when {
            blocked -> "Fix the failed checks"
            ready -> "Start desktop"
            else -> "Install"
        }
    }
}
