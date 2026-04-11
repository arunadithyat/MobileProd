import 'dart:io';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

/// Helper class to manage battery optimization on Android
/// Provides UI prompts and settings navigation
class BatteryOptimizationHelper {
  static const platform = MethodChannel('com.example.homegenieapp/tracking');

  /// Check if app is in battery optimization list
  static Future<bool> isBatteryOptimized() async {
    if (!Platform.isAndroid) return false;

    try {
      final result =
          await platform.invokeMethod<Map<dynamic, dynamic>>(
        'isBatteryOptimized',
      );
      return result?['isOptimized'] ?? false;
    } on PlatformException catch (e) {
      print("⚠️ Error checking battery optimization: ${e.message}");
      return false;
    }
  }

  /// Get explanation based on device manufacturer
  static Future<String> getBatteryOptimizationExplanation() async {
    if (!Platform.isAndroid) return "";

    try {
      final result =
          await platform.invokeMethod<Map<dynamic, dynamic>>(
        'isBatteryOptimized',
      );
      return result?['explanation'] ?? "Please disable battery optimization for this app.";
    } on PlatformException catch (e) {
      print("⚠️ Error getting explanation: ${e.message}");
      return "Please disable battery optimization in your device settings.";
    }
  }

  /// Open battery optimization settings
  static Future<void> openBatteryOptimizationSettings() async {
    if (!Platform.isAndroid) return;

    try {
      await platform.invokeMethod<void>(
        'openBatteryOptimizationSettings',
      );
    } on PlatformException catch (e) {
      print("⚠️ Error opening settings: ${e.message}");
    }
  }

  /// Show a dialog prompting user to disable battery optimization
  static Future<void> showBatteryOptimizationDialog(BuildContext context) async {
    final isOptimized = await isBatteryOptimized();
    if (!isOptimized) return; // No need to show if not optimized

    final explanation = await getBatteryOptimizationExplanation();

    if (!context.mounted) return;

    showDialog(
      context: context,
      barrierDismissible: false,
      builder: (BuildContext context) => AlertDialog(
        title: const Text("⚡ Battery Optimization Detected"),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Text(
              "Background location tracking requires battery optimization to be disabled.",
              style: TextStyle(fontSize: 14),
            ),
            const SizedBox(height: 12),
            Text(
              explanation,
              style: const TextStyle(fontSize: 12, color: Colors.grey),
            ),
          ],
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(context).pop(),
            child: const Text("Later"),
          ),
          ElevatedButton(
            onPressed: () {
              openBatteryOptimizationSettings();
              Navigator.of(context).pop();
            },
            child: const Text("Open Settings"),
          ),
        ],
      ),
    );
  }

  /// Show a banner/snackbar warning about battery optimization
  static void showBatteryOptimizationBanner(BuildContext context) async {
    final isOptimized = await isBatteryOptimized();
    if (!isOptimized) return;

    final explanation = await getBatteryOptimizationExplanation();

    if (!context.mounted) return;

    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(explanation),
        duration: const Duration(seconds: 5),
        action: SnackBarAction(
          label: "Fix",
          onPressed: () {
            openBatteryOptimizationSettings();
          },
        ),
      ),
    );
  }
}
