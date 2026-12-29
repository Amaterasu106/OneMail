package com.onemail.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.ReplyAll
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Unsubscribe
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onemail.app.BuildConfig
import com.onemail.app.data.local.AttachmentEntity
import com.onemail.app.data.local.MessageEntity
import com.onemail.app.data.model.EmailProviderType
import com.onemail.app.ui.components.RestrictedEmailWebView
import com.onemail.app.ui.components.SenderCircleAvatar
import com.onemail.app.ui.components.formatByteSize
import com.onemail.app.ui.components.formatEmailTimestamp
import com.onemail.app.ui.theme.LocalOneMailColors
import com.onemail.app.ui.theme.isEffectiveDarkTheme
import com.onemail.app.ui.viewmodel.ThreadViewModel
import com.onemail.app.util.MimeUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThreadScreen(
    onBack: () -> Unit,
    onReply: (messageId: String, mode: String) -> Unit,
    onUnsubscribeMailto: (mailto: String) -> Unit,
    viewModel: ThreadViewModel = hiltViewModel()
) {
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val attachments by viewModel.attachments.collectAsStateWithLifecycle()
    val account by viewModel.account.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val inlineReply by viewModel.inlineReplyBody.collectAsStateWithLifecycle()
    val isSendingReply by viewModel.isSendingReply.collectAsStateWithLifecycle()
    val downloadingAttId by viewModel.downloadingAttachmentId.collectAsStateWithLifecycle()
    val event by viewModel.messageEvent.collectAsStateWithLifecycle()
    val cidImageMap by viewModel.cidImageMap.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val tokens = LocalOneMailColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val expandedState = remember { mutableStateMapOf<String, Boolean>() }
    var showBlockedImagesOnce by remember { mutableStateOf(false) }
    var pendingUnsubscribeMsg by remember { mutableStateOf<MessageEntity?>(null) }

    val isDark = isEffectiveDarkTheme(preferences)
    val attachmentsByMsg = remember(attachments) { attachments.groupBy { it.messageId } }
    val latest = messages.lastOrNull()
    val provider = remember(account?.provider) { account?.let { EmailProviderType.fromId(it.provider) } }

    LaunchedEffect(messages) {
        if (messages.isNotEmpty()) {
            val lastId = messages.last().id
            if (lastId !in expandedState) {
                expandedState[lastId] = true
            }
        }
    }

    LaunchedEffect(event) {
        event?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearEvent()
        }
    }

    Scaffold(
        containerColor = tokens.outerBg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (latest != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(tokens.outerBg)
                        .imePadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Quick Reply Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = inlineReply,
                            onValueChange = viewModel::updateInlineReply,
                            placeholder = { Text("Quick reply to ${latest.fromName.ifBlank { latest.fromEmail }}...") },
                            maxLines = 3,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            onClick = { if (inlineReply.isNotBlank() && !isSendingReply) viewModel.sendInlineReply() },
                            shape = CircleShape,
                            color = tokens.fabBg,
                            contentColor = tokens.fabText,
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isSendingReply) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = tokens.fabText
                                    )
                                } else {
                                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send Reply", modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }

                    // Bottom Thumb Action Dock (Back, Star, Archive, Trash, Reply)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(tokens.sheetBg)
                            .border(1.dp, tokens.sheetBorder, CircleShape)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            onClick = onBack,
                            shape = CircleShape,
                            color = tokens.cardUnreadBg
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", modifier = Modifier.size(17.dp))
                                Text("Back", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        IconButton(onClick = { viewModel.toggleStar(latest) }, modifier = Modifier.size(38.dp)) {
                            Icon(
                                imageVector = if (latest.isStarred) Icons.Rounded.Star else Icons.Outlined.StarOutline,
                                contentDescription = "Star",
                                tint = if (latest.isStarred) Color(0xFFF59E0B) else tokens.textPrimary
                            )
                        }
                        IconButton(onClick = { viewModel.archiveThread(onBack) }, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.Outlined.Archive, contentDescription = "Archive", tint = tokens.textPrimary)
                        }
                        IconButton(onClick = { viewModel.trashThread(onBack) }, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Trash", tint = tokens.textPrimary)
                        }

                        Surface(
                            onClick = { onReply(latest.id, "reply") },
                            shape = CircleShape,
                            color = tokens.pillActiveBg
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.Reply,
                                    contentDescription = "Reply",
                                    tint = tokens.pillActiveText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    "Reply",
                                    color = tokens.pillActiveText,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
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
            // Minimal Calm Top Title
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "One Mail • ${account?.displayName ?: "Conversation"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textMuted
                )
                Text(
                    text = latest?.subject ?: "Conversation",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Organic Tonal Sheet wrapping messages
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                shape = RoundedCornerShape((preferences.cornerRadiusDp + 4).coerceIn(12, 34).dp),
                color = tokens.sheetBg,
                border = BorderStroke(1.dp, tokens.sheetBorder)
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val unsubTarget = messages.lastOrNull {
                        !it.unsubscribeUrl.isNullOrBlank() || !it.unsubscribeMailto.isNullOrBlank()
                    }
                    if ((preferences.blockRemoteImages && !showBlockedImagesOnce) || unsubTarget != null) {
                        item {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (preferences.blockRemoteImages && !showBlockedImagesOnce) {
                                    AssistChip(
                                        onClick = { showBlockedImagesOnce = true },
                                        label = { Text("Show blocked images") },
                                        leadingIcon = { Icon(Icons.Outlined.Image, null, modifier = Modifier.size(16.dp)) }
                                    )
                                }
                                if (unsubTarget != null) {
                                    AssistChip(
                                        onClick = { pendingUnsubscribeMsg = unsubTarget },
                                        label = { Text("Unsubscribe") },
                                        leadingIcon = { Icon(Icons.Outlined.Unsubscribe, null, modifier = Modifier.size(16.dp)) }
                                    )
                                }
                            }
                        }
                    }

                    itemsIndexed(messages, key = { _, m -> m.id }) { index, msg ->
                        val isExpanded = expandedState[msg.id] ?: (index == messages.lastIndex)
                        val msgAtts = attachmentsByMsg[msg.id].orEmpty().filter { !it.isInline }

                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = tokens.cardUnreadBg,
                            border = BorderStroke(1.dp, tokens.sheetBorder)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(24.dp))
                                        .clickable { expandedState[msg.id] = !isExpanded }
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SenderCircleAvatar(
                                        name = msg.fromName,
                                        email = msg.fromEmail,
                                        provider = provider,
                                        isSelected = false,
                                        isUnread = msg.isUnread
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = msg.fromName.ifBlank { msg.fromEmail },
                                            style = MaterialTheme.typography.titleSmall,
                                            color = tokens.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val recipients = MimeUtils.decodeAddressList(msg.toJson)
                                            .joinToString(", ") { it.displayLabel }
                                        Text(
                                            text = if (isExpanded) "To: ${recipients.ifBlank { account?.email.orEmpty() }}" else msg.snippet,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = tokens.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Column(horizontalAlignment = Alignment.End) {
                                        val chevronRotation by animateFloatAsState(
                                            targetValue = if (isExpanded) 180f else 0f,
                                            label = "thread_chevron"
                                        )
                                        Text(
                                            text = formatEmailTimestamp(msg.dateEpochMs),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.textMuted
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.ExpandMore,
                                            contentDescription = if (isExpanded) "Collapse" else "Expand",
                                            tint = tokens.textMuted,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .graphicsLayer { rotationZ = chevronRotation }
                                        )
                                    }
                                }

                                AnimatedVisibility(
                                    visible = isExpanded,
                                    enter = expandVertically() + fadeIn(),
                                    exit = shrinkVertically() + fadeOut()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, end = 12.dp, bottom = 14.dp)
                                    ) {
                                        HorizontalDivider(color = tokens.sheetBorder)
                                        Spacer(Modifier.height(10.dp))

                                        RestrictedEmailWebView(
                                            rawHtml = msg.htmlBody,
                                            plainTextFallback = msg.textBody,
                                            isDarkMode = isDark,
                                            fontSizeSp = preferences.fontSizeSp,
                                            blockRemoteImages = preferences.blockRemoteImages && !showBlockedImagesOnce,
                                            cidToDataUri = cidImageMap
                                        )

                                        if (msgAtts.isNotEmpty()) {
                                            Spacer(Modifier.height(10.dp))
                                            Text("Attachments (${msgAtts.size})", style = MaterialTheme.typography.labelLarge)
                                            Spacer(Modifier.height(6.dp))
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                msgAtts.forEach { att ->
                                                    AttachmentChip(
                                                        attachment = att,
                                                        isDownloading = downloadingAttId == att.id,
                                                        onClick = {
                                                            viewModel.downloadAndOpenAttachment(att) { file ->
                                                                val uri = FileProvider.getUriForFile(
                                                                    context,
                                                                    "${BuildConfig.APPLICATION_ID}.fileprovider",
                                                                    file
                                                                )
                                                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                                                    setDataAndType(uri, att.mimeType)
                                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                                }
                                                                runCatching {
                                                                    context.startActivity(Intent.createChooser(intent, att.filename))
                                                                }
                                                            }
                                                        }
                                                    )
                                                }
                                            }
                                        }

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 12.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            AssistChip(
                                                onClick = { onReply(msg.id, "reply") },
                                                label = { Text("Reply") },
                                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Reply, null, modifier = Modifier.size(16.dp)) }
                                            )
                                            AssistChip(
                                                onClick = { onReply(msg.id, "reply_all") },
                                                label = { Text("Reply All") },
                                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ReplyAll, null, modifier = Modifier.size(16.dp)) }
                                            )
                                            AssistChip(
                                                onClick = { onReply(msg.id, "forward") },
                                                label = { Text("Forward") },
                                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Forward, null, modifier = Modifier.size(16.dp)) }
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
    }

    pendingUnsubscribeMsg?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingUnsubscribeMsg = null },
            title = { Text("Unsubscribe from ${target.fromName.ifBlank { target.fromEmail }}?") },
            text = {
                Text(
                    target.unsubscribeUrl?.let { "One Mail will open the sender's unsubscribe link in your browser." }
                        ?: "One Mail will prepare an unsubscribe email to ${target.unsubscribeMailto?.removePrefix("mailto:")}."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingUnsubscribeMsg = null
                        val url = target.unsubscribeUrl
                        val mailto = target.unsubscribeMailto
                        if (!url.isNullOrBlank()) {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        } else if (!mailto.isNullOrBlank()) {
                            onUnsubscribeMailto(mailto.removePrefix("mailto:"))
                        }
                    }
                ) { Text("Unsubscribe") }
            },
            dismissButton = {
                TextButton(onClick = { pendingUnsubscribeMsg = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AttachmentChip(
    attachment: AttachmentEntity,
    isDownloading: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalOneMailColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = tokens.chipBg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isDownloading) {
                CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.Rounded.AttachFile, null, modifier = Modifier.size(15.dp), tint = tokens.textPrimary)
            }
            Column {
                Text(
                    text = attachment.filename,
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatByteSize(attachment.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textMuted
                )
            }
        }
    }
}
