
package com.devicemanager.app

import android.app.Activity
import android.os.Bundle
import android.os.BatteryManager
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.ScrollView

class MainActivity : Activity() {

    private lateinit var info: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.VERTICAL
        layout.setPadding(28, 40, 28, 28)
        layout.setBackgroundColor(Color.rgb(15, 23, 42))

        val title = TextView(this)
        title.text = "Device Manager"
        title.textSize = 28f
        title.setTextColor(Color.WHITE)
        title.gravity = Gravity.CENTER
        layout.addView(title)

        info = TextView(this)
        info.textSize = 17f
        info.setTextColor(Color.WHITE)
        info.setPadding(10, 35, 10, 35)
        layout.addView(info)

        val refresh = TextView(this)
        refresh.text = "تحديث معلومات الجهاز"
        refresh.textSize = 18f
        refresh.gravity = Gravity.CENTER
        refresh.setTextColor(Color.WHITE)
        refresh.setPadding(15, 20, 15, 20)
        refresh.setBackgroundColor(Color.rgb(37, 99, 235))
        layout.addView(refresh)

        refresh.setOnClickListener {
            updateInfo()
        }

        val scroll = ScrollView(this)
        scroll.addView(layout)
        setContentView(scroll)

        updateInfo()
    }

    private fun updateInfo() {
        val batteryManager =
            getSystemService(Context.BATTERY_SERVICE) as BatteryManager

        val battery = batteryManager.getIntProperty(
            BatteryManager.BATTERY_PROPERTY_CAPACITY
        )

        val device = android.os.Build.MODEL
        val androidVersion = android.os.Build.VERSION.RELEASE
        val manufacturer = android.os.Build.MANUFACTURER

        info.text = """
            حالة التطبيق: يعمل
            الشركة: $manufacturer
            الجهاز: $device
            إصدار Android: $androidVersion
            البطارية: $battery%
            
            Device Manager جاهز
        """.trimIndent()
    }
}
