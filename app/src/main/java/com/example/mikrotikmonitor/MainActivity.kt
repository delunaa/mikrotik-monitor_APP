package com.example.mikrotikmonitor

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import java.util.Calendar

class MainActivity : AppCompatActivity() {

    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var txtInfo: TextView
    private lateinit var txtTotalCount: TextView
    private lateinit var txtOnlineCount: TextView
    private lateinit var txtOfflineCount: TextView
    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: DeviceAdapter

    private val handler = Handler(Looper.getMainLooper())
    private val lastStatusMap = mutableMapOf<String, String>()

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val autoRefreshRunnable = object : Runnable {
        override fun run() {
            fetchDevicesFromApi()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        swipeRefresh = findViewById(R.id.swipeRefresh)
        txtInfo = findViewById(R.id.txtInfo)
        txtTotalCount = findViewById(R.id.txtTotalCount)
        txtOnlineCount = findViewById(R.id.txtOnlineCount)
        txtOfflineCount = findViewById(R.id.txtOfflineCount)
        recyclerView = findViewById(R.id.recyclerView)

        adapter = DeviceAdapter()
        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = adapter

        swipeRefresh.setOnRefreshListener {
            fetchDevicesFromApi()
        }

        swipeRefresh.setColorSchemeResources(
            android.R.color.holo_blue_light,
            android.R.color.holo_green_light,
            android.R.color.holo_orange_light
        )

        requestNotificationPermissionIfNeeded()
        fetchDevicesFromApi()
    }

    override fun onResume() {
        super.onResume()
        startAutoRefresh()
    }

    override fun onPause() {
        super.onPause()
        stopAutoRefresh()
    }

    private fun fetchDevicesFromApi() {
        if (!swipeRefresh.isRefreshing) {
            txtInfo.visibility = View.VISIBLE
            txtInfo.text = "Memuat data terbaru..."
        }

        Thread {
            val result = FirebaseApi.getDevices()
            runOnUiThread {
                handleResult(result)
            }
        }.start()
    }

    private fun handleResult(result: FirebaseApi.FetchResult) {
        swipeRefresh.isRefreshing = false

        if (result.errorMessage != null) {
            txtInfo.visibility = View.VISIBLE
            txtInfo.text = "Gagal memuat data: ${result.errorMessage}"
            renderSummary(0, 0, 0)
            adapter.setData(emptyList())
            restartAutoRefresh()
            return
        }

        if (result.devices.isEmpty()) {
            txtInfo.visibility = View.VISIBLE
            txtInfo.text = "Tidak ada client"
            renderSummary(0, 0, 0)
            adapter.setData(emptyList())
            restartAutoRefresh()
            return
        }

        val displayDevices = result.devices.mapNotNull { device ->
            val mac = device.mac ?: return@mapNotNull null
            val ip = device.ip ?: "-"
            val lastSeen = device.lastSeen

            val currentStatus = when {
                lastSeen.isNullOrBlank() -> "offline"
                isOffline(lastSeen) -> "offline"
                else -> "online"
            }

            val previousStatus = lastStatusMap[mac]

            println("STATUS CHANGE: $mac dari $previousStatus ke $currentStatus")

            if (previousStatus == null || previousStatus != currentStatus) {
                if (currentStatus == "offline") {
                    showNotification("Device Offline", "IP $ip terputus")
                } else {
                    showNotification("Device Online", "IP $ip terhubung")
                }
            }

            lastStatusMap[mac] = currentStatus
            device.copy(status = currentStatus)
        }

        val total = displayDevices.size
        val online = displayDevices.count { it.status.equals("online", ignoreCase = true) }
        val offline = displayDevices.count { it.status.equals("offline", ignoreCase = true) }

        txtInfo.visibility = View.VISIBLE
        txtInfo.text = if (offline > 0) {
            "$offline device offline terdeteksi"
        } else {
            "Semua client online"
        }

        renderSummary(total, online, offline)
        adapter.setData(displayDevices)

        restartAutoRefresh()
    }

    private fun renderSummary(total: Int, online: Int, offline: Int) {
        txtTotalCount.text = total.toString()
        txtOnlineCount.text = online.toString()
        txtOfflineCount.text = offline.toString()
    }

    private fun isOffline(lastSeen: String): Boolean {
        return try {
            val parts = lastSeen.split(":")
            if (parts.size != 3) return true

            val now = Calendar.getInstance()

            val last = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, parts[0].toInt())
                set(Calendar.MINUTE, parts[1].toInt())
                set(Calendar.SECOND, parts[2].toInt())
                set(Calendar.MILLISECOND, 0)
            }

            var diff = now.timeInMillis - last.timeInMillis
            if (diff < 0) diff += 24L * 60L * 60L * 1000L

            diff > 15_000L
        } catch (_: Exception) {
            true
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun showNotification(title: String, message: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

            if (!granted) return
        }

        val channelId = "mikrotik_monitor"
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Mikrotik Monitor",
                NotificationManager.IMPORTANCE_HIGH
            )
            manager.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        manager.notify(System.currentTimeMillis().toInt(), notification)
    }

    private fun startAutoRefresh() {
        handler.postDelayed(autoRefreshRunnable, 5000)
    }

    private fun stopAutoRefresh() {
        handler.removeCallbacks(autoRefreshRunnable)
    }

    private fun restartAutoRefresh() {
        stopAutoRefresh()
        startAutoRefresh()
    }
}