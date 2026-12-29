package com.onemail.app.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onemail.app.BuildConfig
import com.onemail.app.data.local.AccountEntity
import com.onemail.app.data.model.AppAccentPalette
import com.onemail.app.data.model.AppFontStyle
import com.onemail.app.data.model.AppThemeStyle
import com.onemail.app.data.model.BottomBarItem
import com.onemail.app.data.model.DarkModePreference
import com.onemail.app.data.model.EmailProviderType
import com.onemail.app.data.model.ListDensity
import com.onemail.app.data.model.SwipeAction
import com.onemail.app.data.model.UserPreferences
import com.onemail.app.ui.components.OneMailLogo
import com.onemail.app.ui.theme.LocalOneMailColors
import com.onemail.app.ui.theme.isEffectiveDarkTheme
import com.onemail.app.ui.viewmodel.SettingsViewModel
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onAddAccount: () -> Unit,
    onOpenCreator: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val basePrefs by viewModel.preferences.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val toast by viewModel.toastMessage.collectAsStateWithLifecycle()
    var selectedProfileAccountId by remember { mutableStateOf<String?>(null) }
    val copyTargets = remember { mutableStateListOf<String>() }

    LaunchedEffect(accounts, selectedProfileAccountId) {
        if (selectedProfileAccountId != null && accounts.none { it.id == selectedProfileAccountId }) {
            selectedProfileAccountId = null
        }
        copyTargets.removeAll { id -> accounts.none { it.id == id } || id == selectedProfileAccountId }
    }

    val prefs = basePrefs.resolvedForAccount(selectedProfileAccountId)
    val isDarkTheme = isEffectiveDarkTheme(prefs)
    val tokens = LocalOneMailColors.current
    val sheetRadius = (prefs.cornerRadiusDp + 4).coerceIn(12, 34).dp

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var editingSignatureAccount by remember { mutableStateOf<AccountEntity?>(null) }
    var signatureDraft by remember { mutableStateOf("") }

    LaunchedEffect(toast) {
        toast?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearToast()
        }
    }

    Scaffold(
        containerColor = tokens.outerBg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            // Bottom-ergonomic Settings Dock
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tokens.outerBg)
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onBack,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, tokens.sheetBorder),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Back to Inbox")
                }
                Button(
                    onClick = onAddAccount,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.fabBg,
                        contentColor = tokens.fabText
                    ),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Account")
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "One Mail • v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textMuted
                )
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary
                )
            }

            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                shape = RoundedCornerShape(sheetRadius),
                color = tokens.sheetBg,
                border = BorderStroke(1.dp, tokens.sheetBorder)
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 0. Brand Header
                    item {
                        Surface(
                            shape = RoundedCornerShape(prefs.cornerRadiusDp.coerceIn(10, 32).dp),
                            color = tokens.cardUnreadBg,
                            border = BorderStroke(1.dp, tokens.sheetBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                OneMailLogo(
                                    isDarkTheme = isDarkTheme,
                                    size = 50.dp,
                                    cornerRadius = 14.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "One Mail",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.textPrimary
                                    )
                                    Text(
                                        text = "Offline-First • Encrypted Universal Email",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.textMuted
                                    )
                                }
                            }
                        }
                    }

                    // 0B. Account-Based Settings + Apply Settings to Other Accounts
                    if (accounts.isNotEmpty()) {
                        item {
                            val activeProfileName = accounts.firstOrNull { it.id == selectedProfileAccountId }?.email
                                ?: "Global Default"
                            SettingsSectionCard(
                                title = "Account-Based Settings",
                                cornerRadiusDp = prefs.cornerRadiusDp
                            ) {
                                Text(
                                    text = "Currently editing: $activeProfileName",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.textMuted
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterChip(
                                        selected = selectedProfileAccountId == null,
                                        onClick = { selectedProfileAccountId = null },
                                        label = { Text("Global Default") }
                                    )
                                    accounts.forEach { acc ->
                                        FilterChip(
                                            selected = selectedProfileAccountId == acc.id,
                                            onClick = { selectedProfileAccountId = acc.id },
                                            label = { Text(acc.email.substringBefore("@")) }
                                        )
                                    }
                                }

                                val otherAccounts = accounts.filter { it.id != selectedProfileAccountId }
                                if (otherAccounts.isNotEmpty()) {
                                    HorizontalDivider(color = tokens.sheetBorder, modifier = Modifier.padding(vertical = 4.dp))
                                    Text(
                                        text = "Use These Settings for Other Accounts",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        otherAccounts.forEach { target ->
                                            val checked = target.id in copyTargets
                                            FilterChip(
                                                selected = checked,
                                                onClick = {
                                                    if (checked) copyTargets.remove(target.id)
                                                    else copyTargets.add(target.id)
                                                },
                                                label = { Text(target.email.substringBefore("@")) }
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                viewModel.copyProfileToAccounts(selectedProfileAccountId, copyTargets.toList())
                                            },
                                            enabled = copyTargets.isNotEmpty(),
                                            shape = CircleShape,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = tokens.fabBg,
                                                contentColor = tokens.fabText
                                            ),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Apply Selected", fontSize = 12.sp)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                viewModel.copyProfileToAccounts(
                                                    selectedProfileAccountId,
                                                    otherAccounts.map { it.id }
                                                )
                                            },
                                            shape = CircleShape,
                                            border = BorderStroke(1.dp, tokens.sheetBorder),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Apply to All", fontSize = 12.sp)
                                        }
                                    }
                                }

                                if (selectedProfileAccountId != null &&
                                    basePrefs.accountOverrides.containsKey(selectedProfileAccountId)
                                ) {
                                    TextButton(
                                        onClick = { viewModel.resetAccountProfile(selectedProfileAccountId!!) }
                                    ) {
                                        Text("Reset Account to Global Defaults")
                                    }
                                }
                            }
                        }
                    }

                    // 1. App Accent Color & Theme
                    item {
                        SettingsSectionCard(
                            title = "App Accent Color & Theme",
                            cornerRadiusDp = prefs.cornerRadiusDp
                        ) {
                            Text("Choose App Color", style = MaterialTheme.typography.labelLarge)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AppAccentPalette.entries.forEach { palette ->
                                    val selected = prefs.accentPalette == palette
                                    Surface(
                                        onClick = { viewModel.updateAccentPalette(palette, selectedProfileAccountId) },
                                        shape = RoundedCornerShape(18.dp),
                                        color = if (selected) tokens.pillActiveBg else tokens.cardBg,
                                        border = BorderStroke(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) tokens.fabBg else tokens.sheetBorder
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(12.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(palette.swatchHex))
                                            )
                                            Text(
                                                text = palette.label,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (selected) tokens.pillActiveText else tokens.textPrimary
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(8.dp))
                            Text("Layout Style", style = MaterialTheme.typography.labelLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AppThemeStyle.entries.forEach { style ->
                                    FilterChip(
                                        selected = prefs.themeStyle == style,
                                        onClick = { viewModel.updateThemeStyle(style, selectedProfileAccountId) },
                                        label = { Text(style.label) }
                                    )
                                }
                            }

                            Spacer(Modifier.height(8.dp))
                            Text("Color Mode", style = MaterialTheme.typography.labelLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DarkModePreference.entries.forEach { mode ->
                                    FilterChip(
                                        selected = prefs.darkMode == mode,
                                        onClick = { viewModel.updateDarkMode(mode, selectedProfileAccountId) },
                                        label = { Text(mode.label) }
                                    )
                                }
                            }
                        }
                    }

                    // 2. Offline Mail Fetch Window (User Selectable Days!)
                    item {
                        SettingsSectionCard(
                            title = "Offline Mail Fetch Window",
                            cornerRadiusDp = prefs.cornerRadiusDp
                        ) {
                            Text(
                                text = "Fetch this many days of mail locally first (${prefs.syncWindowDays} days selected). Recent mail syncs continuously in the background.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textMuted
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                UserPreferences.syncDayOptions.forEach { days ->
                                    val selected = prefs.syncWindowDays == days
                                    Surface(
                                        onClick = { viewModel.updateSyncWindowDays(days, selectedProfileAccountId) },
                                        shape = CircleShape,
                                        color = if (selected) tokens.fabBg else tokens.cardBg,
                                        border = BorderStroke(1.dp, if (selected) tokens.fabBg else tokens.sheetBorder)
                                    ) {
                                        Text(
                                            text = "${days}d",
                                            color = if (selected) tokens.fabText else tokens.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 3. Typography, Corner Radius, Bottom Buttons & Reading
                    item {
                        SettingsSectionCard(
                            title = "Typography, Shape & Bottom Bar",
                            cornerRadiusDp = prefs.cornerRadiusDp
                        ) {
                            Text("Font Family", style = MaterialTheme.typography.labelLarge)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AppFontStyle.entries.forEach { font ->
                                    FilterChip(
                                        selected = prefs.fontStyle == font,
                                        onClick = { viewModel.updateFontStyle(font, selectedProfileAccountId) },
                                        label = { Text(font.label) }
                                    )
                                }
                            }

                            Spacer(Modifier.height(6.dp))
                            Text("Card Corner Radius: ${prefs.cornerRadiusDp} dp", style = MaterialTheme.typography.labelLarge)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                UserPreferences.cornerRadiusOptions.forEach { radiusDp ->
                                    FilterChip(
                                        selected = prefs.cornerRadiusDp == radiusDp,
                                        onClick = { viewModel.updateCornerRadius(radiusDp, selectedProfileAccountId) },
                                        label = { Text("${radiusDp}dp") }
                                    )
                                }
                            }

                            Spacer(Modifier.height(6.dp))
                            Text("Bottom Bar Buttons (Add / Remove)", style = MaterialTheme.typography.labelLarge)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                BottomBarItem.entries.forEach { item ->
                                    val enabled = item.id in prefs.enabledBottomItems
                                    FilterChip(
                                        selected = enabled,
                                        onClick = { viewModel.toggleBottomBarItem(item.id, selectedProfileAccountId) },
                                        label = { Text(if (item.pinned) "${item.label} (Pinned)" else item.label) }
                                    )
                                }
                            }

                            Spacer(Modifier.height(6.dp))
                            Text("Message List Density", style = MaterialTheme.typography.labelLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ListDensity.entries.forEach { density ->
                                    FilterChip(
                                        selected = prefs.density == density,
                                        onClick = { viewModel.updateDensity(density) },
                                        label = { Text(density.label) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("Text Size: ${prefs.fontSizeSp.toInt()} sp", style = MaterialTheme.typography.labelLarge)
                            Slider(
                                value = prefs.fontSizeSp,
                                onValueChange = { viewModel.updateFontSize(it, selectedProfileAccountId) },
                                valueRange = 12f..20f,
                                steps = 7
                            )
                            SettingsSwitchRow("Show Sender Avatars", checked = prefs.showAvatars, onCheckedChange = viewModel::setShowAvatars)
                            SettingsSwitchRow("Show Message Previews", checked = prefs.showPreviews, onCheckedChange = viewModel::setShowPreviews)
                            SettingsSwitchRow("Block Remote Images", subtitle = "Prevents tracking pixels until tapped", checked = prefs.blockRemoteImages, onCheckedChange = viewModel::setBlockRemoteImages)
                            SettingsSwitchRow("Right-to-Left (RTL) Layout", checked = prefs.isRtl, onCheckedChange = viewModel::setRtl)
                            SettingsSwitchRow("Reduce Motion", checked = prefs.reduceMotion, onCheckedChange = viewModel::setReduceMotion)
                        }
                    }

                    // 4. Swipe Actions
                    item {
                        SettingsSectionCard(title = "Swipe Actions") {
                            SettingsSwitchRow(
                                title = "Require Deliberate Long Swipe",
                                subtitle = "Prevents accidental archive or delete while scrolling",
                                checked = prefs.requireDeliberateSwipe,
                                onCheckedChange = viewModel::setRequireDeliberateSwipe
                            )
                            Text("Right Swipe", style = MaterialTheme.typography.labelLarge)
                            SwipePickerRow(selected = prefs.rightSwipeAction, onSelect = viewModel::setRightSwipeAction)
                            Spacer(Modifier.height(8.dp))
                            Text("Left Swipe", style = MaterialTheme.typography.labelLarge)
                            SwipePickerRow(selected = prefs.leftSwipeAction, onSelect = viewModel::setLeftSwipeAction)
                        }
                    }

                    // 5. Notifications & Quiet Hours
                    item {
                        SettingsSectionCard(title = "Notifications & Quiet Hours") {
                            SettingsSwitchRow("Background Sync Notifications", checked = prefs.notificationsEnabled, onCheckedChange = viewModel::setNotificationsEnabled)
                            SettingsSwitchRow(
                                title = "Quiet Hours",
                                subtitle = "Silence alerts ${formatMinutes(prefs.quietStartMinutes)} – ${formatMinutes(prefs.quietEndMinutes)}",
                                checked = prefs.quietHoursEnabled,
                                onCheckedChange = viewModel::setQuietHoursEnabled
                            )
                            if (prefs.quietHoursEnabled) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = prefs.quietStartMinutes == 22 * 60 && prefs.quietEndMinutes == 7 * 60,
                                        onClick = { viewModel.setQuietHoursWindow(22 * 60, 7 * 60) },
                                        label = { Text("10 PM - 7 AM") }
                                    )
                                    FilterChip(
                                        selected = prefs.quietStartMinutes == 23 * 60 && prefs.quietEndMinutes == 8 * 60,
                                        onClick = { viewModel.setQuietHoursWindow(23 * 60, 8 * 60) },
                                        label = { Text("11 PM - 8 AM") }
                                    )
                                }
                            }
                        }
                    }

                    // 6. Connected Accounts & Signatures
                    item {
                        SettingsSectionCard(title = "Connected Accounts (${accounts.size})") {
                            accounts.forEach { acc ->
                                val provider = EmailProviderType.fromId(acc.provider)
                                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(acc.displayName, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                                            Text(
                                                "${provider.displayName} • ${acc.email}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = tokens.textMuted
                                            )
                                        }
                                        Row {
                                            IconButton(onClick = {
                                                val channelId = viewModel.ensureChannelId(acc)
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                                    val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                                                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                                        putExtra(Settings.EXTRA_CHANNEL_ID, channelId)
                                                    }
                                                    runCatching { context.startActivity(intent) }
                                                }
                                            }) {
                                                Icon(Icons.Outlined.Notifications, contentDescription = "Channel settings")
                                            }
                                            IconButton(onClick = {
                                                editingSignatureAccount = acc
                                                signatureDraft = acc.signature
                                            }) {
                                                Icon(Icons.Outlined.Edit, contentDescription = "Edit Signature")
                                            }
                                            IconButton(onClick = { viewModel.disconnectAccount(acc.id) }) {
                                                Icon(
                                                    Icons.Outlined.DeleteOutline,
                                                    contentDescription = "Disconnect",
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                    HorizontalDivider(color = tokens.sheetBorder)
                                }
                            }
                        }
                    }

                    // 7. Play Protect Security & Cache
                    item {
                        SettingsSectionCard(title = "Security & Storage") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = tokens.fabBg)
                                Column {
                                    Text("Play Protect & Hardware Keystore Active", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "AES-256-GCM credentials • Strict TLS 1.2/1.3 • Zero-JS WebView • HTTPS-Only",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.textMuted
                                    )
                                }
                            }
                            HorizontalDivider(color = tokens.sheetBorder)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = viewModel::clearCache)
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Outlined.CleaningServices, contentDescription = null)
                                Column {
                                    Text("Clear Cached Email Bodies & Attachments", style = MaterialTheme.typography.titleSmall)
                                    Text("Frees local disk space while keeping accounts", style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
                                }
                            }
                        }
                    }
                    // 8. Anonymous Creator & Open-Source Support Page
                    item {
                        Surface(
                            onClick = onOpenCreator,
                            shape = RoundedCornerShape(prefs.cornerRadiusDp.coerceIn(10, 32).dp),
                            color = tokens.cardUnreadBg,
                            border = BorderStroke(1.dp, tokens.sheetBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFFFFDD00),
                                    contentColor = Color(0xFF111111),
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Outlined.Coffee, contentDescription = null, modifier = Modifier.size(20.dp))
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "About Creator & Support",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.textPrimary
                                    )
                                    Text(
                                        text = "GitHub & Buy Me a Coffee • Amaterasu106",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.textMuted
                                    )
                                }
                                Text(
                                    text = "Open →",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.fabBg
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editingSignatureAccount?.let { acc ->
        AlertDialog(
            onDismissRequest = { editingSignatureAccount = null },
            title = { Text("Signature for ${acc.email}") },
            text = {
                OutlinedTextField(
                    value = signatureDraft,
                    onValueChange = { signatureDraft = it },
                    placeholder = { Text("Sent from One Mail") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.updateSignature(acc.id, signatureDraft)
                        editingSignatureAccount = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingSignatureAccount = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    cornerRadiusDp: Int = 24,
    content: @Composable () -> Unit
) {
    val tokens = LocalOneMailColors.current
    Surface(
        shape = RoundedCornerShape(cornerRadiusDp.coerceIn(10, 32).dp),
        color = tokens.cardUnreadBg,
        border = BorderStroke(1.dp, tokens.sheetBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary
            )
            Spacer(Modifier.height(2.dp))
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val tokens = LocalOneMailColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, color = tokens.textPrimary)
            if (!subtitle.isNullOrBlank()) {
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SwipePickerRow(
    selected: SwipeAction,
    onSelect: (SwipeAction) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        SwipeAction.entries.forEach { action ->
            FilterChip(
                selected = selected == action,
                onClick = { onSelect(action) },
                label = { Text(action.label) }
            )
        }
    }
}

private fun formatMinutes(totalMinutes: Int): String {
    val hour = (totalMinutes / 60) % 24
    val min = totalMinutes % 60
    val amPm = if (hour >= 12) "PM" else "AM"
    val h12 = when {
        hour == 0 -> 12
        hour > 12 -> hour - 12
        else -> hour
    }
    return String.format(Locale.getDefault(), "%d:%02d %s", h12, min, amPm)
}
