package com.example.core.design

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R

/**
 * Spatial ambient background with deep obsidian-navy gradient and radial cyan/blue glow orbs.
 */
@Composable
fun SpatialBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val clay = LocalClayColors.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(clay.background, clay.backgroundEnd, clay.background)
                )
            )
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(clay.ambientGlowTeal, Color.Transparent),
                        center = Offset(size.width * 0.15f, size.height * 0.12f),
                        radius = size.width * 0.9f
                    ),
                    radius = size.width * 0.9f,
                    center = Offset(size.width * 0.15f, size.height * 0.12f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(clay.ambientGlowBlue, Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.35f),
                        radius = size.width * 0.85f
                    ),
                    radius = size.width * 0.85f,
                    center = Offset(size.width * 0.88f, size.height * 0.35f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(clay.ambientGlowTeal.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.88f),
                        radius = size.width * 0.85f
                    ),
                    radius = size.width * 0.85f,
                    center = Offset(size.width * 0.5f, size.height * 0.88f)
                )
            },
        content = content
    )
}

/**
 * App brand mark built from the user's launcher artwork (res/drawable/ic_launcher_art)
 * inside a luminous frosted-glass frame. Used in the drawer, about/settings and reports.
 */
@Composable
fun SpatialBrandLogo(
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val clay = LocalClayColors.current
    val shape = RoundedCornerShape(size * 0.28f)
    Box(
        modifier = modifier
            .size(size)
            .shadow(
                elevation = 12.dp,
                shape = shape,
                clip = false,
                ambientColor = clay.cyan.copy(alpha = 0.42f),
                spotColor = Color.Black.copy(alpha = 0.35f)
            )
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF0E2A45), Color(0xFF17406A))
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(clay.cyan.copy(alpha = 0.85f), clay.primary.copy(alpha = 0.45f))
                ),
                shape = shape
            )
            .padding(size * 0.055f),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_launcher_art),
            contentDescription = "وقت و حقوق پرو | My Time & Salary Pro",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(size * 0.22f))
        )
    }
}

/**
 * Translucent frosted Glassmorphism card with luminous hairline border and soft vertical sheen.
 */
