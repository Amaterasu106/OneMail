package com.onemail.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onemail.app.BuildConfig
import com.onemail.app.ui.components.OneMailLogo
import com.onemail.app.ui.theme.LocalOneMailColors
import com.onemail.app.ui.theme.isEffectiveDarkTheme
import com.onemail.app.ui.viewmodel.SettingsViewModel

private const val CREATOR_HANDLE = "Amaterasu106"
private const val CREATOR_GITHUB_URL = "https://github.com/Amaterasu106"
private const val CREATOR_COFFEE_URL = "https://buymeacoffee.com/amaterasu_106"

@Composable
fun CreatorScreen(
    onBack: () -> Unit,
    onBackToInbox: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val tokens = LocalOneMailColors.current
    val isDark = isEffectiveDarkTheme(prefs)
    val cardRadius = prefs.cornerRadiusDp.coerceIn(10, 34).dp
    val context = LocalContext.current

    fun openExternal(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        runCatching { context.startActivity(intent) }
    }

    Scaffold(
        containerColor = tokens.outerBg,
        bottomBar = {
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
                    Text("Settings")
                }
                Button(
                    onClick = onBackToInbox,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.fabBg,
                        contentColor = tokens.fabText
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Back to Inbox", fontWeight = FontWeight.Bold)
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
                    text = "Creator & Support",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary
                )
            }

            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                shape = RoundedCornerShape((prefs.cornerRadiusDp + 4).coerceIn(12, 34).dp),
                color = tokens.sheetBg,
                border = BorderStroke(1.dp, tokens.sheetBorder)
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Anonymous Creator Profile Card
                    item {
                        Surface(
                            shape = RoundedCornerShape(cardRadius),
                            color = tokens.cardUnreadBg,
                            border = BorderStroke(1.dp, tokens.sheetBorder)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                OneMailLogo(
                                    isDarkTheme = isDark,
                                    size = 76.dp,
                                    cornerRadius = 22.dp
                                )
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = CREATOR_HANDLE,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.textPrimary
                                )
                                Text(
                                    text = "Independent Creator • Open Source",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.fabBg
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = "Built with Kotlin, Jetpack Compose & Material 3 Expressive for fast offline-first multi-provider email with zero ads and zero tracking.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.textMuted,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    // GitHub Repository Link
                    item {
                        Surface(
                            onClick = { openExternal(CREATOR_GITHUB_URL) },
                            shape = RoundedCornerShape(cardRadius),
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
                                    color = Color(0xFF18181B),
                                    contentColor = Color.White,
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(22.dp))
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Follow on GitHub",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.textPrimary
                                    )
                                    Text(
                                        text = CREATOR_GITHUB_URL,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.textMuted
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = "Open GitHub",
                                    tint = tokens.textMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Buy Me a Coffee Card
                    item {
                        Surface(
                            onClick = { openExternal(CREATOR_COFFEE_URL) },
                            shape = RoundedCornerShape(cardRadius),
                            color = Color(0xFFFFDD00),
                            contentColor = Color(0xFF111111),
                            border = BorderStroke(1.dp, Color(0xFFE5C600))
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
                                    color = Color(0xFF111111),
                                    contentColor = Color(0xFFFFDD00),
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Outlined.Coffee, contentDescription = null, modifier = Modifier.size(22.dp))
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Buy Me a Coffee",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF111111)
                                    )
                                    Text(
                                        text = CREATOR_COFFEE_URL,
                                        fontSize = 12.sp,
                                        color = Color(0xFF2B2B2B)
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = "Open Buy Me a Coffee",
                                    tint = Color(0xFF111111),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Privacy / Zero Identity Pledge Card
                    item {
                        Surface(
                            shape = RoundedCornerShape(cardRadius),
                            color = tokens.cardBg,
                            border = BorderStroke(1.dp, tokens.sheetBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Shield,
                                    contentDescription = null,
                                    tint = tokens.fabBg
                                )
                                Column {
                                    Text(
                                        text = "Zero Telemetry & No Identity Collection",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.textPrimary
                                    )
                                    Text(
                                        text = "Your emails, tokens, and app passwords stay strictly on your device inside Android Hardware Keystore.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.textMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
