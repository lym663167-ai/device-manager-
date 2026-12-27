package com.devicemanager.app

import android.content.Context
import android.os.BatteryManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONObject
import java.net.URL
import java.net.HttpURLConnection

class DeviceWorker(
    context: Context,
    params: WorkerParameters
) : Worker(context, params) {

    private val api = "https://nosndbot.fadehost.app"

    override fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences(
            "device_manager",
            Context.MODE_PRIVATE
        )

        val token = prefs.getString("device_token", null)
            ?: return Result.failure()

        return try {
            val batteryManager =
                applicationContext.getSystemService(
                    Context.BATTERY_SERVICE
                ) as BatteryManager

            val battery = batteryManager.getIntProperty(
                BatteryManager.BATTERY_PROPERTY_CAPACITY
            ).coerceIn(0, 100)

            val cm = applicationContext.getSystemService(
                Context.CONNECTIVITY_SERVICE
            ) as ConnectivityManager

            val capabilities = cm.activeNetwork?.let {
                cm.getNetworkCapabilities(it)
            }

            val internet = capabilities?.hasCapability(
                NetworkCapabilities.NET_CAPABILITY_INTERNET
            ) == true

            val deviceData = JSONObject().apply {
                put("battery", battery)
                put("internet", internet)
                put("model", Build.MODEL)
                put("manufacturer", Build.MANUFACTURER)
                put("androidVersion", Build.VERSION.RELEASE)
            }

            val updateResponse = post(
                "$api/api/device/update",
                token,
                deviceData
            )

            if (updateResponse !in 200..299) {
                return Result.retry()
            }

            // إرسال رمز Firebase للسيرفر
            val fcmToken = prefs.getString("fcm_token", null)

            if (!fcmToken.isNullOrBlank()) {
                val fcmData = JSONObject().apply {
                    put("fcmToken", fcmToken)
                }

                val fcmResponse = post(
                    "$api/api/device/fcm-token",
                    token,
                    fcmData
                )

                if (fcmResponse !in 200..299) {
                    return Result.retry()
                }
            }

            // استقبال أمر من قائمة الانتظار
            val commandConnection = URL(
                "$api/api/device/next"
            ).openConnection() as HttpURLConnection

            try {
                commandConnection.requestMethod = "GET"
                commandConnection.connectTimeout = 15000
                commandConnection.readTimeout = 15000
                commandConnection.setRequestProperty(
                    "Authorization",
                    "Bearer $token"
                )

                if (commandConnection.responseCode !in 200..299) {
                    return Result.retry()
                }

                val response = commandConnection.inputStream
                    .bufferedReader()
                    .use { it.readText() }

                val result = JSONObject(response)
                val command = result.optJSONObject("command")

                if (command != null) {
                    prefs.edit()
                        .putString(
                            "pending_command",
                            command.toString()
                        )
                        .apply()
                }
            } finally {
                commandConnection.disconnect()
            }

            Result.success()

        } catch (e: Exception) {
            Result.retry()
        }
    }

    private fun post(
        endpoint: String,
        token: String,
        data: JSONObject
    ): Int {
        val connection = URL(endpoint)
            .openConnection() as HttpURLConnection

        try {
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
                "Bearer $token"
            )

            connection.outputStream.use {
                it.write(data.toString().toByteArray(Charsets.UTF_8))
            }

            return connection.responseCode

        } finally {
            connection.disconnect()
        }
    }
}
