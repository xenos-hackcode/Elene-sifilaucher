package com.example.scifilauncher

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

private const val PREFS = "malicious_blocklist_update_prefs"
private const val KEY_LIST = "list"
private const val KEY_LAST_UPDATED = "last_updated"
// URLhaus (abuse.ch) - a real, actively-maintained feed of domains hosting live malware/phishing,
// published in the same plain hosts-file format TrackerBlocklistUpdater already parses. There is
// no bundled starter list here (unlike the tracker blocklist) - hand-writing a "malware domains"
// list risks being wrong/stale in a way a tracker list doesn't, so this only ever blocks real,
// currently-tracked threat-intel entries, nothing invented.
private const val SOURCE_URL = "https://urlhaus.abuse.ch/downloads/hostfile/"

/** Same update mechanism as TrackerBlocklistUpdater, a separate list/prefs so a tracker-list
 * failure never affects the malicious-domain list or vice versa. See TrackerBlockVpnService,
 * which checks this list first (more severe) before the tracker list. */
object MaliciousBlocklistUpdater {
    suspend fun update(context: Context): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val client = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build()
            val body = client.newCall(Request.Builder().url(SOURCE_URL).build()).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                resp.body?.string() ?: error("Empty response")
            }
            val domains = body.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") && (it.startsWith("0.0.0.0 ") || it.startsWith("127.0.0.1 ")) }
                .mapNotNull { line -> line.substringAfter(' ').trim().takeIf { it.isNotEmpty() && it != "localhost" } }
                .toSet()
            if (domains.isEmpty()) error("Downloaded list was empty - not replacing the current one")
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putStringSet(KEY_LIST, domains)
                .putLong(KEY_LAST_UPDATED, System.currentTimeMillis())
                .apply()
            domains.size
        }
    }

    /** Null/empty means nothing has been fetched yet - the VPN service treats that as
     * "no malicious-domain blocking active yet", not an error. */
    fun currentList(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(KEY_LIST, null).orEmpty()

    fun lastUpdatedMillis(context: Context): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_LAST_UPDATED, 0L)
}
