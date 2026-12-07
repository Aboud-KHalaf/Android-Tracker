package com.example.tracker.ui.settings.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.tracker.R
import com.example.tracker.domain.model.WeightUnit
import com.example.tracker.ui.common.pick
import com.example.tracker.ui.theme.spacing

/** Kilograms or pounds, side by side. */
@Composable
fun WeightUnitOptions(
    selected: WeightUnit,
    onSelect: (WeightUnit) -> Unit,
    modifier: Modifier = Modifier,
) {
    SingleChoiceSegmentedButtonRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = MaterialTheme.spacing.lg, vertical = MaterialTheme.spacing.sm),
    ) {
        WeightUnit.entries.forEachIndexed { index, unit ->
            SegmentedButton(
                selected = unit == selected,
                onClick = { onSelect(unit) },
                shape = SegmentedButtonDefaults.itemShape(index, WeightUnit.entries.size),
            ) { Text(stringResource(unit.pick(R.string.settings_weight_unit_kg, R.string.settings_weight_unit_lb))) }
        }
    }
}
