package com.example.scifilauncher

import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs

data class SystemInfoSnapshot(
    val deviceModel: String,
    val manufacturer: String,
    val androidVersion: String,
    val sdkInt: Int,
    val isDeviceOwner: Boolean,
    val isAccessibilityServiceRunning: Boolean,
    val isDefaultLauncher: Boolean,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val networkType: String,
    val isOnline: Boolean,
    val totalStorageBytes: Long,
    val freeStorageBytes: Long,
    val totalRamBytes: Long,
    val freeRamBytes: Long
)

/** One place to read real device/battery/network/storage state, instead of each screen making
 * its own scattered system-service calls - the "system information centralized" the user asked
 * for. Every field here is a genuine live read, not cached/estimated, so building this snapshot
 * has the same real cost as the calls it replaces; it just collects them in one function. */
object SystemInfoCenter {
    fun snapshot(context: Context): SystemInfoSnapshot {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        val isDeviceOwner = runCatching { dpm?.isDeviceOwnerApp(context.packageName) == true }.getOrDefault(false)

        val isAccessibilityRunning = ScifiAccessibilityService.instance != null

        val isDefaultLauncher = runCatching {
            val intent = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME)
            context.packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName == context.packageName
        }.getOrDefault(false)

        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val batteryPercent = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val isCharging = batteryManager?.isCharging ?: false

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeCaps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val isOnline = activeCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ?: false
        val networkType = when {
            activeCaps == null -> "Offline"
            activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Other"
        }

        val stat = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
        val totalStorage = stat?.let { it.blockCountLong * it.blockSizeLong } ?: 0L
        val freeStorage = stat?.let { it.availableBlocksLong * it.blockSizeLong } ?: 0L

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo().also { am?.getMemoryInfo(it) }

        return SystemInfoSnapshot(
            deviceModel = Build.MODEL,
            manufacturer = Build.MANUFACTURER,
            androidVersion = Build.VERSION.RELEASE ?: "?",
            sdkInt = Build.VERSION.SDK_INT,
            isDeviceOwner = isDeviceOwner,
            isAccessibilityServiceRunning = isAccessibilityRunning,
            isDefaultLauncher = isDefaultLauncher,
            batteryPercent = batteryPercent,
            isCharging = isCharging,
            networkType = networkType,
            isOnline = isOnline,
            totalStorageBytes = totalStorage,
            freeStorageBytes = freeStorage,
            totalRamBytes = memInfo.totalMem,
            freeRamBytes = memInfo.availMem
        )
    }
}
