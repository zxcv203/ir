package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.SensorsOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ir.IrFormat
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.AmberMuted
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.HardwareBorder
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.KeyCapHighlight
import com.example.ui.theme.KeyCapSurface
import com.example.ui.theme.PowerCrimson
import com.example.ui.theme.PowerCrimsonBright
import com.example.ui.theme.PowerCrimsonContainer
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusEmeraldContainer

enum class HardwareKeyVariant {
    DEFAULT,
    AMBER,
    POWER
}

/**
 * Tactile recessed matte hardware button with spring press scale and haptic tick.
 */
@Composable
fun HardwareKeyButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    subLabel: String? = null,
    variant: HardwareKeyVariant = HardwareKeyVariant.DEFAULT,
    shape: Shape = RoundedCornerShape(18.dp),
    height: Dp = 64.dp,
    tag: String? = null,
    repeatOnHold: Boolean = false
) {
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "key_scale"
    )

    // Hold-to-repeat for Volume & Channel rockers
    LaunchedEffect(isPressed, repeatOnHold) {
        if (repeatOnHold && isPressed) {
            kotlinx.coroutines.delay(400L)
            while (true) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
                kotlinx.coroutines.delay(260L)
            }
        }
    }

    val topColor = when (variant) {
        HardwareKeyVariant.POWER -> PowerCrimsonContainer.copy(alpha = 0.95f)
        HardwareKeyVariant.AMBER -> AmberMuted
        HardwareKeyVariant.DEFAULT -> KeyCapSurface
    }
    val bottomColor = when (variant) {
        HardwareKeyVariant.POWER -> Color(0xFF281210)
        HardwareKeyVariant.AMBER -> Color(0xFF261A07)
        HardwareKeyVariant.DEFAULT -> MaterialTheme.colorScheme.surfaceContainer
    }
    val borderColor = when {
        isPressed && variant == HardwareKeyVariant.POWER -> PowerCrimsonBright
        isPressed -> AmberPrimary
        variant == HardwareKeyVariant.POWER -> PowerCrimson.copy(alpha = 0.55f)
        variant == HardwareKeyVariant.AMBER -> AmberPrimary.copy(alpha = 0.6f)
        else -> KeyCapHighlight.copy(alpha = 0.6f)
    }
    val contentColor = when (variant) {
        HardwareKeyVariant.POWER -> PowerCrimsonBright
        HardwareKeyVariant.AMBER -> AmberGlow
        HardwareKeyVariant.DEFAULT -> InkPrimary
    }

    val baseModifier = modifier
        .scale(scale)
        .height(height)
        .clip(shape)
        .then(if (tag != null) Modifier.testTag(tag) else Modifier)

    Surface(
        modifier = baseModifier
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = if (variant == HardwareKeyVariant.POWER) PowerCrimson else AmberPrimary),
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                }
            ),
        shape = shape,
        border = BorderStroke(1.dp, borderColor),
        color = Color.Transparent,
        tonalElevation = 2.dp
    ) {
        Box(
            modifier = Modifier
                .background(Brush.verticalGradient(listOf(topColor, bottomColor)))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            if (icon != null && label.isBlank()) {
                Icon(
                    imageVector = icon,
                    contentDescription = subLabel ?: "Remote button",
                    tint = contentColor,
                    modifier = Modifier.size(24.dp)
                )
            } else if (icon != null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = contentColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subLabel.isNullOrBlank()) {
                        Text(
                            text = subLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Animated amber IR LED indicator that briefly flares whenever a signal fires.
 */
@Composable
fun IrLedPulseIndicator(
    pulseSequenceId: Long,
    hasEmitter: Boolean,
    modifier: Modifier = Modifier
) {
    val ringScale = remember { Animatable(1f) }
    val ringAlpha = remember { Animatable(0f) }

    LaunchedEffect(pulseSequenceId) {
        if (pulseSequenceId > 0L) {
            ringScale.snapTo(1f)
            ringAlpha.snapTo(0.95f)
            ringScale.animateTo(2.4f, animationSpec = tween(360))
            ringAlpha.animateTo(0f, animationSpec = tween(180))
        }
    }

    val dotColor = if (pulseSequenceId > 0L || hasEmitter) AmberGlow else InkSecondary

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier.size(18.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .scale(ringScale.value)
                    .alpha(ringAlpha.value)
                    .clip(CircleShape)
                    .background(AmberPrimary)
            )
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(if (hasEmitter) StatusEmerald else dotColor)
            )
        }
        Text(
            text = if (hasEmitter) "IR ON" else "SIM",
            style = MaterialTheme.typography.labelSmall,
            color = if (hasEmitter) StatusEmerald else AmberGlow
        )
    }
}

/**
 * Hardware availability banner shown at the top of the Home screen.
 */
@Composable
fun IrHardwareStatusBanner(
    hasEmitter: Boolean,
    carrierRangeLabel: String?,
    modifier: Modifier = Modifier
) {
    val border = if (hasEmitter) StatusEmerald.copy(alpha = 0.45f) else AmberPrimary.copy(alpha = 0.55f)
    val bg = if (hasEmitter) StatusEmeraldContainer else AmberMuted.copy(alpha = 0.65f)
    val iconColor = if (hasEmitter) StatusEmerald else AmberGlow
    val title = if (hasEmitter) "IR Blaster Ready" else "No IR Emitter Detected"
    val subtitle = if (hasEmitter) {
        val range = carrierRangeLabel?.let { " • Range $it" } ?: ""
        "Hardware emitter online$range"
    } else {
        "Preview mode active • Signals validated & animated without crashing"
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ir_hardware_status_banner"),
        shape = RoundedCornerShape(18.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (hasEmitter) Icons.Rounded.Sensors else Icons.Rounded.SensorsOff,
                    contentDescription = title,
                    tint = iconColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = InkPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSecondary
                )
            }
        }
    }
}

/**
 * Compact monospace pill showing IR protocol encoding (NEC, PRONTO, RAW).
 */
@Composable
fun FormatBadge(
    format: IrFormat,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        border = BorderStroke(1.dp, HardwareBorder)
    ) {
        Text(
            text = format.name,
            style = MaterialTheme.typography.labelSmall,
            color = AmberGlow,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
