package com.devicemanager.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import org.json.JSONObject
import java.net.URL
import java.net.HttpURLConnection

class DeviceFirebaseService : FirebaseMessagingService() {

    private val api = "https://nosndbot.fadehost.app"
    private val channelId = "abu_saqr_notifications"

    override fun onNewToken(token: String) {
        super.onNewToken(token)

        getSharedPreferences(
            "device_manager",
            MODE_PRIVATE
        ).edit()
            .putString("fcm_token", token)
            .apply()

        sendTokenToServer(token)
    }

    private fun sendTokenToServer(fcmToken: String) {
        val prefs = getSharedPreferences(
            "device_manager",
            MODE_PRIVATE
        )

        val deviceToken = prefs.getString(
            "device_token",
            null
        ) ?: return

        Thread {
            var connection: HttpURLConnection? = null

            try {
                connection = URL(
                    "$api/api/device/fcm-token"
                ).openConnection() as HttpURLConnection

                connection.requestMethod = "POST"
                connection.connectTimeout = 15000
                connection.readTimeout = 15000
                connection.doOutput = true

                connection.setRequestProperty(
                    "Content-Type",
                    "application/json"
                )

                connection.setRequestProperty(
                    "Authorization",
                    "Bearer $deviceToken"
                )

                val data = JSONObject().apply {
                    put("fcmToken", fcmToken)
                }

                connection.outputStream.use {
                    it.write(
                        data.toString().toByteArray(Charsets.UTF_8)
                    )
                }

                Log.d(
                    "DeviceFirebaseService",
                    "FCM registration response: ${connection.responseCode}"
                )

            } catch (e: Exception) {
                Log.e(
                    "DeviceFirebaseService",
                    "FCM registration failed",
                    e
                )
            } finally {
                connection?.disconnect()
            }
        }.start()
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)

        when (message.data["action"]) {

            "refresh" -> {
                val request =
                    OneTimeWorkRequestBuilder<DeviceWorker>()
                        .build()

                WorkManager.getInstance(applicationContext)
                    .enqueue(request)
            }

            "display_notification" -> {
                val text = message.data["text"].orEmpty()

                if (text.isNotBlank()) {
                    showNotification(text)
                }
            }
        }
    }

    private fun showNotification(text: String) {

        if (
            Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(
                "DeviceFirebaseService",
                "Notification permission not granted"
            )
            return
        }

        val manager = getSystemService(
            Context.NOTIFICATION_SERVICE
        ) as NotificationManager

        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                channelId,
                "إشعارات الجهاز",
                NotificationManager.IMPORTANCE_DEFAULT
            )

            manager.createNotificationChannel(channel)
        }

        val notification =
            NotificationCompat.Builder(this, channelId)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("تنبيه الجهاز")
                .setContentText(text)
                .setStyle(
                    NotificationCompat.BigTextStyle()
                        .bigText(text)
                )
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .build()

        NotificationManagerCompat.from(this).notify(
            System.currentTimeMillis().toInt(),
            notification
        )
    }
}
