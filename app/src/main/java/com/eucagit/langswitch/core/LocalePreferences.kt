package com.eucagit.langswitch.core

import android.content.Context
import java.util.Locale

enum class WidgetTapMode(val key: String) {
    INSTANT_TOGGLE("instant_toggle"),
    OPEN_PICKER("open_picker");

    companion object {
        fun fromKey(key: String?): WidgetTapMode =
            entries.firstOrNull { it.key == key } ?: INSTANT_TOGGLE
    }
}

object LocalePreferences {
    private const val PREFS_NAME = "lang_switch_prefs"
    private const val KEY_CHINESE_TAG = "chinese_locale_tag"
    private const val KEY_ENGLISH_TAG = "english_locale_tag"
    private const val KEY_WIDGET_TAP_MODE = "widget_tap_mode"

    const val TAG_ZH_CN = "zh-CN"
    const val TAG_ZH_TW = "zh-TW"
    const val TAG_EN_US = "en-US"
    const val TAG_EN_GB = "en-GB"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getChineseLocaleTag(context: Context): String =
        prefs(context).getString(KEY_CHINESE_TAG, TAG_ZH_CN) ?: TAG_ZH_CN

    fun setChineseLocaleTag(context: Context, tag: String) {
        prefs(context).edit().putString(KEY_CHINESE_TAG, tag).apply()
    }

    fun getEnglishLocaleTag(context: Context): String =
        prefs(context).getString(KEY_ENGLISH_TAG, TAG_EN_US) ?: TAG_EN_US

    fun setEnglishLocaleTag(context: Context, tag: String) {
        prefs(context).edit().putString(KEY_ENGLISH_TAG, tag).apply()
    }

    fun getChineseLocale(context: Context): Locale =
        Locale.forLanguageTag(getChineseLocaleTag(context))

    fun getEnglishLocale(context: Context): Locale =
        Locale.forLanguageTag(getEnglishLocaleTag(context))

    fun getWidgetTapMode(context: Context): WidgetTapMode =
        WidgetTapMode.fromKey(prefs(context).getString(KEY_WIDGET_TAP_MODE, WidgetTapMode.INSTANT_TOGGLE.key))

    fun setWidgetTapMode(context: Context, mode: WidgetTapMode) {
        prefs(context).edit().putString(KEY_WIDGET_TAP_MODE, mode.key).apply()
    }
}
