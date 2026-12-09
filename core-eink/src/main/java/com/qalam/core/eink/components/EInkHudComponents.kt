package com.qalam.core.eink.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qalam.core.eink.theme.LocalEInkColors
import kotlin.math.cos
import kotlin.math.sin

/**
 * 8-point Rub el Hizb geometric emblem for QALAM.
 */
@Composable
fun QalamEmblem(
    modifier: Modifier = Modifier.size(26.dp),
    color: Color = LocalEInkColors.current.ink
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val r = minOf(w, h) * 0.34f
        val d = r * 1.38f
        val stroke = Stroke(width = (w * 0.065f).coerceAtLeast(1.8f))

        val sq = Path().apply {
            moveTo(cx - r, cy - r)
            lineTo(cx + r, cy - r)
            lineTo(cx + r, cy + r)
            lineTo(cx - r, cy + r)
            close()
        }
        drawPath(sq, color = color, style = stroke)

        val dia = Path().apply {
            moveTo(cx, cy - d)
            lineTo(cx + d, cy)
            lineTo(cx, cy + d)
            lineTo(cx - d, cy)
            close()
        }
        drawPath(dia, color = color, style = stroke)
        drawCircle(color = color, radius = w * 0.11f, center = Offset(cx, cy))
    }
}

/**
 * Astrolabe rings + celestial pointer emblem for ASTROLB.
 */
@Composable
fun AstrolbEmblem(
    modifier: Modifier = Modifier.size(26.dp),
    color: Color = LocalEInkColors.current.ink
) {
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = minOf(size.width, size.height) * 0.42f
        val sw = (size.width * 0.065f).coerceAtLeast(1.8f)
        drawCircle(color, radius = r, center = Offset(cx, cy), style = Stroke(sw))
        drawCircle(color, radius = r * 0.56f, center = Offset(cx, cy), style = Stroke(sw * 0.8f))
        drawLine(color, Offset(cx - r * 1.1f, cy), Offset(cx + r * 1.1f, cy), sw * 0.75f)
        drawLine(color, Offset(cx, cy - r * 1.1f), Offset(cx, cy + r * 1.1f), sw * 0.75f)
        val angle = Math.toRadians(-40.0)
        drawCircle(
            color = color,
            radius = r * 0.16f,
            center = Offset(cx + (r * 0.56f * cos(angle)).toFloat(), cy + (r * 0.56f * sin(angle)).toFloat())
        )
    }
}

/**
 * Open codex + geometric root node emblem for BAYAN.
 */
@Composable
fun BayanEmblem(
    modifier: Modifier = Modifier.size(26.dp),
    color: Color = LocalEInkColors.current.ink
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = (w * 0.068f).coerceAtLeast(1.8f)
        val p = Path().apply {
            moveTo(w * 0.12f, h * 0.24f)
            lineTo(w * 0.50f, h * 0.34f)
            lineTo(w * 0.88f, h * 0.24f)
            lineTo(w * 0.88f, h * 0.78f)
            lineTo(w * 0.50f, h * 0.88f)
            lineTo(w * 0.12f, h * 0.78f)
            close()
        }
        drawPath(p, color = color, style = Stroke(sw))
        drawLine(color, Offset(w * 0.50f, h * 0.34f), Offset(w * 0.50f, h * 0.88f), sw)
        drawCircle(color, radius = w * 0.09f, center = Offset(w * 0.50f, h * 0.16f))
    }
}

/**
 * Architectural blueprint grid + folded sheet emblem for WARAQ.
 */
@Composable
fun WaraqEmblem(
    modifier: Modifier = Modifier.size(26.dp),
    color: Color = LocalEInkColors.current.ink
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = (w * 0.068f).coerceAtLeast(1.8f)
        val p = Path().apply {
            moveTo(w * 0.18f, h * 0.12f)
            lineTo(w * 0.66f, h * 0.12f)
            lineTo(w * 0.84f, h * 0.30f)
            lineTo(w * 0.84f, h * 0.88f)
            lineTo(w * 0.18f, h * 0.88f)
            close()
        }
        drawPath(p, color = color, style = Stroke(sw))
        drawLine(color, Offset(w * 0.66f, h * 0.12f), Offset(w * 0.66f, h * 0.30f), sw)
        drawLine(color, Offset(w * 0.66f, h * 0.30f), Offset(w * 0.84f, h * 0.30f), sw)
        drawLine(color, Offset(w * 0.30f, h * 0.48f), Offset(w * 0.72f, h * 0.48f), sw)
        drawLine(color, Offset(w * 0.30f, h * 0.66f), Offset(w * 0.64f, h * 0.66f), sw)
    }
}

