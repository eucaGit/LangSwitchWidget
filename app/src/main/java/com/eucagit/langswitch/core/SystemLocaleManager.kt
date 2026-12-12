package com.eucagit.langswitch.core

import android.Manifest
import android.annotation.SuppressLint
import android.app.backup.BackupManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.LocaleList
import android.os.Process
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import org.lsposed.hiddenapibypass.HiddenApiBypass
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed class SwitchResult {
    data class Success(val appliedLocale: Locale, val via: String) : SwitchResult()
    data class NeedsPermission(
        val missingChangeConfig: Boolean,
        val missingWriteSettings: Boolean
    ) : SwitchResult()
    data class Error(val reason: String) : SwitchResult()
}

data class PermissionStatus(
    val hasChangeConfig: Boolean,
    val hasWriteSettings: Boolean,
    val shizukuRunning: Boolean,
    val shizukuGranted: Boolean
) {
    val isFullyReady: Boolean
        get() = (hasChangeConfig && hasWriteSettings) || (shizukuRunning && shizukuGranted)

    val isDirectPermanentReady: Boolean
        get() = hasChangeConfig && hasWriteSettings
}

object SystemLocaleManager {
    private const val TAG = "SystemLocaleManager"

    /**
     * Pure ordering logic for system LocaleList:
     * Places [targetTag] first, [alternateTag] second, and retains any other
     * existing user locales without duplicates (comparing by normalized BCP-47 tag).
     */
    internal fun buildOrderedLocaleTags(
        targetTag: String,
        alternateTag: String,
        existingTags: List<String>
    ): List<String> {
        val result = LinkedHashMap<String, String>()
        fun addTag(raw: String) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return
            val key = trimmed.lowercase(Locale.ROOT).replace('_', '-')
            if (!result.containsKey(key)) {
                result[key] = trimmed.replace('_', '-')
            }
        }
        addTag(targetTag)
        addTag(alternateTag)
        existingTags.forEach { addTag(it) }
        return result.values.toList()
    }

    fun getCurrentSystemLocale(): Locale {
        val sysLocales = Resources.getSystem().configuration.locales
        return if (!sysLocales.isEmpty) sysLocales[0] else Locale.getDefault()
    }

    fun isChineseActive(): Boolean =
        getCurrentSystemLocale().language.equals("zh", ignoreCase = true)

    fun getNextTargetLocale(context: Context): Locale =
        if (isChineseActive()) {
            LocalePreferences.getEnglishLocale(context)
        } else {
            LocalePreferences.getChineseLocale(context)
        }

    fun hasChangeConfigurationPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CHANGE_CONFIGURATION
        ) == PackageManager.PERMISSION_GRANTED

    fun hasWriteSettingsPermission(context: Context): Boolean =
        Settings.System.canWrite(context)

    fun isShizukuRunning(): Boolean =
        runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun isShizukuGranted(): Boolean =
        runCatching {
            Shizuku.pingBinder() &&
                !Shizuku.isPreV11() &&
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

    fun getPermissionStatus(context: Context): PermissionStatus = PermissionStatus(
        hasChangeConfig = hasChangeConfigurationPermission(context),
        hasWriteSettings = hasWriteSettingsPermission(context),
        shizukuRunning = isShizukuRunning(),
        shizukuGranted = isShizukuGranted()
    )

    fun getAdbGrantCommand(context: Context): String =
        "adb shell pm grant ${context.packageName} android.permission.CHANGE_CONFIGURATION"

    fun toggleSystemLanguage(context: Context): SwitchResult {
        val target = getNextTargetLocale(context)
        return switchSystemLocale(context, target)
    }

    fun switchSystemLocale(context: Context, targetLocale: Locale): SwitchResult {
        ensureHiddenApiExemptions()
        val localeList = buildLocaleList(context, targetLocale)
        val status = getPermissionStatus(context)

        // Path 1: Permanent app permissions (works instantly even after reboot without Shizuku)
        if (status.isDirectPermanentReady) {
            val directError = applyViaLocalActivityManager(context, localeList)
            if (directError == null) {
                notifySettingsBackup()
                return SwitchResult.Success(targetLocale, "direct")
            }
            Log.w(TAG, "Direct update failed, checking Shizuku fallback: $directError")
            if (!status.shizukuGranted) {
                return SwitchResult.Error(directError)
            }
        }

        // Path 2: Shizuku shell binder (also opportunistically grants permanent permission!)
        if (status.shizukuRunning && status.shizukuGranted) {
            runCatching { grantChangeConfigurationViaShizuku(context) }
            val shizukuError = applyViaShizukuActivityManager(localeList)
            if (shizukuError == null) {
                notifySettingsBackup()
                return SwitchResult.Success(targetLocale, "shizuku")
            }
            Log.e(TAG, "Shizuku update failed: $shizukuError")
            return SwitchResult.Error(shizukuError)
        }

        return SwitchResult.NeedsPermission(
            missingChangeConfig = !status.hasChangeConfig,
            missingWriteSettings = !status.hasWriteSettings
        )
    }

    /**
     * Grants CHANGE_CONFIGURATION permanently using Shizuku (survives phone reboot!).
     * Uses dynamic method-signature scanning so Android 11, 12, 13, 14, 15, and 16+
     * (including deviceId / persistentDeviceId overloads) all succeed without NoSuchMethodError.
     */
    @SuppressLint("PrivateApi")
    fun grantChangeConfigurationViaShizuku(context: Context): Result<Unit> {
        ensureHiddenApiExemptions()
        if (!isShizukuRunning() || !isShizukuGranted()) {
            return Result.failure(IllegalStateException("Shizuku is not running or not authorized"))
        }

        val packageName = context.packageName
        val permissionName = Manifest.permission.CHANGE_CONFIGURATION
        val userId = Process.myUserHandle().hashCode()

        // Try IPermissionManager on Android 11+ (API 30+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val permResult = runCatching {
                val rawBinder = SystemServiceHelper.getSystemService("permissionmgr")
                    ?: error("permissionmgr service unavailable")
                val wrapped = ShizukuBinderWrapper(rawBinder)
                val stubClass = Class.forName("android.permission.IPermissionManager\$Stub")
                val asInterface = stubClass.getMethod("asInterface", IBinder::class.java)
                val service = asInterface.invoke(null, wrapped)
                    ?: error("IPermissionManager interface null")
                invokeGrantRuntimePermission(service, packageName, permissionName, userId)
            }
            if (permResult.isSuccess && hasChangeConfigurationPermission(context)) {
                return Result.success(Unit)
            }
            Log.w(TAG, "IPermissionManager grant attempt note: ${permResult.exceptionOrNull()?.message}")
        }

        // Fallback to IPackageManager (Android 8-10 or OEM variants)
        val pkgResult = runCatching {
            val rawBinder = SystemServiceHelper.getSystemService("package")
                ?: error("package service unavailable")
            val wrapped = ShizukuBinderWrapper(rawBinder)
            val stubClass = Class.forName("android.content.pm.IPackageManager\$Stub")
            val asInterface = stubClass.getMethod("asInterface", IBinder::class.java)
            val service = asInterface.invoke(null, wrapped)
                ?: error("IPackageManager interface null")
            invokeGrantRuntimePermission(service, packageName, permissionName, userId)
        }
        return if (pkgResult.isSuccess && hasChangeConfigurationPermission(context)) {
            Result.success(Unit)
        } else {
            Result.failure(
                pkgResult.exceptionOrNull()
                    ?: IllegalStateException("Permission was not granted after Shizuku call")
            )
        }
    }

    fun grantChangeConfigurationViaRoot(context: Context): Boolean {
        return runCatching {
            val cmd = "pm grant ${context.packageName} android.permission.CHANGE_CONFIGURATION"
            val proc = ProcessBuilder("su", "-c", cmd)
                .redirectErrorStream(true)
                .start()
            val finished = proc.waitFor(5, TimeUnit.SECONDS)
            finished && proc.exitValue() == 0 && hasChangeConfigurationPermission(context)
        }.getOrDefault(false)
    }

    fun openWriteSettingsScreen(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openSystemLocaleSettings(context: Context) {
        val intent = Intent(Settings.ACTION_LOCALE_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun ensureHiddenApiExemptions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { HiddenApiBypass.addHiddenApiExemptions("") }
        }
    }

    private fun buildLocaleList(context: Context, targetLocale: Locale): LocaleList {
        val chineseTag = LocalePreferences.getChineseLocaleTag(context)
        val englishTag = LocalePreferences.getEnglishLocaleTag(context)
        val targetTag = targetLocale.toLanguageTag()
        val alternateTag = if (targetLocale.language.equals("zh", ignoreCase = true)) {
            englishTag
        } else {
            chineseTag
        }
        val currentList = Resources.getSystem().configuration.locales
        val existingTags = buildList {
            for (i in 0 until currentList.size()) {
                add(currentList[i].toLanguageTag())
            }
        }
        val ordered = buildOrderedLocaleTags(targetTag, alternateTag, existingTags)
        val locales = ordered.map { Locale.forLanguageTag(it) }.toTypedArray()
        return LocaleList(*locales)
    }

    @SuppressLint("PrivateApi")
    private fun applyViaLocalActivityManager(context: Context, locales: LocaleList): String? {
        return runCatching {
            val am = getLocalActivityManager()
            val attributionTag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.attributionTag
            } else {
                null
            }
            updateActivityManagerLocales(am, locales, context.packageName, attributionTag)
        }.exceptionOrNull()?.let { formatThrowable(it) }
    }

    @SuppressLint("PrivateApi")
    private fun applyViaShizukuActivityManager(locales: LocaleList): String? {
        return runCatching {
            val rawBinder = SystemServiceHelper.getSystemService("activity")
                ?: error("activity system service unavailable")
            val wrapped = ShizukuBinderWrapper(rawBinder)
            val stubClass = Class.forName("android.app.IActivityManager\$Stub")
            val asInterface = stubClass.getMethod("asInterface", IBinder::class.java)
            val am = asInterface.invoke(null, wrapped)
                ?: error("IActivityManager Shizuku interface null")
            updateActivityManagerLocales(am, locales, "com.android.shell", null)
        }.exceptionOrNull()?.let { formatThrowable(it) }
    }

    @SuppressLint("PrivateApi")
    private fun getLocalActivityManager(): Any {
        // Android 8.0+ (API 26+): ActivityManager.getService()
        val amResult = runCatching {
            val amClass = Class.forName("android.app.ActivityManager")
            amClass.getMethod("getService").invoke(null)
        }.getOrNull()
        if (amResult != null) return amResult

        // Fallback: ActivityManagerNative.getDefault()
        val nativeClass = Class.forName("android.app.ActivityManagerNative")
        return nativeClass.getMethod("getDefault").invoke(null)
            ?: error("Unable to obtain IActivityManager")
    }

    private fun updateActivityManagerLocales(
        am: Any,
        locales: LocaleList,
        attributionPackage: String,
        attributionTag: String?
    ) {
        val getConfigMethod = am.javaClass.getMethod("getConfiguration")
        val config = getConfigMethod.invoke(am) as Configuration
        config.setLocales(locales)

        // Mark as user-set locale (same as AOSP LocalePicker.updateLocales)
        runCatching {
            val userSetField = Configuration::class.java.getField("userSetLocale")
            userSetField.setBoolean(config, true)
        }

        // Standard updatePersistentConfiguration(Configuration) works reliably on Android 8-15
        val directUpdate = runCatching {
            val updateMethod = am.javaClass.getMethod(
                "updatePersistentConfiguration",
                Configuration::class.java
            )
            updateMethod.invoke(am, config)
        }
        if (directUpdate.isSuccess) return

        // Fallback: updatePersistentConfigurationWithAttribution on Android 12+ if needed
        val withAttrMethod = am.javaClass.methods.firstOrNull { method ->
            method.name == "updatePersistentConfigurationWithAttribution" &&
                method.parameterTypes.size == 3 &&
                method.parameterTypes[0] == Configuration::class.java &&
                method.parameterTypes[1] == String::class.java &&
                method.parameterTypes[2] == String::class.java
        }
        if (withAttrMethod != null) {
            withAttrMethod.invoke(am, config, attributionPackage, attributionTag)
            return
        }

        throw directUpdate.exceptionOrNull()
            ?: IllegalStateException("updatePersistentConfiguration failed")
    }

    private fun invokeGrantRuntimePermission(
        service: Any,
        packageName: String,
        permissionName: String,
        userId: Int
    ) {
        val candidates = service.javaClass.methods.filter { it.name == "grantRuntimePermission" }
        var lastError: Throwable? = null

        for (method in candidates) {
            val params = method.parameterTypes
            val args: Array<Any?>? = when {
                params.size == 3 &&
                    params[0] == String::class.java &&
                    params[1] == String::class.java &&
                    params[2] == Int::class.javaPrimitiveType ->
                    arrayOf(packageName, permissionName, userId)

                params.size == 4 &&
                    params[0] == String::class.java &&
                    params[1] == String::class.java &&
                    params[2] == Int::class.javaPrimitiveType &&
                    params[3] == Int::class.javaPrimitiveType ->
                    // Android 14 QPR2+ (deviceId = 0, userId)
                    arrayOf(packageName, permissionName, 0, userId)

                params.size == 4 &&
                    params[0] == String::class.java &&
                    params[1] == String::class.java &&
                    params[2] == String::class.java &&
                    params[3] == Int::class.javaPrimitiveType ->
                    // Android 15+ persistentDeviceId = "default"
                    arrayOf(packageName, permissionName, "default", userId)

                else -> null
            }
            if (args != null) {
                val res = runCatching { method.invoke(service, *args) }
                if (res.isSuccess) return
                lastError = res.exceptionOrNull()
            }
        }
        throw lastError ?: NoSuchMethodException("No compatible grantRuntimePermission overload found")
    }

    private fun notifySettingsBackup() {
        runCatching {
            BackupManager.dataChanged("com.android.providers.settings")
        }
    }

    private fun formatThrowable(t: Throwable): String {
        val cause = t.cause ?: t
        return "${cause.javaClass.simpleName}: ${cause.message ?: "unknown error"}"
    }
}
