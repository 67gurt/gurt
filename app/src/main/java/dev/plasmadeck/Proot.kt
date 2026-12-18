package dev.plasmadeck

import android.content.Context
import java.io.File

class Proot(private val ctx: Context) {

    private val libDir = File(ctx.applicationInfo.nativeLibraryDir)
    private val root = Rootfs.dir(ctx)
    private val tmp = File(ctx.filesDir, "tmp").apply { mkdirs() }

    fun prepare() {
        File(root, "etc/resolv.conf").writeText("nameserver 1.1.1.1\nnameserver 8.8.8.8\n")
        File(root, "etc/hosts").writeText("127.0.0.1 localhost\n::1 localhost\n")
        File(root, "etc/apt/apt.conf.d/99proot").writeText("APT::Sandbox::User \"root\";\n")
        File(root, "root").mkdirs()
        for (name in listOf("provision.sh", "start-plasma.sh")) {
            val out = File(root, "root/$name")
            ctx.assets.open(name).use { src -> out.outputStream().use { src.copyTo(it) } }
            out.setExecutable(true, true)
        }
    }

    fun start(script: String, onLine: (String) -> Unit): Int {
        val cmd = listOf(
            File(libDir, "libproot.so").path,
            "--link2symlink",
            "--kill-on-exit",
            "-0",
            "-r", root.path,
            "-b", "/dev",
            "-b", "/proc",
            "-b", "/sys",
            "-b", "${tmp.path}:/tmp",
            "-b", "${Preflight.driversDir(ctx).path}:/opt/drivers",
            "-w", "/root",
            "/usr/bin/env", "-i",
            "HOME=/root",
            "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
            "TERM=xterm-256color",
            "LANG=C.UTF-8",
            "TMPDIR=/tmp",
            "/bin/sh", "/root/$script"
        )
        val pb = ProcessBuilder(cmd).redirectErrorStream(true)
        pb.environment().apply {
            put("PROOT_LOADER", File(libDir, "libproot-loader.so").path)
            put("PROOT_TMP_DIR", tmp.path)
        }
        val proc = pb.start()
        proc.inputStream.bufferedReader().forEachLine(onLine)
        return proc.waitFor()
    }
}
