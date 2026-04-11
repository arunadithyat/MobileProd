package com.thirvusoft.homegeniecom

import android.app.Service
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.location.Location
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class LocationService : Service() {
    private val TAG = "LocationService"
    private val CHANNEL_ID = "location_tracking_channel"
    private val NOTIFICATION_ID = 9001
    private val LOCATION_UPDATE_INTERVAL_MS = 15 * 60 * 1000L // 15 minutes
    
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var handler: Handler
    private lateinit var runnable: Runnable
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()
    
    private var userId: String? = null
    private var authToken: String? = null
    private var siteUrl: String? = null
    private var isRunning = false

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "LocationService Created")
        
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        handler = Handler(Looper.getMainLooper())
        
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "onStartCommand called")
        
        // Extract parameters from intent
        userId = intent?.getStringExtra("userId")
        authToken = intent?.getStringExtra("authToken")
        siteUrl = intent?.getStringExtra("siteUrl")
        
        if (userId.isNullOrEmpty() || authToken.isNullOrEmpty() || siteUrl.isNullOrEmpty()) {
            Log.e(TAG, "Missing required parameters: userId=$userId, token=$authToken, siteUrl=$siteUrl")
            stopSelf()
            return START_NOT_STICKY
        }
        
        Log.d(TAG, "Starting location tracking for userId: $userId")
        
        // Start foreground service with persistent notification
        val notification = createNotification()
        startForeground(NOTIFICATION_ID, notification)
        
        isRunning = true
        
        // Start location polling immediately, then every 15 minutes
        startLocationPolling()
        
        // Return START_STICKY to restart service if killed
        return START_STICKY
    }

    private fun startLocationPolling() {
        if (isRunning) {
            // Fetch and post location immediately
            fetchAndPostLocation()
            
            // Schedule next fetch in 15 minutes
            runnable = Runnable {
                if (isRunning) {
                    fetchAndPostLocation()
                    startLocationPolling() // Reschedule
                }
            }
            
            handler.postDelayed(runnable, LOCATION_UPDATE_INTERVAL_MS)
        }
    }

    private fun fetchAndPostLocation() {
        scope.launch {
            try {
                Log.d(TAG, "Fetching location...")
                
                // Create location request
                val locationRequest = LocationRequest.Builder(1000)
                    .setMaxUpdateDelayMillis(2000)
                    .build()
                
                // Check permission before requesting location
                val lastLocation = try {
                    fusedLocationClient.lastLocation.addOnSuccessListener { location: Location? ->
                        if (location != null) {
                            Log.d(TAG, "Location obtained: ${location.latitude}, ${location.longitude}")
                            postLocationToAPI(location.latitude, location.longitude)
                        } else {
                            Log.w(TAG, "Last location is null")
                        }
                    }.addOnFailureListener { e ->
                        Log.e(TAG, "Failed to get location: ${e.message}")
                    }
                } catch (e: SecurityException) {
                    Log.e(TAG, "Permission denied: ${e.message}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error in fetchAndPostLocation: ${e.message}", e)
            }
        }
    }

    private fun postLocationToAPI(latitude: Double, longitude: Double) {
        scope.launch {
            try {
                if (userId.isNullOrEmpty() || authToken.isNullOrEmpty() || siteUrl.isNullOrEmpty()) {
                    Log.w(TAG, "Missing API parameters, skipping post")
                    return@launch
                }
                
                val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
                
                val payload = JSONObject().apply {
                    put("latitude", latitude)
                    put("longitude", longitude)
                    put("location", "Auto-tracked") // Can be enhanced with reverse geocoding
                    put("user", userId)
                    put("timestamp", timestamp)
                }
                
                Log.d(TAG, "Posting location: $payload")
                
                val url = "$siteUrl/api/resource/Live%20Location"
                val requestBody = payload.toString()
                    .toRequestBody("application/json; charset=utf-8".toMediaType())
                
                val request = Request.Builder()
                    .url(url)
                    .post(requestBody)
                    .addHeader("Authorization", authToken!!)
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Accept", "application/json")
                    .build()
                
                val response = okHttpClient.newCall(request).execute()
                
                if (response.isSuccessful) {
                    Log.d(TAG, "✅ Location posted successfully: $latitude, $longitude")
                } else {
                    Log.w(TAG, "⚠️ Failed to post location. Status: ${response.code}, Body: ${response.body?.string()}")
                }
                response.close()
                
            } catch (e: Exception) {
                Log.e(TAG, "❌ Error posting location to API: ${e.message}", e)
            }
        }
    }

    private fun createNotification(): Notification {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Location Tracking Active")
            .setContentText("📍 Background location tracking in progress")
            .setSmallIcon(android.R.drawable.ic_dialog_map)
            .setContentIntent(pendingIntent)
            .setAutoCancel(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val importance = NotificationManager.IMPORTANCE_LOW
            val channel = NotificationChannel(CHANNEL_ID, "Location Tracking", importance).apply {
                description = "Notifications for background location tracking"
                enableVibration(false)
            }
            
            val notificationManager: NotificationManager =
                getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
            Log.d(TAG, "Notification channel created")
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "LocationService Destroyed")
        
        isRunning = false
        handler.removeCallbacks(runnable)
        scope.cancel()
        
        // Remove foreground notification
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null // No binding needed
    }
}
