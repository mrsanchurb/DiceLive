package com.dicelive.app.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dicelive.app.R
import com.dicelive.app.model.DiceCount

/**
 * Minimalist floating 1 Die / 2 Dice selector bar.
 * Rolling (single tap / shake) and resetting (double tap) are handled directly on the 3D tray.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiceControls(
    diceCount: DiceCount,
    onSelectDiceCount: (DiceCount) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectorCd = stringResource(R.string.dice_count_selector_cd)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
    ) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
                .heightIn(min = 50.dp)
                .semantics { contentDescription = selectorCd }
        ) {
            SegmentedButton(
                selected = diceCount == DiceCount.ONE,
                onClick = { onSelectDiceCount(DiceCount.ONE) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                modifier = Modifier.heightIn(min = 50.dp)
            ) {
                Text(
                    text = stringResource(R.string.one_die_option),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            SegmentedButton(
                selected = diceCount == DiceCount.TWO,
                onClick = { onSelectDiceCount(DiceCount.TWO) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                modifier = Modifier.heightIn(min = 50.dp)
            ) {
                Text(
                    text = stringResource(R.string.two_dice_option),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
