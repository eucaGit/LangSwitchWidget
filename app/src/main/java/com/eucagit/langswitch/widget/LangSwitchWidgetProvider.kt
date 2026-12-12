package com.eucagit.langswitch.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.eucagit.langswitch.R
import com.eucagit.langswitch.core.LocalePreferences
import com.eucagit.langswitch.core.SwitchResult
import com.eucagit.langswitch.core.SystemLocaleManager
import com.eucagit.langswitch.core.WidgetTapMode
import com.eucagit.langswitch.ui.MainActivity

class LangSwitchWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Intent.ACTION_LOCALE_CHANGED,
            AppWidgetManager.ACTION_APPWIDGET_UPDATE -> {
                updateAllWidgets(context)
            }

            ACTION_TOGGLE_LANGUAGE -> {
                handleToggleClick(context)
            }
        }
    }

    private fun handleToggleClick(context: Context) {
        when (val result = SystemLocaleManager.toggleSystemLanguage(context)) {
            is SwitchResult.Success -> {
                val isNowChinese = result.appliedLocale.language.equals("zh", ignoreCase = true)
                updateAllWidgets(context, overrideIsChinese = isNowChinese)
                val msg = if (isNowChinese) {
                    context.getString(R.string.toast_switched_zh)
                } else {
                    context.getString(R.string.toast_switched_en)
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }

            is SwitchResult.NeedsPermission -> {
                Toast.makeText(
                    context,
                    context.getString(R.string.toast_need_setup),
                    Toast.LENGTH_SHORT
                ).show()
                openMainApp(context)
            }

            is SwitchResult.Error -> {
                Toast.makeText(
                    context,
                    context.getString(R.string.toast_switch_error, result.reason),
                    Toast.LENGTH_LONG
                ).show()
                openMainApp(context)
            }
        }
    }

    private fun openMainApp(context: Context) {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        context.startActivity(intent)
    }

    companion object {
        const val ACTION_TOGGLE_LANGUAGE = "com.eucagit.langswitch.ACTION_TOGGLE_LANGUAGE"

        fun updateAllWidgets(context: Context, overrideIsChinese: Boolean? = null) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, LangSwitchWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            for (id in ids) {
                updateWidget(context, manager, id, overrideIsChinese)
            }
        }

        private fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            overrideIsChinese: Boolean? = null
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_lang_switch)
            val isChinese = overrideIsChinese ?: SystemLocaleManager.isChineseActive()

            val activeTextColor = ContextCompat.getColor(context, R.color.widget_text_active)
            val inactiveTextColor = ContextCompat.getColor(context, R.color.widget_text_inactive)

            if (isChinese) {
                views.setInt(R.id.widget_pill_zh, "setBackgroundResource", R.drawable.bg_widget_pill_active)
                views.setTextColor(R.id.widget_pill_zh, activeTextColor)
                views.setInt(R.id.widget_pill_en, "setBackgroundResource", android.R.color.transparent)
                views.setTextColor(R.id.widget_pill_en, inactiveTextColor)
            } else {
                views.setInt(R.id.widget_pill_zh, "setBackgroundResource", android.R.color.transparent)
                views.setTextColor(R.id.widget_pill_zh, inactiveTextColor)
                views.setInt(R.id.widget_pill_en, "setBackgroundResource", R.drawable.bg_widget_pill_active)
                views.setTextColor(R.id.widget_pill_en, activeTextColor)
            }

            // Open 中文/English UI intent
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val openAppPendingIntent = PendingIntent.getActivity(
                context,
                1001,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            // Main pill tap: instant toggle OR open picker depending on user preference
            val mainPendingIntent = if (LocalePreferences.getWidgetTapMode(context) == WidgetTapMode.INSTANT_TOGGLE) {
                val toggleIntent = Intent(context, LangSwitchWidgetProvider::class.java).apply {
                    action = ACTION_TOGGLE_LANGUAGE
                }
                PendingIntent.getBroadcast(
                    context,
                    1002,
                    toggleIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            } else {
                openAppPendingIntent
            }

            views.setOnClickPendingIntent(R.id.widget_toggle_area, mainPendingIntent)
            views.setOnClickPendingIntent(R.id.widget_open_app, openAppPendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
