package app.capsule.focus.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class ArenaBoxTone { Surface, Outline, Attack, Volt }
enum class ArenaButtonTone { Attack, Volt, Dark, Outline, Ghost, Danger }
enum class ArenaAlertTone { Warn, Win, Loss }
enum class ArenaStatTone { Neutral, Up, Down }

/** Uppercase condensed-style display label matching `.ca-label`. */
@Composable
internal fun ArenaLabel(
    text: String,
    color: Color = ArenaMuted,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text.uppercase(),
        color = color,
        style = MaterialTheme.typography.labelMedium,
        modifier = modifier,
    )
}

/** Square-corner Arena container matching `.ca-box` and its variants. */
@Composable
internal fun ArenaBox(
    modifier: Modifier = Modifier,
    tone: ArenaBoxTone = ArenaBoxTone.Surface,
    cutCorner: Boolean = false,
    padding: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cutPx = with(LocalDensity.current) { 28.dp.toPx() }
    val shape = if (cutCorner) {
        GenericShape { size, _ ->
            val cut = minOf(cutPx, size.width * 0.35f, size.height * 0.35f)
            moveTo(0f, 0f)
            lineTo(size.width - cut, 0f)
            lineTo(size.width, cut)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
    } else RectangleShape

    val bg = when (tone) {
        ArenaBoxTone.Surface -> ArenaSurface
        ArenaBoxTone.Outline -> Color.Transparent
        ArenaBoxTone.Attack -> ArenaAttack
        ArenaBoxTone.Volt -> ArenaVolt
    }
    val border = when (tone) {
        ArenaBoxTone.Surface -> BorderStroke(2.dp, ArenaLine)
        ArenaBoxTone.Outline -> BorderStroke(3.dp, ArenaAttack)
        ArenaBoxTone.Attack, ArenaBoxTone.Volt -> null
    }
    val contentColor = when (tone) {
        ArenaBoxTone.Attack, ArenaBoxTone.Volt -> ArenaInk
        ArenaBoxTone.Surface, ArenaBoxTone.Outline -> ArenaText
    }

    Surface(
        modifier = modifier.fillMaxWidth().clip(shape),
        shape = shape,
        color = bg,
        contentColor = contentColor,
        border = border,
    ) {
        Column(
            modifier = Modifier.padding(padding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

/** High-contrast square-corner Arena CTA button matching `.ca-btn`. */
@Composable
internal fun ArenaButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: ArenaButtonTone = ArenaButtonTone.Attack,
    icon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    large: Boolean = false,
    small: Boolean = false,
    block: Boolean = false,
    enabled: Boolean = true,
) {
    val minHeight = when {
        large -> 68.dp
        small -> 44.dp
        else -> 52.dp
    }
    val fontSize = when {
        large -> 26.sp
        small -> 17.sp
        else -> 21.sp
    }
    val hPad = when {
        large -> 24.dp
        small -> 14.dp
        else -> 20.dp
    }
    val horizontalArrangement = if (block && trailingIcon != null) Arrangement.SpaceBetween else Arrangement.Center
    val shape = RectangleShape
    val sizeMod = modifier
        .then(if (block) Modifier.fillMaxWidth() else Modifier)
        .defaultMinSize(minHeight = minHeight)

    when (tone) {
        ArenaButtonTone.Attack, ArenaButtonTone.Volt, ArenaButtonTone.Dark -> {
            val bg = when (tone) {
                ArenaButtonTone.Attack -> ArenaAttack
                ArenaButtonTone.Volt -> ArenaVolt
                ArenaButtonTone.Dark -> ArenaInk
                else -> ArenaAttack
            }
            val fg = when (tone) {
                ArenaButtonTone.Dark -> ArenaVolt
                else -> ArenaInk
            }
            Button(
                onClick = onClick,
                enabled = enabled,
                shape = shape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = bg,
                    contentColor = fg,
                    disabledContainerColor = ArenaSurface2,
                    disabledContentColor = ArenaMuted,
                ),
                contentPadding = PaddingValues(horizontal = hPad, vertical = 10.dp),
                modifier = sizeMod,
            ) {
                ArenaButtonContent(
                    text = text,
                    fg = if (enabled) fg else ArenaMuted,
                    fontSize = fontSize,
                    icon = icon,
                    trailingIcon = trailingIcon,
                    block = block,
                    horizontalArrangement = horizontalArrangement,
                )
            }
        }

        ArenaButtonTone.Outline, ArenaButtonTone.Danger -> {
            val fg = if (tone == ArenaButtonTone.Danger) ArenaAttack else ArenaText
            val borderColor = if (!enabled) ArenaLine else fg
            OutlinedButton(
                onClick = onClick,
                enabled = enabled,
                shape = shape,
                border = BorderStroke(2.dp, borderColor),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color.Transparent,
                    contentColor = fg,
                    disabledContentColor = ArenaMuted,
                ),
                contentPadding = PaddingValues(horizontal = hPad, vertical = 10.dp),
                modifier = sizeMod,
            ) {
                ArenaButtonContent(
                    text = text,
                    fg = if (enabled) fg else ArenaMuted,
                    fontSize = fontSize,
                    icon = icon,
                    trailingIcon = trailingIcon,
                    block = block,
                    horizontalArrangement = horizontalArrangement,
                )
            }
        }

        ArenaButtonTone.Ghost -> {
            TextButton(
                onClick = onClick,
                enabled = enabled,
                shape = shape,
                contentPadding = PaddingValues(horizontal = hPad, vertical = 8.dp),
                modifier = sizeMod,
            ) {
                Text(
                    text = text.uppercase(),
                    color = if (enabled) ArenaText else ArenaMuted,
                    style = ArenaDisplayStyle.copy(
                        fontSize = fontSize,
                        lineHeight = fontSize,
                        textDecoration = TextDecoration.Underline,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ArenaButtonContent(
    text: String,
    fg: Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    icon: ImageVector?,
    trailingIcon: ImageVector?,
    block: Boolean,
    horizontalArrangement: Arrangement.Horizontal,
) {
    Row(
        modifier = Modifier.then(if (block) Modifier.fillMaxWidth() else Modifier),
        horizontalArrangement = horizontalArrangement,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
            }
            Text(
                text = text.uppercase(),
                color = fg,
                style = ArenaDisplayStyle.copy(fontSize = fontSize, lineHeight = fontSize),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailingIcon != null) {
            Icon(trailingIcon, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
        }
    }
}

/** Status badge matching `.ca-badge` and semantic modifiers. */
@Composable
internal fun ArenaBadge(
    text: String,
    tone: ArenaBoxTone = ArenaBoxTone.Surface,
    warn: Boolean = false,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
) {
    val bg = when {
        warn -> Color.Transparent
        tone == ArenaBoxTone.Attack -> ArenaAttack
        tone == ArenaBoxTone.Volt -> ArenaVolt
        else -> Color.Transparent
    }
    val fg = when {
        warn -> ArenaWarn
        tone == ArenaBoxTone.Attack || tone == ArenaBoxTone.Volt -> ArenaInk
        else -> ArenaText
    }
    val borderColor = when {
        warn -> ArenaWarn
        tone == ArenaBoxTone.Attack -> ArenaAttack
        tone == ArenaBoxTone.Volt -> ArenaVolt
        else -> ArenaLineStrong
    }
    Row(
        modifier = modifier
            .background(bg)
            .border(2.dp, borderColor)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
        }
        Text(
            text = text.uppercase(),
            color = fg,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
            maxLines = 1,
        )
    }
}

/** Alert callout matching `.ca-alert` (`Win` = volt, `Loss` = attack, `Warn` = warn). */
@Composable
internal fun ArenaAlert(
    title: String,
    detail: String,
    tone: ArenaAlertTone,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    val accent = when (tone) {
        ArenaAlertTone.Win -> ArenaVolt
        ArenaAlertTone.Loss -> ArenaAttack
        ArenaAlertTone.Warn -> ArenaWarn
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(ArenaSurface)
            .border(2.dp, accent)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = ArenaText)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = ArenaMuted)
        }
    }
}

/** Stat tile with 6dp left bar matching `.ca-stat`. */
@Composable
internal fun ArenaStatCard(
    label: String,
    value: String,
    tone: ArenaStatTone = ArenaStatTone.Neutral,
    modifier: Modifier = Modifier,
) {
    val stripe = when (tone) {
        ArenaStatTone.Up -> ArenaVolt
        ArenaStatTone.Down -> ArenaAttack
        ArenaStatTone.Neutral -> ArenaLineStrong
    }
    Column(
        modifier = modifier
            .background(ArenaSurface)
            .drawBehind {
                drawRect(color = stripe, topLeft = Offset.Zero, size = Size(6.dp.toPx(), size.height))
            }
            .padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = ArenaMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            text = value.uppercase(),
            style = ArenaDisplayStyle.copy(fontSize = 34.sp, lineHeight = 36.sp),
            color = ArenaText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Dashed-border empty state matching `.ca-empty`. */
@Composable
internal fun ArenaEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val stroke = Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f),
                )
                drawRect(color = ArenaLineStrong, style = stroke)
            }
            .padding(horizontal = 20.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = ArenaText, modifier = Modifier.size(36.dp))
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.titleLarge,
            color = ArenaText,
            textAlign = TextAlign.Center,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = ArenaMuted,
            textAlign = TextAlign.Center,
        )
        if (actionText != null && onAction != null) {
            Spacer(Modifier.height(4.dp))
            ArenaButton(text = actionText, onClick = onAction, icon = ArenaIcons.Plus)
        }
    }
}

