package com.onemail.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.MarkEmailUnread
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onemail.app.data.model.EmailProviderType
import com.onemail.app.data.model.ProviderPresets
import com.onemail.app.data.model.TlsMode
import com.onemail.app.data.model.UserPreferences
import com.onemail.app.ui.components.OneMailLogo
import com.onemail.app.ui.theme.LocalOneMailColors
import com.onemail.app.ui.theme.OneMailTheme
import com.onemail.app.ui.theme.isEffectiveDarkTheme
import com.onemail.app.ui.viewmodel.AddAccountUiState
import com.onemail.app.ui.viewmodel.AddAccountViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAccountScreen(
    isOnboarding: Boolean,
    onBack: (() -> Unit)?,
    onAccountConnected: () -> Unit,
    viewModel: AddAccountViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val tokens = LocalOneMailColors.current

    val oauthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.handleOAuthActivityResult(result.data)
    }

    LaunchedEffect(state.connectedSuccess) {
        if (state.connectedSuccess) {
            viewModel.resetSuccess()
            onAccountConnected()
        }
    }

    Scaffold(
        containerColor = tokens.outerBg,
        bottomBar = {
            if (!isOnboarding || state.selectedImapProvider != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(tokens.outerBg)
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (state.selectedImapProvider != null) viewModel.backToProviderPicker()
                            else onBack?.invoke()
                        },
                        shape = androidx.compose.foundation.shape.CircleShape,
                        border = BorderStroke(1.dp, tokens.sheetBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.selectedImapProvider != null) "Back to Providers" else "Back")
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(bottom = padding.calculateBottomPadding())
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OneMailLogo(
                    isDarkTheme = isEffectiveDarkTheme(UserPreferences()),
                    size = 52.dp,
                    cornerRadius = 16.dp
                )
                Column {
                    Text(
                        text = if (isOnboarding) "Welcome to One Mail" else "One Mail",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = state.selectedImapProvider?.displayName ?: "Connect any email provider securely",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textMuted
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                shape = RoundedCornerShape(28.dp),
                color = tokens.sheetBg,
                border = BorderStroke(1.dp, tokens.sheetBorder)
            ) {
                AnimatedContent(
                    targetState = state.selectedImapProvider,
                    label = "add_account_step",
                    modifier = Modifier.fillMaxSize()
                ) { imapProvider ->
                    if (imapProvider == null) {
                        ProviderPickerContent(
                            isOnboarding = isOnboarding,
                            isConnecting = state.isConnecting,
                            errorMessage = state.errorMessage,
                            isGoogleConfigured = viewModel.isOAuthConfigured(EmailProviderType.GMAIL),
                            isMicrosoftConfigured = viewModel.isOAuthConfigured(EmailProviderType.OUTLOOK),
                            onSelectGoogle = {
                                viewModel.prepareOAuthIntent(EmailProviderType.GMAIL)
                                    .onSuccess { intent -> oauthLauncher.launch(intent) }
                            },
                            onSelectMicrosoft = {
                                viewModel.prepareOAuthIntent(EmailProviderType.OUTLOOK)
                                    .onSuccess { intent -> oauthLauncher.launch(intent) }
                            },
                            onSelectImap = { provider -> viewModel.openImapPreset(provider) }
                        )
                    } else {
                        ImapConfigForm(
                            provider = imapProvider,
                            state = state,
                            onApplyZohoRegion = viewModel::applyZohoRegion,
                            onDisplayNameChange = viewModel::updateDisplayName,
                            onEmailChange = viewModel::updateEmail,
                            onUsernameChange = viewModel::updateUsername,
                            onPasswordChange = viewModel::updatePassword,
                            onImapHostChange = viewModel::updateImapHost,
                            onImapPortChange = viewModel::updateImapPort,
                            onImapTlsChange = viewModel::updateImapTls,
                            onSmtpHostChange = viewModel::updateSmtpHost,
                            onSmtpPortChange = viewModel::updateSmtpPort,
                            onSmtpTlsChange = viewModel::updateSmtpTls,
                            onTestConnection = viewModel::testConnection,
                            onSaveAccount = viewModel::saveImapAccount
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderPickerContent(
    isOnboarding: Boolean,
    isConnecting: Boolean,
    errorMessage: String?,
    isGoogleConfigured: Boolean,
    isMicrosoftConfigured: Boolean,
    onSelectGoogle: () -> Unit,
    onSelectMicrosoft: () -> Unit,
    onSelectImap: (EmailProviderType) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {

        if (!errorMessage.isNullOrBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }

        if (isConnecting) {
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                        Text("Completing sign-in and syncing Inbox...", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        item {
            ProviderActionCard(
                title = "Continue with Google",
                subtitle = if (isGoogleConfigured) "Gmail OAuth 2.0 via Chrome Custom Tabs"
                else "Set GOOGLE_CLIENT_ID in local.properties (see README)",
                accent = Color(0xFFEA4335),
                badgeText = "G",
                onClick = onSelectGoogle
            )
        }
        item {
            ProviderActionCard(
                title = "Continue with Microsoft",
                subtitle = if (isMicrosoftConfigured) "Outlook, Hotmail & Microsoft 365 Graph API"
                else "Set MICROSOFT_CLIENT_ID in local.properties (see README)",
                accent = Color(0xFF0078D4),
                badgeText = "M",
                onClick = onSelectMicrosoft
            )
        }
        item {
            ProviderActionCard(
                title = "Apple iCloud Mail",
                subtitle = "imap.mail.me.com • App-Specific Password",
                accent = Color(0xFF0A84FF),
                badgeText = "iC",
                onClick = { onSelectImap(EmailProviderType.ICLOUD) }
            )
        }
        item {
            ProviderActionCard(
                title = "Yahoo Mail",
                subtitle = "imap.mail.yahoo.com • App Password",
                accent = Color(0xFF6001D2),
                badgeText = "Y!",
                onClick = { onSelectImap(EmailProviderType.YAHOO) }
            )
        }
        item {
            ProviderActionCard(
                title = "Zoho Mail",
                subtitle = "imap.zoho.com / .in / .eu • IMAP & SMTP",
                accent = Color(0xFFD93829),
                badgeText = "Z",
                onClick = { onSelectImap(EmailProviderType.ZOHO) }
            )
        }
        item {
            ProviderActionCard(
                title = "Other IMAP / SMTP",
                subtitle = "Custom domain, Fastmail, cPanel, Hostinger",
                accent = Color(0xFF52525B),
                badgeText = "@",
                onClick = { onSelectImap(EmailProviderType.CUSTOM) }
            )
        }
    }
}

@Composable
private fun ProviderActionCard(
    title: String,
    subtitle: String,
    accent: Color,
    badgeText: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badgeText,
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ImapConfigForm(
    provider: EmailProviderType,
    state: AddAccountUiState,
    onApplyZohoRegion: (String, String) -> Unit,
    onDisplayNameChange: (String) -> Unit,
    onEmailChange: (String) -> Unit,
    onUsernameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onImapHostChange: (String) -> Unit,
    onImapPortChange: (String) -> Unit,
    onImapTlsChange: (TlsMode) -> Unit,
    onSmtpHostChange: (String) -> Unit,
    onSmtpPortChange: (String) -> Unit,
    onSmtpTlsChange: (TlsMode) -> Unit,
    onTestConnection: () -> Unit,
    onSaveAccount: () -> Unit
) {
    val preset = remember(provider) { ProviderPresets.forProvider(provider) }
    val context = LocalContext.current
    var showPassword by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Inline App-Specific Password / Setup Guide
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = preset.helperTitle,
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = preset.helperNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (preset.helperUrl.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Open ${preset.helperUrl} ->",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.clickable {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(preset.helperUrl)))
                                }
                            }
                        )
                    }
                }
            }
        }

        if (preset.regions.isNotEmpty()) {
            item {
                Text("Zoho Server Region", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    preset.regions.forEach { region ->
                        FilterChip(
                            selected = state.imapHost == region.imapHost,
                            onClick = { onApplyZohoRegion(region.imapHost, region.smtpHost) },
                            label = { Text(region.label) }
                        )
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = state.displayName,
                onValueChange = onDisplayNameChange,
                label = { Text("Display Name (optional)") },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            OutlinedTextField(
                value = state.email,
                onValueChange = onEmailChange,
                label = { Text("Email Address") },
                leadingIcon = { Icon(Icons.Outlined.Mail, null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            OutlinedTextField(
                value = state.username,
                onValueChange = onUsernameChange,
                label = { Text("IMAP / SMTP Username") },
                leadingIcon = { Icon(Icons.Rounded.AlternateEmail, null) },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            OutlinedTextField(
                value = state.password,
                onValueChange = onPasswordChange,
                label = {
                    Text(
                        if (provider == EmailProviderType.ICLOUD || provider == EmailProviderType.YAHOO)
                            "App-Specific Password" else "Password / App Password"
                    )
                },
                leadingIcon = { Icon(Icons.Outlined.Lock, null) },
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = "Toggle password"
                        )
                    }
                },
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        // IMAP Server Settings
        item {
            Text("Incoming IMAP Server", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = state.imapHost,
                    onValueChange = onImapHostChange,
                    label = { Text("IMAP Host") },
                    leadingIcon = { Icon(Icons.Rounded.Dns, null) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.weight(2f)
                )
                OutlinedTextField(
                    value = state.imapPort,
                    onValueChange = onImapPortChange,
                    label = { Text("Port") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TlsMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.imapTls == mode,
                        onClick = { onImapTlsChange(mode) },
                        label = { Text(mode.label) }
                    )
                }
            }
        }

        // SMTP Server Settings
        item {
            Text("Outgoing SMTP Server", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = state.smtpHost,
                    onValueChange = onSmtpHostChange,
                    label = { Text("SMTP Host") },
                    leadingIcon = { Icon(Icons.Rounded.Dns, null) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.weight(2f)
                )
                OutlinedTextField(
                    value = state.smtpPort,
                    onValueChange = onSmtpPortChange,
                    label = { Text("Port") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TlsMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.smtpTls == mode,
                        onClick = { onSmtpTlsChange(mode) },
                        label = { Text(mode.label) }
                    )
                }
            }
        }

        if (!state.errorMessage.isNullOrBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = state.errorMessage,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        if (state.connectionTestedOk) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF16A34A).copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF16A34A))
                        Text(
                            text = "IMAP & SMTP connection verified!",
                            color = Color(0xFF15803D),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onTestConnection,
                    enabled = !state.isTestingConnection && !state.isConnecting,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                ) {
                    if (state.isTestingConnection) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.CloudDone, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Test Connection")
                    }
                }

                Button(
                    onClick = onSaveAccount,
                    enabled = !state.isConnecting && !state.isTestingConnection,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                ) {
                    if (state.isConnecting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text("Connect & Save")
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OnboardingPreview() {
    OneMailTheme(UserPreferences()) {
        ProviderPickerContent(
            isOnboarding = true,
            isConnecting = false,
            errorMessage = null,
            isGoogleConfigured = true,
            isMicrosoftConfigured = true,
            onSelectGoogle = {},
            onSelectMicrosoft = {},
            onSelectImap = {}
        )
    }
}
