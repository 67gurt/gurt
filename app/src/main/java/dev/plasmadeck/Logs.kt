package dev.plasmadeck

import android.content.Context
import java.io.File
import java.io.OutputStream

object Logs {

    private val names = listOf("app.log", "provision.log", "session.log", "x11.log")

    fun error(ctx: Context, e: Throwable) {
        File(ctx.filesDir, "app.log").appendText(e.stackTraceToString() + "\n")
    }

    private fun logcat(): String = try {
        val p = ProcessBuilder("logcat", "-d", "-v", "time", "-t", "1500").redirectErrorStream(true).start()
        p.inputStream.bufferedReader().readText()
    } catch (e: Exception) {
        "(unavailable: ${e.message})\n"
    }

    fun export(ctx: Context, out: OutputStream) {
        out.bufferedWriter().use { w ->
            for (name in names) {
                val f = File(ctx.filesDir, name)
                w.write("== $name ==\n")
                w.write(if (f.exists()) f.readText() else "(none)\n")
                w.write("\n")
            }
            w.write("== logcat ==\n")
            w.write(logcat())
        }
    }
}
