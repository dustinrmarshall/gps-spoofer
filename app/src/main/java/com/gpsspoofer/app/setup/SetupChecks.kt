package com.gpsspoofer.app.setup

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat

enum class SetupStep(val title: String, val help: String) {
    DEVELOPER_OPTIONS(
        "Turn on Developer options",
        "Settings > About phone, then tap Build number 7 times. Some phones don't report this; " +
            "if yours is already on, skip to selecting the mock location app.",
    ),
    LOCATION_PERMISSION(
        "Allow location access",
        "Needed to run the spoofing service in the background.",
    ),
    NOTIFICATIONS(
        "Allow notifications",
        "Shows the status notification with a Stop button.",
    ),
    MOCK_APP(
        "Select this app as the mock location app",
        "Developer options > Select mock location app > GPS Spoofer.",
    ),
    OVERLAY(
        "Allow display over other apps",
        "Lets the joystick float over your other apps.",
    ),
}

object SetupChecks {

    fun isDone(context: Context, step: SetupStep): Boolean = when (step) {
        SetupStep.DEVELOPER_OPTIONS -> developerOptionsEnabled(context)
        SetupStep.LOCATION_PERMISSION -> granted(context, Manifest.permission.ACCESS_FINE_LOCATION)
        SetupStep.NOTIFICATIONS -> Build.VERSION.SDK_INT < 33 ||
            granted(context, Manifest.permission.POST_NOTIFICATIONS)
        SetupStep.MOCK_APP -> isMockLocationApp(context)
        SetupStep.OVERLAY -> Settings.canDrawOverlays(context)
    }

    fun missing(context: Context): List<SetupStep> = SetupStep.entries.filterNot { isDone(context, it) }

    /**
     * Steps that block spoofing. The overlay is optional, and Developer options only matter as
     * the way to reach the mock location setting, so neither blocks on its own.
     */
    fun blocking(context: Context): List<SetupStep> =
        missing(context) - SetupStep.OVERLAY - SetupStep.DEVELOPER_OPTIONS

    /**
     * Stock Android keeps this flag in Settings.Global, but some OEM builds keep it in
     * Settings.Secure or don't update it at all. If this app is already the mock location app,
     * Developer options must be on, whatever the flag says.
     */
    fun developerOptionsEnabled(context: Context): Boolean {
        val r = context.contentResolver
        @Suppress("DEPRECATION")
        return Settings.Global.getInt(r, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) != 0 ||
            Settings.Secure.getInt(r, Settings.Secure.DEVELOPMENT_SETTINGS_ENABLED, 0) != 0 ||
            Settings.Global.getInt(r, Settings.Global.ADB_ENABLED, 0) != 0 ||
            isMockLocationApp(context)
    }

    private fun granted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun isMockLocationApp(context: Context): Boolean {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        return try {
            val mode = if (Build.VERSION.SDK_INT >= 29) {
                ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION, Process.myUid(), context.packageName)
            } else {
                @Suppress("DEPRECATION")
                ops.checkOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION, Process.myUid(), context.packageName)
            }
            mode == AppOpsManager.MODE_ALLOWED
        } catch (e: SecurityException) {
            false
        }
    }

    /** The settings screen that fixes a step, or null when it is a runtime permission prompt. */
    fun settingsIntent(context: Context, step: SetupStep): Intent? = when (step) {
        SetupStep.DEVELOPER_OPTIONS -> Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)
        SetupStep.MOCK_APP -> Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
        SetupStep.OVERLAY -> Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        )
        SetupStep.LOCATION_PERMISSION, SetupStep.NOTIFICATIONS -> null
    }?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
