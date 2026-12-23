package com.devicemanager.app
import android.app.Activity
import android.os.Bundle
import android.os.BatteryManager
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.widget.*
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import org.json.JSONObject
import java.net.URL
import java.net.HttpURLConnection

import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {

    private val api = "https://nosndbot.fadehost.app"

    private val prefs by lazy {
        getSharedPreferences("device_manager", Context.MODE_PRIVATE)
    }

    private var deviceToken: String? = null

    private lateinit var info: TextView
    private lateinit var codeInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        deviceToken = prefs.getString("device_token", null)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 35, 28, 28)
            setBackgroundColor(Color.rgb(15, 23, 42))
        }

        val title = TextView(this).apply {
            text = "Device Manager"
            textSize = 28f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        layout.addView(title)

        info = TextView(this).apply {
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(5, 30, 5, 25)
        }
        layout.addView(info)

        codeInput = EditText(this).apply {
            hint = "أدخل رمز الربط من البوت"
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
        }
        layout.addView(codeInput)

        val pairButton = Button(this).apply {
            text = "ربط الجهاز"
        }
        layout.addView(pairButton)

        val refreshButton = Button(this).apply {
            text = "تحديث معلومات الجهاز"
        }
        layout.addView(refreshButton)

        pairButton.setOnClickListener {
            val code = codeInput.text.toString().trim().uppercase()

            if (code.isEmpty()) {
                info.text = "أدخل رمز الربط أولاً."
            } else {
                pairDevice(code)
            }
        }

        refreshButton.setOnClickListener {
            updateDevice()
        }

        setContentView(ScrollView(this).apply {
            addView(layout)
        })

        showLocalInfo()

        if (deviceToken != null) {
            codeInput.isEnabled = false
            scheduleMonitoring()
            updateDevice()
        }
    }

    private fun scheduleMonitoring() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request =
            PeriodicWorkRequestBuilder<DeviceWorker>(
                15, TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .build()

        WorkManager.getInstance(applicationContext)
            .enqueueUniquePeriodicWork(
                "device_monitor",
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
    }

    private fun showLocalInfo() {
        val batteryManager =
            getSystemService(Context.BATTERY_SERVICE) as BatteryManager

        val battery = batteryManager.getIntProperty(
            BatteryManager.BATTERY_PROPERTY_CAPACITY
        ).coerceIn(0, 100)

        val cm = getSystemService(
            Context.CONNECTIVITY_SERVICE
        ) as ConnectivityManager

        val network = cm.activeNetwork
        val capabilities = network?.let {
            cm.getNetworkCapabilities(it)
        }

        val internet = capabilities?.hasCapability(
            NetworkCapabilities.NET_CAPABILITY_INTERNET
        ) == true

        info.text = """
            Device Manager

            حالة التطبيق: يعمل
            الشركة: ${Build.MANUFACTURER}
            الجهاز: ${Build.MODEL}
            Android: ${Build.VERSION.RELEASE}
            البطارية: $battery%
            الإنترنت: ${if (internet) "متصل" else "غير متصل"}
            حالة الربط: ${if (deviceToken != null) "مرتبط" else "غير مربوط"}
        """.trimIndent()
    }

    private fun pairDevice(code: String) {
        info.text = "جارٍ ربط الجهاز..."

        Thread {
            try {
                val data = JSONObject().apply {
                    put("code", code)
                    put("deviceName", Build.MODEL)
                    put("model", Build.MODEL)
                    put("manufacturer", Build.MANUFACTURER)
                    put("androidVersion", Build.VERSION.RELEASE)
                }

                val response = request("/api/pair", data, null)
                val result = JSONObject(response)
                val token = result.getString("deviceToken")

                prefs.edit()
                    .putString("device_token", token)
                    .apply()

                deviceToken = token

                scheduleMonitoring()

                runOnUiThread {
                    codeInput.isEnabled = false
                    showLocalInfo()
                    info.append("\nتم ربط الجهاز بنجاح ✅")
                }

                sendDeviceInfo()

            } catch (e: Exception) {
                runOnUiThread {
                    info.text = "فشل الربط:\n${e.message}"
                }
            }
        }.start()
    }

    private fun updateDevice() {
        val token = deviceToken

        if (token == null) {
            info.text = "اربط الجهاز أولاً باستخدام رمز البوت."
            return
        }

        info.text = "جارٍ تحديث المعلومات..."

        Thread {
            try {
                sendDeviceInfo()

                runOnUiThread {
                    showLocalInfo()
                    info.append("\nحالة الربط: متصل بالخادم ✅")
                }

            } catch (e: Exception) {
                runOnUiThread {
                    info.text = "تعذر التحديث:\n${e.message}"
                }
            }
        }.start()
    }

    private fun sendDeviceInfo() {
        val batteryManager =
            getSystemService(Context.BATTERY_SERVICE) as BatteryManager

        val battery = batteryManager.getIntProperty(
            BatteryManager.BATTERY_PROPERTY_CAPACITY
        ).coerceIn(0, 100)

        val cm = getSystemService(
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

        request(
            "/api/device/update",
            data,
            deviceToken ?: throw Exception("الجهاز غير مربوط")
        )
    }

    private fun request(
        path: String,
        data: JSONObject,
        token: String?
    ): String {

        val connection = URL(api + path)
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

            if (token != null) {
                connection.setRequestProperty(
                    "Authorization",
                    "Bearer $token"
                )
            }

            connection.outputStream.use {
                it.write(data.toString().toByteArray(Charsets.UTF_8))
            }

            val status = connection.responseCode

            val stream = if (status in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }

            val response = stream?.bufferedReader()?.use {
                it.readText()
            } ?: ""

            if (status !in 200..299) {
                throw Exception("HTTP $status: $response")
            }

            return response

        } finally {
            connection.disconnect()
        }
    }
}
