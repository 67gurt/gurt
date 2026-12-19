package dev.plasmadeck

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.Build
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object Updater {

    private const val RELEASE = "https://api.github.com/repos/67gurt/gurt/releases/tags/nightly"
    private const val ACTION = "dev.plasmadeck.INSTALL_RESULT"

    class Update(val versionCode: Int, val url: String, val size: Long)

    fun installedVersion(ctx: Context): Int =
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).let {
            if (Build.VERSION.SDK_INT >= 28) it.longVersionCode.toInt() else @Suppress("DEPRECATION") it.versionCode
        }

    fun check(ctx: Context): Update? {
        val conn = URL(RELEASE).openConnection() as HttpURLConnection
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.connectTimeout = 15000
        conn.readTimeout = 15000
        val json = JSONObject(conn.inputStream.bufferedReader().readText())
        val body = json.optString("body")
        val code = Regex("versionCode=(\\d+)").find(body)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        if (code <= installedVersion(ctx)) return null
        val assets = json.getJSONArray("assets")
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            if (a.getString("name").endsWith(".apk")) {
                return Update(code, a.getString("browser_download_url"), a.optLong("size"))
            }
        }
        return null
    }

    fun install(ctx: Context, update: Update, progress: (Int) -> Unit) {
        val apk = File(ctx.cacheDir, "update.apk")
        val conn = URL(update.url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        val total = conn.contentLengthLong.takeIf { it > 0 } ?: update.size
        var done = 0L
        conn.inputStream.use { input ->
            apk.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    done += n
                    if (total > 0) progress((done * 100 / total).toInt())
                }
            }
        }

        val installer = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("update.apk", 0, apk.length()).use { out ->
                    input.copyTo(out)
                    session.fsync(out)
                }
            }

            val receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context, intent: Intent) {
                    val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)
                    if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                        val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                        confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        c.startActivity(confirm)
                    } else {
                        c.unregisterReceiver(this)
                        if (status != PackageInstaller.STATUS_SUCCESS) {
                            Logs.error(c, Exception("update failed: " + intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)))
                        }
                    }
                }
            }
            ctx.registerReceiver(receiver, IntentFilter(ACTION))
            val pending = PendingIntent.getBroadcast(
                ctx, id, Intent(ACTION).setPackage(ctx.packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            session.commit(pending.intentSender)
        }
    }
}
