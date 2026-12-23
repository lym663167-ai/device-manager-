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

            val network = cm.activeNetwork
            val capabilities = network?.let {
                cm.getNetworkCapabilities(it)
            }

            val internet = capabilities?.hasCapability(
                NetworkCapabilities.NET_CAPABILITY_INTERNET
            ) == true

            val data = JSONObject().apply {
                put("battery", battery)
                put("internet", internet)
                put("model", Build.MODEL)
                put("manufacturer", Build.MANUFACTURER)
                put("androidVersion", Build.VERSION.RELEASE)
            }

            val connection = URL(
                "https://nosndbot.fadehost.app/api/device/update"
            ).openConnection() as HttpURLConnection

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

                if (connection.responseCode in 200..299) {
                    Result.success()
                } else {
                    Result.retry()
                }
            } finally {
                connection.disconnect()
            }

        } catch (e: Exception) {
            Result.retry()
        }
    }
}