@Composable
fun ClayCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    containerColor: Color = LocalClayColors.current.surface,
    elevation: Dp = 0.dp,
    borderColor: Color? = null,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val clay = LocalClayColors.current
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.98f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "glassCardScale"
    )

    val clickMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = ripple(color = clay.cyan.copy(alpha = 0.20f)),
            onClick = onClick
        )
    } else Modifier

    val borderBrush = if (borderColor != null) {
        Brush.linearGradient(listOf(borderColor.copy(alpha = 0.72f), borderColor.copy(alpha = 0.22f)))
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = if (clay.isDark) 0.22f else 0.90f),
                clay.glassBorder.copy(alpha = if (clay.isDark) 0.16f else 0.55f)
            )
        )
    }

    val topSheen = if (clay.isDark) Color.White.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.45f)

    Column(
        modifier = modifier
            .scale(scale)
            .shadow(
                elevation = if (clay.isDark) 16.dp else 10.dp,
                shape = shape,
                clip = false,
                ambientColor = clay.cyan.copy(alpha = if (clay.isDark) 0.18f else 0.10f),
                spotColor = if (clay.isDark) Color.Black.copy(alpha = 0.55f) else Color(0xFF1E3A5F).copy(alpha = 0.22f)
            )
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        containerColor.copy(alpha = (containerColor.alpha + 0.08f).coerceAtMost(1f)),
                        containerColor
                    )
                )
            )
            .background(
                Brush.verticalGradient(
                    colors = listOf(topSheen, Color.Transparent),
                    startY = 0f,
                    endY = 180f
                )
            )
            // Matte frosted-glass micro texture (kept subtle on both dark and light themes)
            .drawBehind {
                val step = 16.dp.toPx()
                val baseRadius = 0.8.dp.toPx()
                val grain = if (clay.isDark) Color.White.copy(alpha = 0.032f) else Color.White.copy(alpha = 0.38f)
                var y = step * 0.5f
                var row = 0
                while (y < size.height) {
                    var x = if (row % 2 == 0) step * 0.5f else step
                    while (x < size.width) {
                        val radius = if (((row + (x / step).toInt()) % 3) == 0) baseRadius * 1.15f else baseRadius * 0.7f
                        drawCircle(color = grain, radius = radius, center = Offset(x, y))
                        x += step
                    }
                    y += step * 0.88f
                    row++
                }
            }
            .border(1.dp, borderBrush, shape)
            .then(clickMod)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun ClayButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = LocalClayColors.current.primary,
    contentColor: Color = Color.White,
    icon: ImageVector? = null,
    outlined: Boolean = false,
    testTag: String? = null
) {
    val clay = LocalClayColors.current
    val shape = RoundedCornerShape(16.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "glassBtnScale"
    )

    val tagMod = if (testTag != null) Modifier.testTag(testTag) else Modifier
    val fg = when {
        !enabled -> clay.textSecondary.copy(alpha = 0.55f)
        outlined -> containerColor
        else -> contentColor
    }
    val bgBrush = when {
        !enabled -> Brush.horizontalGradient(listOf(clay.secondarySurface.copy(alpha = 0.4f), clay.secondarySurface.copy(alpha = 0.4f)))
        outlined -> Brush.verticalGradient(listOf(containerColor.copy(alpha = 0.14f), containerColor.copy(alpha = 0.08f)))
        else -> Brush.horizontalGradient(
            listOf(
                containerColor.copy(alpha = 0.94f),
                containerColor
            )
        )
    }
    val borderBrush = when {
        !enabled -> Brush.linearGradient(listOf(Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.05f)))
        outlined -> Brush.linearGradient(listOf(containerColor.copy(alpha = 0.65f), containerColor.copy(alpha = 0.25f)))
        else -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.10f)))
    }

    Row(
        modifier = modifier
            .then(tagMod)
            .heightIn(min = 48.dp)
            .scale(scale)
            .shadow(
                elevation = if (enabled && !outlined) 9.dp else 0.dp,
                shape = shape,
                clip = false,
                ambientColor = containerColor.copy(alpha = 0.42f),
                spotColor = containerColor.copy(alpha = 0.32f)
            )
            .clip(shape)
            .background(bgBrush)
            .border(1.dp, borderBrush, shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = fg.copy(alpha = 0.24f)),
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            color = fg,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun ClayIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = LocalClayColors.current.secondarySurface,
    tint: Color = LocalClayColors.current.textPrimary,
    testTag: String? = null
) {
    val clay = LocalClayColors.current
    Box(
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = false, radius = 24.dp, color = clay.cyan.copy(alpha = 0.28f)),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(containerColor)
                .border(1.dp, clay.glassBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
fun ClayStatCard(
    title: String,
    value: String,
    accentColor: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null
) {
    val clay = LocalClayColors.current
    ClayCard(
        modifier = modifier,
        cornerRadius = 20.dp,
        borderColor = accentColor.copy(alpha = 0.42f),
        onClick = onClick,
        contentPadding = PaddingValues(13.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(accentColor.copy(alpha = 0.18f))
                    .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = clay.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(9.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = clay.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = accentColor.copy(alpha = 0.9f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ClayStatusBadge(
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = color,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun ClayProgressBar(
    progress: Float,
    color: Color = LocalClayColors.current.cyan,
    modifier: Modifier = Modifier
) {
    val clay = LocalClayColors.current
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(50))
            .background(clay.secondarySurface.copy(alpha = 0.8f))
            .border(1.dp, clay.glassBorder, RoundedCornerShape(50))
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(clamped)
                    .clip(RoundedCornerShape(50))
                    .background(Brush.horizontalGradient(listOf(clay.primary, color)))
            )
        }
    }
}

@Composable
fun ClayInput(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    isError: Boolean = false,
    supportingText: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    trailingIcon: @Composable (() -> Unit)? = null
) {
    val clay = LocalClayColors.current
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = clay.textSecondary,
            modifier = Modifier.padding(bottom = 4.dp, start = 4.dp, end = 4.dp)
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = {
                if (placeholder.isNotEmpty()) {
                    Text(placeholder, color = clay.textSecondary.copy(alpha = 0.6f))
                }
            },
            singleLine = singleLine,
            isError = isError,
            keyboardOptions = keyboardOptions,
            trailingIcon = trailingIcon,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = clay.textPrimary,
                unfocusedTextColor = clay.textPrimary,
                focusedContainerColor = clay.secondarySurface.copy(alpha = 0.70f),
                unfocusedContainerColor = clay.secondarySurface.copy(alpha = 0.40f),
                focusedBorderColor = clay.cyan,
                unfocusedBorderColor = clay.glassBorder,
                cursorColor = clay.cyan,
                errorBorderColor = clay.red
            )
        )
        if (!supportingText.isNullOrBlank()) {
            Text(
                text = supportingText,
                style = MaterialTheme.typography.labelSmall,
                color = if (isError) clay.red else clay.textSecondary,
                modifier = Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp)
            )
        }
    }
}

