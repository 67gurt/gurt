package dev.plasmadeck

import android.content.Context
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.Paths
import java.security.MessageDigest

object Rootfs {

    fun dir(ctx: Context) = File(ctx.filesDir, "debian")

    fun extracted(ctx: Context) = File(dir(ctx), ".extracted").exists()

    fun provisioned(ctx: Context, de: String) =
        File(dir(ctx), "root/.provisioned-$de").exists() ||
            (de == "kde" && File(dir(ctx), "root/.provisioned").exists())

    fun download(url: String, dest: File, onProgress: (Int) -> Unit) {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = true
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        val total = conn.contentLengthLong
        conn.inputStream.use { input ->
            dest.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                var done = 0L
                var last = -1
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    done += n
                    if (total > 0) {
                        val pct = (done * 100 / total).toInt()
                        if (pct != last) {
                            last = pct
                            onProgress(pct)
                        }
                    }
                }
            }
        }
    }

    fun verify(file: File, expected: String): Boolean {
        if (expected.isEmpty()) return true
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { s ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = s.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) } == expected.lowercase()
    }

    fun extract(archive: File, target: File, onCount: (Int) -> Unit) {
        target.mkdirs()
        val base = target.toPath().toAbsolutePath().normalize()
        var count = 0
        TarArchiveInputStream(decompress(archive)).use { tar ->
            var entry: TarArchiveEntry? = tar.nextEntry as TarArchiveEntry?
            while (entry != null) {
                val rel = clean(entry.name)
                if (rel.isNotEmpty()) {
                    val path = base.resolve(rel).normalize()
                    if (!path.startsWith(base)) throw SecurityException(entry.name)
                    val file = path.toFile()
                    when {
                        entry.isDirectory -> {
                            file.mkdirs()
                            file.setReadable(true, true)
                            file.setWritable(true, true)
                            file.setExecutable(true, true)
                        }
                        entry.isSymbolicLink -> {
                            file.parentFile?.mkdirs()
                            Files.deleteIfExists(path)
                            Files.createSymbolicLink(path, Paths.get(entry.linkName))
                        }
                        entry.isLink -> {
                            file.parentFile?.mkdirs()
                            val src = base.resolve(clean(entry.linkName)).normalize()
                            if (!src.startsWith(base)) throw SecurityException(entry.linkName)
                            Files.deleteIfExists(path)
                            Files.copy(src, path)
                        }
                        entry.isFile -> {
                            file.parentFile?.mkdirs()
                            file.outputStream().use { tar.copyTo(it) }
                            file.setReadable(true, true)
                            file.setWritable(true, true)
                            if (entry.mode and 0b001_001_001 != 0) file.setExecutable(true, true)
                        }
                    }
                    count++
                    if (count % 500 == 0) onCount(count)
                }
                entry = tar.nextEntry as TarArchiveEntry?
            }
        }
        File(target, ".extracted").writeText("1")
    }

    private fun decompress(archive: File): java.io.InputStream {
        val raw = BufferedInputStream(archive.inputStream(), 1 shl 16)
        raw.mark(2)
        val gzip = raw.read() == 0x1F && raw.read() == 0x8B
        raw.reset()
        return if (gzip) GzipCompressorInputStream(raw) else XZCompressorInputStream(raw)
    }

    private fun clean(name: String): String = name.removePrefix("./").trimEnd('/')
}
