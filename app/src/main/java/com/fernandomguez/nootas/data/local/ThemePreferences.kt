package com.fernandomguez.nootas.data.local

import android.content.Context

/** Tema elegido en Ajustes. [AUTO] sigue el del teléfono. */
enum class ThemeMode(val label: String) {
    AUTO("Auto"),
    LIGHT("Claro"),
    DARK("Oscuro");

    fun isDark(systemDark: Boolean): Boolean = when (this) {
        AUTO -> systemDark
        LIGHT -> false
        DARK -> true
    }
}

/** No es un secreto: va en unas preferencias normales, aparte de las cifradas de la API Key. */
class ThemePreferences(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("nootas_ui", Context.MODE_PRIVATE)

    fun get(): ThemeMode = ThemeMode.entries.firstOrNull { it.name == prefs.getString(KEY, null) } ?: ThemeMode.AUTO

    fun set(mode: ThemeMode) {
        prefs.edit().putString(KEY, mode.name).apply()
    }

    private companion object {
        const val KEY = "theme_mode"
    }
}
