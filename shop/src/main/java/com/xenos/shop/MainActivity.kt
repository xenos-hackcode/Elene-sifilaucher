package com.xenos.shop

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File

// The catalog lives in the (public) repo so the new-app pipeline can publish to the shop just by
// committing to store/catalog.json - no backend changes or store server needed.
private const val CATALOG_URL =
    "https://raw.githubusercontent.com/xenos-hackcode/Elene-sifilaucher/master/store/catalog.json"

data class StoreApp(
    val id: String,
    val name: String,
    val packageName: String,
    val category: String,
    val description: String,
    val versionName: String,
    val versionCode: Long,
    val downloadUrl: String?,
    val source: String,
)

private enum class InstallState { NOT_INSTALLED, INSTALLED, UPDATE_AVAILABLE }

private val http = OkHttpClient()

private suspend fun fetchCatalog(): List<StoreApp> = withContext(Dispatchers.IO) {
    val request = Request.Builder().url(CATALOG_URL).header("Cache-Control", "no-cache").build()
    http.newCall(request).execute().use { response ->
        check(response.isSuccessful) { "Catalog download failed (HTTP ${response.code})" }
        val apps = JSONObject(response.body!!.string()).getJSONArray("apps")
        (0 until apps.length()).map { i ->
            val o = apps.getJSONObject(i)
            StoreApp(
                id = o.getString("id"),
                name = o.getString("name"),
                packageName = o.getString("packageName"),
                category = o.optString("category", "Other"),
                description = o.optString("description", ""),
                versionName = o.optString("versionName", "1.0"),
                versionCode = o.optLong("versionCode", 1),
                downloadUrl = o.optString("downloadUrl").takeIf { it.isNotBlank() && it != "null" },
                source = o.optString("source", "owner"),
            )
        }
    }
}

private fun installState(context: Context, app: StoreApp): InstallState = try {
    val info = context.packageManager.getPackageInfo(app.packageName, 0)
    if (info.longVersionCode < app.versionCode) InstallState.UPDATE_AVAILABLE else InstallState.INSTALLED
} catch (e: PackageManager.NameNotFoundException) {
    InstallState.NOT_INSTALLED
}

/** Downloads the APK and opens Android's installer; the user confirms in the system prompt. */
private suspend fun downloadAndInstall(context: Context, app: StoreApp): String? {
    val url = app.downloadUrl ?: return "No download available yet."
    if (!context.packageManager.canRequestPackageInstalls()) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return "Allow Xenos Shop to install apps, then tap Install again."
    }
    val file = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "apks").apply { mkdirs() }
            val out = File(dir, "${app.id}.apk")
            http.newCall(Request.Builder().url(url).build()).execute().use { response ->
                check(response.isSuccessful) { "HTTP ${response.code}" }
                out.outputStream().use { response.body!!.byteStream().copyTo(it) }
            }
            out
        }
    }.getOrElse { return "Download failed: ${it.message}" }

    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    context.startActivity(
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    )
    return null
}

class MainActivity : ComponentActivity() {
    // Bumped on every resume so install states refresh after returning from the system installer.
    private var resumeTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF4FC3F7))) {
                ShopScreen(resumeTick)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick++
    }
}