@Composable
fun <T> ClayDropdown(
    label: String,
    options: List<T>,
    selected: T,
    optionLabel: (T) -> String,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val clay = LocalClayColors.current
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = clay.textSecondary,
            modifier = Modifier.padding(bottom = 4.dp, start = 4.dp, end = 4.dp)
        )
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(clay.secondarySurface.copy(alpha = 0.6f))
                    .border(1.dp, clay.glassBorder, RoundedCornerShape(16.dp))
                    .clickable { expanded = true }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = optionLabel(selected),
                    style = MaterialTheme.typography.bodyLarge,
                    color = clay.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = clay.cyan)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(if (clay.isDark) ClayPalette.DarkSurfaceSolid else Color.White)
            ) {
                options.forEach { item ->
                    DropdownMenuItem(
                        text = { Text(optionLabel(item), color = clay.textPrimary) },
                        onClick = {
                            onSelected(item)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun ClayTabBar(
    tabs: List<String>,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val clay = LocalClayColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(clay.secondarySurface.copy(alpha = 0.65f))
            .border(1.dp, clay.glassBorder, RoundedCornerShape(16.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        tabs.forEachIndexed { idx, title ->
            val active = idx == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (active) Brush.horizontalGradient(listOf(clay.primary.copy(alpha = 0.85f), clay.cyan.copy(alpha = 0.55f)))
                        else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                    )
                    .then(
                        if (active) Modifier.border(1.dp, clay.cyan.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                        else Modifier
                    )
                    .clickable { onTabSelected(idx) }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (active) Color.White else clay.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ClayCalendarCell(
    dayLabel: String,
    isToday: Boolean,
    isSelected: Boolean,
    statusColor: Color?,
    isWeekend: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clay = LocalClayColors.current
    val bgBrush = when {
        isSelected -> Brush.radialGradient(listOf(clay.cyan.copy(alpha = 0.55f), clay.primary))
        statusColor != null -> Brush.verticalGradient(listOf(statusColor.copy(alpha = 0.22f), statusColor.copy(alpha = 0.12f)))
        isWeekend -> Brush.verticalGradient(listOf(clay.red.copy(alpha = 0.08f), Color.Transparent))
        else -> Brush.verticalGradient(listOf(clay.secondarySurface.copy(alpha = 0.35f), Color.Transparent))
    }
    val textColor = when {
        isSelected -> Color.White
        isToday -> clay.cyan
        isWeekend -> clay.red
        else -> clay.textPrimary
    }
    val borderColor = when {
        isSelected -> clay.cyan
        isToday -> clay.cyan.copy(alpha = 0.85f)
        statusColor != null -> statusColor.copy(alpha = 0.45f)
        else -> clay.glassBorder.copy(alpha = 0.28f)
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .aspectRatio(1f)
            .padding(2.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(bgBrush)
            .border(if (isToday || isSelected) 1.5.dp else 0.75.dp, borderColor, RoundedCornerShape(13.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = dayLabel,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Medium
                ),
                color = textColor,
                textAlign = TextAlign.Center
            )
            if (statusColor != null && !isSelected) {
                Spacer(Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
            }
        }
    }
}

@Composable
fun ClayChartCard(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val clay = LocalClayColors.current
    ClayCard(modifier = modifier, cornerRadius = 22.dp) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = clay.textPrimary)
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = clay.textSecondary)
        }
        Spacer(Modifier.height(12.dp))
        content()
    }
}

@Composable
fun ClayEmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val clay = LocalClayColors.current
    ClayCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = clay.secondarySurface.copy(alpha = 0.45f),
        borderColor = clay.cyan.copy(alpha = 0.25f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(clay.cyan.copy(alpha = 0.14f))
                    .border(1.dp, clay.cyan.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = clay.cyan, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = clay.textPrimary, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = clay.textSecondary, textAlign = TextAlign.Center)
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(14.dp))
                ClayButton(text = actionLabel, onClick = onAction)
            }
        }
    }
}

@Composable
fun ClayDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmText: String,
    onConfirm: () -> Unit,
    dismissText: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val clay = LocalClayColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (clay.isDark) ClayPalette.DarkSurfaceSolid else Color.White,
        shape = RoundedCornerShape(26.dp),
        title = { Text(title, style = MaterialTheme.typography.titleLarge, color = clay.textPrimary) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp), content = content) },
        confirmButton = { ClayButton(text = confirmText, onClick = onConfirm) },
        dismissButton = dismissText?.let {
            {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, clay.glassBorder)
                ) {
                    Text(it, color = clay.textSecondary)
                }
            }
        }
    )
}

