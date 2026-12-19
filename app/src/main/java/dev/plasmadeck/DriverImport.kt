package dev.plasmadeck

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

object DriverImport {

    private const val LIB = "libvulkan_freedreno.so"

    fun import(ctx: Context, uri: Uri): String {
        val input = ctx.contentResolver.openInputStream(uri) ?: return "Could not open file"
        return input.use { importStream(ctx, displayName(ctx, uri), it) }
    }

    fun importFile(ctx: Context, file: File): String =
        file.inputStream().use { importStream(ctx, file.name, it) }

    private fun importStream(ctx: Context, name: String, input: InputStream): String {
        val dir = Preflight.driversDir(ctx)
        val tmp = File(ctx.cacheDir, "driver.tmp")
        val staged = mutableListOf<Pair<String, File>>()

        try {
            if (name.endsWith(".zip", true)) {
                ZipInputStream(input).use { zip ->
                    var e = zip.nextEntry
                    while (e != null) {
                        val base = e.name.substringAfterLast('/')
                        if (!e.isDirectory && base.endsWith(".so")) {
                            val f = File(ctx.cacheDir, "driver-$base")
                            f.outputStream().use { zip.copyTo(it) }
                            staged += base to f
                        }
                        e = zip.nextEntry
                    }
                }
            } else {
                tmp.outputStream().use { input.copyTo(it) }
                staged += LIB to tmp
            }

            if (staged.isEmpty()) return "No .so files found"
            for ((n, f) in staged) if (!isArm64Elf(f)) return "$n is not an arm64 library"
            for ((n, f) in staged) {
                if (usesAndroidLibs(f)) {
                    return "$n is an Android driver. Pick a zip with Linux in its name, for example A8xx-Linux"
                }
            }

            val main = staged.firstOrNull { it.first.contains("freedreno") || it.first.contains("vulkan") }
                ?: staged.first()

            dir.listFiles()?.forEach { it.delete() }
            for ((n, f) in staged) {
                val target = if (f == main.second) LIB else n
                f.copyTo(File(dir, target), overwrite = true)
            }
            File(dir, "icd.json").writeText(
                """{"file_format_version":"1.0.0","ICD":{"library_path":"/opt/drivers/$LIB","api_version":"1.3.0"}}"""
            )
            return "Imported ${main.first}"
        } finally {
            tmp.delete()
            staged.forEach { it.second.delete() }
        }
    }

    private fun usesAndroidLibs(f: File): Boolean {
        val needles = listOf("libhardware.so", "libnativewindow.so", "libsync.so").map { it.toByteArray() }
        val bytes = f.readBytes()
        return needles.any { n ->
            var i = 0
            var hit = false
            while (i <= bytes.size - n.size && !hit) {
                var j = 0
                while (j < n.size && bytes[i + j] == n[j]) j++
                if (j == n.size) hit = true else i++
            }
            hit
        }
    }

    private fun isArm64Elf(f: File): Boolean {
        val h = ByteArray(20)
        val n = f.inputStream().use { it.read(h) }
        if (n < 20) return false
        val magic = h[0] == 0x7F.toByte() && h[1] == 'E'.code.toByte() &&
            h[2] == 'L'.code.toByte() && h[3] == 'F'.code.toByte()
        val machine = (h[18].toInt() and 0xFF) or ((h[19].toInt() and 0xFF) shl 8)
        return magic && h[4].toInt() == 2 && machine == 0xB7
    }

    private fun displayName(ctx: Context, uri: Uri): String =
        ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (i >= 0 && c.moveToFirst()) c.getString(i) else null
        } ?: uri.lastPathSegment.orEmpty()
}
