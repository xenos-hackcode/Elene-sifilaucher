package com.example.scifilauncher

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

enum class ThreatType { SUSPICIOUS_APP, MALICIOUS_NETWORK }

data class ThreatLogEntry(
    val timestamp: Long,
    val type: ThreatType,
    val detail: String
)

private const val PREFS = "threat_log_prefs"
private const val KEY_ENTRIES = "entries"
private const val MAX_ENTRIES = 500

/** "the system can see virus coming to it and block it and have an info log of how it going" -
 * one combined log of every real threat-related event this app has acted on: a flagged/blocked
 * app install (PackageInstallWatcher) and a blocked malicious-network connection
 * (TrackerBlockVpnService's malicious-domain list). Not a malware signature scanner - the same
 * kind of real, verifiable events those two systems already produce, just kept in one place. */
object ThreatLog {
    @Synchronized
    fun record(context: Context, type: ThreatType, detail: String) {
        val list = loadAll(context).toMutableList()
        list.add(0, ThreatLogEntry(System.currentTimeMillis(), type, detail))
        while (list.size > MAX_ENTRIES) list.removeAt(list.lastIndex)
        saveAll(context, list)
    }

    fun loadAll(context: Context): List<ThreatLogEntry> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ENTRIES, null)
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                ThreatLogEntry(
                    o.getLong("timestamp"),
                    runCatching { ThreatType.valueOf(o.getString("type")) }.getOrDefault(ThreatType.SUSPICIOUS_APP),
                    o.getString("detail")
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveAll(context: Context, list: List<ThreatLogEntry>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(JSONObject().apply {
                put("timestamp", e.timestamp)
                put("type", e.type.name)
                put("detail", e.detail)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_ENTRIES, arr.toString()).apply()
    }
}
