package dev.plasmadeck

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import java.io.File

object Status {
    @Volatile var text = ""
    @Volatile var percent = -1
    @Volatile var running = false
    @Volatile var listener: (() -> Unit)? = null

    fun set(t: String, p: Int = -1) {
        text = t
        percent = p
        listener?.invoke()
    }
}

class SetupService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Status.running) return START_NOT_STICKY
        Status.running = true

        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("setup", "Setup", NotificationManager.IMPORTANCE_LOW))
        val note = Notification.Builder(this, "setup")
            .setContentTitle("PlasmaDeck")
            .setContentText("Installing")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .build()
        startForeground(1, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)

        Thread { run() }.start()
        return START_NOT_STICKY
    }

    private fun run() {
        try {
            if (!Rootfs.extracted(this)) {
                val archive = File(cacheDir, "rootfs.tar.xz")
                Status.set("Downloading Debian", 0)
                Rootfs.download(BuildConfig.ROOTFS_URL, archive) { Status.set("Downloading Debian", it) }
                if (!Rootfs.verify(archive, BuildConfig.ROOTFS_SHA256)) error("Checksum mismatch")
                Status.set("Unpacking")
                Rootfs.extract(archive, Rootfs.dir(this)) { Status.set("Unpacking ($it files)") }
                archive.delete()
            }

            val proot = Proot(this)
            proot.prepare()

            val de = Desktops.current(this)
            if (!Rootfs.provisioned(this, de)) {
                Status.set("Installing ${Desktops.label(de)}")
                val log = File(filesDir, "provision.log")
                log.delete()
                val code = proot.start("provision.sh", listOf(de)) { line ->
                    log.appendText(line + "\n")
                    Status.set(line.take(80))
                }
                if (code != 0) error("Provisioning failed ($code), see provision.log")
            }

            Status.set("Ready")
        } catch (e: Exception) {
            Logs.error(this, e)
            Status.set("Failed: ${e.message}")
        } finally {
            Status.running = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }
}
