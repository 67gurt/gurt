package dev.plasmadeck

import android.content.Context
import java.io.File

class Proot(private val ctx: Context) {

    private val bin = File(ctx.filesDir, "bin")
    private val root = Rootfs.dir(ctx)
    val tmp = File(ctx.filesDir, "tmp")

    fun prepare() {
        bin.mkdirs()
        tmp.mkdirs()
        for (name in ctx.assets.list("proot").orEmpty()) {
            val out = File(bin, name)
            ctx.assets.open("proot/$name").use { src -> out.outputStream().use { src.copyTo(it) } }
            out.setExecutable(true, true)
        }

        File(root, "etc/resolv.conf").writeText("nameserver 1.1.1.1\nnameserver 8.8.8.8\n")
        File(root, "etc/hosts").writeText("127.0.0.1 localhost\n::1 localhost\n")
        File(root, "etc/apt/apt.conf.d/99proot").writeText("APT::Sandbox::User \"root\";\n")
        File(root, "root").mkdirs()
        for (name in listOf("provision.sh", "start-desktop.sh")) {
            val out = File(root, "root/$name")
            ctx.assets.open(name).use { src -> out.outputStream().use { src.copyTo(it) } }
            out.setExecutable(true, true)
        }
    }

    fun start(script: String, args: List<String>, onLine: (String) -> Unit): Int {
        val cmd = listOf(
            File(bin, "proot").path,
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
        ) + args
        val pb = ProcessBuilder(cmd).redirectErrorStream(true)
        pb.environment().apply {
            put("LD_LIBRARY_PATH", bin.path)
            put("PROOT_LOADER", File(bin, "proot-loader").path)
            put("PROOT_TMP_DIR", tmp.path)
        }
        val proc = pb.start()
        proc.inputStream.bufferedReader().forEachLine(onLine)
        return proc.waitFor()
    }
}