/**
 * Bound codex + bookmark ribbon emblem for KITAB E-Book Reader.
 */
@Composable
fun KitabEmblem(
    modifier: Modifier = Modifier.size(26.dp),
    color: Color = LocalEInkColors.current.ink
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = (w * 0.07f).coerceAtLeast(1.8f)
        val cover = Path().apply {
            moveTo(w * 0.20f, h * 0.14f)
            lineTo(w * 0.82f, h * 0.14f)
            lineTo(w * 0.82f, h * 0.86f)
            lineTo(w * 0.20f, h * 0.86f)
            close()
        }
        drawPath(cover, color = color, style = Stroke(sw))
        drawLine(color, Offset(w * 0.34f, h * 0.14f), Offset(w * 0.34f, h * 0.86f), sw)
        // Bookmark ribbon notch
        val rib = Path().apply {
            moveTo(w * 0.56f, h * 0.14f)
            lineTo(w * 0.70f, h * 0.14f)
            lineTo(w * 0.70f, h * 0.44f)
            lineTo(w * 0.63f, h * 0.36f)
            lineTo(w * 0.56f, h * 0.44f)
            close()
        }
        drawPath(rib, color = color)
    }
}

/**
 * Pointed architectural Mihrab arch emblem for MIHRAB Launcher.
 */
@Composable
fun MihrabEmblem(
    modifier: Modifier = Modifier.size(26.dp),
    color: Color = LocalEInkColors.current.ink
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = (w * 0.07f).coerceAtLeast(1.8f)
        val arch = Path().apply {
            moveTo(w * 0.16f, h * 0.88f)
            lineTo(w * 0.16f, h * 0.44f)
            lineTo(w * 0.50f, h * 0.12f)
            lineTo(w * 0.84f, h * 0.44f)
            lineTo(w * 0.84f, h * 0.88f)
            close()
        }
        drawPath(arch, color = color, style = Stroke(sw))
        drawCircle(color, radius = w * 0.09f, center = Offset(w * 0.50f, h * 0.50f))
        drawLine(color, Offset(w * 0.50f, h * 0.14f), Offset(w * 0.50f, h * 0.41f), sw * 0.8f)
    }
}

/**
 * Futuristic HUD container with crisp architectural corner brackets.
 */
@Composable
fun HudBracketCard(
    modifier: Modifier = Modifier,
    label: String? = null,
    rightLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalEInkColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(c.paper)
            .border(1.5.dp, c.borderStrong)
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val tick = 7.dp.toPx()
            val sw = 3.dp.toPx()
            drawLine(c.ink, Offset(0f, 0f), Offset(tick, 0f), sw)
            drawLine(c.ink, Offset(0f, 0f), Offset(0f, tick), sw)
            drawLine(c.ink, Offset(size.width, 0f), Offset(size.width - tick, 0f), sw)
            drawLine(c.ink, Offset(size.width, 0f), Offset(size.width, tick), sw)
            drawLine(c.ink, Offset(0f, size.height), Offset(tick, size.height), sw)
            drawLine(c.ink, Offset(0f, size.height), Offset(0f, size.height - tick), sw)
            drawLine(c.ink, Offset(size.width, size.height), Offset(size.width - tick, size.height), sw)
            drawLine(c.ink, Offset(size.width, size.height), Offset(size.width, size.height - tick), sw)
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            if (label != null || rightLabel != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(c.surfaceAlt)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (label != null) {
                        Text(
                            text = label,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp,
                            letterSpacing = 0.6.sp,
                            color = c.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (rightLabel != null) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = rightLabel,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                            fontSize = 9.5.sp,
                            letterSpacing = 0.4.sp,
                            color = c.inkMuted,
                            maxLines = 1
                        )
                    }
                }
                EInkDivider(thickness = 1.dp)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                content = content
            )
        }
    }
}

@Composable
fun EInkDivider(
    modifier: Modifier = Modifier,
    thickness: Dp = 1.dp,
    subtle: Boolean = false
) {
    val c = LocalEInkColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(thickness)
            .background(if (subtle) c.borderSubtle else c.borderStrong)
    )
}

