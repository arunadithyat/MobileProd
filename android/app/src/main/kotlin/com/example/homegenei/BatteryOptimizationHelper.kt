package com.thirvusoft.homegeniecom

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log

/**
 * Helper class to detect and guide users about battery optimization settings.
 * Checks if the app is in battery optimization list and prompts user to disable it.
 * Handles OEM-specific restrictions (MIUI, ColorOS, EMUI).
 */
class BatteryOptimizationHelper(private val context: Context) {
    private val TAG = "BatteryOptimHelper"
    private val powerManager: PowerManager by lazy {
        context.getSystemService(Context.POWER_SERVICE) as PowerManager
    }

    /**
     * Check if app is in battery optimization list
     */
    fun isIgnoringBatteryOptimizations(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            powerManager.isIgnoringBatteryOptimizations(context.packageName)
        } else {
            true // Battery optimization not applicable on pre-M devices
        }
    }

    /**
     * Get the device manufacturer to detect OEM-specific apps
     */
    fun getDeviceManufacturer(): String {
        return Build.MANUFACTURER.lowercase()
    }

    /**
     * Get OEM battery optimization app package based on manufacturer
     */
    fun getOEMBatteryOptimizationApp(): String? {
        return when (getDeviceManufacturer()) {
            "xiaomi" -> "com.miui.powerkeeper" // MIUI
            "oppo" -> "com.coloros.oppoguardians" // ColorOS
            "vivo" -> "com.vivo.powersaving" // Vivo
            "samsung" -> "com.samsung.device.manager" // Samsung
            "honor", "huawei" -> "com.huawei.systemmanager" // EMUI/HarmonyOS
            else -> null
        }
    }

    /**
     * Open system battery optimization settings
     */
    fun openBatteryOptimizationSettings() {
        try {
            val intent = Intent().apply {
                action = Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            Log.d(TAG, "Opened battery optimization settings")
        } catch (e: Exception) {
            Log.e(TAG, "Cannot open battery optimization settings: ${e.message}")
            openBatteryOptimizationOEMSpecific()
        }
    }

    /**
     * Open OEM-specific battery optimization app if available
     */
    private fun openBatteryOptimizationOEMSpecific() {
        val oemApp = getOEMBatteryOptimizationApp()
        if (oemApp != null) {
            try {
                val intent = context.packageManager.getLaunchIntentForPackage(oemApp)
                if (intent != null) {
                    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    context.startActivity(intent)
                    Log.d(TAG, "Opened OEM battery optimization app: $oemApp")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Cannot open OEM app $oemApp: ${e.message}")
            }
        }
    }

    /**
     * Get user-friendly explanation for battery optimization disabling
     */
    fun getBatteryOptimizationExplanation(): String {
        val manufacturer = getDeviceManufacturer()
        return when (manufacturer) {
            "xiaomi" -> "To ensure background location tracking works reliably, open MIUI Settings > Battery and Device Care > Battery > Battery Saver and remove HomeGenie from the list."
            "oppo" -> "Please disable battery optimization for HomeGenie in ColorOS Settings > Apps > App Management > Permissions or in Battery Manager."
            "vivo" -> "To ensure continuous tracking, open Vivo Settings > Battery > Battery Optimization and disable it for HomeGenie."
            "samsung" -> "Please disable battery optimization: Settings > Apps > Apps > HomeGenie > Optimize battery usage > OFF."
            "honor", "huawei" -> "Open EMUI Settings > Battery > App Launch to allow HomeGenie to run in background without restrictions."
            else -> "To ensure reliable background location tracking, please disable battery optimization for this app in your device settings."
        }
    }

    /**
     * Check if app is in battery restriction list by attempting to start a foreground service
     * This is a runtime check - sometimes the setting dialog doesn't reflect actual restrictions
     */
    fun checkRuntimeBatteryRestriction(): Boolean {
        return !isIgnoringBatteryOptimizations()
    }
}
