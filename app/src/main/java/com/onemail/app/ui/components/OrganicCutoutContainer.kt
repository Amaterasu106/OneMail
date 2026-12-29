package com.onemail.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemail.app.ui.theme.LocalOneMailColors

/**
 * Renders the asymmetric organic container with a top-left concave circular cutout
 * housing the floating One Mail `1 + envelope` badge and mini account avatar.
 */
@Composable
fun OrganicCutoutContainer(
    accountInitials: String,
    accountAccentColor: Color,
    isDarkTheme: Boolean = false,
    sheetRadiusDp: Int = 28,
    onBadgeClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalOneMailColors.current
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val r = with(density) { sheetRadiusDp.coerceIn(12, 36).dp.toPx() }
            val cutoutSize = with(density) { 96.dp.toPx() }
            val cornerBridge = with(density) { 22.dp.toPx() }
            val strokePx = with(density) { 1.25.dp.toPx() }

            val path = Path().apply {
                if (!isRtl) {
                    // Start right of top-left cutout
                    moveTo(cutoutSize + cornerBridge, 0f)
                    lineTo(w - r, 0f)
                    arcTo(Rect(w - 2 * r, 0f, w, 2 * r), -90f, 90f, false)
                    lineTo(w, h - r)
                    arcTo(Rect(w - 2 * r, h - 2 * r, w, h), 0f, 90f, false)
                    lineTo(r, h)
                    arcTo(Rect(0f, h - 2 * r, 2 * r, h), 90f, 90f, false)
                    lineTo(0f, cutoutSize + cornerBridge)
                    arcTo(Rect(0f, cutoutSize, 2 * cornerBridge, cutoutSize + 2 * cornerBridge), 180f, 90f, false)
                    // Concave circular notch wrapping the 1+envelope badge
                    lineTo(cutoutSize * 0.52f, cutoutSize)
                    arcTo(
                        Rect(
                            left = cutoutSize * 0.08f,
                            top = cutoutSize * 0.08f,
                            right = cutoutSize,
                            bottom = cutoutSize
                        ),
                        90f,
                        -90f,
                        false
                    )
                    arcTo(
                        Rect(cutoutSize, 0f, cutoutSize + 2 * cornerBridge, 2 * cornerBridge),
                        180f,
                        90f,
                        false
                    )
                    close()
                } else {
                    // Mirrored RTL top-right cutout
                    moveTo(r, 0f)
                    lineTo(w - cutoutSize - cornerBridge, 0f)
                    arcTo(Rect(w - cutoutSize - 2 * cornerBridge, 0f, w - cutoutSize, 2 * cornerBridge), -90f, 90f, false)
                    arcTo(
                        Rect(
                            left = w - cutoutSize,
                            top = cutoutSize * 0.08f,
                            right = w - cutoutSize * 0.08f,
                            bottom = cutoutSize
                        ),
                        180f,
                        -90f,
                        false
                    )
                    lineTo(w - cornerBridge, cutoutSize)
                    arcTo(Rect(w - 2 * cornerBridge, cutoutSize, w, cutoutSize + 2 * cornerBridge), -90f, 90f, false)
                    lineTo(w, h - r)
                    arcTo(Rect(w - 2 * r, h - 2 * r, w, h), 0f, 90f, false)
                    lineTo(r, h)
                    arcTo(Rect(0f, h - 2 * r, 2 * r, h), 90f, 90f, false)
                    lineTo(0f, r)
                    arcTo(Rect(0f, 0f, 2 * r, 2 * r), 180f, 90f, false)
                    close()
                }
            }

            drawPath(path = path, color = tokens.sheetBg)
            drawPath(path = path, color = tokens.sheetBorder, style = Stroke(width = strokePx))
        }

        // Top-left floating One Mail new 3D ribbon circular badge + mini account avatar
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = 4.dp, y = 4.dp)
                .size(80.dp)
                .shadow(4.dp, CircleShape)
                .clip(CircleShape)
                .background(if (isDarkTheme) Color(0xFF141416) else Color.White)
                .border(1.2.dp, tokens.sheetBorder, CircleShape)
                .clickable(onClick = onBadgeClick),
            contentAlignment = Alignment.Center
        ) {
            OneMailLogo(
                isDarkTheme = isDarkTheme,
                size = 64.dp,
                cornerRadius = 32.dp
            )

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = (-4).dp, y = (-4).dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(accountAccentColor)
                    .border(2.dp, tokens.outerBg, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = accountInitials.take(1),
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Box(modifier = Modifier.fillMaxSize(), content = content)
    }
}

@Composable
fun OneMailMarkVector(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeThick = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val strokeMed = Stroke(width = w * 0.06f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // Stylised "1"
        val onePath = Path().apply {
            moveTo(w * 0.16f, h * 0.34f)
            lineTo(w * 0.27f, h * 0.22f)
            lineTo(w * 0.27f, h * 0.78f)
        }
        drawPath(onePath, color = tint, style = strokeThick)

        // Envelope body
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.39f, h * 0.29f),
            size = Size(w * 0.45f, h * 0.34f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
            style = strokeMed
        )

        // Envelope flap
        val flap = Path().apply {
            moveTo(w * 0.41f, h * 0.33f)
            lineTo(w * 0.615f, h * 0.50f)
            lineTo(w * 0.82f, h * 0.33f)
        }
        drawPath(flap, color = tint, style = strokeMed)

        // Underline bar beneath envelope
        drawLine(
            color = tint,
            start = Offset(w * 0.37f, h * 0.75f),
            end = Offset(w * 0.82f, h * 0.75f),
            strokeWidth = w * 0.065f,
            cap = StrokeCap.Round
        )
    }
}
