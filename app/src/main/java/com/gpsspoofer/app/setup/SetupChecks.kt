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
        "Settings > About phone, then tap Build number 7 times.",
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
        SetupStep.DEVELOPER_OPTIONS -> Settings.Global.getInt(
            context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0,
        ) != 0
        SetupStep.LOCATION_PERMISSION -> granted(context, Manifest.permission.ACCESS_FINE_LOCATION)
        SetupStep.NOTIFICATIONS -> Build.VERSION.SDK_INT < 33 ||
            granted(context, Manifest.permission.POST_NOTIFICATIONS)
        SetupStep.MOCK_APP -> isMockLocationApp(context)
        SetupStep.OVERLAY -> Settings.canDrawOverlays(context)
    }

    fun missing(context: Context): List<SetupStep> = SetupStep.entries.filterNot { isDone(context, it) }

    /** Steps that block spoofing. The overlay is optional; the map works without it. */
    fun blocking(context: Context): List<SetupStep> = missing(context) - SetupStep.OVERLAY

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
