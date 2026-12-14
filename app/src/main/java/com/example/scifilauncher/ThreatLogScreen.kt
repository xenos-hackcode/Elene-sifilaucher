package com.example.scifilauncher

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Security > Threat log - every real blocked/flagged event this app has recorded: a sideloaded
 * or sensitive-permission app install (see InstallFlags/InstallFlagsScreen for the full detail
 * and the BLOCK action), and a blocked malicious-network connection (TrackerBlockVpnService's
 * malicious-domain list). */
@Composable
fun ThreatLogScreen(
    themeColor: Color,
    isDark: Boolean,
    entries: List<ThreatLogEntry>,
    onBack: () -> Unit
) {
    val sdf = remember { SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault()) }

    TerminalScaffold(
        themeColor = themeColor,
        code = "THREATS",
        title = "Threat log",
        subtitle = "Every suspicious app and blocked malicious network connection this app has recorded.",
        backLabel = "‹  BACK",
        onBack = onBack
    ) {
        TerminalCard(label = "EVENTS (${entries.size})", themeColor = themeColor) {
            if (entries.isEmpty()) {
                Text(
                    text = "Nothing recorded yet.",
                    color = TerminalStyle.muted,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace
                )
            } else {
                entries.forEach { entry ->
                    val typeLabel = when (entry.type) {
                        ThreatType.SUSPICIOUS_APP -> "SUSPICIOUS APP"
                        ThreatType.MALICIOUS_NETWORK -> "MALICIOUS NETWORK BLOCKED"
                    }
                    val typeColor = when (entry.type) {
                        ThreatType.SUSPICIOUS_APP -> Color(0xFFFFC107)
                        ThreatType.MALICIOUS_NETWORK -> Color(0xFFFF5555)
                    }
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(text = typeLabel, color = typeColor, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                            Text(text = sdf.format(Date(entry.timestamp)), color = TerminalStyle.muted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                        Text(text = entry.detail, color = TerminalStyle.ink, fontSize = 12.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
        }
    }
}
