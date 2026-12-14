package com.example.scifilauncher

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SystemInfoScreen(
    themeColor: Color,
    isDark: Boolean,
    snapshot: SystemInfoSnapshot,
    onBack: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var capabilities by remember { mutableStateOf<List<Pair<String, CapabilityStatus>>>(emptyList()) }
    LaunchedEffect(Unit) {
        capabilities = DeviceCapabilityRegistry.all(context).map { it.name to it.status() }
    }

    TerminalScaffold(
        themeColor = themeColor,
        code = "SYSINFO",
        title = "System info",
        subtitle = "Every real device/battery/network/storage read this app makes, in one place.",
        backLabel = "‹  BACK",
        onBack = onBack
    ) {
        TerminalCard(label = "DEVICE MANAGEMENT CAPABILITIES", themeColor = themeColor) {
            if (capabilities.isEmpty()) {
                Text("Checking...", color = TerminalStyle.muted, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            } else {
                capabilities.forEach { (name, status) ->
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(name, color = if (status.available) themeColor else TerminalStyle.muted, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                            Text(if (status.available) "ACTIVE" else "INACTIVE", color = if (status.available) Color(0xFF00E676) else Color(0xFFFF5555), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                        Text(status.detail, color = TerminalStyle.muted, fontSize = 10.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
        }
        TerminalCard(label = "DEVICE", themeColor = themeColor) {
            InfoRow("Model", "${snapshot.manufacturer} ${snapshot.deviceModel}", themeColor)
            InfoRow("Android", "${snapshot.androidVersion} (API ${snapshot.sdkInt})", themeColor)
            InfoRow("Device Owner", if (snapshot.isDeviceOwner) "Yes" else "No", themeColor)
            InfoRow("Accessibility service", if (snapshot.isAccessibilityServiceRunning) "Running" else "Not running", themeColor)
            InfoRow("Default launcher", if (snapshot.isDefaultLauncher) "Yes" else "No", themeColor)
        }
        TerminalCard(label = "BATTERY", themeColor = themeColor) {
            InfoRow("Level", if (snapshot.batteryPercent >= 0) "${snapshot.batteryPercent}%" else "Unavailable", themeColor)
            InfoRow("Charging", if (snapshot.isCharging) "Yes" else "No", themeColor)
        }
        TerminalCard(label = "NETWORK", themeColor = themeColor) {
            InfoRow("Type", snapshot.networkType, themeColor)
            InfoRow("Online", if (snapshot.isOnline) "Yes" else "No", themeColor)
        }
        TerminalCard(label = "STORAGE", themeColor = themeColor) {
            InfoRow("Free", formatBytes(snapshot.freeStorageBytes), themeColor)
            InfoRow("Total", formatBytes(snapshot.totalStorageBytes), themeColor)
        }
        TerminalCard(label = "MEMORY", themeColor = themeColor) {
            InfoRow("Free", formatBytes(snapshot.freeRamBytes), themeColor)
            InfoRow("Total", formatBytes(snapshot.totalRamBytes), themeColor)
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String, themeColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = TerminalStyle.muted, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
        Text(text = value, color = themeColor, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var i = 0
    while (value >= 1024 && i < units.lastIndex) {
        value /= 1024
        i++
    }
    return "%.1f %s".format(value, units[i])
}
