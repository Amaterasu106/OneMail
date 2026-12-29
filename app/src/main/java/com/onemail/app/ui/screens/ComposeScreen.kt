package com.onemail.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onemail.app.ui.components.formatByteSize
import com.onemail.app.ui.theme.LocalOneMailColors
import com.onemail.app.ui.viewmodel.ComposeViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ComposeScreen(
    replyToMessageId: String? = null,
    replyMode: String? = null,
    draftId: String? = null,
    mailtoTo: String? = null,
    mailtoSubject: String? = null,
    mailtoBody: String? = null,
    onBack: () -> Unit,
    viewModel: ComposeViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val tokens = LocalOneMailColors.current

    var showFromMenu by remember { mutableStateOf(false) }

    val attachmentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addAttachments(uris)
        }
    }

    LaunchedEffect(replyToMessageId, replyMode, draftId, mailtoTo, mailtoSubject, mailtoBody) {
        viewModel.initialize(
            replyToMessageId = replyToMessageId,
            replyMode = replyMode,
            draftId = draftId,
            mailtoTo = mailtoTo,
            mailtoSubject = mailtoSubject,
            mailtoBody = mailtoBody
        )
    }

    LaunchedEffect(state.sentSuccess) {
        if (state.sentSuccess) {
            onBack()
        }
    }

    val selectedAccount = accounts.firstOrNull { it.id == state.selectedAccountId } ?: accounts.firstOrNull()

    Scaffold(
        containerColor = tokens.outerBg,
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tokens.outerBg)
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 5-Second Undo Send Capsule
                AnimatedVisibility(visible = state.pendingUndoSendSeconds != null) {
                    Surface(
                        shape = CircleShape,
                        color = tokens.fabBg,
                        contentColor = tokens.fabText,
                        shadowElevation = 6.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Sending via One Mail in ${state.pendingUndoSendSeconds ?: 0}s...",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            TextButton(onClick = viewModel::cancelPendingSend) {
                                Text("Undo", color = tokens.fabText, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Bottom Ergonomic Compose Toolbar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(tokens.sheetBg)
                            .border(1.dp, tokens.sheetBorder, CircleShape)
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            onClick = {
                                viewModel.saveDraftNow(syncRemote = true)
                                onBack()
                            },
                            shape = CircleShape,
                            color = tokens.cardUnreadBg
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", modifier = Modifier.size(16.dp))
                                Text("Back", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Surface(
                            onClick = { attachmentPicker.launch("*/*") },
                            shape = CircleShape,
                            color = tokens.sheetBg
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Outlined.AttachFile, contentDescription = "Attach", modifier = Modifier.size(16.dp), tint = tokens.textPrimary)
                                Text("Attach", fontSize = 12.sp, color = tokens.textPrimary)
                            }
                        }
                        Surface(
                            onClick = { viewModel.saveDraftNow(syncRemote = true) },
                            shape = CircleShape,
                            color = tokens.sheetBg
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Outlined.Save, contentDescription = "Save Draft", modifier = Modifier.size(16.dp), tint = tokens.textPrimary)
                                Text("Draft", fontSize = 12.sp, color = tokens.textPrimary)
                            }
                        }
                    }

                    Button(
                        onClick = viewModel::triggerSendWithUndo,
                        enabled = state.pendingUndoSendSeconds == null,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.fabBg,
                            contentColor = tokens.fabText
                        ),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Send", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Rounded.Send, null, modifier = Modifier.size(16.dp))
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(
                    text = state.lastSavedLabel.ifBlank { "One Mail • Compose" },
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textMuted
                )
                Text(
                    text = if (state.subject.isNotBlank()) state.subject else "New Message",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.textPrimary,
                    maxLines = 1
                )
            }

            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                shape = RoundedCornerShape(28.dp),
                color = tokens.sheetBg,
                border = BorderStroke(1.dp, tokens.sheetBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!state.errorMessage.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = state.errorMessage.orEmpty(),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }

                    // From Account Picker
                    Box {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = accounts.isNotEmpty()) { showFromMenu = true },
                            shape = RoundedCornerShape(20.dp),
                            color = tokens.cardUnreadBg,
                            border = BorderStroke(1.dp, tokens.sheetBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("From", style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                                    Text(
                                        text = selectedAccount?.let { "${it.displayName} <${it.email}>" } ?: "No connected account",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = tokens.textPrimary
                                    )
                                }
                                Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Pick From Account", tint = tokens.textPrimary)
                            }
                        }
                        DropdownMenu(
                            expanded = showFromMenu,
                            onDismissRequest = { showFromMenu = false }
                        ) {
                            accounts.forEach { acc ->
                                DropdownMenuItem(
                                    text = { Text("${acc.displayName} (${acc.email})") },
                                    onClick = {
                                        showFromMenu = false
                                        viewModel.selectFromAccount(acc.id)
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = state.to,
                        onValueChange = viewModel::updateTo,
                        label = { Text("To") },
                        trailingIcon = {
                            TextButton(onClick = viewModel::toggleCcBcc) {
                                Text(if (state.showCcBcc) "Hide" else "Cc/Bcc")
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        shape = RoundedCornerShape(20.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = tokens.cardUnreadBg,
                            unfocusedContainerColor = tokens.cardUnreadBg
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    AnimatedVisibility(visible = state.showCcBcc) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = state.cc,
                                onValueChange = viewModel::updateCc,
                                label = { Text("Cc") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                singleLine = true,
                                shape = RoundedCornerShape(20.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = tokens.cardUnreadBg,
                                    unfocusedContainerColor = tokens.cardUnreadBg
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = state.bcc,
                                onValueChange = viewModel::updateBcc,
                                label = { Text("Bcc") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                singleLine = true,
                                shape = RoundedCornerShape(20.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = tokens.cardUnreadBg,
                                    unfocusedContainerColor = tokens.cardUnreadBg
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    OutlinedTextField(
                        value = state.subject,
                        onValueChange = viewModel::updateSubject,
                        label = { Text("Subject") },
                        singleLine = true,
                        shape = RoundedCornerShape(20.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = tokens.cardUnreadBg,
                            unfocusedContainerColor = tokens.cardUnreadBg
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (state.attachments.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            state.attachments.forEach { att ->
                                InputChip(
                                    selected = true,
                                    onClick = { viewModel.removeAttachment(att.uriString) },
                                    label = { Text("${att.filename} (${formatByteSize(att.sizeBytes)})") },
                                    trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp)) }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = state.bodyText,
                        onValueChange = viewModel::updateBody,
                        placeholder = { Text("Write your message in One Mail...") },
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = tokens.cardUnreadBg,
                            unfocusedContainerColor = tokens.cardUnreadBg
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(290.dp)
                    )
                }
            }
        }
    }
}
