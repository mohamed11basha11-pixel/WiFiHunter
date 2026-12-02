package com.dotbhai.wifihunter

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var wifi: WifiManager
    private lateinit var output: TextView
    private var receiverRegistered = false

    private val scanReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = showNetworks()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 30, 24, 24)
            setBackgroundColor(0xFF101820.toInt())
        }
        val title = TextView(this).apply {
            text = "WiFi Hunter"
            textSize = 28f
            gravity = Gravity.CENTER
            setTextColor(0xFF7CFFB2.toInt())
        }
        val subtitle = TextView(this).apply {
            text = "فحص شبكات Wi-Fi التي يمكنك الوصول إليها"
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(0xFFE7EDF3.toInt())
            setPadding(0, 12, 0, 20)
        }
        output = TextView(this).apply {
            textSize = 16f
            setTextColor(0xFFE7EDF3.toInt())
            setPadding(16, 16, 16, 16)
            setBackgroundColor(0xFF1B2835.toInt())
        }
        root.addView(title)
        root.addView(subtitle)
        root.addView(button("معلومات الشبكة الحالية") { showCurrentNetwork() })
        root.addView(button("فحص شبكات Wi-Fi القريبة") { requestAndScan() })
        root.addView(button("إعدادات Wi-Fi ومشاركة كلمة المرور") {
            startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
        })
        val scroll = ScrollView(this).apply { addView(output) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val note = TextView(this).apply {
            text = "مهم: لا يستطيع التطبيق استخراج كلمات مرور الشبكات المحفوظة. لمشاركة كلمة مرور شبكتك، افتح إعدادات Wi-Fi واختر الشبكة ثم مشاركة وأكّد قفل الشاشة."
            textSize = 12f
            setTextColor(0xFFFFD27D.toInt())
            setPadding(4, 16, 4, 4)
        }
        root.addView(note)
        setContentView(root)
        showCurrentNetwork()
    }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { action() }
    }

    @Suppress("DEPRECATION")
    private fun showCurrentNetwork() {
        try {
            val info = wifi.connectionInfo
            val ssid = info?.ssid?.removeSurrounding("\"", "\"") ?: "غير متاح"
            val bssid = info?.bssid ?: "غير متاح"
            val signal = if (info != null && info.rssi != -127) "${info.rssi} dBm" else "غير متاح"
            val speed = info?.linkSpeed?.let { "${it} Mbps" } ?: "غير متاح"
            output.text = "الشبكة الحالية\n\nالاسم: $ssid\nنقطة الوصول: $bssid\nقوة الإشارة: $signal\nسرعة الربط: $speed"
        } catch (_: SecurityException) {
            output.text = "النظام لا يسمح بقراءة بعض معلومات الشبكة."
        }
    }

    private fun requestAndScan() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 42)
        } else beginScan()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 42) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) beginScan()
            else Toast.makeText(this, "اسمح بإذن الموقع لفحص الشبكات القريبة.", Toast.LENGTH_LONG).show()
        }
    }

    @Suppress("DEPRECATION")
    private fun beginScan() {
        try {
            if (!receiverRegistered) {
                val filter = IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
                if (Build.VERSION.SDK_INT >= 33) registerReceiver(scanReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
                else registerReceiver(scanReceiver, filter)
                receiverRegistered = true
            }
            output.text = "جارٍ فحص الشبكات..."
            if (!wifi.startScan()) showNetworks()
        } catch (_: SecurityException) {
            output.text = "تعذّر الفحص بسبب أذونات النظام."
        }
    }

    @Suppress("DEPRECATION")
    private fun showNetworks() {
        try {
            val results = wifi.scanResults
            if (results.isNullOrEmpty()) {
                output.text = "لا توجد نتائج. شغّل Wi-Fi وخدمات الموقع وحاول مرة أخرى."
                return
            }
            output.text = buildString {
                append("الشبكات القريبة\n\n")
                results.sortedByDescending { it.level }.forEachIndexed { index, item ->
                    val security = when {
                        item.capabilities.contains("WPA3") -> "WPA3"
                        item.capabilities.contains("WPA2") -> "WPA2"
                        item.capabilities.contains("WEP") -> "WEP"
                        item.capabilities.contains("WPA") -> "WPA"
                        else -> "مفتوحة أو غير محددة"
                    }
                    append("${index + 1}. ${item.SSID.ifBlank { "(شبكة مخفية)" }}\n")
                    append("   الإشارة: ${item.level} dBm | التردد: ${item.frequency} MHz\n")
                    append("   الحماية المعلنة: $security\n\n")
                }
                append("هذه بيانات بث الشبكات وليست اختبار اختراق.")
            }
        } catch (_: SecurityException) {
            output.text = "لا يمكن قراءة النتائج دون الأذونات المطلوبة."
        }
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            try { unregisterReceiver(scanReceiver) } catch (_: Exception) {}
            receiverRegistered = false
        }
        super.onDestroy()
    }
}
