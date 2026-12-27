package com.devicemanager.app

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import org.json.JSONObject
import java.net.URL
import java.net.HttpURLConnection

class DeviceFirebaseService : FirebaseMessagingService() {

    private val api = "https://nosndbot.fadehost.app"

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

        if (message.data["action"] == "refresh") {
            val request =
                OneTimeWorkRequestBuilder<DeviceWorker>().build()

            WorkManager.getInstance(applicationContext)
                .enqueue(request)
        }
    }
}
