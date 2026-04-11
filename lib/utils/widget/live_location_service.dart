import 'dart:async';
import 'dart:convert';
import 'package:flutter/services.dart';
import 'package:geolocator/geolocator.dart';
import 'package:http/http.dart' as http;
import 'package:shared_preferences/shared_preferences.dart';
import 'package:flutter_dotenv/flutter_dotenv.dart';
import '../api/location_api.dart';

class LiveLocationService {
  static final LiveLocationService _instance =
      LiveLocationService._internal();

  factory LiveLocationService() => _instance;

  LiveLocationService._internal();

  static const platform = MethodChannel('com.example.homegenieapp/tracking');

  Timer? _locationTimer;
  bool _isTracking = false;
  late SharedPreferences prefs;
  final String baseUrl = dotenv.env['URL'] ?? '';

  /// Start tracking live location every 15 minutes
  /// - Immediately posts location
  /// - Then posts every 15 minutes while app is active
  /// - Triggers Android foreground service for background tracking
  Future<void> startTracking() async {
    if (_isTracking) return;

    prefs = await SharedPreferences.getInstance();
    _isTracking = true;

    // Get required parameters
    final String? userEmail = prefs.getString('email');
    final String? token = prefs.getString('token');
    final String siteUrl = dotenv.env['SITE_URL'] ?? '';

    if (userEmail == null || token == null) {
      print("❌ Cannot start tracking: missing email or token");
      _isTracking = false;
      return;
    }

    print("✅ Live Location Tracking Started");

    // Post location immediately
    await _postLiveLocation();

    // Then post every 15 minutes while app is running
    _locationTimer = Timer.periodic(
      const Duration(minutes: 15),
      (_) async {
        if (_isTracking) {
          await _postLiveLocation();
        }
      },
    );

    // Start Android background service for reliability when app is closed
    try {
      await _startAndroidBackgroundService(userEmail, token, siteUrl);
    } catch (e) {
      print("⚠️ Warning: Could not start Android background service: $e");
      print("   App will continue tracking while running (foreground mode)");
    }
  }

  /// Stop tracking live location
  /// - Cancels Flutter Timer
  /// - Stops Android background service
  Future<void> stopTracking() async {
    if (_locationTimer != null) {
      _locationTimer!.cancel();
      _locationTimer = null;
    }
    _isTracking = false;

    // Stop Android background service
    try {
      await _stopAndroidBackgroundService();
    } catch (e) {
      print("⚠️ Warning: Could not stop Android background service: $e");
    }

    print("🛑 Live Location Tracking Stopped");
  }

  /// Start Android foreground service for background location tracking
  /// The service will:
  /// - Run even when app is closed
  /// - Fetch location every 15 minutes
  /// - Post to the same API endpoint
  /// - Show persistent notification
  Future<void> _startAndroidBackgroundService(
    String userId,
    String authToken,
    String siteUrl,
  ) async {
    try {
      final result = await platform.invokeMethod<String>(
        'startLocationTracking',
        {
          'userId': userId,
          'authToken': authToken,
          'siteUrl': siteUrl,
        },
      );
      print("✅ Android background service started: $result");
    } on PlatformException catch (e) {
      print("❌ Failed to start Android service: ${e.message}");
      rethrow;
    }
  }

  /// Stop Android foreground service
  Future<void> _stopAndroidBackgroundService() async {
    try {
      final result = await platform.invokeMethod<String>(
        'stopLocationTracking',
      );
      print("✅ Android background service stopped: $result");
    } on PlatformException catch (e) {
      print("⚠️ Failed to stop Android service: ${e.message}");
    }
  }

  /// Check battery optimization status and get explanation
  Future<Map<String, dynamic>> getBatteryOptimizationStatus() async {
    try {
      final result =
          await platform.invokeMethod<Map<dynamic, dynamic>>(
        'isBatteryOptimized',
      );
      return Map<String, dynamic>.from(result ?? {});
    } on PlatformException catch (e) {
      print("⚠️ Failed to check battery optimization: ${e.message}");
      return {};
    }
  }

  /// Open battery optimization settings
  Future<void> openBatteryOptimizationSettings() async {
    try {
      await platform.invokeMethod<void>(
        'openBatteryOptimizationSettings',
      );
      print("✅ Battery optimization settings opened");
    } on PlatformException catch (e) {
      print("⚠️ Failed to open settings: ${e.message}");
    }
  }

  /// Post current location to ERPNext
  /// This runs in foreground mode every 15 minutes
  Future<void> _postLiveLocation() async {
    try {
      // Check if location services are enabled
      bool serviceEnabled = await Geolocator.isLocationServiceEnabled();
      if (!serviceEnabled) {
        print("⚠️ Location services are disabled");
        return;
      }

      // Check location permission
      LocationPermission permission = await Geolocator.checkPermission();
      if (permission == LocationPermission.denied) {
        permission = await Geolocator.requestPermission();
        if (permission != LocationPermission.whileInUse &&
            permission != LocationPermission.always) {
          print("⚠️ Location permission denied");
          return;
        }
      }
      
      // Handle permanently denied permission
      if (permission == LocationPermission.deniedForever) {
        print("⚠️ Location permission permanently denied");
        await Geolocator.openLocationSettings();
        return;
      }

      // Get current position
      final Position position = await Geolocator.getCurrentPosition(
        desiredAccuracy: LocationAccuracy.high,
      );

      // Get address from coordinates
      final String address =
          await LocationHelper.getAddressFromCoordinates(
        position.latitude,
        position.longitude,
      );

      // Get user email from SharedPreferences
      final String? userEmail = prefs.getString('email');
      if (userEmail == null) {
        print("⚠️ User email not found");
        return;
      }

      // Prepare payload
      final Map<String, dynamic> payload = {
        'latitude': position.latitude,
        'longitude': position.longitude,
        'location': address,
        'user': userEmail,
      };

      // Get authorization token
      final String? token = prefs.getString('token');
      if (token == null) {
        print("⚠️ Authorization token not found");
        return;
      }

      // Post to ERPNext
      final String siteUrl = dotenv.env['SITE_URL'] ?? '';
      final Uri uri = Uri.parse(
        '$siteUrl/api/resource/Live%20Location',
      );

      final response = await http.post(
        uri,
        headers: {
          'Authorization': token,
          'Content-Type': 'application/json',
          'Accept': 'application/json',
        },
        body: jsonEncode(payload),
      );

      if (response.statusCode == 200 || response.statusCode == 201) {
        print(
          "📍 Live location posted (foreground): ${position.latitude}, ${position.longitude}",
        );
      } else {
        print(
          "⚠️ Failed to post location. Status: ${response.statusCode}",
        );
      }
    } catch (e) {
      print("❌ Error posting live location: $e");
    }
  }

  bool get isTracking => _isTracking;
}
