package com.example.mikrotikmonitor

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

object FirebaseApi {

    private val client = OkHttpClient()
    private const val URL =
        "https://mikrotik-monitor-f0f8e-default-rtdb.asia-southeast1.firebasedatabase.app/users.json"

    data class FetchResult(
        val devices: List<DeviceModel>,
        val errorMessage: String?
    )

    fun getDevices(): FetchResult {
        return try {
            val request = Request.Builder().url(URL).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return FetchResult(emptyList(), "HTTP ${response.code}")
                }

                val body = response.body?.string().orEmpty()
                val devices = parseDeviceList(body)
                FetchResult(devices, null)
            }
        } catch (e: Exception) {
            FetchResult(emptyList(), e.message ?: "Gagal terhubung")
        }
    }

    private fun parseDeviceList(jsonString: String): List<DeviceModel> {
        if (jsonString.isBlank() || jsonString == "null") return emptyList()

        return try {
            val trimmed = jsonString.trim()
            when {
                trimmed.startsWith("[") -> {
                    val jsonArray = JSONArray(trimmed)
                    (0 until jsonArray.length()).mapNotNull { index ->
                        parseItem(jsonArray.get(index))
                    }
                }

                trimmed.startsWith("{") -> {
                    val jsonObject = JSONObject(trimmed)
                    val list = mutableListOf<DeviceModel>()
                    val keys = jsonObject.keys()

                    while (keys.hasNext()) {
                        val key = keys.next()
                        val value = jsonObject.get(key)
                        parseItem(value)?.let { list.add(it) }
                    }

                    list
                }

                else -> emptyList()
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun parseItem(item: Any?): DeviceModel? {
        return when (item) {
            is String -> DeviceModel(
                ip = item,
                mac = "",
                lastSeen = null,
                status = null
            )

            is JSONObject -> {
                DeviceModel(
                    ip = item.optString("ip").takeIf { it.isNotBlank() },
                    mac = item.optString("mac").takeIf { it.isNotBlank() },
                    lastSeen = item.optString("lastSeen").takeIf { it.isNotBlank() },
                    status = item.optString("status").takeIf { it.isNotBlank() }
                )
            }

            else -> null
        }
    }
}