@Composable
private fun ShopScreen(resumeTick: Int) {
    var apps by remember { mutableStateOf<List<StoreApp>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<StoreApp?>(null) }

    LaunchedEffect(reloadKey) {
        error = null
        runCatching { fetchCatalog() }
            .onSuccess { apps = it }
            .onFailure { error = it.message ?: "Could not load the shop." }
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF0B0F14)).systemBarsPadding()) {
        val current = selected
        if (current != null) {
            BackHandler { selected = null }
            AppDetail(current, resumeTick, onBack = { selected = null })
        } else Column(Modifier.fillMaxSize().padding(16.dp)) {
            Text("Xenos Shop", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text("Your apps, including everything Elene builds for you", color = Color.Gray, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search apps") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))

            val loaded = apps
            when {
                loaded == null && error == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                loaded == null -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(error ?: "", color = Color(0xFFFF8A80))
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { reloadKey++ }) { Text("Retry") }
                }
                else -> {
                    val categories = loaded.map { it.category }.distinct().sorted()
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { FilterChip(selected = category == null, onClick = { category = null }, label = { Text("All") }) }
                        items(categories) { c ->
                            FilterChip(selected = category == c, onClick = { category = if (category == c) null else c }, label = { Text(c) })
                        }
                    }
                    val shown = loaded.filter {
                        (category == null || it.category == category) &&
                            (query.isBlank() || it.name.contains(query, true) || it.description.contains(query, true))
                    }
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(shown, key = { it.id }) { app -> AppRow(app, resumeTick) { selected = app } }
                        if (shown.isEmpty()) item { Text("No apps match.", color = Color.Gray, modifier = Modifier.padding(16.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppIcon(app: StoreApp, size: Int) {
    // Letter tile with a colour derived from the package name, so each app looks consistent
    // without the catalog needing to host icon images.
    val hue = (app.packageName.hashCode() and 0x7fffffff) % 360
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape((size / 4).dp))
            .background(Color.hsv(hue.toFloat(), 0.55f, 0.75f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(app.name.take(1).uppercase(), color = Color.White, fontSize = (size / 2).sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AppRow(app: StoreApp, resumeTick: Int, onClick: () -> Unit) {
    val context = LocalContext.current
    val state = remember(app, resumeTick) { installState(context, app) }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app, 52)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(app.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "${app.category}${if (app.source == "elene-generated") " · Made by Elene" else ""}",
                color = Color.Gray, fontSize = 12.sp,
            )
        }
        Text(
            when {
                state == InstallState.UPDATE_AVAILABLE -> "Update"
                state == InstallState.INSTALLED -> "Installed"
                app.downloadUrl == null -> "Soon"
                else -> "Get"
            },
            color = MaterialTheme.colorScheme.primary, fontSize = 13.sp,
        )
    }
}

@Composable
private fun AppDetail(app: StoreApp, resumeTick: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember(app, resumeTick) { installState(context, app) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun install() {
        busy = true
        message = null
        scope.launch {
            message = downloadAndInstall(context, app)
            busy = false
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Text("‹ Back", color = MaterialTheme.colorScheme.primary, modifier = Modifier.clickable(onClick = onBack).padding(bottom = 16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(app, 72)
            Spacer(Modifier.width(16.dp))
            Column {
                Text(app.name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("${app.category} · v${app.versionName}", color = Color.Gray, fontSize = 13.sp)
                if (app.source == "elene-generated") Text("Made by Elene", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(20.dp))

        when {
            busy -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
                Text("Downloading…", color = Color.White)
            }
            state == InstallState.NOT_INSTALLED && app.downloadUrl == null ->
                Text("Listed, but no download has been published yet.", color = Color.Gray)
            state == InstallState.NOT_INSTALLED -> Button(onClick = ::install, modifier = Modifier.fillMaxWidth()) { Text("Install") }
            else -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state == InstallState.UPDATE_AVAILABLE && app.downloadUrl != null) {
                    Button(onClick = ::install, modifier = Modifier.weight(1f)) { Text("Update") }
                }
                OutlinedButton(
                    onClick = {
                        context.packageManager.getLaunchIntentForPackage(app.packageName)?.let(context::startActivity)
                            ?: run { message = "This app has no screen to open." }
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Open") }
                OutlinedButton(
                    onClick = { context.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}"))) },
                    modifier = Modifier.weight(1f),
                ) { Text("Uninstall") }
            }
        }
        message?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = Color(0xFFFFCC80), fontSize = 13.sp)
        }

        Spacer(Modifier.height(24.dp))
        Text("About this app", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(app.description.ifBlank { "No description yet." }, color = Color(0xFFCFD8DC), fontSize = 14.sp)
        Spacer(Modifier.height(16.dp))
        Text(app.packageName, color = Color.Gray, fontSize = 12.sp)
    }
}
