package com.fernandomguez.nootas.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Almacena la Gemini API Key cifrada en el dispositivo.
 * `EncryptedSharedPreferences` está deprecado en Security Crypto 1.1.0, pero `tech.md` lo permite.
 *
 * Tolerante a fallos del Keystore / archivo cifrado corrupto (GeneralSecurityException, IOException,
 * etc.): si crear o leer falla, se borra el archivo de prefs y se recrea una vez; si vuelve a fallar,
 * se trata como "sin API key". Nunca se registra la key en logs.
 * Todas las llamadas hacen E/S y criptografía: invocarlas fuera del main thread.
 */
@Suppress("DEPRECATION")
class SecurePreferences(context: Context) {

    private val appContext = context.applicationContext

    @Volatile
    private var cached: SharedPreferences? = null

    private fun create(): SharedPreferences {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            appContext,
            PREFS_FILE,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    /** Borra el archivo cifrado (corrupto o con clave maestra perdida) y olvida la instancia. */
    private fun resetStorage() {
        cached = null
        runCatching { appContext.deleteSharedPreferences(PREFS_FILE) }
    }

    /** Devuelve las prefs, recreándolas una vez si fallan; null si siguen fallando. */
    @Synchronized
    private fun prefsOrNull(): SharedPreferences? {
        cached?.let { return it }
        val prefs = runCatching { create() }.getOrNull()
            ?: run {
                resetStorage()
                runCatching { create() }.getOrNull()
            }
        cached = prefs
        return prefs
    }

    /** Ejecuta [block]; si falla, borra y recrea el almacenamiento y reintenta una vez. */
    private fun <T> withRecovery(block: (SharedPreferences) -> T): Result<T> {
        val first = prefsOrNull()?.let { prefs -> runCatching { block(prefs) } }
        if (first != null && first.isSuccess) return first
        synchronized(this) { resetStorage() }
        val prefs = prefsOrNull() ?: return Result.failure(IllegalStateException("Almacenamiento seguro no disponible"))
        return runCatching { block(prefs) }
    }

    /** La key guardada, o null si no hay o el almacenamiento seguro no está disponible. */
    fun getApiKey(): String? = withRecovery { it.getString(KEY_API_KEY, null) }.getOrNull()

    /** Guarda la key de forma síncrona; devuelve false si no se pudo guardar. */
    fun saveApiKey(key: String): Boolean =
        withRecovery { it.edit().putString(KEY_API_KEY, key.trim()).commit() }.getOrDefault(false)

    /** Borra la key; devuelve false si no se pudo. */
    fun clearApiKey(): Boolean =
        withRecovery { it.edit().remove(KEY_API_KEY).commit() }.getOrElse {
            // Si el almacenamiento no se puede abrir, borrar el archivo también elimina la key.
            resetStorage()
            true
        }

    fun hasApiKey(): Boolean = !getApiKey().isNullOrBlank()

    private companion object {
        const val PREFS_FILE = "nootas_secure_prefs"
        const val KEY_API_KEY = "gemini_api_key"
    }
}
