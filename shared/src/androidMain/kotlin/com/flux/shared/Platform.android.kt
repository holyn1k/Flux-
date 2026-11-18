package com.flux.shared

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.util.Base64
import java.nio.charset.StandardCharsets

actual fun platformLabel(): String = "Android ${Build.VERSION.RELEASE}"

actual fun decodeUtf8Base64(encoded: String): String? {
    return runCatching {
        val clean = encoded.trim()
            .filterNot { it.isWhitespace() }
            .replace('-', '+')
            .replace('_', '/')
        val padded = when (clean.length % 4) {
            2 -> "$clean=="
            3 -> "$clean="
            else -> clean
        }
        val bytes = Base64.decode(padded, Base64.DEFAULT)
        String(bytes, StandardCharsets.UTF_8)
    }.getOrNull()
}

object AndroidSharedStorageHolder {
    @Volatile
    var appContext: Context? = null
        private set

    @Volatile
    private var prefs: SharedPreferences? = null
    private val memoryFallback = LinkedHashMap<String, String>()

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        prefs = app.getSharedPreferences("flux_max_core", Context.MODE_PRIVATE)
    }

    fun get(key: String): String? =
        prefs?.getString(key, null) ?: synchronized(memoryFallback) { memoryFallback[key] }

    fun put(key: String, value: String) {
        val p = prefs
        if (p != null) {
            p.edit().putString(key, value).apply()
        } else {
            synchronized(memoryFallback) { memoryFallback[key] = value }
        }
    }

    fun remove(key: String) {
        val p = prefs
        if (p != null) {
            p.edit().remove(key).apply()
        } else {
            synchronized(memoryFallback) { memoryFallback.remove(key) }
        }
    }
}