/**
 * Horizontal daily pace bar matching `.ca-pace`:
 * diagonal hatched track, volt confirmed fill (plus optional live session overlay),
 * and protruding attack-red target marker at 90% (or minimum/scale).
 */
@Composable
internal fun ArenaPaceBar(
    confirmedMs: Long,
    pendingMs: Long,
    scaleMs: Long,
    minimumMs: Long,
    description: String,
    modifier: Modifier = Modifier,
) {
    val safeScale = scaleMs.coerceAtLeast(1L).toFloat()
    val confirmedFrac = (confirmedMs / safeScale).coerceIn(0f, 1f)
    val totalFrac = ((confirmedMs + pendingMs) / safeScale).coerceIn(0f, 1f)
    val targetFrac = (minimumMs / safeScale).coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .height(48.dp)
            .semantics { contentDescription = description },
    ) {
        val barHeight = 48.dp
        val markerWidth = 5.dp
        val markerOffset = (maxWidth - markerWidth) * targetFrac

        // Hatched background + volt progress fill
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight),
        ) {
            drawRect(color = ArenaHatchDark)
            clipRect {
                val stripeStep = 14.dp.toPx()
                val strokeW = 6.dp.toPx()
                var x = -size.height
                while (x < size.width + size.height) {
                    drawLine(
                        color = ArenaHatchLight,
                        start = Offset(x, size.height),
                        end = Offset(x + size.height * 0.65f, 0f),
                        strokeWidth = strokeW,
                    )
                    x += stripeStep
                }
            }
            if (totalFrac > confirmedFrac) {
                drawRect(
                    color = ArenaVolt.copy(alpha = 0.32f),
                    topLeft = Offset.Zero,
                    size = Size(size.width * totalFrac, size.height),
                )
            }
            if (confirmedFrac > 0f) {
                drawRect(
                    color = ArenaVolt,
                    topLeft = Offset.Zero,
                    size = Size(size.width * confirmedFrac, size.height),
                )
            }
        }

        // Protruding red line marker (minimum = 90%)
        Box(
            modifier = Modifier
                .offset(x = markerOffset, y = (-8).dp)
                .width(markerWidth)
                .height(64.dp)
                .background(ArenaAttack),
        )
    }
}

