package com.example.scifilauncher

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch

/** Security > Shop - a Play-Store-like page, but ONLY for apps Xenos actually built: the
 * backend's hand-curated catalog plus any app finished through the chat "create an app"
 * pipeline (see MyAppsScreen). Not a storefront for third-party apps - installing still goes
 * through Android's normal unknown-app install prompt, same as My Apps. */
@Composable
fun ShopScreen(
    themeColor: Color,
    isDark: Boolean,
    helperBotAlreadyRequested: Boolean,
    onCreateHelperBot: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<ShopAppEntry>?>(null) }
    var loadFailed by remember { mutableStateOf(false) }
    var localApps by remember { mutableStateOf(LocalShopStore.loadAll(context)) }

    LaunchedEffect(Unit) {
        val result = EleneApiClient.fetchShopApps()
        if (result.isEmpty()) loadFailed = true
        apps = result
    }

    TerminalScaffold(
        themeColor = themeColor,
        code = "SHOP",
        title = "Shop",
        subtitle = "Apps Xenos has built - install or update them here, no third-party apps.",
        backLabel = "‹  BACK",
        onBack = onBack
    ) {
        TerminalCard(label = "LITE HELPER BOT", themeColor = themeColor) {
            Text(
                text = "A small companion app you can share with other people - not as powerful as this launcher, just the basics: decline calls, flashlight, scroll, and open/close apps. No internet access, since it has no reason to need any. Shows \"Created by Xenos\" on launch.",
                color = TerminalStyle.muted,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
            Box(
                modifier = Modifier
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(themeColor.copy(alpha = if (helperBotAlreadyRequested) 0.05f else 0.15f))
                    .then(if (!helperBotAlreadyRequested) Modifier.clickable { onCreateHelperBot() } else Modifier)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = if (helperBotAlreadyRequested) "ALREADY QUEUED - SEE MY APPS" else "CREATE HELPER BOT",
                    color = if (helperBotAlreadyRequested) TerminalStyle.muted else themeColor,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
        // "in shop u can download, share or copy apk and add to the apps on the phone" - apps
        // sent/copied here from AppsScreen's "SEND TO SHOP"/"COPY TO SHOP" actions (see
        // LocalShopStore), a real local .apk this app holds, not a remote download.
        TerminalCard(label = "ON THIS PHONE (${localApps.size})", themeColor = themeColor) {
            if (localApps.isEmpty()) {
                Text(
                    text = "Nothing yet - use \"SEND TO SHOP\" or \"COPY TO SHOP\" on any app in Apps to put it here.",
                    color = TerminalStyle.muted,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            } else {
                localApps.forEach { entry ->
                    LocalShopRow(entry, themeColor, isDark, onDeleted = {
                        localApps = LocalShopStore.loadAll(context)
                    })
                }
            }
        }
        when {
            apps == null -> TerminalCard(label = "LOADING", themeColor = themeColor) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), color = themeColor, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Fetching catalog...", color = TerminalStyle.muted, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
            }
            apps!!.isEmpty() -> TerminalCard(label = "CATALOG", themeColor = themeColor) {
                Text(
                    text = if (loadFailed) "Couldn't reach the shop right now." else "Nothing in the shop yet.",
                    color = TerminalStyle.muted,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            else -> TerminalCard(label = "APPS (${apps!!.size})", themeColor = themeColor) {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(apps!!) { app -> ShopAppRow(app, themeColor, isDark) }
                }
            }
        }
    }
}

@Composable
private fun LocalShopRow(entry: LocalShopEntry, themeColor: Color, isDark: Boolean, onDeleted: () -> Unit) {
    val context = LocalContext.current
    val textColor = if (isDark) Color.White else Color.Black

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(text = entry.label, color = textColor, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontFamily = FontFamily.Monospace)
        Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ShopActionChip("INSTALL", themeColor) {
                runCatching {
                    val file = entry.file(context)
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    val mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension("apk") ?: "application/vnd.android.package-archive"
                    context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, mimeType)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                }
            }
            ShopActionChip("SHARE", themeColor) {
                runCatching {
                    val file = entry.file(context)
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                        type = "application/vnd.android.package-archive"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }, "Share ${entry.label}"))
                }
            }
            ShopActionChip("DELETE", Color(0xFFFF5555)) {
                LocalShopStore.remove(context, entry.fileName)
                onDeleted()
            }
        }
    }
}

@Composable
private fun ShopActionChip(label: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.15f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(text = label, color = color, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun ShopAppRow(app: ShopAppEntry, themeColor: Color, isDark: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var installing by remember(app.id) { mutableStateOf(false) }
    val textColor = if (isDark) Color.White else Color.Black

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = app.name, color = textColor, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontFamily = FontFamily.Monospace)
            if (app.category != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(themeColor.copy(alpha = 0.15f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(text = app.category, color = themeColor, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }
        if (app.description.isNotBlank()) {
            Text(
                text = app.description,
                color = Color.Gray,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(top = 3.dp)
            )
        }
        Text(
            text = if (installing) "Downloading..." else "INSTALL",
            color = if (installing) Color.Gray else themeColor,
            fontSize = 13.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier
                .padding(top = 8.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(themeColor.copy(alpha = if (installing) 0.05f else 0.15f))
                .clickable(enabled = !installing) {
                    installing = true
                    scope.launch {
                        downloadAndOpenApk(context, app.downloadUrl, app.name)
                        installing = false
                    }
                }
                .padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}
