package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

/**
 * Total bottom clearance (in Dp) required by scrollable lists and bottom action bars
 * so content never hides behind the independent floating navigation dock or system nav bar.
 */
val LocalBottomOverlayClearance = compositionLocalOf<Dp> { 16.dp }

sealed interface NavIcon {
    data class Vector(val imageVector: ImageVector) : NavIcon
    data class Drawable(@param:DrawableRes val resId: Int) : NavIcon
}

data class FloatingNavItem(
    val route: String,
    val label: String,
    val selectedIcon: NavIcon,
    val unselectedIcon: NavIcon,
    val testTag: String
)

/**
 * Sleek detached floating navigation pill with large crisp icons.
 * The active emerald pill expands horizontally to show the active destination's label
 * beside its icon, tracking [pagerPosition] directly in real time for instant directional motion.
 */
@Composable
fun FloatingBottomNavBar(
    items: List<FloatingNavItem>,
    pagerPosition: Float,
    currentIndex: Int,
    onSelect: (Int, FloatingNavItem) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp),
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
        ),
        shadowElevation = 14.dp,
        tonalElevation = 0.dp
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            val count = items.size.coerceAtLeast(1)
            val clampedOffset = pagerPosition.coerceIn(0f, (count - 1).toFloat())
            val totalWidth = maxWidth
            val density = LocalDensity.current

            // Compute proportional widths directly from pager offset so the pill tracks swipes 1:1
            val activeExtra = 0.85f
            val weights = FloatArray(count) { i ->
                val proximity = (1f - abs(clampedOffset - i)).coerceIn(0f, 1f)
                1f + proximity * activeExtra
            }
            val weightSum = weights.sum().coerceAtLeast(1f)
            val slotWidths = Array(count) { i -> totalWidth * (weights[i] / weightSum) }
            val slotStartPx = FloatArray(count)
            var runningPx = 0f
            for (i in 0 until count) {
                slotStartPx[i] = runningPx
                runningPx += with(density) { slotWidths[i].toPx() }
            }

            val lowerIdx = clampedOffset.toInt().coerceIn(0, count - 1)
            val upperIdx = (lowerIdx + 1).coerceIn(0, count - 1)
            val frac = clampedOffset - lowerIdx
            val pillStartPx = slotStartPx[lowerIdx] + (slotStartPx[upperIdx] - slotStartPx[lowerIdx]) * frac
            val pillWidth = slotWidths[lowerIdx] + (slotWidths[upperIdx] - slotWidths[lowerIdx]) * frac

            // Sliding emerald pill driven directly by pager position
            Box(
                modifier = Modifier
                    .width(pillWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        translationX = pillStartPx
                    }
                    .clip(RoundedCornerShape(26.dp))
                    .background(MaterialTheme.colorScheme.primary)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { index, item ->
                    val proximity = (1f - abs(clampedOffset - index)).coerceIn(0f, 1f)
                    val isSelected = index == currentIndex
                    val showLabel = proximity > 0.35f
                    val contentColor by animateColorAsState(
                        targetValue = if (proximity > 0.5f) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = tween(durationMillis = 80),
                        label = "dock_content_color"
                    )
                    val interactionSource = remember { MutableInteractionSource() }
                    val iconScale = 1f + (proximity * 0.08f)

                    Box(
                        modifier = Modifier
                            .width(slotWidths[index])
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(26.dp))
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                onClick = { onSelect(index, item) }
                            )
                            .testTag(item.testTag),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = if (showLabel) 6.dp else 0.dp)
                        ) {
                            val icon = if (isSelected) item.selectedIcon else item.unselectedIcon
                            when (icon) {
                                is NavIcon.Vector -> Icon(
                                    imageVector = icon.imageVector,
                                    contentDescription = item.label,
                                    tint = contentColor,
                                    modifier = Modifier
                                        .size(25.dp)
                                        .graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        }
                                )
                                is NavIcon.Drawable -> Icon(
                                    painter = painterResource(id = icon.resId),
                                    contentDescription = item.label,
                                    tint = contentColor,
                                    modifier = Modifier
                                        .size(25.dp)
                                        .graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        }
                                )
                            }
                            if (showLabel) {
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = contentColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Clip,
                                    modifier = Modifier.graphicsLayer {
                                        alpha = ((proximity - 0.35f) / 0.65f).coerceIn(0f, 1f)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