/** Flat progress bar matching `.ca-bar`. */
@Composable
internal fun ArenaProgressBar(
    fraction: Float,
    description: String,
    attackTone: Boolean = false,
    height: Dp = 16.dp,
    modifier: Modifier = Modifier,
) {
    val clamped = fraction.coerceIn(0f, 1f)
    val fill = if (attackTone) ArenaAttack else ArenaVolt
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(ArenaSurface2)
            .semantics { contentDescription = description },
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .fillMaxHeight()
                    .background(fill),
            )
        }
    }
}

/** Segmented block tracker matching `.ca-segments`. */
@Composable
internal fun ArenaBlockSegments(
    completedBlocks: Int,
    hasActive: Boolean,
    totalBlocks: Int,
    modifier: Modifier = Modifier,
) {
    val count = totalBlocks.coerceIn(1, 14)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (i in 0 until count) {
            val isDone = i < completedBlocks
            val isNow = !isDone && hasActive && i == completedBlocks
            val bg = when {
                isDone -> ArenaVolt
                isNow -> ArenaAttack
                else -> ArenaSurface2
            }
            val border = when {
                isDone -> ArenaVolt
                isNow -> ArenaAttack
                else -> ArenaLineStrong
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(22.dp)
                    .background(bg)
                    .border(2.dp, border),
            )
        }
    }
}