@Composable
fun SegmentedProgressBar(
    fraction: Float,
    segments: Int = 16,
    modifier: Modifier = Modifier
) {
    val c = LocalEInkColors.current
    val filled = (fraction.coerceIn(0f, 1f) * segments).toInt()
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        for (i in 0 until segments) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(8.dp)
                    .background(if (i < filled) c.ink else c.paper)
                    .border(1.dp, c.borderStrong)
            )
        }
    }
}

@Composable
fun EInkButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    inverted: Boolean = false,
    enabled: Boolean = true,
    compact: Boolean = false
) {
    val c = LocalEInkColors.current
    val bg = when {
        !enabled -> c.surfaceAlt
        inverted -> c.invertedBg
        else -> c.paper
    }
    val fg = when {
        !enabled -> c.inkMuted
        inverted -> c.invertedText
        else -> c.ink
    }
    Box(
        modifier = modifier
            .background(bg)
            .border(BorderStroke(1.5.dp, if (enabled) c.borderStrong else c.borderSubtle))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(
                horizontal = if (compact) 8.dp else 12.dp,
                vertical = if (compact) 6.dp else 9.dp
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = if (compact) 11.sp else 12.sp,
            letterSpacing = 0.6.sp,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun EInkTag(
    text: String,
    inverted: Boolean = false,
    modifier: Modifier = Modifier
) {
    val c = LocalEInkColors.current
    Box(
        modifier = modifier
            .background(if (inverted) c.invertedBg else c.paper)
            .border(1.dp, c.borderStrong)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            letterSpacing = 0.5.sp,
            color = if (inverted) c.invertedText else c.ink,
            maxLines = 1
        )
    }
}

@Composable
fun EInkChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalEInkColors.current
    Box(
        modifier = modifier
            .background(if (selected) c.invertedBg else c.paper)
            .border(1.5.dp, c.borderStrong)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            letterSpacing = 0.5.sp,
            color = if (selected) c.invertedText else c.ink,
            maxLines = 1
        )
    }
}

@Composable
fun EInkPaginationBar(
    currentPage: Int,
    totalPages: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    extraHint: String = "BOOX KEYS ACTIVE"
) {
    val c = LocalEInkColors.current
    val safeTotal = totalPages.coerceAtLeast(1)
    val safePage = currentPage.coerceIn(0, safeTotal - 1)

    Column(modifier = modifier.fillMaxWidth()) {
        EInkDivider(thickness = 1.5.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.paper)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            EInkButton(
                text = "◂ PREV",
                onClick = onPrev,
                enabled = safePage > 0,
                compact = true,
                modifier = Modifier.width(88.dp)
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "PAGE %02d / %02d".format(safePage + 1, safeTotal),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 0.8.sp,
                    color = c.ink
                )
                if (extraHint.isNotBlank()) {
                    Text(
                        text = extraHint,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        letterSpacing = 0.6.sp,
                        color = c.inkMuted
                    )
                }
            }
            EInkButton(
                text = "NEXT ▸",
                onClick = onNext,
                enabled = safePage < safeTotal - 1,
                compact = true,
                modifier = Modifier.width(88.dp)
            )
        }
    }
}

@Composable
fun EInkInputRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onTextInputFocus: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val c = LocalEInkColors.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (label.isNotBlank()) {
            Text(
                text = label,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = c.inkMuted
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            cursorBrush = SolidColor(c.ink),
            textStyle = TextStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                color = c.ink
            ),
            modifier = Modifier
                .fillMaxWidth()
                .background(c.paper)
                .border(1.5.dp, c.borderStrong)
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .onFocusChanged { onTextInputFocus(it.isFocused) },
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = c.inkMuted
                    )
                }
                inner()
            }
        )
    }
}

@Composable
fun EmptyStateBox(title: String, subtitle: String, modifier: Modifier = Modifier) {
    val c = LocalEInkColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .border(1.5.dp, c.borderStrong)
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = c.ink
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            fontFamily = FontFamily.Serif,
            fontSize = 14.sp,
            color = c.inkSecondary
        )
    }
}

/**
 * Full-screen 2-phase black->white sweep to purge Carta E-Ink ghosting.
 */
@Composable
fun CleanInkFlashOverlay(phase: Int) {
    if (phase <= 0) return
    val color = if (phase == 1) Color.Black else Color.White
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(color)
    )
}
