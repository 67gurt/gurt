package dev.plasmadeck

import android.content.Context

object Desktops {

    fun current(ctx: Context): String =
        ctx.getSharedPreferences("app", Context.MODE_PRIVATE).getString("desktop", "kde") ?: "kde"

    fun select(ctx: Context, de: String) {
        ctx.getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("desktop", de).apply()
    }

    fun label(de: String) = if (de == "portrait") "KDE Plasma (portrait)" else "KDE Plasma (landscape)"
}
