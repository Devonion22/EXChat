package com.rpdevelopment.exchat.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.core.content.edit
import java.util.Locale

object AppLanguage {
    const val ENGLISH = "en"
    const val RUSSIAN = "ru"

    private const val PREFERENCES_NAME = "app_language"
    private const val LANGUAGE_KEY = "language_tag"

    fun currentTag(context: Context): String = preferences(context).getString(LANGUAGE_KEY, ENGLISH) ?: ENGLISH

    fun set(context: Context, languageTag: String) {
        preferences(context).edit { putString(LANGUAGE_KEY, languageTag) }
        context.findActivity()?.recreate()
    }

    fun wrap(context: Context): Context {
        val locale = Locale.forLanguageTag(currentTag(context))
        Locale.setDefault(locale)
        val configuration = Configuration(context.resources.configuration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        return context.createConfigurationContext(configuration)
    }

    fun getString(context: Context, @StringRes resourceId: Int, vararg formatArgs: Any): String {
        val localizedContext = wrap(context)
        return if (formatArgs.isEmpty()) localizedContext.getString(resourceId)
        else localizedContext.getString(resourceId, *formatArgs)
    }

    private fun preferences(context: Context) =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
