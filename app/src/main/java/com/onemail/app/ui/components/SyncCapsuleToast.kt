package com.onemail.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemail.app.ui.theme.LocalOneMailColors
import com.onemail.app.ui.viewmodel.SyncCapsuleState

/**
 * Floating capsule-shaped toaster notification displaying live mail fetch progress & counts.
 */
@Composable
fun SyncCapsuleToast(
    state: SyncCapsuleState?,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOneMailColors.current

    AnimatedVisibility(
        visible = state != null,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier
    ) {
        state?.let { capsule ->
            val label = if (capsule.isSyncing) {
                "Fetching ${capsule.daysWindow}d mail • ${capsule.fetchedCount} cached"
            } else if (capsule.newCount > 0) {
                "Synced ${capsule.fetchedCount} mails (${capsule.daysWindow}d) • ${capsule.newCount} new"
            } else {
                "Up to date • ${capsule.fetchedCount} mails (${capsule.daysWindow}d)"
            }

            Surface(
                shape = CircleShape,
                color = tokens.fabBg,
                contentColor = tokens.fabText,
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, tokens.sheetBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (capsule.isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(13.dp),
                            strokeWidth = 2.dp,
                            color = tokens.fabText
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF4ADE80))
                        )
                    }
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
