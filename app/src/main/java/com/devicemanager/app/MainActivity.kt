package com.devicemanager.app

import android.app.Activity
import android.os.Bundle
import android.os.BatteryManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.*
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.Manifest
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager.PERMISSION_GRANTED
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.google.firebase.messaging.FirebaseMessaging
import org.json.JSONObject
import java.net.URL
import java.net.HttpURLConnection
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {

    private val api = "https://nosndbot.fadehost.app"

    private val prefs by lazy {
        getSharedPreferences("device_manager", Context.MODE_PRIVATE)
    }

    private var deviceToken: String? = null

    private lateinit var info: TextView
    private lateinit var codeInput: EditText
    private lateinit var pairButton: Button
    private lateinit var refreshButton: Button
    private lateinit var permissionButton: Button

    private val backgroundColor = Color.rgb(12, 18, 32)
    private val cardColor = Color.rgb(25, 35, 55)
    private val goldColor = Color.rgb(220, 170, 65)

    private val permissionRequestCode = 715

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        deviceToken = prefs.getString("device_token", null)

        buildInterface()
        showLocalInfo()

        if (!prefs.getBoolean("permissions_checked", false)) {
            requestAppPermissions()
        }

        if (deviceToken != null) {
            codeInput.isEnabled = false
            scheduleMonitoring()
            refreshFcmToken()
            updateDevice()
        }
    }

    private fun buildInterface() {

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(35), dp(22), dp(25))
            setBackgroundColor(backgroundColor)
        }

        val title = TextView(this).apply {
            text = "أبو صقر 715"
            textSize = 30f
            gravity = Gravity.CENTER
            setTextColor(goldColor)
            typeface = Typeface.DEFAULT_BOLD
        }

        layout.addView(title)

        val subtitle = TextView(this).apply {
            text = "إدارة ومراقبة الجهاز"
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(Color.LTGRAY)
            setPadding(0, dp(8), 0, dp(25))
        }

        layout.addView(subtitle)

        val infoCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            background = roundedBackground(cardColor, 18)
        }

        val infoTitle = TextView(this).apply {
            text = "معلومات الجهاز والصلاحيات"
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(goldColor)
            typeface = Typeface.DEFAULT_BOLD
        }

        infoCard.addView(infoTitle)

        info = TextView(this).apply {
            textSize = 15f
            setTextColor(Color.WHITE)
            setPadding(0, dp(20), 0, dp(5))
            gravity = Gravity.RIGHT
            textDirection = View.TEXT_DIRECTION_RTL
        }

        infoCard.addView(info)

        layout.addView(
            infoCard,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(20)
            }
        )

        permissionButton = createButton("إعداد صلاحيات الجهاز")
        layout.addView(permissionButton)

        permissionButton.setOnClickListener {
            requestAppPermissions()
        }

        codeInput = EditText(this).apply {
            hint = "أدخل رمز الربط من البوت"
            setSingleLine(true)
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = roundedBackground(cardColor, 12)
        }

        layout.addView(
            codeInput,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(55)
            ).apply {
                bottomMargin = dp(15)
            }
        )

        pairButton = createButton("ربط الجهاز")
        layout.addView(pairButton)

        refreshButton = createButton("تحديث معلومات الجهاز")
        layout.addView(refreshButton)

        pairButton.setOnClickListener {
            val code = codeInput.text.toString().trim().uppercase()

            if (code.isEmpty()) {
                info.text = "يرجى إدخال رمز الربط أولاً."
            } else {
                pairDevice(code)
            }
        }

        refreshButton.setOnClickListener {
            updateDevice()
        }

        val footer = TextView(this).apply {
            text = "أبو صقر 715 • Device Manager"
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(Color.GRAY)
            setPadding(0, dp(30), 0, dp(5))
        }

        layout.addView(footer)

        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(layout)
        })
    }

    private fun requestAppPermissions() {

        val permissions = mutableListOf(
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION
        )

        if (Build.VERSION.SDK_INT >= 33) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        val missing = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) !=
                PERMISSION_GRANTED
        }

        if (missing.isEmpty()) {
            prefs.edit()
                .putBoolean("permissions_checked", true)
                .apply()

            showLocalInfo()
            return
        }

        ActivityCompat.requestPermissions(
            this,
            missing.toTypedArray(),
            permissionRequestCode
        )
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode,
            permissions,
            grantResults
        )

        if (requestCode == permissionRequestCode) {

            val allGranted = permissions.isNotEmpty() &&
                grantResults.all { it == PERMISSION_GRANTED }

            prefs.edit()
                .putBoolean("permissions_checked", allGranted)
                .apply()

            showLocalInfo()

            if (!allGranted) {
                info.append("\n\nبعض الصلاحيات لم تتم الموافقة عليها.")
            }
        }
    }

    override fun onResume() {
        super.onResume()

        if (::info.isInitialized) {
            showLocalInfo()
        }
    }

    private fun refreshFcmToken() {

        FirebaseMessaging.getInstance().token
            .addOnCompleteListener { task ->

                if (!task.isSuccessful) {
                    return@addOnCompleteListener
                }

                val fcmToken = task.result ?: return@addOnCompleteListener

                prefs.edit()
                    .putString("fcm_token", fcmToken)
                    .apply()

                if (deviceToken != null) {
                    val request =
                        OneTimeWorkRequestBuilder<DeviceWorker>()
                            .build()

                    WorkManager.getInstance(applicationContext)
                        .enqueue(request)
                }
            }
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun roundedBackground(
        color: Int,
        radius: Int
    ): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }
    }

    private fun createButton(label: String): Button {
        return Button(this).apply {
            text = label
            textSize = 16f
            setTextColor(Color.BLACK)
            typeface = Typeface.DEFAULT_BOLD
            background = roundedBackground(goldColor, 12)
            isAllCaps = false

            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(55)
            ).apply {
                bottomMargin = dp(12)
            }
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

    private fun hasInternet(): Boolean {

        val cm = getSystemService(
            Context.CONNECTIVITY_SERVICE
        ) as ConnectivityManager

        val network = cm.activeNetwork

        val capabilities = network?.let {
            cm.getNetworkCapabilities(it)
        }

        return capabilities?.hasCapability(
            NetworkCapabilities.NET_CAPABILITY_INTERNET
        ) == true
    }

    private fun getBattery(): Int {

        val batteryManager =
            getSystemService(Context.BATTERY_SERVICE) as BatteryManager

        return batteryManager.getIntProperty(
            BatteryManager.BATTERY_PROPERTY_CAPACITY
        ).coerceIn(0, 100)
    }

    private fun permissionStatus(permission: String): String {
        return if (
            ContextCompat.checkSelfPermission(this, permission) ==
            PERMISSION_GRANTED
        ) "مسموح ✅" else "غير مسموح ❌"
    }

    private fun showLocalInfo() {

        info.text = """
            حالة التطبيق: يعمل
            الشركة: ${Build.MANUFACTURER}
            الجهاز: ${Build.MODEL}
            إصدار Android: ${Build.VERSION.RELEASE}
            البطارية: ${getBattery()}%
            الإنترنت: ${if (hasInternet()) "متصل" else "غير متصل"}

            حالة الربط: ${if (deviceToken != null) "مرتبط" else "غير مربوط"}

            صلاحيات الجهاز:
            الكاميرا: ${permissionStatus(Manifest.permission.CAMERA)}
            الميكروفون: ${permissionStatus(Manifest.permission.RECORD_AUDIO)}
            الموقع: ${permissionStatus(Manifest.permission.ACCESS_FINE_LOCATION)}
            الإشعارات: ${
                if (Build.VERSION.SDK_INT >= 33)
                    permissionStatus(Manifest.permission.POST_NOTIFICATIONS)
                else "غير مطلوبة لهذا الإصدار"
            }
        """.trimIndent()
    }

    private fun pairDevice(code: String) {

        info.text = "جارٍ ربط الجهاز..."
        pairButton.isEnabled = false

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
                refreshFcmToken()

                runOnUiThread {
                    codeInput.isEnabled = false
                    pairButton.isEnabled = true
                    showLocalInfo()
                    info.append("\n\nتم ربط الجهاز بنجاح ✅")
                }

                sendDeviceInfo()

            } catch (e: Exception) {

                runOnUiThread {
                    pairButton.isEnabled = true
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

        refreshButton.isEnabled = false
        info.text = "جارٍ تحديث المعلومات..."

        Thread {
            try {

                sendDeviceInfo()

                runOnUiThread {
                    refreshButton.isEnabled = true
                    showLocalInfo()
                    info.append("\n\nتم تحديث المعلومات بنجاح ✅")
                }

            } catch (e: Exception) {

                runOnUiThread {
                    refreshButton.isEnabled = true
                    info.text = "تعذر التحديث:\n${e.message}"
                }
            }

        }.start()
    }

    private fun sendDeviceInfo() {

        val data = JSONObject().apply {
            put("battery", getBattery())
            put("internet", hasInternet())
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
                it.write(
                    data.toString().toByteArray(Charsets.UTF_8)
                )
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
