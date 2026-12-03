package com.kruzenlab.nexoracloud.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import android.app.Activity
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.unit.dp
import com.kruzenlab.nexoracloud.core.AppLog
import com.kruzenlab.nexoracloud.core.BiometricLockHelper
import com.kruzenlab.nexoracloud.core.TelegramAppConfiguration
import com.kruzenlab.nexoracloud.data.cache.NexoraCacheManager
import com.kruzenlab.nexoracloud.data.cache.ThumbnailCacheManager
import com.kruzenlab.nexoracloud.data.local.DriveSortField
import com.kruzenlab.nexoracloud.data.local.LocalFileDatabase
import com.kruzenlab.nexoracloud.data.local.LocalStorageInspector
import com.kruzenlab.nexoracloud.tdlib.TdAuthState
import com.kruzenlab.nexoracloud.tdlib.TdClient
import com.kruzenlab.nexoracloud.transfer.NexoraSaf
import com.kruzenlab.nexoracloud.transfer.NexoraTransferEngine
import com.kruzenlab.nexoracloud.ui.components.NexoraBadge
import com.kruzenlab.nexoracloud.ui.components.NexoraCard
import com.kruzenlab.nexoracloud.ui.components.NexoraSectionHeader
import com.kruzenlab.nexoracloud.ui.components.formatBytes
import com.kruzenlab.nexoracloud.ui.theme.AppStyle
import com.kruzenlab.nexoracloud.ui.theme.ContrastMode
import com.kruzenlab.nexoracloud.ui.theme.LavenderPalettes
import com.kruzenlab.nexoracloud.ui.theme.LocalNexoraColors
import com.kruzenlab.nexoracloud.ui.theme.ThemePreferences
import com.kruzenlab.nexoracloud.ui.theme.WallpaperScale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SettingsSection(val label: String, val icon: ImageVector) {
    ALL("All", Icons.Rounded.Settings),
    TELEGRAM("Telegram", Icons.Rounded.Cloud),
    STORAGE("Storage", Icons.Rounded.Storage),
    TRANSFERS("Transfers", Icons.Rounded.SwapVert),
    SECURITY("Security", Icons.Rounded.Security),
    INTERFACE("Interface", Icons.Rounded.Palette),
    MAINTENANCE("Maintenance", Icons.Rounded.Build)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsTabScreen(
    themePrefs: ThemePreferences,
    onUpdateTheme: (ThemePreferences) -> Unit,
    onPickGalleryWallpaper: () -> Unit,
    onClearGalleryWallpaper: () -> Unit,
    onOpenTelegramAuth: () -> Unit,
    onOpenTelegramExplorer: () -> Unit,
    onPickDownloadFolder: (preferRemovable: Boolean) -> Unit,
    onOpenToolsBackup: () -> Unit,
    onLogoutTelegram: () -> Unit,
    onPreferencesChanged: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    // Cast ke ComponentActivity murni (tanpa FragmentActivity) agar selaras dengan MainActivity
    val activity = context as? ComponentActivity
    val cs = MaterialTheme.colorScheme
    val ext = LocalNexoraColors.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    val db = remember { LocalFileDatabase.get(context) }
    val dbTick by db.mutationTick.collectAsState(initial = 0L)
    val tdState by TdClient.state.collectAsState()

    var activeSection by rememberSaveable { mutableStateOf(SettingsSection.ALL) }

    // Telegram & Proxy
    var cfg by remember { mutableStateOf(TelegramAppConfiguration.load(context)) }
    var proxy by remember { mutableStateOf(TelegramAppConfiguration.loadProxy(context)) }
    var showLogoutDialog by remember { mutableStateOf(false) }

    // Storage & Cache
    var storageSources by remember { mutableStateOf(db.listStorageSources()) }
    var activeChatId by remember { mutableStateOf(db.activeChatId()) }
    var defaultFolder by remember { mutableStateOf(db.getSetting(LocalFileDatabase.SETTING_DEFAULT_FOLDER, "")) }
    var autoOrganizeByDate by remember {
        mutableStateOf(db.getSetting(LocalFileDatabase.SETTING_AUTO_ORGANIZE_BY_DATE, "false") == "true")
    }
    var thumbStats by remember { mutableStateOf(ThumbnailCacheManager.stats(context, db)) }
    var thumbLimitMb by remember { mutableFloatStateOf(thumbStats.maxLimitMb.toFloat()) }
    var previewLimitMb by remember {
        mutableFloatStateOf(
            (db.getSetting(LocalFileDatabase.SETTING_PREVIEW_CACHE_MAX_MB, "256").toIntOrNull() ?: 256)
                .coerceIn(32, 2048)
                .toFloat()
        )
    }
    var cacheOverview by remember { mutableStateOf(NexoraCacheManager.inspectCaches(context)) }
    var localStorageSnapshot by remember { mutableStateOf(LocalStorageInspector.inspect(context, db)) }

    // Transfers
    var transferConcurrency by remember { mutableIntStateOf(NexoraTransferEngine.concurrencyLimit(db)) }
    var autoRetryEnabled by remember { mutableStateOf(NexoraTransferEngine.isAutoRetryEnabled(db)) }
    var retryIntervalSec by remember { mutableStateOf(NexoraTransferEngine.retryIntervalSeconds(db)) }
    var wifiOnlyTransfers by remember { mutableStateOf(NexoraTransferEngine.isWifiOnly(db)) }
    var requireCharging by remember { mutableStateOf(NexoraTransferEngine.isRequireCharging(db)) }
    var requireBatteryNotLow by remember { mutableStateOf(NexoraTransferEngine.isRequireBatteryNotLow(db)) }
    var transferNotifications by remember {
        mutableStateOf(db.getSetting(LocalFileDatabase.SETTING_TRANSFER_NOTIFICATIONS, "true") == "true")
    }

    // Security & Biometric Launcher (Activity Result API aman tanpa requestCode 16-bit manual)
    val biometricCapability = remember { BiometricLockHelper.checkCapability(context) }
    var biometricLockEnabled by remember {
        mutableStateOf(db.getSetting(LocalFileDatabase.SETTING_BIOMETRIC_LOCK, "false") == "true")
    }
    val legacyCredentialLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            biometricLockEnabled = true
            db.putSetting(LocalFileDatabase.SETTING_BIOMETRIC_LOCK, "true")
            onShowMessage("Biometric app lock enabled.")
        } else {
            onShowMessage("Biometric verification failed or cancelled.")
        }
    }
    var maskSensitiveInputs by remember {
        mutableStateOf(db.getSetting(LocalFileDatabase.SETTING_MASK_SENSITIVE_INPUTS, "true") == "true")
    }
    var sqliteEncryptionMode by remember {
        mutableStateOf(db.getSetting(LocalFileDatabase.SETTING_SQLITE_ENCRYPTION_MODE, "STANDARD"))
    }

    // Interface
    var gridDensity by remember {
        mutableStateOf(db.getSetting(LocalFileDatabase.SETTING_GRID_DENSITY, "STANDARD"))
    }
    var defaultSortField by remember {
        val raw = db.getSetting(LocalFileDatabase.SETTING_DEFAULT_SORT_FIELD, DriveSortField.DATE.name)
        mutableStateOf(DriveSortField.entries.firstOrNull { it.name == raw } ?: DriveSortField.DATE)
    }
    var defaultSortAsc by remember {
        mutableStateOf(db.getSetting(LocalFileDatabase.SETTING_DEFAULT_SORT_ASC, "false") == "true")
    }
    var dateFormatPattern by remember {
        mutableStateOf(db.getSetting(LocalFileDatabase.SETTING_DATE_FORMAT, "yyyy-MM-dd HH:mm"))
    }
    var timezoneId by remember {
        mutableStateOf(db.getSetting(LocalFileDatabase.SETTING_TIMEZONE_ID, "Asia/Jakarta"))
    }

    // Maintenance & Config JSON
    var maintenanceStats by remember { mutableStateOf(db.getMaintenanceStats()) }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJsonText by remember { mutableStateOf("") }
    var includeSecretsOnExport by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var resetTdlibParamsToo by remember { mutableStateOf(false) }

    LaunchedEffect(dbTick) {
        withContext(Dispatchers.IO) {
            storageSources = db.listStorageSources()
            activeChatId = db.activeChatId()
            maintenanceStats = db.getMaintenanceStats()
            thumbStats = ThumbnailCacheManager.stats(context, db)
            cacheOverview = NexoraCacheManager.inspectCaches(context)
            localStorageSnapshot = LocalStorageInspector.inspect(context, db)
        }
    }

    val downloadTreeUri = NexoraSaf.savedDownloadTreeUri(db)
    val downloadTreeLabel = NexoraSaf.label(downloadTreeUri)

    fun showDomain(target: SettingsSection): Boolean =
        activeSection == SettingsSection.ALL || activeSection == target

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 30.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // ------------------------------------------------------------ Section Navigation Header
        item {
            NexoraCard(elevated = true) {
                NexoraSectionHeader(
                    title = "Settings & Local Storage",
                    subtitle = "Telegram · Storage · Transfers · Security · Interface · Maintenance"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingsSection.entries.forEach { sec ->
                        val selected = sec == activeSection
                        FilterChip(
                            selected = selected,
                            onClick = { activeSection = sec },
                            leadingIcon = {
                                Icon(sec.icon, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text(sec.label) }
                        )
                    }
                }
            }
        }

        // ============================================================ 1. TELEGRAM
        if (showDomain(SettingsSection.TELEGRAM)) {
            item {
                NexoraCard {
                    NexoraSectionHeader(
                        title = "1. Telegram TDLib Account & API",
                        subtitle = "Session status, custom API ID / Hash, TDLib parameters & proxy"
                    )

                    val authStatusLabel = when (val st = tdState) {
                        is TdAuthState.Ready -> "Authenticated (${st.displayName.ifBlank { "Telegram" }})"
                        is TdAuthState.WaitPhone -> "Waiting for phone number"
                        is TdAuthState.WaitCode -> "Waiting for login code"
                        is TdAuthState.WaitPassword -> "Waiting for 2FA password"
                        is TdAuthState.WaitQr -> "Waiting for QR confirmation"
                        is TdAuthState.NativeUnavailable -> "Native TDLib library not linked"
                        is TdAuthState.MissingCredentials -> "Missing valid API ID / Hash"
                        is TdAuthState.Failed -> "Error: ${st.message}"
                        else -> st.javaClass.simpleName
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ext.cardSurfaceElevated,
                        border = BorderStroke(1.dp, ext.hairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("TDLib Session State", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                                NexoraBadge(
                                    text = if (TdClient.isReady) "READY" else if (TdClient.isNativeLibraryLinked()) "LINKED" else "UNLINKED",
                                    containerColor = if (TdClient.isReady) cs.primaryContainer else cs.secondaryContainer,
                                    contentColor = if (TdClient.isReady) cs.onPrimaryContainer else cs.onSecondaryContainer
                                )
                            }
                            Text(
                                text = "Auth State: $authStatusLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                            Text(
                                text = buildString {
                                    append("Native lib: ${if (TdClient.isNativeLibraryLinked()) "Linked" else "Missing"} · ")
                                    append("Saved DB: ${if (TdClient.hasSavedSession(context)) "Present" else "Empty"} · ")
                                    append("Environment: ${if (cfg.useTestDc) "Test DC" else "Production"}")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onOpenTelegramAuth,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Telegram Auth")
                        }
                        FilledTonalButton(
                            onClick = onOpenTelegramExplorer,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Chat Explorer")
                        }
                        OutlinedButton(
                            onClick = { showLogoutDialog = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = cs.error)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Logout")
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    CustomCodeField(
                        label = "API ID (my.telegram.org)",
                        value = cfg.apiId,
                        onValueChange = { cfg = cfg.copy(apiId = it.filter(Char::isDigit).take(12)) },
                        placeholder = "Enter numeric Telegram API ID",
                        keyboardType = KeyboardType.Number,
                        monospace = true
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    CustomCodeField(
                        label = "API Hash (32-char hex · AES-GCM encrypted)",
                        value = cfg.apiHash,
                        onValueChange = { cfg = cfg.copy(apiHash = it.trim().take(32)) },
                        placeholder = "32 hexadecimal characters",
                        secret = maskSensitiveInputs,
                        monospace = true
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    CustomCodeField(
                        label = "Custom TDLib DB Encryption Key / Passphrase (optional)",
                        value = cfg.customDbKeyHexOrPhrase,
                        onValueChange = { cfg = cfg.copy(customDbKeyHexOrPhrase = it) },
                        placeholder = "Blank = auto Keystore 256-bit key · or enter 64-hex / phrase",
                        secret = maskSensitiveInputs,
                        monospace = true
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    CustomCodeField(
                        label = "App Title",
                        value = cfg.appTitle,
                        onValueChange = { cfg = cfg.copy(appTitle = it) },
                        placeholder = "NEXORA CLOUD"
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CustomCodeField(
                            label = "Short Name",
                            value = cfg.shortName,
                            onValueChange = { cfg = cfg.copy(shortName = it) },
                            placeholder = "nexoracloud",
                            modifier = Modifier.weight(1f)
                        )
                        CustomCodeField(
                            label = "Lang Code",
                            value = cfg.systemLanguageCode,
                            onValueChange = { cfg = cfg.copy(systemLanguageCode = it.take(8)) },
                            placeholder = "en",
                            modifier = Modifier.weight(0.6f)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    CustomCodeField(
                        label = "Device Model (SetTdlibParameters)",
                        value = cfg.deviceModel,
                        onValueChange = { cfg = cfg.copy(deviceModel = it) },
                        placeholder = "Android Device"
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CustomCodeField(
                            label = "System Version",
                            value = cfg.systemVersion,
                            onValueChange = { cfg = cfg.copy(systemVersion = it) },
                            placeholder = "14",
                            modifier = Modifier.weight(1f)
                        )
                        CustomCodeField(
                            label = "App Version",
                            value = cfg.applicationVersion,
                            onValueChange = { cfg = cfg.copy(applicationVersion = it) },
                            placeholder = "1.0.0",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CustomCodeField(
                            label = "Production DC2 Ref",
                            value = cfg.productionDc2,
                            onValueChange = { cfg = cfg.copy(productionDc2 = it.trim()) },
                            placeholder = "149.154.167.50:443",
                            monospace = true,
                            modifier = Modifier.weight(1f)
                        )
                        CustomCodeField(
                            label = "Test DC2 Ref",
                            value = cfg.testDc2,
                            onValueChange = { cfg = cfg.copy(testDc2 = it.trim()) },
                            placeholder = "149.154.167.40:443",
                            monospace = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    SettingsToggleRow(
                        title = "Use Telegram Test Server (Test DC)",
                        subtitle = "Uses separate TDLib DB directory without touching production account",
                        checked = cfg.useTestDc,
                        onCheckedChange = { cfg = cfg.copy(useTestDc = it) }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            val cleanHash = cfg.apiHash.trim()
                            val idInt = cfg.apiId.trim().toIntOrNull() ?: 0
                            if (cfg.apiId.isNotBlank() && idInt <= 0) {
                                onShowMessage("API ID must be a positive integer.")
                                return@Button
                            }
                            if (cleanHash.isNotBlank() && !cleanHash.matches(Regex("^[0-9a-fA-F]{32}$"))) {
                                onShowMessage("API Hash must be exactly 32 hexadecimal characters.")
                                return@Button
                            }
                            TelegramAppConfiguration.save(context, cfg.copy(chunkSizeMb = cfg.chunkSizeMb.coerceIn(50, 1900)))
                            cfg = TelegramAppConfiguration.load(context)
                            AppLog.ok("Saved custom TDLib configuration")
                            if (TdClient.hasValidCredentials(context)) {
                                TdClient.restart()
                                onShowMessage("Custom API/Hash & parameters saved. TDLib restarted.")
                            } else {
                                onShowMessage("Parameters saved. Enter valid API ID & 32-hex API Hash to initialize TDLib.")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save & Apply Custom Parameters")
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = ext.hairlineBorder)
                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "TDLib Proxy (SOCKS5 / MTProto)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("socks5" to "SOCKS5", "mtproto" to "MTProto").forEach { (typeKey, label) ->
                            val selected = proxy.type == typeKey
                            FilledTonalButton(
                                onClick = { proxy = proxy.copy(type = typeKey) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (selected) "✓ $label" else label)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CustomCodeField(
                            label = "Proxy Host / IP",
                            value = proxy.host,
                            onValueChange = { proxy = proxy.copy(host = it.trim()) },
                            placeholder = "proxy.example.com",
                            monospace = true,
                            modifier = Modifier.weight(1.4f)
                        )
                        CustomCodeField(
                            label = "Port",
                            value = proxy.port,
                            onValueChange = { proxy = proxy.copy(port = it.filter(Char::isDigit).take(5)) },
                            placeholder = "1080",
                            keyboardType = KeyboardType.Number,
                            monospace = true,
                            modifier = Modifier.weight(0.7f)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    if (proxy.type == "mtproto") {
                        CustomCodeField(
                            label = "MTProto Hex Secret",
                            value = proxy.secret,
                            onValueChange = { proxy = proxy.copy(secret = it.trim()) },
                            placeholder = "dd...",
                            secret = maskSensitiveInputs,
                            monospace = true
                        )
                    } else {
                        CustomCodeField(
                            label = "Username (optional)",
                            value = proxy.username,
                            onValueChange = { proxy = proxy.copy(username = it) },
                            placeholder = "username"
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        CustomCodeField(
                            label = "Password (optional)",
                            value = proxy.password,
                            onValueChange = { proxy = proxy.copy(password = it) },
                            placeholder = "password",
                            secret = maskSensitiveInputs
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val portNum = proxy.port.toIntOrNull() ?: 0
                                if (proxy.host.isBlank() || portNum !in 1..65535) {
                                    onShowMessage("Enter valid proxy host and port (1..65535).")
                                    return@Button
                                }
                                TelegramAppConfiguration.saveProxy(context, proxy.copy(enabled = true))
                                if (!TdClient.isNativeLibraryLinked()) {
                                    onShowMessage("Proxy saved locally. Link TDLib archive to apply proxy remotely.")
                                    return@Button
                                }
                                scope.launch {
                                    runCatching {
                                        TdClient.start(context)
                                        if (proxy.type == "mtproto") {
                                            TdClient.applyMtprotoProxy(proxy.host.trim(), portNum, proxy.secret)
                                        } else {
                                            TdClient.applySocks5Proxy(proxy.host.trim(), portNum, proxy.username, proxy.password)
                                        }
                                    }.onSuccess {
                                        onShowMessage("Proxy saved & enabled in TDLib.")
                                    }.onFailure { err ->
                                        onShowMessage("Proxy saved locally; TDLib apply note: ${err.message}")
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Save & Enable Proxy")
                        }
                        OutlinedButton(
                            onClick = {
                                TelegramAppConfiguration.saveProxy(context, proxy.copy(enabled = false))
                                proxy = proxy.copy(enabled = false)
                                scope.launch {
                                    runCatching { TdClient.disableProxy() }
                                    onShowMessage("Proxy disabled (direct connection).")
                                }
                            }
                        ) {
                            Text("Disable")
                        }
                    }
                }
            }
        }

        // ============================================================ 2. STORAGE & LOCAL STORAGE MANAGER
        if (showDomain(SettingsSection.STORAGE)) {
            item {
                NexoraCard {
                    NexoraSectionHeader(
                        title = "2. Cloud Storage & Organization Preferences",
                        subtitle = "Default Telegram target source, virtual folder, chunking, date auto-grouping & caches"
                    )

                    Text("Default Telegram Storage Source", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        storageSources.forEach { src ->
                            val selected = src.chatId == activeChatId
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    db.setActiveStorageSource(src.chatId)
                                    activeChatId = src.chatId
                                    onPreferencesChanged()
                                    onShowMessage("Default storage source switched to '${src.title}'.")
                                },
                                label = { Text("${src.title} (${src.chatId})") }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    CustomCodeField(
                        label = "Default Virtual Upload Folder",
                        value = defaultFolder,
                        onValueChange = { defaultFolder = it },
                        placeholder = "e.g. Backups/Mobile (blank = Root)",
                        monospace = true
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CustomCodeField(
                            label = "Chunk Size MB (50–1900)",
                            value = cfg.chunkSizeMb.toString(),
                            onValueChange = { raw ->
                                val v = raw.filter(Char::isDigit).toIntOrNull()
                                if (v != null) cfg = cfg.copy(chunkSizeMb = v)
                            },
                            placeholder = "1900",
                            keyboardType = KeyboardType.Number,
                            monospace = true,
                            modifier = Modifier.weight(1f)
                        )
                        CustomCodeField(
                            label = "Date Grouping Pattern",
                            value = cfg.archivePattern,
                            onValueChange = { cfg = cfg.copy(archivePattern = it) },
                            placeholder = "yyyy/MM/dd",
                            monospace = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    SettingsToggleRow(
                        title = "Auto-Organize Uploads by Date",
                        subtitle = "Automatically append '${cfg.archivePattern.ifBlank { "yyyy/MM/dd" }}' to default upload destination",
                        checked = autoOrganizeByDate,
                        onCheckedChange = { enabled ->
                            autoOrganizeByDate = enabled
                            db.putSetting(LocalFileDatabase.SETTING_AUTO_ORGANIZE_BY_DATE, enabled.toString())
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            db.putSetting(
                                LocalFileDatabase.SETTING_DEFAULT_FOLDER,
                                LocalFileDatabase.normalizeFolderPath(defaultFolder)
                            )
                            TelegramAppConfiguration.save(
                                context,
                                cfg.copy(chunkSizeMb = cfg.chunkSizeMb.coerceIn(50, 1900))
                            )
                            cfg = TelegramAppConfiguration.load(context)
                            defaultFolder = db.getSetting(LocalFileDatabase.SETTING_DEFAULT_FOLDER, "")
                            onShowMessage("Saved default folder, chunk size (${cfg.chunkSizeMb} MB), and date pattern.")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save Storage & Chunk Rules")
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = ext.hairlineBorder)
                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "SAF Download Destination: $downloadTreeLabel",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.primary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { onPickDownloadFolder(false) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Choose SAF Folder")
                        }
                        OutlinedButton(
                            onClick = { onPickDownloadFolder(true) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("SD / USB OTG")
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = ext.hairlineBorder)
                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Thumbnail Cache Limit: ${thumbLimitMb.roundToInt()} MB (${thumbStats.fileCount} files · ${formatBytes(thumbStats.totalBytes)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurface
                    )
                    Slider(
                        value = thumbLimitMb,
                        onValueChange = { thumbLimitMb = it },
                        valueRange = 16f..1024f
                    )
                    Text(
                        text = "Viewer Preview Cache Limit: ${previewLimitMb.roundToInt()} MB (${cacheOverview.previews.fileCount} files · ${formatBytes(cacheOverview.previews.totalBytes)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurface
                    )
                    Slider(
                        value = previewLimitMb,
                        onValueChange = { previewLimitMb = it },
                        valueRange = 32f..2048f
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val tMb = thumbLimitMb.roundToInt().coerceIn(16, 2048)
                                val pMb = previewLimitMb.roundToInt().coerceIn(32, 2048)
                                ThumbnailCacheManager.setMaxLimitMb(context, db, tMb)
                                db.putSetting(LocalFileDatabase.SETTING_PREVIEW_CACHE_MAX_MB, pMb.toString())
                                thumbStats = ThumbnailCacheManager.stats(context, db)
                                cacheOverview = NexoraCacheManager.inspectCaches(context)
                                onShowMessage("Saved cache limits (Thumbnails $tMb MB, Previews $pMb MB).")
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Apply Cache Limits")
                        }
                        OutlinedButton(
                            onClick = {
                                val freed = NexoraCacheManager.clearAllCaches(context)
                                thumbStats = ThumbnailCacheManager.stats(context, db)
                                cacheOverview = NexoraCacheManager.inspectCaches(context)
                                onShowMessage("Cleared caches (${formatBytes(freed)} reclaimed).")
                            }
                        ) {
                            Text("Clear Caches")
                        }
                    }
                }
            }

            item {
                LocalStorageManagerCard(
                    snapshot = localStorageSnapshot,
                    onRefresh = {
                        localStorageSnapshot = LocalStorageInspector.inspect(context, db)
                        onShowMessage("Refreshed physical storage and SAF volume stats.")
                    },
                    onPickSafDirectory = onPickDownloadFolder,
                    onSetDownloadTarget = { entry ->
                        LocalStorageInspector.setAsDownloadTarget(db, entry.uri)
                        localStorageSnapshot = LocalStorageInspector.inspect(context, db)
                        onShowMessage("SAF download destination switched to ${entry.label}.")
                    },
                    onReleaseSafDirectory = { entry ->
                        LocalStorageInspector.releaseSafPermission(context, db, entry.uri)
                        localStorageSnapshot = LocalStorageInspector.inspect(context, db)
                        onShowMessage("Released persisted SAF permission for ${entry.label}.")
                    }
                )
            }
        }

        // ============================================================ 3. TRANSFERS
        if (showDomain(SettingsSection.TRANSFERS)) {
            item {
                NexoraCard {
                    NexoraSectionHeader(
                        title = "3. Transfers & WorkManager Constraints",
                        subtitle = "Concurrency ceiling, exponential auto-retry & background network/battery rules"
                    )

                    Text(
                        text = "Concurrent Active Workers: $transferConcurrency",
                        style = MaterialTheme.typography.titleSmall,
                        color = cs.primary
                    )
                    Text(
                        text = "Controls simultaneous WorkManager uploads/downloads via CloudTransferWorker gate (1–4).",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (1..4).forEach { count ->
                            val selected = transferConcurrency == count
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    transferConcurrency = count
                                    NexoraTransferEngine.setConcurrencyLimit(db, count)
                                    onShowMessage("Transfer concurrency set to $count worker(s).")
                                },
                                label = { Text("${count}x") }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    SettingsToggleRow(
                        title = "Auto-Retry Transient I/O Failures",
                        subtitle = "Automatically schedule WorkManager exponential backoff retries on transient network errors",
                        checked = autoRetryEnabled,
                        onCheckedChange = { enabled ->
                            autoRetryEnabled = enabled
                            NexoraTransferEngine.setAutoRetryEnabled(db, enabled)
                        }
                    )

                    if (autoRetryEnabled) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Initial Retry Backoff Interval",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(15L, 30L, 60L, 180L).forEach { sec ->
                                FilterChip(
                                    selected = retryIntervalSec == sec,
                                    onClick = {
                                        retryIntervalSec = sec
                                        NexoraTransferEngine.setRetryIntervalSeconds(db, sec)
                                    },
                                    label = { Text("${sec}s") }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = ext.hairlineBorder)
                    Spacer(modifier = Modifier.height(8.dp))

                    SettingsToggleRow(
                        title = "Wi-Fi Only Transfers",
                        subtitle = "Require UNMETERED network type for queued WorkManager jobs",
                        checked = wifiOnlyTransfers,
                        onCheckedChange = { enabled ->
                            wifiOnlyTransfers = enabled
                            NexoraTransferEngine.setWifiOnly(db, enabled)
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SettingsToggleRow(
                        title = "Require Charging",
                        subtitle = "Only run newly queued background transfers while device is charging",
                        checked = requireCharging,
                        onCheckedChange = { enabled ->
                            requireCharging = enabled
                            NexoraTransferEngine.setRequireCharging(db, enabled)
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SettingsToggleRow(
                        title = "Require Battery Not Low",
                        subtitle = "Defer newly queued background transfers when battery level is critically low",
                        checked = requireBatteryNotLow,
                        onCheckedChange = { enabled ->
                            requireBatteryNotLow = enabled
                            NexoraTransferEngine.setRequireBatteryNotLow(db, enabled)
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SettingsToggleRow(
                        title = "Transfer Completion Notifications",
                        subtitle = "Post system notifications when uploads/downloads succeed or fail",
                        checked = transferNotifications,
                        onCheckedChange = { enabled ->
                            transferNotifications = enabled
                            db.putSetting(LocalFileDatabase.SETTING_TRANSFER_NOTIFICATIONS, enabled.toString())
                        }
                    )
                }
            }
        }

        // ============================================================ 4. SECURITY
        if (showDomain(SettingsSection.SECURITY)) {
            item {
                NexoraCard {
                    NexoraSectionHeader(
                        title = "4. Security, Biometric Lock & Encryption",
                        subtitle = "BiometricPrompt lock, sensitive masking, Keystore secrets & encrypted backup"
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ext.cardSurfaceElevated,
                        border = BorderStroke(1.dp, ext.hairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = cs.primary, modifier = Modifier.size(22.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text("App Lock (BiometricPrompt)", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                                        Text(biometricCapability.statusText, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                                    }
                                }
                                Switch(
                                    checked = biometricLockEnabled,
                                    onCheckedChange = { wantEnable ->
                                        if (!wantEnable) {
                                            biometricLockEnabled = false
                                            db.putSetting(LocalFileDatabase.SETTING_BIOMETRIC_LOCK, "false")
                                            onShowMessage("Biometric app lock disabled.")
                                        } else if (!biometricCapability.isAvailable || activity == null) {
                                            onShowMessage("Cannot enable lock: ${biometricCapability.statusText}.")
                                        } else {
                                            BiometricLockHelper.authenticate(
                                                activity = activity,
                                                title = "Confirm Biometric Lock",
                                                subtitle = "Verify identity before enabling workspace lock",
                                                onLaunchLegacyCredential = { intent ->
                                                    legacyCredentialLauncher.launch(intent)
                                                },
                                                onSuccess = {
                                                    biometricLockEnabled = true
                                                    db.putSetting(LocalFileDatabase.SETTING_BIOMETRIC_LOCK, "true")
                                                    onShowMessage("Biometric app lock enabled.")
                                                },
                                                onFailure = { err ->
                                                    onShowMessage("Biometric verification failed: $err")
                                                }
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    SettingsToggleRow(
                        title = "Mask Sensitive Inputs by Default",
                        subtitle = "Hide API Hash, Custom DB Key, MTProto Secret & Proxy Passwords until explicitly revealed",
                        checked = maskSensitiveInputs,
                        onCheckedChange = { enabled ->
                            maskSensitiveInputs = enabled
                            db.putSetting(LocalFileDatabase.SETTING_MASK_SENSITIVE_INPUTS, enabled.toString())
                        }
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = ext.hairlineBorder)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.EnhancedEncryption, contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Database & Secret Encryption Posture", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "• SecretStore (API Hash, DB Key, Proxy Secrets): Android Keystore AES-256-GCM.\n" +
                            "• TDLib Database: Encrypted using user/Keystore 256-bit key in SetTdlibParameters.\n" +
                            "• Local Index SQLite (nexora_cloud.db): Uses standard Android SQLiteOpenHelper (SQLCipher native wrapper is NOT bundled in APK).",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "STANDARD" to "Android SQLite + Keystore (Active)",
                            "SQLCIPHER_PLANNED" to "SQLCipher Preference (Not Bundled)"
                        ).forEach { (modeKey, label) ->
                            FilterChip(
                                selected = sqliteEncryptionMode == modeKey,
                                onClick = {
                                    sqliteEncryptionMode = modeKey
                                    db.putSetting(LocalFileDatabase.SETTING_SQLITE_ENCRYPTION_MODE, modeKey)
                                    if (modeKey != "STANDARD") {
                                        onShowMessage("Preference noted; full SQLCipher requires adding net.zetetic:sqlcipher-android native dependency.")
                                    }
                                },
                                label = { Text(label) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    FilledTonalButton(
                        onClick = onOpenToolsBackup,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Encrypted .nexora Backup Manager (Tools)")
                    }
                }
            }
        }

        // ============================================================ 5. INTERFACE
        if (showDomain(SettingsSection.INTERFACE)) {
            item {
                NexoraCard(elevated = true) {
                    NexoraSectionHeader(
                        title = "5. Interface, Lavender Themes & Display Rules",
                        subtitle = "10 Lavender palettes · Night AMOLED · Transparent Glass · Wallpaper · Density · Sorting · Timezone"
                    )

                    Text("Lavender Color Palette", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LavenderPalettes.all.forEach { pair ->
                            val selected = pair.theme == themePrefs.themeName
                            val swatchColor = if (ext.isDark) pair.dark.primary else pair.light.primary
                            val containerColor = if (ext.isDark) pair.dark.primaryContainer else pair.light.primaryContainer
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onUpdateTheme(themePrefs.copy(themeName = pair.theme)) }
                                    .padding(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(containerColor)
                                        .border(
                                            width = if (selected) 3.dp else 1.dp,
                                            color = if (selected) swatchColor else ext.hairlineBorder,
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(swatchColor),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) {
                                            Icon(
                                                Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = if (ext.isDark) pair.dark.onPrimary else pair.light.onPrimary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = pair.theme.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) cs.primary else cs.onSurfaceVariant,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text("Theme Style Mode", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppStyle.entries.forEach { style ->
                            val selected = style == themePrefs.appStyle
                            Surface(
                                onClick = { onUpdateTheme(themePrefs.copy(appStyle = style)) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) cs.primaryContainer else ext.cardSurfaceElevated,
                                border = BorderStroke(1.dp, if (selected) cs.primary else ext.hairlineBorder)
                            ) {
                                Text(
                                    text = style.label,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) cs.onPrimaryContainer else cs.onSurface
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = ext.hairlineBorder)
                    Spacer(modifier = Modifier.height(14.dp))

                    Text("Custom Gallery Background Theme", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (themePrefs.hasWallpaper) {
                            "Custom gallery background active. Adjust opacity, blur, dim, and contrast below."
                        } else {
                            "Pick any photo from your gallery to turn the entire app into a frosted glass canvas."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onPickGalleryWallpaper,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pick from Gallery")
                        }
                        if (themePrefs.hasWallpaper) {
                            OutlinedButton(onClick = onClearGalleryWallpaper) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Remove")
                            }
                        }
                    }

                    if (themePrefs.isGlassActive) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Card Opacity: ${(themePrefs.surfaceAlpha * 100).roundToInt()}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurface
                        )
                        Slider(
                            value = themePrefs.surfaceAlpha,
                            onValueChange = { onUpdateTheme(themePrefs.copy(surfaceAlpha = it)) },
                            valueRange = 0.15f..0.95f
                        )

                        if (themePrefs.hasWallpaper) {
                            Text(
                                text = "Backdrop Blur: ${themePrefs.backdropBlurDp.roundToInt()} dp (Android 12+)",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurface
                            )
                            Slider(
                                value = themePrefs.backdropBlurDp,
                                onValueChange = { onUpdateTheme(themePrefs.copy(backdropBlurDp = it)) },
                                valueRange = 0f..32f
                            )

                            Text(
                                text = "Backdrop Dim Overlay: ${(themePrefs.backdropDimAlpha * 100).roundToInt()}%",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurface
                            )
                            Slider(
                                value = themePrefs.backdropDimAlpha,
                                onValueChange = { onUpdateTheme(themePrefs.copy(backdropDimAlpha = it)) },
                                valueRange = 0f..0.85f
                            )

                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Wallpaper Scaling", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                WallpaperScale.entries.forEach { mode ->
                                    val selected = mode == themePrefs.wallpaperScale
                                    FilledTonalButton(
                                        onClick = { onUpdateTheme(themePrefs.copy(wallpaperScale = mode)) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = if (selected) "✓ ${mode.label}" else mode.label,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Text & Glass Contrast", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ContrastMode.entries.forEach { mode ->
                                    val selected = mode == themePrefs.contrastMode
                                    Surface(
                                        onClick = { onUpdateTheme(themePrefs.copy(contrastMode = mode)) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) cs.primaryContainer else ext.cardSurfaceElevated,
                                        border = BorderStroke(1.dp, if (selected) cs.primary else ext.hairlineBorder)
                                    ) {
                                        Text(
                                            text = mode.label,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) cs.onPrimaryContainer else cs.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = ext.hairlineBorder)
                    Spacer(modifier = Modifier.height(12.dp))

                    Text("Gallery Grid Density", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "COMFORTABLE" to "Comfortable (2 cols)",
                            "STANDARD" to "Standard (3 cols)",
                            "COMPACT" to "Compact (4 cols)"
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = gridDensity == key,
                                onClick = {
                                    gridDensity = key
                                    db.putSetting(LocalFileDatabase.SETTING_GRID_DENSITY, key)
                                    onPreferencesChanged()
                                },
                                label = { Text(label) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Default Drive Sort Order", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DriveSortField.entries.forEach { field ->
                            FilterChip(
                                selected = defaultSortField == field,
                                onClick = {
                                    defaultSortField = field
                                    db.putSetting(LocalFileDatabase.SETTING_DEFAULT_SORT_FIELD, field.name)
                                    onPreferencesChanged()
                                },
                                label = { Text(field.label) }
                            )
                        }
                        FilterChip(
                            selected = defaultSortAsc,
                            onClick = {
                                val next = !defaultSortAsc
                                defaultSortAsc = next
                                db.putSetting(LocalFileDatabase.SETTING_DEFAULT_SORT_ASC, next.toString())
                                onPreferencesChanged()
                            },
                            label = { Text(if (defaultSortAsc) "Ascending ↑" else "Descending ↓") }
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Date Format & Timezone", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Preview: ${db.formatConfiguredTimestamp(System.currentTimeMillis())} ($timezoneId)",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "yyyy-MM-dd HH:mm",
                            "dd MMM yyyy · HH:mm",
                            "dd/MM/yyyy HH:mm"
                        ).forEach { fmt ->
                            FilterChip(
                                selected = dateFormatPattern == fmt,
                                onClick = {
                                    dateFormatPattern = fmt
                                    db.putSetting(LocalFileDatabase.SETTING_DATE_FORMAT, fmt)
                                    onPreferencesChanged()
                                },
                                label = { Text(fmt) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "Asia/Jakarta" to "WIB (Asia/Jakarta)",
                            "Asia/Makassar" to "WITA (Asia/Makassar)",
                            "Asia/Jayapura" to "WIT (Asia/Jayapura)",
                            "UTC" to "UTC",
                            "DEVICE_LOCAL" to "Device Local"
                        ).forEach { (tzKey, label) ->
                            FilterChip(
                                selected = timezoneId == tzKey,
                                onClick = {
                                    timezoneId = tzKey
                                    db.putSetting(LocalFileDatabase.SETTING_TIMEZONE_ID, tzKey)
                                    onPreferencesChanged()
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }

        // ============================================================ 6. MAINTENANCE & CONFIG JSON
        if (showDomain(SettingsSection.MAINTENANCE)) {
            item {
                NexoraCard {
                    NexoraSectionHeader(
                        title = "6. Maintenance, Diagnostics & Config Portability",
                        subtitle = "SQLite index statistics, cache cleanup, rebuild index, JSON portability & reset"
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ext.cardSurfaceElevated,
                        border = BorderStroke(1.dp, ext.hairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "SQLite Database Footprint: ${formatBytes(maintenanceStats.dbSizeBytes)}",
                                style = MaterialTheme.typography.titleSmall,
                                color = cs.primary
                            )
                            Text(
                                text = "Sources: ${maintenanceStats.sourcesCount} · Folders: ${maintenanceStats.foldersCount} · Files: ${maintenanceStats.filesCount} · Favorites: ${maintenanceStats.favoritesCount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                            Text(
                                text = "Labels: ${maintenanceStats.labelsCount} · Transfers: ${maintenanceStats.transfersCount} · Activity Rows: ${maintenanceStats.activitiesCount} · Settings: ${maintenanceStats.settingsCount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                            Text(
                                text = "Disk Caches Total: ${formatBytes(cacheOverview.totalBytes)} (${cacheOverview.totalFiles} cached files)",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                scope.launch {
                                    val reindexed = withContext(Dispatchers.IO) { db.rebuildLocalIndex() }
                                    maintenanceStats = db.getMaintenanceStats()
                                    onPreferencesChanged()
                                    onShowMessage("Rebuilt local SQLite index ($reindexed file rows verified & compacted).")
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Rebuild Index")
                        }
                        FilledTonalButton(
                            onClick = {
                                val freed = NexoraCacheManager.clearAllCaches(context)
                                cacheOverview = NexoraCacheManager.inspectCaches(context)
                                thumbStats = ThumbnailCacheManager.stats(context, db)
                                onShowMessage("Cleared all caches (${formatBytes(freed)} freed).")
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Clean Caches")
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = ext.hairlineBorder)
                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Configuration JSON Portability (NEXORA CLOUD · DEV BAGJA / KRUZENLAB)",
                        style = MaterialTheme.typography.titleSmall,
                        color = cs.onSurface
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = includeSecretsOnExport,
                            onCheckedChange = { includeSecretsOnExport = it }
                        )
                        Text("Include API Hash, Proxy Secrets & Custom DB Key in JSON export", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                val json = TelegramAppConfiguration.exportJson(context, includeSecretsOnExport)
                                clipboard.setText(AnnotatedString(json))
                                onShowMessage("Copied configuration JSON to clipboard.")
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Export JSON")
                        }
                        FilledTonalButton(
                            onClick = { showImportDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Import JSON")
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { showResetDialog = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = cs.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reset Settings to Defaults")
                    }
                }
            }
        }
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text("Log out of Telegram?") },
            text = {
                Text("This signs out the active TDLib session on this device. Indexed local metadata stays in SQLite until cleared.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutDialog = false
                        onLogoutTelegram()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = cs.error)
                ) { Text("Log Out") }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Reset App Settings?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Restores theme, sort, density, timezone, transfer rules, and security lock preferences to factory defaults.")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = resetTdlibParamsToo,
                            onCheckedChange = { resetTdlibParamsToo = it }
                        )
                        Text("Also clear custom Telegram API ID / Hash / TDLib parameters", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        db.resetAppSettingsToDefaults()
                        if (resetTdlibParamsToo) {
                            TelegramAppConfiguration.reset(context)
                            cfg = TelegramAppConfiguration.load(context)
                        }
                        biometricLockEnabled = false
                        maskSensitiveInputs = true
                        wifiOnlyTransfers = false
                        requireCharging = false
                        requireBatteryNotLow = false
                        autoRetryEnabled = true
                        retryIntervalSec = 30L
                        transferConcurrency = 2
                        gridDensity = "STANDARD"
                        defaultSortField = DriveSortField.DATE
                        defaultSortAsc = false
                        timezoneId = "Asia/Jakarta"
                        dateFormatPattern = "yyyy-MM-dd HH:mm"
                        defaultFolder = ""
                        autoOrganizeByDate = false
                        maintenanceStats = db.getMaintenanceStats()
                        showResetDialog = false
                        onPreferencesChanged()
                        onShowMessage("Settings restored to defaults.")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = cs.error)
                ) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import Configuration JSON") },
            text = {
                OutlinedTextField(
                    value = importJsonText,
                    onValueChange = { importJsonText = it },
                    label = { Text("Paste JSON") },
                    minLines = 5,
                    maxLines = 10,
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    runCatching {
                        TelegramAppConfiguration.importJson(context, importJsonText)
                    }.onSuccess { imported ->
                        cfg = imported
                        proxy = TelegramAppConfiguration.loadProxy(context)
                        importJsonText = ""
                        showImportDialog = false
                        onShowMessage("Imported custom configuration.")
                    }.onFailure { err ->
                        onShowMessage("Invalid JSON: ${err.message}")
                    }
                }) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun CustomCodeField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    secret: Boolean = false,
    monospace: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    var revealed by remember(secret) { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label, maxLines = 1) },
        placeholder = { Text(placeholder) },
        singleLine = true,
        textStyle = if (monospace) TextStyle(fontFamily = FontFamily.Monospace) else MaterialTheme.typography.bodyMedium,
        visualTransformation = if (secret && !revealed) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (secret && keyboardType == KeyboardType.Text) KeyboardType.Password else keyboardType
        ),
        trailingIcon = if (secret) {
            {
                IconButton(onClick = { revealed = !revealed }) {
                    Icon(
                        imageVector = if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (revealed) "Hide" else "Reveal"
                    )
                }
            }
        } else null
    )
}