/** Circular countdown / elapsed ring matching `.ca-ring`. */
@Composable
internal fun ArenaRingClock(
    timeText: String,
    progressFraction: Float?,
    finalWarning: Boolean,
    doneOrExpired: Boolean,
    modifier: Modifier = Modifier,
) {
    val arcColor = when {
        doneOrExpired -> ArenaAttack
        finalWarning -> ArenaWarn
        else -> ArenaVolt
    }
    val textColor = when {
        doneOrExpired -> ArenaAttack
        finalWarning -> ArenaWarn
        else -> ArenaText
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(264.dp)
                .aspectRatio(1f),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                val stroke = Stroke(width = 18.dp.toPx(), cap = StrokeCap.Butt)
                drawArc(
                    color = ArenaSurface2,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = stroke,
                )
                val sweep = ((progressFraction ?: 1f).coerceIn(0f, 1f)) * 360f
                if (sweep > 0f) {
                    drawArc(
                        color = arcColor,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        style = stroke,
                    )
                }
            }
            Text(
                text = timeText,
                color = textColor,
                style = ArenaDisplayStyle.copy(fontSize = 54.sp, lineHeight = 56.sp),
                maxLines = 1,
            )
        }
    }
}

/** Split-flap style window display matching `.ca-flip` (`03 : 00`). */
@Composable
internal fun ArenaSplitFlap(
    hours: Int,
    minutes: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FlipCell(hours.toString().padStart(2, '0'))
        Text(":", style = ArenaDisplayStyle.copy(fontSize = 44.sp, lineHeight = 44.sp), color = ArenaText)
        FlipCell(minutes.toString().padStart(2, '0'))
    }
}

@Composable
private fun FlipCell(value: String) {
    Box(
        modifier = Modifier
            .background(ArenaSurface2)
            .drawBehind {
                val bar = 4.dp.toPx()
                drawRect(color = ArenaAttack, topLeft = Offset(0f, size.height - bar), size = Size(size.width, bar))
            }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = value,
            style = ArenaDisplayStyle.copy(fontSize = 46.sp, lineHeight = 46.sp),
            color = ArenaText,
        )
    }
}

/** Checkable target row matching `.ca-tasks` with square checkbox and semantic badge. */
@Composable
internal fun ArenaTaskRow(
    title: String,
    done: Boolean,
    highStakes: Boolean,
    plannedMinutes: Int,
    onToggleDone: () -> Unit,
    onStart: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(ArenaSurface)
            .clickable(onClick = onToggleDone)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .background(if (done) ArenaAttack else Color.Transparent)
                    .border(2.dp, if (done) ArenaAttack else ArenaLineStrong),
                contentAlignment = Alignment.Center,
            ) {
                if (done) {
                    Icon(ArenaIcons.Check, contentDescription = "Completed", tint = ArenaInk, modifier = Modifier.size(14.dp))
                }
            }
            Text(
                text = title,
                color = if (done) ArenaMuted else ArenaText,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                done -> ArenaBadge("Taken", tone = ArenaBoxTone.Volt)
                highStakes -> ArenaBadge("High stakes", tone = ArenaBoxTone.Attack)
                else -> ArenaBadge("${plannedMinutes}m")
            }
            if (!done && onStart != null) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(ArenaSurface2)
                        .border(2.dp, ArenaLineStrong)
                        .clickable(onClick = onStart),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(ArenaIcons.Play, contentDescription = "Attack target", tint = ArenaVolt, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}
