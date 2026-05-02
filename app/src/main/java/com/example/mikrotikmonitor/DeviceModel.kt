package com.example.mikrotikmonitor

data class DeviceModel(
    val ip: String? = null,
    val mac: String? = null,
    val lastSeen: String? = null,
    val status: String? = null
)