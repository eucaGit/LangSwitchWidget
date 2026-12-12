package com.eucagit.langswitch.tile

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.eucagit.langswitch.R
import com.eucagit.langswitch.core.SwitchResult
import com.eucagit.langswitch.core.SystemLocaleManager
import com.eucagit.langswitch.ui.MainActivity
import com.eucagit.langswitch.widget.LangSwitchWidgetProvider

class LangSwitchTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        when (val result = SystemLocaleManager.toggleSystemLanguage(this)) {
            is SwitchResult.Success -> {
                val isNowChinese = result.appliedLocale.language.equals("zh", ignoreCase = true)
                LangSwitchWidgetProvider.updateAllWidgets(this, overrideIsChinese = isNowChinese)
                refreshTile(overrideIsChinese = isNowChinese)
                val msg = if (isNowChinese) {
                    getString(R.string.toast_switched_zh)
                } else {
                    getString(R.string.toast_switched_en)
                }
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            }

            is SwitchResult.NeedsPermission -> {
                val intent = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val pi = PendingIntent.getActivity(
                        this,
                        2001,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    startActivityAndCollapse(pi)
                } else {
                    @Suppress("DEPRECATION")
                    startActivityAndCollapse(intent)
                }
            }

            is SwitchResult.Error -> {
                Toast.makeText(
                    this,
                    getString(R.string.toast_switch_error, result.reason),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun refreshTile(overrideIsChinese: Boolean? = null) {
        val tile = qsTile ?: return
        val isChinese = overrideIsChinese ?: SystemLocaleManager.isChineseActive()
        tile.state = Tile.STATE_ACTIVE
        tile.label = if (isChinese) "中文 → EN" else "EN → 中文"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (isChinese) "中文" else "English"
        }
        tile.updateTile()
    }
}
