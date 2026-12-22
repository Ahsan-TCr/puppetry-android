package {{PACKAGE_NAME}}.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.engine.BlueprintState
import java.util.Locale

fun BlueprintState.cardShape(): Shape = RoundedCornerShape(cardCornerDp.dp)

fun BlueprintState.buttonShape(): Shape = when (buttonStyle.uppercase(Locale.ROOT)) {
    "PILL" -> CircleShape
    "SHARP" -> RoundedCornerShape(4.dp)
    else -> RoundedCornerShape(12.dp)
}

fun BlueprintState.densityPaddingDp(): Dp = when (contentDensity.uppercase(Locale.ROOT)) {
    "COMPACT" -> 10.dp
    "SPACIOUS" -> 22.dp
    else -> 16.dp
}

/**
 * Adaptive card primitive that dynamically morphs corner radius, elevation,
 * borders, gradients, and internal padding according to [AppBlueprint.stateFlow].
 */
@Composable
fun AdaptiveCard(
    modifier: Modifier = Modifier,
    shape: Shape? = null,
    containerColor: Color? = null,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues? = null,
    applyDefaultPadding: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val skin = blueprint.uiSkin.uppercase(Locale.ROOT)
    val resolvedShape = shape ?: blueprint.cardShape()
    val resolvedPadding = contentPadding ?: if (applyDefaultPadding) {
        PaddingValues(blueprint.densityPaddingDp())
    } else {
        PaddingValues(0.dp)
    }

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    val resolvedColor = containerColor ?: when (skin) {
        "CLEAN_FLAT" -> MaterialTheme.colorScheme.surface
        "GLASS_MODERN" -> MaterialTheme.colorScheme.surface.copy(alpha = 0.80f)
        "BOLD_CONTRAST" -> MaterialTheme.colorScheme.surfaceContainerHighest
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }

    val resolvedBorder: BorderStroke? = when (skin) {
        "CLEAN_FLAT" -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        "GLASS_MODERN" -> BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                listOf(primary.copy(alpha = 0.42f), secondary.copy(alpha = 0.22f))
            )
        )
        "BOLD_CONTRAST" -> BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.80f))
        else -> null
    }

    val resolvedTonalElevation: Dp = when (skin) {
        "CLEAN_FLAT", "BOLD_CONTRAST" -> 0.dp
        "GLASS_MODERN" -> 1.dp
        else -> blueprint.cardElevationDp.dp
    }

    val resolvedShadowElevation: Dp = when (skin) {
        "CLEAN_FLAT", "BOLD_CONTRAST" -> 0.dp
        "GLASS_MODERN" -> (blueprint.cardElevationDp / 2).dp
        else -> blueprint.cardElevationDp.dp
    }

    val glassModifier = if (skin == "GLASS_MODERN" && containerColor == null) {
        Modifier.background(
            brush = Brush.verticalGradient(
                listOf(
                    primary.copy(alpha = 0.08f),
                    secondary.copy(alpha = 0.05f)
                )
            ),
            shape = resolvedShape
        )
    } else {
        Modifier
    }

    val useBounce = remember(blueprint.modeExtrasJson) {
        blueprint.extraString("tap_animation", "RIPPLE").equals("BOUNCE", ignoreCase = true)
    }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val bounceScale by animateFloatAsState(
        targetValue = if (onClick != null && useBounce && isPressed) 0.96f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "adaptive_card_bounce"
    )

    val interactiveModifier = if (onClick != null) {
        modifier
            .graphicsLayer {
                scaleX = bounceScale
                scaleY = bounceScale
            }
            .clip(resolvedShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
    } else {
        modifier
    }

    Surface(
        modifier = interactiveModifier,
        shape = resolvedShape,
        color = resolvedColor,
        border = resolvedBorder,
        tonalElevation = resolvedTonalElevation,
        shadowElevation = resolvedShadowElevation
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(glassModifier)
                .padding(resolvedPadding),
            content = content
        )
    }
}

/**
 * Adaptive button shaped by [BlueprintState.buttonStyle] ("PILL", "ROUNDED", "SHARP").
 */
@Composable
fun AdaptiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    isOutlined: Boolean = false,
    enabled: Boolean = true
) {
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val shape = blueprint.buttonShape()

    val innerContent: @Composable () -> Unit = {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(text = text, fontWeight = FontWeight.SemiBold)
    }

    if (isOutlined) {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            enabled = enabled
        ) {
            innerContent()
        }
    } else {
        Button(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            enabled = enabled
        ) {
            innerContent()
        }
    }
}

/**
 * Bespoke empty-state card driven by [BlueprintState.emptyStateTitle],
 * [BlueprintState.emptyStateSubtitle], and [BlueprintState.primaryActionText].
 */
@Composable
fun BespokeEmptyState(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    titleOverride: String? = null,
    subtitleOverride: String? = null,
    actionTextOverride: String? = null,
    onPrimaryAction: (() -> Unit)? = null
) {
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val title = titleOverride?.takeIf { it.isNotBlank() } ?: blueprint.emptyStateTitle
    val subtitle = subtitleOverride?.takeIf { it.isNotBlank() } ?: blueprint.emptyStateSubtitle
    val actionLabel = actionTextOverride?.takeIf { it.isNotBlank() } ?: blueprint.primaryActionText

    AdaptiveCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(56.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (onPrimaryAction != null) {
                Spacer(modifier = Modifier.height(4.dp))
                AdaptiveButton(
                    text = actionLabel,
                    onClick = onPrimaryAction
                )
            }
        }
    }
}
