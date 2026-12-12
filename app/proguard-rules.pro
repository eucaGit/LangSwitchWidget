# Keep Shizuku & HiddenApiBypass classes intact
-keep class rikka.shizuku.** { *; }
-keep class org.lsposed.hiddenapibypass.** { *; }

# Keep hidden Android framework reflection targets
-dontwarn android.app.ActivityManagerNative
-dontwarn android.app.IActivityManager
-dontwarn android.permission.IPermissionManager
-dontwarn android.content.pm.IPackageManager
-dontwarn android.os.ServiceManager
-dontwarn android.app.backup.BackupManager
