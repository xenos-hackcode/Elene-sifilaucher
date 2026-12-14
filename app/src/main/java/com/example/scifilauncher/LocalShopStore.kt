package com.example.scifilauncher

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One app you've put in the Shop's "ON THIS PHONE" section - a real local .apk file this app
 * copied, not a remote download. See AppsScreen's "SEND TO SHOP" (copies, then uninstalls the
 * original) and "COPY TO SHOP" (copies, keeps the original installed) actions. */
data class LocalShopEntry(
    val fileName: String,
    val label: String,
    val addedAt: Long
) {
    fun file(context: Context): File = File(LocalShopStore.dir(context), fileName)
}

private const val PREFS = "local_shop_prefs"
private const val KEY_ENTRIES = "entries"

object LocalShopStore {
    fun dir(context: Context): File = File(context.filesDir, "local_shop").apply { mkdirs() }

    /** Copies [sourceApk] in as a new entry (overwriting any existing entry with the same
     * label), ready to be installed on another phone or re-installed on this one later. */
    @Synchronized
    fun add(context: Context, label: String, sourceApk: File): LocalShopEntry {
        val safeName = label.filter { it.isLetterOrDigit() }.take(40).ifBlank { "app" }
        val fileName = "$safeName.apk"
        sourceApk.copyTo(File(dir(context), fileName), overwrite = true)
        val entry = LocalShopEntry(fileName, label, System.currentTimeMillis())
        val list = loadAll(context).filterNot { it.fileName == fileName }.toMutableList()
        list.add(0, entry)
        saveAll(context, list)
        return entry
    }

    @Synchronized
    fun remove(context: Context, fileName: String) {
        runCatching { File(dir(context), fileName).delete() }
        saveAll(context, loadAll(context).filterNot { it.fileName == fileName })
    }

    fun loadAll(context: Context): List<LocalShopEntry> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ENTRIES, null)
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                LocalShopEntry(o.getString("fileName"), o.getString("label"), o.getLong("addedAt"))
            }
        }.getOrDefault(emptyList())
    }

    private fun saveAll(context: Context, list: List<LocalShopEntry>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(JSONObject().apply {
                put("fileName", e.fileName)
                put("label", e.label)
                put("addedAt", e.addedAt)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_ENTRIES, arr.toString()).apply()
    }
}
