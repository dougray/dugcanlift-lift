package com.dugcanlift.macrocalc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.dugcanlift.macrocalc.data.BarcodeFoodDraft
import com.dugcanlift.macrocalc.data.ServingUnit
import com.dugcanlift.macrocalc.ui.theme.dclCardBorder
import com.dugcanlift.macrocalc.ui.theme.dclOutlinedButtonColors

/**
 * The per-100 g form against a barcode. The rules are [BarcodeFoodDraft]'s; this only draws them.
 */
@Composable
internal fun BarcodeFoodForm(
    draft: BarcodeFoodDraft,
    unit: ServingUnit,
    onChange: (BarcodeFoodDraft) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit
) {
    var moreNutrients by remember { mutableStateOf(false) }

    Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(if (draft.logs) R.string.today_add_food else R.string.food_barcode_edit_title),
                style = MaterialTheme.typography.titleMedium
            )
            if (draft.logs) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.food_barcode_unknown),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.food_barcode_number, draft.barcode.printed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))
            NameField(value = draft.name, onValueChange = { onChange(draft.copy(name = it)) },
                label = stringResource(R.string.gyms_name))
            Spacer(modifier = Modifier.height(12.dp))
            NumberField(value = draft.calories, onValueChange = { onChange(draft.copy(calories = it)) },
                label = stringResource(R.string.today_calories_per_100))
            Spacer(modifier = Modifier.height(12.dp))
            NumberField(value = draft.protein, onValueChange = { onChange(draft.copy(protein = it)) },
                label = stringResource(R.string.today_protein_per_100))
            Spacer(modifier = Modifier.height(12.dp))
            NumberField(value = draft.fat, onValueChange = { onChange(draft.copy(fat = it)) },
                label = stringResource(R.string.today_fat_per_100))
            Spacer(modifier = Modifier.height(12.dp))
            NumberField(value = draft.carbs, onValueChange = { onChange(draft.copy(carbs = it)) },
                label = stringResource(R.string.today_carbs_per_100))
            Spacer(modifier = Modifier.height(12.dp))
            NumberField(value = draft.fiber, onValueChange = { onChange(draft.copy(fiber = it)) },
                label = stringResource(R.string.today_fiber_per_100))
            MoreNutrientsFields(
                expanded = moreNutrients,
                onToggle = { moreNutrients = !moreNutrients },
                label = { name, nutrientUnit -> "$name ($nutrientUnit/100g)" },
                saturatedFat = draft.saturatedFat, onSaturatedFat = { onChange(draft.copy(saturatedFat = it)) },
                sugar = draft.sugar, onSugar = { onChange(draft.copy(sugar = it)) },
                sodium = draft.sodium, onSodium = { onChange(draft.copy(sodium = it)) }
            )
            if (draft.logs) {
                Spacer(modifier = Modifier.height(12.dp))
                NumberField(value = draft.amount, onValueChange = { onChange(draft.copy(amount = it)) },
                    label = stringResource(R.string.food_amount_unit, unit.abbreviation))
            }

            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onSave, enabled = draft.canSave(unit)) {
                    Text(stringResource(if (draft.logs) R.string.common_add else R.string.common_save))
                }
                OutlinedButton(onClick = onCancel, colors = dclOutlinedButtonColors()) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        }
    }
}
