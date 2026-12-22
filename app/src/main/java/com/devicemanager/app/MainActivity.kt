
package com.devicemanager.app

import android.app.Activity
import android.os.Bundle
import android.os.BatteryManager
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.widget.*
import android.net.ConnectivityManager
import android.os.Build
import org.json.JSONObject
import java.net.URL
import java.net.HttpURLConnection

class MainActivity : Activity() {

    private val api = "https://nosndbot.fadehost.app"
    private var deviceToken: String? = null

    private lateinit var info: TextView
    private lateinit var codeInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.VERTICAL
        layout.setPadding(28, 35, 28, 28)
        layout.setBackgroundColor(Color.rgb(15, 23, 42))

        val title = TextView(this)
        title.text = "Device Manager"
        title.textSize = 28f
        title.gravity = Gravity.CENTER
        title.setTextColor(Color.WHITE)
        layout.addView(title)

        info = TextView(this)
        info.textSize = 17f
        info.setTextColor(Color.WHITE)
        info.setPadding(5, 30, 5, 25)
        layout.addView(info)

        codeInput = EditText(this)
        codeInput.hint = "أدخل رمز الربط من البوت"
        codeInput.setSingleLine(true)
        codeInput.setTextColor(Color.WHITE)
        codeInput.setHintTextColor(Color.LTGRAY)
        layout.addView(codeInput)

        val pairButton = Button(this)
        pairButton.text = "ربط الجهاز"
        layout.addView(pairButton)

        val refreshButton = Button(this)
        refreshButton.text = "تحديث معلومات الجهاز"
        layout.addView(refreshButton)

        pairButton.setOnClickListener {
            val code = codeInput.text.toString().trim().uppercase()
            if (code.isEmpty()) {
                info.text = "أدخل رمز الربط أولًا."
            } else {
                pairDevice(code)
            }
        }

        refreshButton.setOnClickListener {
            updateDevice()
        }

        val scroll = ScrollView(this)
        scroll.addView(layout)
        setContentView(scroll)

        showLocalInfo()
    }

    private fun showLocalInfo() {
        val batteryManager =
            getSystemService(Context.BATTERY_SERVICE) as BatteryManager

        val battery = batteryManager.getIntProperty(
            BatteryManager.BATTERY_PROPERTY_CAPACITY
        )

        val cm = getSystemService(
            Context.CONNECTIVITY_SERVICE
        ) as ConnectivityManager

        val internet = cm.activeNetworkInfo?.isConnected == true

        info.text = """
            حالة التطبيق: يعمل
            الشركة: ${Build.MANUFACTURER}
            الجهاز: ${Build.MODEL}
            Android: ${Build.VERSION.RELEASE}
            البطارية: $battery%
            الإنترنت: ${if (internet) "متصل" else "غير متصل"}
            حالة الربط: غير مربوط
        """.trimIndent()
    }

    private fun pairDevice(code: String) {
        info.text = "جارٍ ربط الجهاز..."

        Thread {
            try {
                val data = JSONObject()
                data.put("code", code)
                data.put("deviceName", Build.MODEL)
                data.put("model", Build.MODEL)
                data.put("androidVersion", Build.VERSION.RELEASE)

                val response = request(
                    "/api/pair",
                    data,
                    null
                )

                val result = JSONObject(response)
                deviceToken = result.getString("deviceToken")

                runOnUiThread {
                    info.text = "تم ربط الجهاز بنجاح! ✅"
                    codeInput.isEnabled = false
                    showLocalInfo()
                    info.append("\nحالة الربط: متصل بالخادم")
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
        if (deviceToken == null) {
            info.text = "اربط الجهاز أولًا باستخدام رمز البوت."
            return
        }

        info.text = "جارٍ تحديث المعلومات..."

        Thread {
            try {
                sendDeviceInfo()

                runOnUiThread {
                    showLocalInfo()
                    info.append("\nحالة الربط: متصل بالخادم")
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

        val internet = cm.activeNetworkInfo?.isConnected == true

        val data = JSONObject()
        data.put("battery", battery)
        data.put("internet", internet)

        request(
            "/api/device/update",
            data,
            deviceToken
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
