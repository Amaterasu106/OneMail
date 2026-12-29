package com.onemail.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Drafts
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemail.app.data.model.BottomBarItem
import com.onemail.app.data.model.MailFolder
import com.onemail.app.data.model.UserPreferences
import com.onemail.app.ui.theme.OneMailTheme
import kotlin.math.roundToInt

private data class NotchTabSpec(
    val id: String,
    val folder: MailFolder,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val label: String
)

private val allNotchTabs = listOf(
    NotchTabSpec(BottomBarItem.INBOX.id, MailFolder.INBOX, Icons.Rounded.Inbox, Icons.Outlined.Inbox, "Inbox"),
    NotchTabSpec(BottomBarItem.STARRED.id, MailFolder.STARRED, Icons.Rounded.Star, Icons.Outlined.StarOutline, "Starred"),
    NotchTabSpec(BottomBarItem.SENT.id, MailFolder.SENT, Icons.Rounded.Send, Icons.Outlined.Send, "Sent"),
    NotchTabSpec(BottomBarItem.ARCHIVE.id, MailFolder.ARCHIVE, Icons.Rounded.Archive, Icons.Outlined.Archive, "Archive"),
    NotchTabSpec(BottomBarItem.DRAFTS.id, MailFolder.DRAFTS, Icons.Rounded.Drafts, Icons.Outlined.Drafts, "Drafts")
)

/**
 * Mono M3E sliding curved-notch bottom navigation bar (supports adding/removing folder tabs).
 */
@Composable
fun CurvedNotchBottomBar(
    selectedFolder: MailFolder,
    reduceMotion: Boolean,
    enabledItems: Set<String> = allNotchTabs.map { it.id }.toSet(),
    onSelectFolder: (MailFolder) -> Unit,
    modifier: Modifier = Modifier
) {
    val visibleTabs = remember(enabledItems) {
        val filtered = allNotchTabs.filter { it.id == BottomBarItem.INBOX.id || it.id in enabledItems }
        if (filtered.size >= 2) filtered else allNotchTabs.take(2)
    }
    val activeIndex = visibleTabs.indexOfFirst { it.folder == selectedFolder }.coerceAtLeast(0)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val visualIndex = if (isRtl) (visibleTabs.lastIndex - activeIndex).toFloat() else activeIndex.toFloat()

    val animatedSlot by animateFloatAsState(
        targetValue = visualIndex,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = 0.85f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "notch_slot"
    )

    val barColor = MaterialTheme.colorScheme.surface
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    val activeCircleBg = MaterialTheme.colorScheme.primary
    val activeIconTint = MaterialTheme.colorScheme.onPrimary
    val inactiveTint = MaterialTheme.colorScheme.onSurfaceVariant

    val barHeight = 62.dp
    val totalHeight = 80.dp
    val circleSize = 48.dp
    val density = LocalDensity.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .height(totalHeight),
        contentAlignment = Alignment.BottomCenter
    ) {
        // Concave curved-notch bar surface (transparent above curve so sheet background shows cleanly)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .align(Alignment.BottomCenter)
        ) {
            val w = size.width
            val h = size.height
            val slotW = w / visibleTabs.size
            val cx = (animatedSlot + 0.5f) * slotW
            val notchRadius = with(density) { 32.dp.toPx() }
            val notchDepth = with(density) { 24.dp.toPx() }
            val shoulder = with(density) { 16.dp.toPx() }

            val path = Path().apply {
                moveTo(0f, 0f)
                val leftEdge = (cx - notchRadius - shoulder).coerceAtLeast(0f)
                val rightEdge = (cx + notchRadius + shoulder).coerceAtMost(w)
                lineTo(leftEdge, 0f)

                cubicTo(
                    cx - notchRadius * 0.72f, 0f,
                    cx - notchRadius * 0.62f, notchDepth,
                    cx, notchDepth
                )
                cubicTo(
                    cx + notchRadius * 0.62f, notchDepth,
                    cx + notchRadius * 0.72f, 0f,
                    rightEdge, 0f
                )

                lineTo(w, 0f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }

            drawPath(path = path, color = barColor)
            drawPath(
                path = path,
                color = outlineColor,
                style = Stroke(width = with(density) { 1.dp.toPx() })
            )
        }

        // Floating active circle nestled into the concave notch
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val totalWidthPx = with(density) { maxWidth.toPx() }
            val slotWidthPx = totalWidthPx / visibleTabs.size
            val circlePx = with(density) { circleSize.toPx() }
            val centerX = (animatedSlot + 0.5f) * slotWidthPx - circlePx / 2f
            val activeTab = visibleTabs[activeIndex]

            Surface(
                modifier = Modifier
                    .offset { IntOffset(centerX.roundToInt(), with(density) { 1.dp.roundToPx() }) }
                    .size(circleSize)
                    .shadow(6.dp, CircleShape),
                shape = CircleShape,
                color = activeCircleBg,
                contentColor = activeIconTint
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = activeTab.selectedIcon,
                        contentDescription = activeTab.label,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // 5 interactive tab slots
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .align(Alignment.BottomCenter),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            visibleTabs.forEachIndexed { index, tab ->
                val isSelected = index == activeIndex
                val interaction = remember { MutableInteractionSource() }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(barHeight)
                        .clip(MaterialTheme.shapes.small)
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = { onSelectFolder(tab.folder) }
                        )
                        .padding(top = if (isSelected) 28.dp else 6.dp, bottom = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (!isSelected) {
                        Icon(
                            imageVector = tab.unselectedIcon,
                            contentDescription = tab.label,
                            tint = inactiveTint,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Text(
                        text = tab.label,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else inactiveTint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CurvedNotchBottomBarPreview() {
    OneMailTheme(UserPreferences()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(top = 24.dp)
        ) {
            CurvedNotchBottomBar(
                selectedFolder = MailFolder.DRAFTS,
                reduceMotion = false,
                onSelectFolder = {}
            )
        }
    }
}
