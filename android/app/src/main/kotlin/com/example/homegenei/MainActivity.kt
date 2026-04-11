package com.thirvusoft.homegeniecom

import io.flutter.embedding.android.FlutterActivity
import android.content.Intent
import android.util.Log
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    private val RECORDING_CHANNEL = "com.example.audioapp/record"
    private val TRACKING_CHANNEL = "com.example.homegenieapp/tracking"
    private val TAG = "MainActivity"

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)

        // Recording Service Channel (unchanged for backward compatibility)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, RECORDING_CHANNEL)
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "startService" -> {
                        val intent = Intent(this, RecordingService::class.java)
                        startForegroundService(intent)
                        result.success("Service started")
                    }

                    "stopService" -> {
                        val intent = Intent(this, RecordingService::class.java)
                        stopService(intent)
                        result.success("Service stopped")
                    }

                    else -> {
                        result.notImplemented()
                    }
                }
            }

        // Location Tracking Service Channel (new for live location)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, TRACKING_CHANNEL)
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "startLocationTracking" -> {
                        try {
                            val userId = call.argument<String>("userId")
                            val authToken = call.argument<String>("authToken")
                            val siteUrl = call.argument<String>("siteUrl")

                            if (userId.isNullOrEmpty() || authToken.isNullOrEmpty() || siteUrl.isNullOrEmpty()) {
                                result.error("INVALID_ARGS", "Missing required parameters: userId, authToken, or siteUrl", null)
                                return@setMethodCallHandler
                            }

                            Log.d(TAG, "Starting location tracking for userId: $userId")

                            // Check battery optimization and warn user
                            val batteryHelper = BatteryOptimizationHelper(this)
                            if (batteryHelper.checkRuntimeBatteryRestriction()) {
                                Log.w(TAG, "App is in battery optimization list")
                                // Service will still work, but we notify
                            }

                            // Start foreground location service
                            val intent = Intent(this, LocationService::class.java).apply {
                                putExtra("userId", userId)
                                putExtra("authToken", authToken)
                                putExtra("siteUrl", siteUrl)
                            }
                            startForegroundService(intent)

                            result.success("Location tracking started for userId: $userId")
                        } catch (e: Exception) {
                            Log.e(TAG, "Error starting location tracking: ${e.message}", e)
                            result.error("START_ERROR", "Failed to start location tracking: ${e.message}", null)
                        }
                    }

                    "stopLocationTracking" -> {
                        try {
                            Log.d(TAG, "Stopping location tracking")
                            val intent = Intent(this, LocationService::class.java)
                            stopService(intent)
                            result.success("Location tracking stopped")
                        } catch (e: Exception) {
                            Log.e(TAG, "Error stopping location tracking: ${e.message}", e)
                            result.error("STOP_ERROR", "Failed to stop location tracking: ${e.message}", null)
                        }
                    }

                    "isBatteryOptimized" -> {
                        try {
                            val batteryHelper = BatteryOptimizationHelper(this)
                            val isOptimized = !batteryHelper.isIgnoringBatteryOptimizations()
                            result.success(mapOf(
                                "isOptimized" to isOptimized,
                                "explanation" to batteryHelper.getBatteryOptimizationExplanation()
                            ))
                        } catch (e: Exception) {
                            result.error("CHECK_ERROR", "Failed to check battery optimization: ${e.message}", null)
                        }
                    }

                    "openBatteryOptimizationSettings" -> {
                        try {
                            val batteryHelper = BatteryOptimizationHelper(this)
                            batteryHelper.openBatteryOptimizationSettings()
                            result.success("Battery optimization settings opened")
                        } catch (e: Exception) {
                            result.error("SETTINGS_ERROR", "Failed to open settings: ${e.message}", null)
                        }
                    }

                    else -> {
                        result.notImplemented()
                    }
                }
            }
    }
}

