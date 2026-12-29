package com.onemail.app.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemail.app.data.local.AccountEntity
import com.onemail.app.data.local.MessageListItem
import com.onemail.app.data.model.EmailProviderType
import com.onemail.app.data.model.ListDensity
import com.onemail.app.data.model.SwipeAction
import com.onemail.app.data.model.UserPreferences
import com.onemail.app.ui.theme.LocalOneMailColors

/**
 * Lightweight, 120fps-friendly elevated message card with circular avatar + provider mini-badge
 * and deliberate-swipe protection.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageCard(
    message: MessageListItem,
    account: AccountEntity?,
    preferences: UserPreferences,
    isSelected: Boolean,
    inSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleStar: () -> Unit,
    onSwipeLeft: () -> Unit,
    onSwipeRight: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOneMailColors.current
    val deliberate = preferences.requireDeliberateSwipe
    val thresholdFraction = if (deliberate) 0.54f else 0.30f
    val swipeState = rememberSwipeToDismissBoxState(
        positionalThreshold = { totalDistance -> totalDistance * thresholdFraction }
    )
    val haptic = LocalHapticFeedback.current
    var peakDragProgress by remember { mutableFloatStateOf(0f) }
    var hapticFired by remember { mutableStateOf(false) }

    LaunchedEffect(swipeState.progress, swipeState.targetValue, swipeState.currentValue) {
        if (swipeState.currentValue == SwipeToDismissBoxValue.Settled) {
            if (swipeState.targetValue != SwipeToDismissBoxValue.Settled) {
                if (swipeState.progress > peakDragProgress) {
                    peakDragProgress = swipeState.progress
                }
                if (swipeState.progress >= thresholdFraction && !hapticFired) {
                    hapticFired = true
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                } else if (swipeState.progress < thresholdFraction * 0.85f) {
                    hapticFired = false
                }
            } else {
                peakDragProgress = 0f
                hapticFired = false
            }
        }
    }

    LaunchedEffect(swipeState.currentValue) {
        when (swipeState.currentValue) {
            SwipeToDismissBoxValue.StartToEnd -> {
                val shouldFire = !deliberate || peakDragProgress >= 0.42f
                if (shouldFire && preferences.rightSwipeAction != SwipeAction.NONE) {
                    onSwipeRight()
                }
                peakDragProgress = 0f
                hapticFired = false
                swipeState.snapTo(SwipeToDismissBoxValue.Settled)
            }
            SwipeToDismissBoxValue.EndToStart -> {
                val shouldFire = !deliberate || peakDragProgress >= 0.42f
                if (shouldFire && preferences.leftSwipeAction != SwipeAction.NONE) {
                    onSwipeLeft()
                }
                peakDragProgress = 0f
                hapticFired = false
                swipeState.snapTo(SwipeToDismissBoxValue.Settled)
            }
            SwipeToDismissBoxValue.Settled -> Unit
        }
    }

    val cardShape = RoundedCornerShape(preferences.cornerRadiusDp.coerceIn(8, 34).dp)
    val containerColor = when {
        isSelected -> tokens.pillActiveBg
        message.isUnread -> tokens.cardUnreadBg
        else -> tokens.cardBg
    }
    val borderWidth = if (isSelected) 1.75.dp else 1.dp
    val borderColor = if (isSelected) tokens.fabBg else tokens.sheetBorder

    val verticalPadding = when (preferences.density) {
        ListDensity.COMPACT -> 11.dp
        ListDensity.COZY -> 14.dp
        ListDensity.COMFORTABLE -> 18.dp
    }

    val formattedTime = remember(message.dateEpochMs) { formatEmailTimestamp(message.dateEpochMs) }
    val provider = remember(account?.provider) { account?.let { EmailProviderType.fromId(it.provider) } }

    SwipeToDismissBox(
        state = swipeState,
        modifier = modifier.fillMaxWidth(),
        enableDismissFromStartToEnd = !inSelectionMode && preferences.rightSwipeAction != SwipeAction.NONE,
        enableDismissFromEndToStart = !inSelectionMode && preferences.leftSwipeAction != SwipeAction.NONE,
        backgroundContent = {
            val direction = swipeState.dismissDirection
            val action = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> preferences.rightSwipeAction
                SwipeToDismissBoxValue.EndToStart -> preferences.leftSwipeAction
                SwipeToDismissBoxValue.Settled -> SwipeAction.NONE
            }
            val isArmed = !deliberate || swipeState.progress >= thresholdFraction
            val bgColor = when {
                action == SwipeAction.NONE -> Color.Transparent
                isArmed -> swipeBgColor(action)
                else -> tokens.chipBg
            }
            val contentTint = if (isArmed) Color.White else tokens.textMuted
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(cardShape)
                    .background(bgColor)
                    .padding(horizontal = 24.dp),
                contentAlignment = when (direction) {
                    SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                    else -> Alignment.CenterEnd
                }
            ) {
                if (action != SwipeAction.NONE) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = swipeIcon(action),
                            contentDescription = action.label,
                            tint = contentTint
                        )
                        Text(
                            text = if (isArmed) action.label else "Keep swiping...",
                            color = contentTint,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .border(borderWidth, borderColor, cardShape)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick
                ),
            shape = cardShape,
            color = containerColor,
            shadowElevation = if (message.isUnread) 1.5.dp else 0.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = verticalPadding),
                verticalAlignment = Alignment.Top
            ) {
                if (preferences.showAvatars || isSelected) {
                    SenderCircleAvatar(
                        name = message.fromName,
                        email = message.fromEmail,
                        provider = provider,
                        isSelected = isSelected,
                        isUnread = message.isUnread,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (message.isUnread) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(tokens.fabBg)
                                )
                            }
                            Text(
                                text = message.fromName.ifBlank { message.fromEmail },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (message.isUnread) FontWeight.Bold else FontWeight.Medium,
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = formattedTime,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (message.isUnread) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (message.isUnread) tokens.textPrimary else tokens.textMuted
                        )
                    }

                    Text(
                        text = message.subject.ifBlank { "(No subject)" },
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (message.isUnread) FontWeight.SemiBold else FontWeight.Normal,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 3.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            if (preferences.showPreviews && message.snippet.isNotBlank()) {
                                Text(
                                    text = message.snippet,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.textMuted,
                                    maxLines = if (preferences.density == ListDensity.COMPACT) 1 else 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (message.hasAttachments || message.isDraft) {
                                Row(
                                    modifier = Modifier.padding(top = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (message.hasAttachments) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = tokens.chipBg
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.AttachFile,
                                                    contentDescription = "Attachment",
                                                    modifier = Modifier.size(11.dp),
                                                    tint = tokens.textMuted
                                                )
                                                Text(
                                                    text = "File",
                                                    fontSize = 10.5.sp,
                                                    color = tokens.textMuted
                                                )
                                            }
                                        }
                                    }
                                    if (message.isDraft) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.errorContainer
                                        ) {
                                            Text(
                                                text = "Draft",
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        IconButton(
                            onClick = onToggleStar,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = if (message.isStarred) Icons.Rounded.Star else Icons.Outlined.StarOutline,
                                contentDescription = if (message.isStarred) "Unstar" else "Star",
                                tint = if (message.isStarred) Color(0xFFF59E0B) else tokens.textMuted,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SenderCircleAvatar(
    name: String,
    email: String,
    provider: EmailProviderType?,
    isSelected: Boolean,
    isUnread: Boolean,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOneMailColors.current
    val initials = remember(name, email) { extractInitials(name, email) }

    Box(modifier = modifier.size(44.dp)) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(
                    when {
                        isSelected -> tokens.fabBg
                        isUnread -> tokens.pillActiveBg
                        else -> tokens.chipBg
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Selected",
                    tint = tokens.fabText,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                Text(
                    text = initials,
                    color = if (isUnread) tokens.pillActiveText else tokens.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp
                )
            }
        }

        if (provider != null && !isSelected) {
            val badgeText = when (provider) {
                EmailProviderType.GMAIL -> "G"
                EmailProviderType.OUTLOOK -> "M"
                EmailProviderType.ICLOUD -> "i"
                EmailProviderType.YAHOO -> "Y"
                EmailProviderType.ZOHO -> "Z"
                EmailProviderType.CUSTOM -> "@"
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 1.dp, y = 1.dp)
                    .size(17.dp)
                    .clip(CircleShape)
                    .background(tokens.fabBg)
                    .border(1.5.dp, tokens.cardUnreadBg, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badgeText,
                    color = tokens.fabText,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

private fun swipeIcon(action: SwipeAction): ImageVector = when (action) {
    SwipeAction.ARCHIVE -> Icons.Outlined.Archive
    SwipeAction.TRASH -> Icons.Outlined.DeleteOutline
    SwipeAction.MARK_READ -> Icons.Outlined.MarkEmailRead
    SwipeAction.STAR -> Icons.Rounded.Star
    SwipeAction.SNOOZE -> Icons.Outlined.Snooze
    SwipeAction.NONE -> Icons.Outlined.Archive
}

private fun swipeBgColor(action: SwipeAction): Color = when (action) {
    SwipeAction.ARCHIVE -> Color(0xFF16A34A)
    SwipeAction.TRASH -> Color(0xFFDC2626)
    SwipeAction.MARK_READ -> Color(0xFF2F6BFF)
    SwipeAction.STAR -> Color(0xFFD97706)
    SwipeAction.SNOOZE -> Color(0xFF7C3AED)
    SwipeAction.NONE -> Color.Transparent
}
