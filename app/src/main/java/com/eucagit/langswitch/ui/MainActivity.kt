package com.eucagit.langswitch.ui

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.eucagit.langswitch.R
import com.eucagit.langswitch.core.LocalePreferences
import com.eucagit.langswitch.core.SwitchResult
import com.eucagit.langswitch.core.SystemLocaleManager
import com.eucagit.langswitch.core.WidgetTapMode
import com.eucagit.langswitch.databinding.ActivityMainBinding
import com.eucagit.langswitch.widget.LangSwitchWidgetProvider
import rikka.shizuku.Shizuku
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var isUpdatingToggleGroups = false

    private val shizukuPermissionListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQ_SHIZUKU_PERMISSION) {
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    grantPermissionViaShizuku()
                } else {
                    Toast.makeText(
                        this,
                        getString(R.string.toast_shizuku_failed, "Permission denied"),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applyEdgeToEdgeInsets()
        setupListeners()
        Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
        refreshUi()
    }

    override fun onResume() {
        super.onResume()
        refreshUi()
        LangSwitchWidgetProvider.updateAllWidgets(this)
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener)
        super.onDestroy()
    }

    private fun applyEdgeToEdgeInsets() {
        val baseTop = binding.contentContainer.paddingTop
        val baseBottom = binding.contentContainer.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootScroll) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.contentContainer.setPadding(
                binding.contentContainer.paddingLeft,
                baseTop + bars.top,
                binding.contentContainer.paddingRight,
                baseBottom + bars.bottom
            )
            insets
        }
    }

    private fun setupListeners() {
        // Direct 中文 card click
        binding.cardChinese.setOnClickListener {
            performLanguageSwitch(LocalePreferences.getChineseLocale(this))
        }

        // Direct English card click
        binding.cardEnglish.setOnClickListener {
            performLanguageSwitch(LocalePreferences.getEnglishLocale(this))
        }

        // 1-tap toggle button
        binding.btnQuickToggle.setOnClickListener {
            performLanguageSwitch(SystemLocaleManager.getNextTargetLocale(this))
        }

        // 1-tap pin 2x1 widget onto Samsung One UI Home screen
        binding.btnAddWidget.setOnClickListener {
            pinWidgetToHomeScreen()
        }

        // Step 1: WRITE_SETTINGS
        binding.btnGrantWrite.setOnClickListener {
            SystemLocaleManager.openWriteSettingsScreen(this)
        }

        // Step 2A: Shizuku zero-PC grant
        binding.btnGrantShizuku.setOnClickListener {
            requestShizukuGrant()
        }

        // Step 2B: Copy ADB command
        binding.btnCopyAdb.setOnClickListener {
            val cmd = SystemLocaleManager.getAdbGrantCommand(this)
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("ADB Command", cmd))
            Toast.makeText(this, getString(R.string.toast_adb_copied), Toast.LENGTH_SHORT).show()
        }

        // Step 2C: Root grant
        binding.btnGrantRoot.setOnClickListener {
            if (SystemLocaleManager.grantChangeConfigurationViaRoot(this)) {
                Toast.makeText(this, getString(R.string.toast_shizuku_granted), Toast.LENGTH_SHORT).show()
                refreshUi()
            } else {
                Toast.makeText(this, getString(R.string.toast_root_failed), Toast.LENGTH_SHORT).show()
            }
        }

        // Zero-permission fallback to Android Locale Settings
        binding.btnOpenLocaleSettings.setOnClickListener {
            SystemLocaleManager.openSystemLocaleSettings(this)
        }

        // Chinese locale variant toggle
        binding.toggleZhVariant.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked || isUpdatingToggleGroups) return@addOnButtonCheckedListener
            val tag = if (checkedId == R.id.btn_zh_tw) {
                LocalePreferences.TAG_ZH_TW
            } else {
                LocalePreferences.TAG_ZH_CN
            }
            LocalePreferences.setChineseLocaleTag(this, tag)
            refreshUi()
        }

        // English locale variant toggle
        binding.toggleEnVariant.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked || isUpdatingToggleGroups) return@addOnButtonCheckedListener
            val tag = if (checkedId == R.id.btn_en_gb) {
                LocalePreferences.TAG_EN_GB
            } else {
                LocalePreferences.TAG_EN_US
            }
            LocalePreferences.setEnglishLocaleTag(this, tag)
            refreshUi()
        }

        // Widget tap behavior toggle
        binding.toggleWidgetMode.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked || isUpdatingToggleGroups) return@addOnButtonCheckedListener
            val mode = if (checkedId == R.id.btn_mode_picker) {
                WidgetTapMode.OPEN_PICKER
            } else {
                WidgetTapMode.INSTANT_TOGGLE
            }
            LocalePreferences.setWidgetTapMode(this, mode)
            LangSwitchWidgetProvider.updateAllWidgets(this)
        }
    }

    private fun performLanguageSwitch(targetLocale: Locale) {
        when (val result = SystemLocaleManager.switchSystemLocale(this, targetLocale)) {
            is SwitchResult.Success -> {
                val isNowChinese = result.appliedLocale.language.equals("zh", ignoreCase = true)
                LangSwitchWidgetProvider.updateAllWidgets(this, overrideIsChinese = isNowChinese)
                val msg = if (isNowChinese) {
                    getString(R.string.toast_switched_zh)
                } else {
                    getString(R.string.toast_switched_en)
                }
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                refreshUi(overrideIsChinese = isNowChinese)
            }

            is SwitchResult.NeedsPermission -> {
                Toast.makeText(this, getString(R.string.toast_need_setup), Toast.LENGTH_LONG).show()
                binding.cardSetup.visibility = View.VISIBLE
                binding.rootScroll.smoothScrollTo(0, binding.cardSetup.top)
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

    private fun requestShizukuGrant() {
        if (!SystemLocaleManager.isShizukuRunning()) {
            Toast.makeText(this, getString(R.string.toast_shizuku_not_running), Toast.LENGTH_LONG).show()
            return
        }
        if (SystemLocaleManager.isShizukuGranted()) {
            grantPermissionViaShizuku()
        } else {
            runCatching {
                Shizuku.requestPermission(REQ_SHIZUKU_PERMISSION)
            }.onFailure { err ->
                Toast.makeText(
                    this,
                    getString(R.string.toast_shizuku_failed, err.message ?: "unknown"),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun grantPermissionViaShizuku() {
        val result = SystemLocaleManager.grantChangeConfigurationViaShizuku(this)
        if (result.isSuccess) {
            Toast.makeText(this, getString(R.string.toast_shizuku_granted), Toast.LENGTH_LONG).show()
            refreshUi()
            if (!SystemLocaleManager.hasWriteSettingsPermission(this)) {
                SystemLocaleManager.openWriteSettingsScreen(this)
            }
        } else {
            Toast.makeText(
                this,
                getString(R.string.toast_shizuku_failed, result.exceptionOrNull()?.message ?: "unknown"),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun pinWidgetToHomeScreen() {
        val appWidgetManager = AppWidgetManager.getInstance(this)
        val provider = ComponentName(this, LangSwitchWidgetProvider::class.java)
        if (appWidgetManager.isRequestPinAppWidgetSupported) {
            val callbackIntent = Intent(this, LangSwitchWidgetProvider::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
            }
            val successCallback = PendingIntent.getBroadcast(
                this,
                3001,
                callbackIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val requested = appWidgetManager.requestPinAppWidget(provider, null, successCallback)
            if (requested) {
                Toast.makeText(this, getString(R.string.toast_widget_pinned), Toast.LENGTH_SHORT).show()
                return
            }
        }
        Toast.makeText(this, getString(R.string.toast_widget_manual), Toast.LENGTH_LONG).show()
    }

    private fun refreshUi(overrideIsChinese: Boolean? = null) {
        val currentLocale = SystemLocaleManager.getCurrentSystemLocale()
        val isChinese = overrideIsChinese ?: SystemLocaleManager.isChineseActive()
        val status = SystemLocaleManager.getPermissionStatus(this)

        // Header status
        val displayLang = if (isChinese) "中文 (${currentLocale.toLanguageTag()})" else "English (${currentLocale.toLanguageTag()})"
        binding.tvCurrentLanguage.text = getString(R.string.current_lang_format, displayLang)

        if (status.isFullyReady) {
            binding.tvStatusBadge.text = getString(R.string.status_ready)
            binding.tvStatusBadge.setBackgroundResource(R.drawable.bg_status_ready)
            binding.tvStatusBadge.setTextColor(ContextCompat.getColor(this, R.color.accent_emerald))
        } else {
            binding.tvStatusBadge.text = getString(R.string.status_setup_needed)
            binding.tvStatusBadge.setBackgroundResource(R.drawable.bg_status_pending)
            binding.tvStatusBadge.setTextColor(ContextCompat.getColor(this, R.color.accent_amber))
        }

        // Hero 中文 / English cards
        val zhTag = LocalePreferences.getChineseLocaleTag(this)
        val enTag = LocalePreferences.getEnglishLocaleTag(this)
        binding.tvZhSub.text = if (zhTag == LocalePreferences.TAG_ZH_TW) "繁體中文 · zh-TW" else "简体中文 · zh-CN"
        binding.tvEnSub.text = if (enTag == LocalePreferences.TAG_EN_GB) "English (UK) · en-GB" else "English (US) · en-US"

        val emerald = ContextCompat.getColor(this, R.color.accent_emerald)
        val secondary = ContextCompat.getColor(this, R.color.text_secondary)
        val widgetActiveText = ContextCompat.getColor(this, R.color.widget_text_active)
        val widgetInactiveText = ContextCompat.getColor(this, R.color.widget_text_inactive)

        if (isChinese) {
            binding.cardChinese.setBackgroundResource(R.drawable.bg_card_selected)
            binding.tvZhState.text = getString(R.string.badge_active)
            binding.tvZhState.setBackgroundResource(R.drawable.bg_status_ready)
            binding.tvZhState.setTextColor(emerald)

            binding.cardEnglish.setBackgroundResource(R.drawable.bg_card)
            binding.tvEnState.text = getString(R.string.badge_tap_switch)
            binding.tvEnState.setBackgroundResource(R.drawable.bg_subtle_box)
            binding.tvEnState.setTextColor(secondary)

            binding.previewPillZh.setBackgroundResource(R.drawable.bg_widget_pill_active)
            binding.previewPillZh.setTextColor(widgetActiveText)
            binding.previewPillEn.setBackgroundResource(android.R.color.transparent)
            binding.previewPillEn.setTextColor(widgetInactiveText)
        } else {
            binding.cardChinese.setBackgroundResource(R.drawable.bg_card)
            binding.tvZhState.text = getString(R.string.badge_tap_switch)
            binding.tvZhState.setBackgroundResource(R.drawable.bg_subtle_box)
            binding.tvZhState.setTextColor(secondary)

            binding.cardEnglish.setBackgroundResource(R.drawable.bg_card_selected)
            binding.tvEnState.text = getString(R.string.badge_active)
            binding.tvEnState.setBackgroundResource(R.drawable.bg_status_ready)
            binding.tvEnState.setTextColor(emerald)

            binding.previewPillZh.setBackgroundResource(android.R.color.transparent)
            binding.previewPillZh.setTextColor(widgetInactiveText)
            binding.previewPillEn.setBackgroundResource(R.drawable.bg_widget_pill_active)
            binding.previewPillEn.setTextColor(widgetActiveText)
        }

        // Permission checklist card
        val amber = ContextCompat.getColor(this, R.color.accent_amber)
        binding.tvAdbCommand.text = SystemLocaleManager.getAdbGrantCommand(this)

        if (status.hasWriteSettings) {
            binding.tvPermWriteStatus.text = getString(R.string.perm_granted)
            binding.tvPermWriteStatus.setTextColor(emerald)
            binding.btnGrantWrite.isEnabled = false
            binding.btnGrantWrite.alpha = 0.5f
        } else {
            binding.tvPermWriteStatus.text = getString(R.string.perm_not_granted)
            binding.tvPermWriteStatus.setTextColor(amber)
            binding.btnGrantWrite.isEnabled = true
            binding.btnGrantWrite.alpha = 1f
        }

        if (status.hasChangeConfig) {
            binding.tvPermConfigStatus.text = getString(R.string.perm_granted)
            binding.tvPermConfigStatus.setTextColor(emerald)
        } else {
            binding.tvPermConfigStatus.text = getString(R.string.perm_not_granted)
            binding.tvPermConfigStatus.setTextColor(amber)
        }

        // Collapse setup card cleanly once permanent direct permissions are ready
        binding.cardSetup.visibility = if (status.isDirectPermanentReady) View.GONE else View.VISIBLE

        // Sync preference toggles
        isUpdatingToggleGroups = true
        binding.toggleZhVariant.check(
            if (zhTag == LocalePreferences.TAG_ZH_TW) R.id.btn_zh_tw else R.id.btn_zh_cn
        )
        binding.toggleEnVariant.check(
            if (enTag == LocalePreferences.TAG_EN_GB) R.id.btn_en_gb else R.id.btn_en_us
        )
        binding.toggleWidgetMode.check(
            if (LocalePreferences.getWidgetTapMode(this) == WidgetTapMode.OPEN_PICKER) {
                R.id.btn_mode_picker
            } else {
                R.id.btn_mode_instant
            }
        )
        isUpdatingToggleGroups = false
    }

    companion object {
        private const val REQ_SHIZUKU_PERMISSION = 1042
    }
}
