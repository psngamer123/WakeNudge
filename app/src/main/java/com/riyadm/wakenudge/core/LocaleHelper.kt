package com.riyadm.wakenudge.core

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import java.util.Locale

/**
 * Persists the user's chosen in-app language tag in device-protected / standard prefs so [attachBaseContext] can apply
 * it synchronously on every Activity launch (including lock-screen alarm activities and Direct Boot) across Android versions.
 */
object LocaleHelper {
    private const val PREFS = "wakenudge_locale"
    private const val KEY_TAG = "language_tag"

    val SUPPORTED_TAGS = listOf("", "en", "es", "fr", "it", "ru", "zh")
    private val initialSystemLocales: LocaleList = LocaleList.getDefault()

    fun normalize(tag: String): String {
        val cleaned = tag.trim().lowercase(Locale.ROOT)
        return if (cleaned in SUPPORTED_TAGS) cleaned else ""
    }

    fun save(context: Context, tag: String) {
        val normalized = normalize(tag)
        prefs(context).edit().putString(KEY_TAG, normalized).commit()
    }

    fun get(context: Context): String =
        normalize(prefs(context).getString(KEY_TAG, "").orEmpty())

    fun wrap(base: Context): Context {
        val tag = get(base)
        if (tag.isEmpty()) {
            val systemLocale = initialSystemLocales.takeIf { !it.isEmpty }?.get(0) ?: Locale.getDefault()
            Locale.setDefault(systemLocale)
            val config = Configuration(base.resources.configuration)
            config.setLocales(initialSystemLocales)
            config.setLayoutDirection(systemLocale)
            return base.createConfigurationContext(config)
        }
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocales(LocaleList(locale))
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    fun apply(activity: Activity?, tag: String) {
        val normalized = normalize(tag)
        val current = activity?.let(::get)
        if (activity != null) {
            save(activity, normalized)
            if (current != normalized) {
                activity.recreate()
            }
        }
    }

    private fun prefs(context: Context) = runCatching {
        val dp = context.createDeviceProtectedStorageContext()
        dp.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }.getOrElse {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }
}
