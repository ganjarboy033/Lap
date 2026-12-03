package com.kruzenlab.nexoracloud.ui.telegram

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.kruzenlab.nexoracloud.tdlib.TdAuthState
import com.kruzenlab.nexoracloud.tdlib.TelegramAuthViewModel
import com.kruzenlab.nexoracloud.ui.components.NexoraCard
import com.kruzenlab.nexoracloud.ui.components.NexoraSectionHeader
import com.kruzenlab.nexoracloud.ui.theme.LocalNexoraColors

@Composable
fun TelegramAuthScreen(
    viewModel: TelegramAuthViewModel,
    onBack: () -> Unit,
    onOpenExplorer: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalNexoraColors.current
    val clipboard = LocalClipboardManager.current
    val authState by viewModel.authState.collectAsState()
    val ui by viewModel.ui.collectAsState()

    val initialCfg = remember { viewModel.currentConfig() }
    var apiId by remember { mutableStateOf(initialCfg.apiId) }
    var apiHash by remember { mutableStateOf(initialCfg.apiHash) }
    var dbKey by remember { mutableStateOf(initialCfg.customDbKeyHexOrPhrase) }
    var useTestDc by remember { mutableStateOf(initialCfg.useTestDc) }
    var revealHash by remember { mutableStateOf(false) }
    var showCredEditor by remember {
        mutableStateOf(authState is TdAuthState.MissingCredentials || initialCfg.apiId.isBlank())
    }

    var countryCode by remember { mutableStateOf("62") }
    var phoneNumber by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var revealPassword by remember { mutableStateOf(false) }
    var firstName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var emailCode by remember { mutableStateOf("") }
    var confirmLogout by remember { mutableStateOf(false) }

    LaunchedEffect(authState) {
        if (authState is TdAuthState.Ready) {
            viewModel.loadStorageTarget()
        }
        if (authState is TdAuthState.MissingCredentials) {
            showCredEditor = true
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header bar
        Surface(
            color = ext.navBarSurface,
            border = BorderStroke(1.dp, ext.hairlineBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Telegram TDLib Auth",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface
                    )
                    Text(
                        text = "Direct user account session · No proxy backend",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Live Status & Notices
            item {
                NexoraCard(elevated = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "TDLIB SESSION STATUS",
                                style = MaterialTheme.typography.labelMedium,
                                color = cs.primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = describeAuthStateHeadline(authState),
                                style = MaterialTheme.typography.titleMedium,
                                color = cs.onSurface
                            )
                            Text(
                                text = if (ui.nativeLinked) {
                                    "Native TDLib runtime detected"
                                } else {
                                    "Native TDLib binary not yet linked in build"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (ui.nativeLinked) cs.primary else cs.error
                            )
                        }
                        if (ui.busy) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                        } else {
                            FilledTonalButton(onClick = { viewModel.startOrRetry() }) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Refresh")
                            }
                        }
                    }

                    if (ui.error.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = cs.errorContainer
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = cs.onErrorContainer)
                                Text(
                                    text = ui.error,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onErrorContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { viewModel.clearError() }) {
                                    Text("Dismiss")
                                }
                            }
                        }
                    }

                    if (ui.notice.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = cs.primaryContainer.copy(alpha = 0.7f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = cs.onPrimaryContainer)
                                Text(
                                    text = ui.notice,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onPrimaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // Custom API ID & API Hash Card (always user-customizable)
            item {
                NexoraCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showCredEditor = !showCredEditor },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, tint = cs.primary)
                            Column {
                                Text(
                                    text = "Custom API ID, API Hash & DB Key",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = cs.onSurface
                                )
                                Text(
                                    text = if (apiId.isBlank()) "Not configured yet · Required for TDLib"
                                    else "API ID $apiId · ${if (useTestDc) "Test DC" else "Production DC"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            imageVector = if (showCredEditor) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Toggle Credentials"
                        )
                    }

                    if (showCredEditor) {
                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = ext.hairlineBorder)
                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = apiId,
                            onValueChange = { apiId = it.filter(Char::isDigit).take(12) },
                            label = { Text("Telegram API ID (my.telegram.org)") },
                            placeholder = { Text("Numeric API ID") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = TextStyle(fontFamily = FontFamily.Monospace),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = apiHash,
                            onValueChange = { apiHash = it.trim().take(32) },
                            label = { Text("Telegram API Hash (32-hex)") },
                            placeholder = { Text("32 hexadecimal characters") },
                            visualTransformation = if (revealHash) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { revealHash = !revealHash }) {
                                    Icon(
                                        imageVector = if (revealHash) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = null
                                    )
                                }
                            },
                            textStyle = TextStyle(fontFamily = FontFamily.Monospace),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = dbKey,
                            onValueChange = { dbKey = it },
                            label = { Text("Custom TDLib DB Encryption Key / Passphrase (optional)") },
                            placeholder = { Text("Blank = automatic Keystore 256-bit key") },
                            textStyle = TextStyle(fontFamily = FontFamily.Monospace),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Use Telegram Test DC", style = MaterialTheme.typography.bodyMedium, color = cs.onSurface)
                            Switch(checked = useTestDc, onCheckedChange = { useTestDc = it })
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { viewModel.saveCustomCredentials(apiId, apiHash, dbKey, useTestDc) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save Credentials & Initialize TDLib")
                        }
                    }
                }
            }

            // State-Specific Interactive Auth Panels
            item {
                when (val s = authState) {
                    is TdAuthState.NativeUnavailable -> {
                        NexoraCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = cs.error)
                                Text(
                                    text = "TDLib Native Binary Not Linked",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = cs.error
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = s.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurface
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Place your prebuilt libtd AAR/JAR in app/libs/ and native libtdjni.so binaries under app/src/main/jniLibs/<abi>/. Meanwhile, local SQLite catalogs, SAF uploads, and Multi-Storage management remain available.",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { viewModel.startOrRetry() },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Re-check TDLib")
                                }
                                FilledTonalButton(
                                    onClick = onOpenExplorer,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Open Explorer")
                                }
                            }
                        }
                    }

                    is TdAuthState.MissingCredentials -> {
                        NexoraCard {
                            NexoraSectionHeader(
                                title = "Credentials Required",
                                subtitle = "Save your custom API ID & 32-char API Hash above to start TDLib."
                            )
                            Text(
                                text = "NEXORA CLOUD connects directly to Telegram without third-party token servers. Create an app at my.telegram.org/apps and enter your own API ID & API Hash above.",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }

                    is TdAuthState.Idle, is TdAuthState.Starting, is TdAuthState.LoggingOut -> {
                        NexoraCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                Text(
                                    text = if (s is TdAuthState.LoggingOut) "Closing Telegram session safely…"
                                    else "Initializing TDLib session…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(onClick = { viewModel.startOrRetry() }) {
                                Text("Start / Retry Session")
                            }
                        }
                    }

                    is TdAuthState.Failed -> {
                        NexoraCard {
                            NexoraSectionHeader(
                                title = "TDLib Session Error",
                                subtitle = s.message
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { viewModel.startOrRetry() },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Retry")
                                }
                                OutlinedButton(
                                    onClick = { viewModel.leaveQrOrChangePhone() },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Reset Session")
                                }
                            }
                        }
                    }

                    is TdAuthState.WaitPhone -> {
                        NexoraCard {
                            NexoraSectionHeader(
                                title = "Sign in with Telegram Phone",
                                subtitle = "Enter your country code and mobile number"
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = countryCode,
                                    onValueChange = { countryCode = it.filter(Char::isDigit).take(4) },
                                    label = { Text("Code") },
                                    prefix = { Text("+") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.width(108.dp)
                                )
                                OutlinedTextField(
                                    value = phoneNumber,
                                    onValueChange = { phoneNumber = it.filter(Char::isDigit).take(15) },
                                    label = { Text("Phone Number") },
                                    placeholder = { Text("81234567890") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { viewModel.submitPhone(countryCode, phoneNumber) },
                                enabled = !ui.busy && countryCode.isNotBlank() && phoneNumber.length >= 4,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Send Verification Code")
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { viewModel.requestQr() },
                                enabled = !ui.busy,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Log in via QR Code Instead")
                            }
                        }
                    }

                    is TdAuthState.WaitCode -> {
                        NexoraCard {
                            NexoraSectionHeader(
                                title = "Enter Verification Code",
                                subtitle = "Delivered via ${s.delivery} to ${s.phone.ifBlank { "your account" }}"
                            )
                            OutlinedTextField(
                                value = otpCode,
                                onValueChange = { otpCode = it.filter(Char::isDigit).take(8) },
                                label = { Text("OTP Code") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                textStyle = TextStyle(fontFamily = FontFamily.Monospace),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { viewModel.submitCode(otpCode) },
                                enabled = !ui.busy && otpCode.isNotBlank(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Verify Code")
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { viewModel.resendCode() },
                                    enabled = !ui.busy,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Resend Code")
                                }
                                TextButton(
                                    onClick = { viewModel.leaveQrOrChangePhone() },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Change Phone")
                                }
                            }
                        }
                    }

                    is TdAuthState.WaitPassword -> {
                        NexoraCard {
                            NexoraSectionHeader(
                                title = "Two-Step Verification (2FA)",
                                subtitle = if (s.hint.isNotBlank()) "Password hint: ${s.hint}" else "Enter your Telegram cloud password"
                            )
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text("Cloud Password") },
                                visualTransformation = if (revealPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { revealPassword = !revealPassword }) {
                                        Icon(
                                            imageVector = if (revealPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = null
                                        )
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { viewModel.submitPassword(password) },
                                enabled = !ui.busy && password.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Verify Cloud Password")
                            }
                        }
                    }

                    is TdAuthState.WaitQr -> {
                        val qrBitmap = remember(s.link) { generateQrBitmap(s.link, 560) }
                        NexoraCard {
                            NexoraSectionHeader(
                                title = "Scan QR Code with Telegram",
                                subtitle = "Open Telegram → Settings → Devices → Link Desktop Device"
                            )
                            if (qrBitmap != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(230.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(Color.White)
                                            .padding(12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Image(
                                            bitmap = qrBitmap.asImageBitmap(),
                                            contentDescription = "Telegram Login QR Code",
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                            Text(
                                text = s.link,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = cs.onSurfaceVariant,
                                maxLines = 2
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { clipboard.setText(AnnotatedString(s.link)) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Copy Link")
                                }
                                FilledTonalButton(
                                    onClick = { viewModel.leaveQrOrChangePhone() },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Use Phone")
                                }
                            }
                        }
                    }

                    is TdAuthState.WaitRegistration -> {
                        NexoraCard {
                            NexoraSectionHeader(
                                title = "Complete Telegram Registration",
                                subtitle = "Enter your display name"
                            )
                            if (s.terms.isNotBlank()) {
                                Text(
                                    text = s.terms,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                            OutlinedTextField(
                                value = firstName,
                                onValueChange = { firstName = it },
                                label = { Text("First Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = lastName,
                                onValueChange = { lastName = it },
                                label = { Text("Last Name (optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { viewModel.submitRegistration(firstName, lastName) },
                                enabled = !ui.busy && firstName.isNotBlank(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Register Account")
                            }
                        }
                    }

                    is TdAuthState.WaitEmailAddress -> {
                        NexoraCard {
                            NexoraSectionHeader(
                                title = "Verify Recovery Email",
                                subtitle = "Telegram requires an email address for login verification"
                            )
                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it },
                                label = { Text("Email Address") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { viewModel.submitEmail(email) },
                                enabled = !ui.busy && email.contains("@"),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Send Email Code")
                            }
                        }
                    }

                    is TdAuthState.WaitEmailCode -> {
                        NexoraCard {
                            NexoraSectionHeader(
                                title = "Enter Email Verification Code",
                                subtitle = "Check your inbox for the code from Telegram"
                            )
                            OutlinedTextField(
                                value = emailCode,
                                onValueChange = { emailCode = it },
                                label = { Text("Email Code") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { viewModel.submitEmailCode(emailCode) },
                                enabled = !ui.busy && emailCode.isNotBlank(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Verify Email Code")
                            }
                        }
                    }

                    is TdAuthState.Ready -> {
                        NexoraCard(elevated = true) {
                            NexoraSectionHeader(
                                title = "Connected: ${s.displayName.ifBlank { "Telegram Account" }}",
                                subtitle = "TDLib AuthorizationStateReady"
                            )
                            ui.storageTarget?.let { target ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = cs.secondaryContainer.copy(alpha = 0.7f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Rounded.Storage, contentDescription = null, tint = cs.onSecondaryContainer)
                                        Column {
                                            Text(
                                                text = "Active Storage: ${target.title}",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = cs.onSecondaryContainer
                                            )
                                            Text(
                                                text = "chatId: ${target.chatId} · ${if (target.canPost) "Writable" else "Read Only"}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = FontFamily.Monospace,
                                                color = cs.onSecondaryContainer.copy(alpha = 0.8f)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                            }

                            Button(
                                onClick = onOpenExplorer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Forum, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Open Telegram Chat & Multi-Storage Explorer")
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { confirmLogout = true },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = cs.error),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Log Out from Telegram")
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Log Out from Telegram?") },
            text = {
                Text("This closes the active TDLib session on this device. Your uploaded files and messages inside Telegram chats remain safe on Telegram servers.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmLogout = false
                        viewModel.logOut()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = cs.error)
                ) {
                    Text("Log Out")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) { Text("Cancel") }
            }
        )
    }
}

private fun describeAuthStateHeadline(state: TdAuthState): String = when (state) {
    is TdAuthState.Idle -> "Idle"
    is TdAuthState.Starting -> "Starting TDLib…"
    is TdAuthState.NativeUnavailable -> "Native Library Missing"
    is TdAuthState.MissingCredentials -> "API ID / Hash Required"
    is TdAuthState.WaitPhone -> "Waiting for Phone Number"
    is TdAuthState.WaitCode -> "Waiting for Verification Code"
    is TdAuthState.WaitPassword -> "Waiting for 2FA Password"
    is TdAuthState.WaitRegistration -> "Waiting for Registration"
    is TdAuthState.WaitQr -> "Waiting for QR Confirmation"
    is TdAuthState.WaitEmailAddress -> "Waiting for Email Address"
    is TdAuthState.WaitEmailCode -> "Waiting for Email Code"
    is TdAuthState.Ready -> "Authenticated (${state.displayName.ifBlank { "Telegram User" }})"
    is TdAuthState.LoggingOut -> "Logging Out…"
    is TdAuthState.Failed -> "Session Error"
}

private fun generateQrBitmap(content: String, sizePx: Int): Bitmap? = runCatching {
    val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.RGB_565)
    for (x in 0 until sizePx) {
        for (y in 0 until sizePx) {
            bmp.setPixel(x, y, if (matrix[x, y]) AndroidColor.BLACK else AndroidColor.WHITE)
        }
    }
    bmp
}.getOrNull()