@Composable
fun SpatialSectionHeader(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    val clay = LocalClayColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            if (onBack != null) {
                ClayIconButton(
                    icon = androidx.compose.material.icons.Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack,
                    tint = clay.cyan
                )
                Spacer(Modifier.width(8.dp))
            }
            Column {
                Text(title, style = MaterialTheme.typography.headlineMedium, color = clay.textPrimary)
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, style = MaterialTheme.typography.labelSmall, color = clay.textSecondary)
                }
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun SpatialGlowingRingProgress(
    progress: Float,
    ringColor: Color = LocalClayColors.current.cyan,
    secondaryColor: Color = LocalClayColors.current.primary,
    strokeWidth: Dp = 10.dp,
    size: Dp = 176.dp,
    centerContent: @Composable BoxScope.() -> Unit
) {
    val clay = LocalClayColors.current
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val s = strokeWidth.toPx()
            val inset = s * 1.4f
            val arcSize = Size(this.size.width - inset * 2f, this.size.height - inset * 2f)
            val topLeft = Offset(inset, inset)
            // Soft outer halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ringColor.copy(alpha = if (clay.isDark) 0.22f else 0.18f), Color.Transparent),
                    radius = this.size.minDimension / 2f
                ),
                radius = this.size.minDimension / 2f
            )
            // Track circle
            drawArc(
                color = ringColor.copy(alpha = 0.16f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = s, cap = StrokeCap.Round)
            )
            // Progress glowing arc
            val sweep = (clamped * 360f).coerceAtLeast(if (clamped > 0f) 4f else 0f)
            drawArc(
                brush = Brush.sweepGradient(listOf(secondaryColor, ringColor, secondaryColor)),
                startAngle = -90f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = s, cap = StrokeCap.Round)
            )
            // Subtle inner glass disc (theme-aware)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = if (clay.isDark) {
                        listOf(Color(0xFF0E2238), Color(0xFF091524))
                    } else {
                        listOf(Color.White, Color(0xFFEAF4FF))
                    }
                ),
                radius = (arcSize.minDimension / 2f) - s * 0.65f
            )
        }
        centerContent()
    }
}

@Composable
fun SpatialMiniBar(
    values: List<Float>,
    activeColor: Color = LocalClayColors.current.cyan,
    secondaryColor: Color = LocalClayColors.current.primary,
    modifier: Modifier = Modifier
) {
    val maxV = (values.maxOrNull() ?: 1f).coerceAtLeast(0.01f)
    Canvas(modifier = modifier) {
        if (values.isEmpty()) return@Canvas
        val gap = 6.dp.toPx()
        val barW = ((size.width - gap * (values.size - 1)) / values.size).coerceAtLeast(4f)
        values.forEachIndexed { idx, v ->
            val frac = (v / maxV).coerceIn(0.08f, 1f)
            val bh = size.height * frac
            val x = idx * (barW + gap)
            drawRoundRect(
                color = activeColor.copy(alpha = 0.12f),
                topLeft = Offset(x, 0f),
                size = Size(barW, size.height),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            )
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(activeColor, secondaryColor)),
                topLeft = Offset(x, size.height - bh),
                size = Size(barW, bh),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            )
        }
    }
}

/**
 * Dashed frosted glass dropzone card matching Screen 11 (Excel Data Manager).
 */
@Composable
fun SpatialDashedCard(
    borderColor: Color = LocalClayColors.current.teal,
    cornerRadius: Dp = 24.dp,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val clay = LocalClayColors.current
    val shape = RoundedCornerShape(cornerRadius)
    val clickMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(color = borderColor.copy(alpha = 0.25f)),
            onClick = onClick
        )
    } else Modifier
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(borderColor.copy(alpha = if (clay.isDark) 0.10f else 0.08f), clay.surface)
                )
            )
            .then(clickMod)
            .drawBehind {
                drawRoundRect(
                    color = borderColor.copy(alpha = 0.65f),
                    cornerRadius = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx()),
                    style = Stroke(
                        width = 1.6.dp.toPx(),
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                            floatArrayOf(14f, 10f), 0f
                        )
                    )
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content
        )
    }
}
