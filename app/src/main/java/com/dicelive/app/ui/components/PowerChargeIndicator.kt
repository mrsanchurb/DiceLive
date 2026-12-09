package com.dicelive.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dicelive.app.R
import com.dicelive.app.model.RollChargeState

private val LEVEL_COLORS = listOf(
    Color(0xFF4ADE80), // Level 1: Normal (Emerald)
    Color(0xFFA3E635), // Level 2: Firm (Lime)
    Color(0xFFFACC15), // Level 3: Strong (Amber)
    Color(0xFFFB923C), // Level 4: Hard (Orange)
    Color(0xFFF87171)  // Level 5: MAX (Red-Orange)
)

/**
 * Floating 5-level power gauge shown while the user presses and holds on the 3D dice board.
 */
@Composable
fun PowerChargeIndicator(
    chargeState: RollChargeState,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = chargeState.isCharging,
        enter = fadeIn(animationSpec = tween(140)),
        exit = fadeOut(animationSpec = tween(140)),
        modifier = modifier
    ) {
        val levelIdx = (chargeState.powerLevel - 1).coerceIn(0, LEVEL_COLORS.lastIndex)
        val activeColor = LEVEL_COLORS[levelIdx]
        val levelTag = when (chargeState.powerLevel) {
            1 -> stringResource(R.string.power_level_1)
            2 -> stringResource(R.string.power_level_2)
            3 -> stringResource(R.string.power_level_3)
            4 -> stringResource(R.string.power_level_4)
            else -> stringResource(R.string.power_level_5)
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(
                            R.string.power_level_format,
                            chargeState.powerLevel,
                            RollChargeState.MAX_POWER_LEVEL
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Text(
                        text = levelTag,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = activeColor
                    )
                }

                // 5 discrete segments that fill smoothly across 0..5 seconds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val totalSegments = RollChargeState.MAX_POWER_LEVEL
                    val scaledProgress = chargeState.progress * totalSegments

                    for (segment in 0 until totalSegments) {
                        val segmentFill = (scaledProgress - segment).coerceIn(0f, 1f)
                        val segmentColor = LEVEL_COLORS[segment]
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(5.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            if (segmentFill > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(segmentFill)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(segmentColor)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
