package com.onemail.app.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Drafts
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemail.app.data.model.BottomBarItem
import com.onemail.app.data.model.MailFolder
import com.onemail.app.data.model.UserPreferences
import com.onemail.app.ui.theme.LocalOneMailColors

private data class PillNavItem(
    val id: String,
    val folder: MailFolder?,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val label: String
)

private val allPillTabs = listOf(
    PillNavItem(BottomBarItem.INBOX.id, MailFolder.INBOX, Icons.Outlined.Inbox, Icons.Rounded.Inbox, "Inbox"),
    PillNavItem(BottomBarItem.STARRED.id, MailFolder.STARRED, Icons.Outlined.StarOutline, Icons.Rounded.Star, "Starred"),
    PillNavItem(BottomBarItem.SENT.id, MailFolder.SENT, Icons.AutoMirrored.Outlined.Send, Icons.AutoMirrored.Rounded.Send, "Sent"),
    PillNavItem(BottomBarItem.ARCHIVE.id, MailFolder.ARCHIVE, Icons.Outlined.Archive, Icons.Rounded.Archive, "Archive"),
    PillNavItem(BottomBarItem.DRAFTS.id, MailFolder.DRAFTS, Icons.Outlined.Drafts, Icons.Rounded.Drafts, "Drafts"),
    PillNavItem(BottomBarItem.SETTINGS.id, null, Icons.Outlined.Settings, Icons.Outlined.Settings, "Settings")
)

/**
 * Floating pill navigation bar paired with optional Search button and detached circular `+` Compose FAB.
 */
@Composable
fun FloatingPillBottomBar(
    selectedFolder: MailFolder,
    enabledItems: Set<String> = UserPreferences.DEFAULT_BOTTOM_ITEMS,
    isSearchActive: Boolean = false,
    onSelectFolder: (MailFolder) -> Unit,
    onToggleSearch: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onOpenCompose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOneMailColors.current
    val visibleTabs = remember(enabledItems) {
        allPillTabs.filter { it.id == BottomBarItem.INBOX.id || it.id in enabledItems }
    }
    val showSearchButton = BottomBarItem.SEARCH.id in enabledItems

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(tokens.outerBg)
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .shadow(3.dp, CircleShape)
                .clip(CircleShape)
                .background(tokens.sheetBg)
                .border(1.dp, tokens.sheetBorder, CircleShape)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 6.dp)
                .animateContentSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            visibleTabs.forEach { tab ->
                val isSelected = tab.folder != null && tab.folder == selectedFolder
                val interaction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isSelected) tokens.pillActiveBg else tokens.sheetBg)
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = {
                                if (tab.folder != null) onSelectFolder(tab.folder)
                                else onOpenSettings()
                            }
                        )
                        .padding(
                            horizontal = if (isSelected) 12.dp else 9.dp,
                            vertical = 8.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = if (isSelected) tab.selectedIcon else tab.icon,
                        contentDescription = tab.label,
                        tint = if (isSelected) tokens.pillActiveText else tokens.textMuted,
                        modifier = Modifier.size(19.dp)
                    )
                    if (isSelected) {
                        Text(
                            text = tab.label,
                            color = tokens.pillActiveText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        if (showSearchButton) {
            Surface(
                onClick = onToggleSearch,
                shape = CircleShape,
                color = if (isSearchActive) tokens.pillActiveBg else tokens.sheetBg,
                contentColor = if (isSearchActive) tokens.pillActiveText else tokens.textPrimary,
                shadowElevation = 3.dp,
                modifier = Modifier
                    .size(48.dp)
                    .border(1.dp, tokens.sheetBorder, CircleShape)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = "Search",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Detached Circular + Compose FAB
        Surface(
            onClick = onOpenCompose,
            shape = CircleShape,
            color = tokens.fabBg,
            contentColor = tokens.fabText,
            shadowElevation = 6.dp,
            modifier = Modifier.size(54.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Compose",
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}
