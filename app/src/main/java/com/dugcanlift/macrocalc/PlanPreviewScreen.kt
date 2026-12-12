package com.dugcanlift.macrocalc

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dugcanlift.macrocalc.data.*
import com.dugcanlift.kit.PlanDecodeResult
import com.dugcanlift.macrocalc.data.PlanImporter
import kotlinx.coroutines.launch
import com.dugcanlift.macrocalc.ui.theme.dclTextButtonColors
import androidx.annotation.PluralsRes
import androidx.compose.ui.res.stringResource

@Composable
fun PlanPreviewDialog(
    result: PlanDecodeResult,
    onDismiss: () -> Unit,
    /** Called once the plan is in, before Done: the link is answered. */
    onImported: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var importResult by remember { mutableStateOf<PlanImportResult?>(null) }
    var importing by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(titleFor(result, importResult)) },
        text = { Text(bodyFor(result, importResult)) },
        confirmButton = {
            when (result) {
                is PlanDecodeResult.Success -> if (importResult == null) {
                    TextButton(
                        enabled = !importing,
                        onClick = {
                            importing = true
                            scope.launch {
                                try {
                                    importResult = PlanImporter.accept(result.payload, context)
                                    onImported()
                                } finally {
                                    importing = false
                                }
                            }
                        },
                        colors = dclTextButtonColors()
                    ) { Text(stringResource(R.string.plan_accept)) }
                } else {
                    TextButton(onClick = onDismiss, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_done)) }
                }
                else -> TextButton(onClick = onDismiss, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_ok)) }
            }
        },
        dismissButton = {
            if (result is PlanDecodeResult.Success && importResult == null) {
                TextButton(onClick = onDismiss, colors = dclTextButtonColors()) { Text(stringResource(R.string.plan_decline)) }
            }
        }
    )
}

private fun titleFor(result: PlanDecodeResult, importResult: PlanImportResult?): String = when {
    importResult is PlanImportResult.Imported -> L10n.s(R.string.plan_imported)
    importResult is PlanImportResult.AlreadyImported -> L10n.s(R.string.plan_already_imported)
    result is PlanDecodeResult.Success -> L10n.s(
        R.string.plan_from,
        // The kit's decoder fills an unnamed sender with English; read the name as sent.
        PlanImporter.coachName(result.payload.rawJson) ?: L10n.s(R.string.kit_your_coach)
    )
    result is PlanDecodeResult.NotAddressedToYou -> L10n.s(R.string.plan_not_yours)
    result is PlanDecodeResult.UnsupportedVersion -> L10n.s(R.string.plan_update_required)
    else -> L10n.s(R.string.plan_unreadable)
}

private fun bodyFor(result: PlanDecodeResult, importResult: PlanImportResult?): String = when {
    importResult is PlanImportResult.Imported -> {
        val parts = mutableListOf<String>()
        if (importResult.recipeCount > 0) parts += pluralize(importResult.recipeCount, R.plurals.plan_count_recipes)
        if (importResult.mealCount > 0) parts += pluralize(importResult.mealCount, R.plurals.plan_count_meals)
        if (importResult.routineCount > 0) parts += pluralize(importResult.routineCount, R.plurals.plan_count_routines)
        if (importResult.sessionCount > 0) parts += pluralize(importResult.sessionCount, R.plurals.plan_count_sessions)
        if (importResult.roadPickCount > 0) parts += pluralize(importResult.roadPickCount, R.plurals.plan_count_road_picks)
        when {
            parts.isEmpty() -> L10n.s(R.string.plan_nothing_new)
            // Picks on their own belong on the screen that shows them. This
            // dialog has never navigated anywhere -- not for meals, not for
            // training -- so it says where they went rather than going there.
            importResult.roadPickCount > 0 && parts.size == 1 ->
                L10n.s(R.string.plan_added_picks, parts.first())
            else -> L10n.s(R.string.plan_added, parts.joinToString(", "))
        }
    }
    importResult is PlanImportResult.AlreadyImported -> L10n.s(R.string.plan_already_imported_body)
    result is PlanDecodeResult.Success -> PlanImporter.summarize(result.payload)
    result is PlanDecodeResult.NotAddressedToYou -> L10n.s(R.string.plan_not_addressed)
    result is PlanDecodeResult.UnsupportedVersion -> L10n.s(R.string.plan_needs_newer)
    else -> L10n.s(R.string.plan_corrupted)
}

private fun pluralize(count: Int, @PluralsRes noun: Int): String = L10n.p(noun, count, count)
