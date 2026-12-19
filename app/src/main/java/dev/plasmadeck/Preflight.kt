package dev.plasmadeck

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import android.provider.Settings
import java.io.File

enum class Level { OK, WARN, FAIL }

data class Check(
    val name: String,
    val level: Level,
    val detail: String,
    val fix: Intent? = null
)

object Preflight {

    private const val MIN_FREE_GB = 6L
    private const val GB = 1024L * 1024L * 1024L

    fun batteryRequest(ctx: Context) = Intent(
        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        android.net.Uri.parse("package:${ctx.packageName}")
    )

    fun adrenoModel(): Int? = glRenderer()?.let { Regex("\\d{3}").find(it)?.value?.toInt() }

    fun driversDir(ctx: Context) = File(ctx.filesDir, "drivers").apply { mkdirs() }

    fun run(ctx: Context): List<Check> = listOf(
        abi(),
        runtime(ctx),
        android(),
        gpu(),
        driver(ctx),
        childProcesses(ctx),
        powerSave(ctx),
        batteryOptimization(ctx),
        battery(ctx),
        thermal(ctx),
        memory(ctx),
        storage(ctx)
    )

    private fun abi() = if ("arm64-v8a" in Build.SUPPORTED_64_BIT_ABIS)
        Check("CPU", Level.OK, "arm64")
    else
        Check("CPU", Level.FAIL, "arm64 required")

    private fun runtime(ctx: Context): Check {
        val have = ctx.assets.list("proot")?.toSet().orEmpty()
        val missing = listOf("proot", "proot-loader").filterNot { it in have }
        return if (missing.isEmpty())
            Check("proot", Level.OK, "bundled")
        else
            Check("proot", Level.FAIL, "missing ${missing.joinToString()}")
    }

    private fun android() = if (Build.VERSION.SDK_INT >= 34)
        Check("Android", Level.OK, "API ${Build.VERSION.SDK_INT}")
    else
        Check("Android", Level.WARN, "API ${Build.VERSION.SDK_INT}, 14 or newer recommended")

    private fun gpu(): Check {
        val renderer = glRenderer()
        val kgsl = File("/dev/kgsl-3d0")
        return when {
            renderer == null -> Check("GPU", Level.WARN, "could not read renderer")
            !renderer.contains("Adreno", true) -> Check("GPU", Level.WARN, "$renderer, no acceleration, software mode")
            !(kgsl.canRead() && kgsl.canWrite()) -> Check("GPU", Level.WARN, "$renderer, no access to /dev/kgsl-3d0")
            else -> Check("GPU", Level.OK, renderer)
        }
    }

    private fun driver(ctx: Context): Check {
        val icd = File(driversDir(ctx), "icd.json")
        return if (icd.exists())
            Check("Vulkan driver", Level.OK, "imported")
        else
            Check("Vulkan driver", Level.WARN, "none imported, using Debian Mesa")
    }

    private fun childProcesses(ctx: Context): Check {
        val fix = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
        val v = Settings.Global.getInt(ctx.contentResolver, "settings_enable_monitor_phantom_procs", -1)
        return when (v) {
            0 -> Check("Child process limit", Level.OK, "disabled")
            1 -> Check("Child process limit", Level.FAIL, "turn on Disable child process restrictions", fix)
            else -> Check("Child process limit", Level.WARN, "cannot read, check Developer options", fix)
        }
    }

    private fun powerSave(ctx: Context): Check {
        val pm = ctx.getSystemService(PowerManager::class.java)
        return if (pm.isPowerSaveMode)
            Check("Low power mode", Level.FAIL, "on", Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
        else
            Check("Low power mode", Level.OK, "off")
    }

    private fun batteryOptimization(ctx: Context): Check {
        val pm = ctx.getSystemService(PowerManager::class.java)
        return if (pm.isIgnoringBatteryOptimizations(ctx.packageName))
            Check("Battery optimization", Level.OK, "exempt")
        else
            Check(
                "Battery optimization", Level.WARN, "app can be paused in background",
                batteryRequest(ctx)
            )
    }

    private fun battery(ctx: Context): Check {
        val bm = ctx.getSystemService(BatteryManager::class.java)
        val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val status = ctx.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return if (level < 20 && !charging)
            Check("Battery", Level.WARN, "$level%, plug in for the install")
        else
            Check("Battery", Level.OK, if (charging) "$level%, charging" else "$level%")
    }

    private fun thermal(ctx: Context): Check {
        val pm = ctx.getSystemService(PowerManager::class.java)
        val s = pm.currentThermalStatus
        return when {
            s >= PowerManager.THERMAL_STATUS_SEVERE -> Check("Temperature", Level.FAIL, "too hot, let it cool")
            s >= PowerManager.THERMAL_STATUS_MODERATE -> Check("Temperature", Level.WARN, "warm")
            else -> Check("Temperature", Level.OK, "normal")
        }
    }

    private fun memory(ctx: Context): Check {
        val info = ActivityManager.MemoryInfo()
        ctx.getSystemService(ActivityManager::class.java).getMemoryInfo(info)
        val gb = info.totalMem / GB
        return if (gb < 6)
            Check("Memory", Level.WARN, "$gb GB, 8 GB or more recommended")
        else
            Check("Memory", Level.OK, "$gb GB")
    }

    private fun storage(ctx: Context): Check {
        val free = StatFs(ctx.filesDir.path).availableBytes / GB
        return if (free < MIN_FREE_GB)
            Check("Storage", Level.FAIL, "$free GB free, need $MIN_FREE_GB GB")
        else
            Check("Storage", Level.OK, "$free GB free")
    }

    private fun glRenderer(): String? {
        val dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val ver = IntArray(2)
        if (!EGL14.eglInitialize(dpy, ver, 0, ver, 1)) return null

        val cfgAttr = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_NONE
        )
        val cfgs = arrayOfNulls<EGLConfig>(1)
        val n = IntArray(1)
        EGL14.eglChooseConfig(dpy, cfgAttr, 0, cfgs, 0, 1, n, 0)
        if (n[0] == 0) return null

        val ctx = EGL14.eglCreateContext(
            dpy, cfgs[0], EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0
        )
        val surf = EGL14.eglCreatePbufferSurface(
            dpy, cfgs[0], intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0
        )
        EGL14.eglMakeCurrent(dpy, surf, surf, ctx)
        val renderer = GLES20.glGetString(GLES20.GL_RENDERER)
        EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(dpy, surf)
        EGL14.eglDestroyContext(dpy, ctx)
        EGL14.eglTerminate(dpy)
        return renderer
    }
}
