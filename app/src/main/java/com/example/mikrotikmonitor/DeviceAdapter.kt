package com.example.mikrotikmonitor

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.util.Calendar

class DeviceAdapter(private var devices: List<DeviceModel> = emptyList()) :
    RecyclerView.Adapter<DeviceAdapter.ViewHolder>() {

    inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val txtIp: TextView = view.findViewById(R.id.txtIp)
        val txtMac: TextView = view.findViewById(R.id.txtMac)
        val txtSeen: TextView = view.findViewById(R.id.txtSeen)
        val txtStatus: TextView = view.findViewById(R.id.txtStatus)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_device, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val device = devices[position]
        val status = device.status?.lowercase() ?: "offline"

        holder.txtIp.text = device.ip ?: "-"
        holder.txtMac.text = "MAC: ${device.mac ?: "-"}"
        holder.txtSeen.text = "Last seen: ${formatLastSeen(device.lastSeen)}"
        holder.txtStatus.text = if (status == "online") "ONLINE" else "OFFLINE"

        val color = if (status == "online") {
            Color.parseColor("#16A34A")
        } else {
            Color.parseColor("#DC2626")
        }

        val chip = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 999f
            setColor(color)
        }

        holder.txtStatus.background = chip
        holder.txtStatus.setTextColor(Color.WHITE)
    }

    override fun getItemCount(): Int = devices.size

    fun setData(newDevices: List<DeviceModel>) {
        devices = newDevices
        notifyDataSetChanged()
    }

    private fun formatLastSeen(lastSeen: String?): String {
        if (lastSeen.isNullOrBlank()) return "Tidak diketahui"

        return try {
            val parts = lastSeen.split(":")
            if (parts.size != 3) return lastSeen

            val now = Calendar.getInstance()

            val last = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, parts[0].toInt())
                set(Calendar.MINUTE, parts[1].toInt())
                set(Calendar.SECOND, parts[2].toInt())
                set(Calendar.MILLISECOND, 0)
            }

            var diff = now.timeInMillis - last.timeInMillis
            if (diff < 0) diff += 24L * 60L * 60L * 1000L

            val seconds = diff / 1000

            when {
                seconds < 5 -> "Baru saja"
                seconds < 60 -> "$seconds detik lalu"
                seconds < 3600 -> "${seconds / 60} menit lalu"
                else -> "${seconds / 3600} jam lalu"
            }
        } catch (_: Exception) {
            lastSeen
        }
    }
}