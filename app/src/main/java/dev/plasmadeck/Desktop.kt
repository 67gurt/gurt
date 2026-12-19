package dev.plasmadeck

import android.app.Activity
import android.content.Intent
import java.io.File

object Desktop {

    private var server: Process? = null

    fun start(activity: Activity) {
        if (Status.running) return
        Status.running = true
        Thread {
            try {
                run(activity)
            } catch (e: Exception) {
                Logs.error(activity, e)
                Status.set("Failed: ${e.message}")
            } finally {
                server?.destroy()
                server = null
                Status.running = false
                Status.set(Status.text)
            }
        }.start()
    }

    private fun run(activity: Activity) {
        val proot = Proot(activity)
        proot.prepare()

        val socket = File(proot.tmp, ".X11-unix/X0")
        socket.delete()

        applyDisplayPrefs(activity, Desktops.current(activity))

        Status.set("Starting display")
        server = launchServer(activity, proot.tmp)

        activity.runOnUiThread {
            activity.startActivity(Intent().setClassName(activity, "com.termux.x11.MainActivity"))
        }

        repeat(60) {
            if (socket.exists()) return@repeat
            Thread.sleep(500)
        }
        if (!socket.exists()) error("X server did not start, see x11.log")

        val de = Desktops.current(activity)
        Status.set("Starting ${Desktops.label(de)}")
        val log = File(activity.filesDir, "session.log")
        log.delete()
        proot.start("start-desktop.sh", listOf(de)) { line ->
            log.appendText(line + "\n")
            Status.set(line.take(80))
        }
        Status.set("Session ended")
    }

    private fun applyDisplayPrefs(activity: Activity, de: String) {
        val prefs = android.preference.PreferenceManager.getDefaultSharedPreferences(activity).edit()
        if (de == "portrait") {
            prefs.putString("forceOrientation", "portrait")
            prefs.putString("touchMode", "3")
            prefs.putString("displayResolutionMode", "scaled")
            prefs.putInt("displayScale", 270)
        } else {
            prefs.putString("forceOrientation", "landscape")
            prefs.putString("displayResolutionMode", "native")
        }
        prefs.apply()
    }

    private fun launchServer(activity: Activity, tmp: File): Process {
        val root = Rootfs.dir(activity)
        val xkb = listOf("usr/share/X11/xkb", "usr/share/xkeyboard-config-2")
            .map { File(root, it) }
            .firstOrNull { File(it, "rules").exists() }
            ?: error("xkb data not found in rootfs")

        val log = File(activity.filesDir, "x11.log")
        val pb = ProcessBuilder(
            "/system/bin/app_process", "-Xnoimage-dex2oat", "/",
            "--nice-name=plasmadeck-x11", "com.termux.x11.CmdEntryPoint", ":0", "-ac"
        )
        pb.environment().apply {
            remove("LD_LIBRARY_PATH")
            remove("LD_PRELOAD")
            put("CLASSPATH", activity.applicationInfo.sourceDir)
            put("TMPDIR", tmp.path)
            put("XKB_CONFIG_ROOT", xkb.path)
        }
        pb.redirectErrorStream(true)
        pb.redirectOutput(log)
        return pb.start()
    }
}
