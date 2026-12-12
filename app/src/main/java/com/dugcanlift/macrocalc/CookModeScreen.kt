package com.dugcanlift.macrocalc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dugcanlift.kit.CookMode
import com.dugcanlift.macrocalc.data.Recipe
import com.dugcanlift.macrocalc.ui.adaptive.AdaptiveLayout
import com.dugcanlift.macrocalc.ui.theme.dclOutlinedButtonColors
import com.dugcanlift.macrocalc.ui.theme.dclTextButtonColors
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource

/**
 * Cook mode: a recipe one step at a time, in large type, with the screen held on (spec section 2).
 * The rules are the kit's [CookMode] -- paging, "Step 3 of 8", and the ingredients scaled to the
 * servings set in the Ingredients sheet -- so this only draws. Numbers inside a step never scale.
 *
 * **The screen.** A full-screen dialog is a window of its own, so its keep-screen-on flag is its own
 * too: setting it here and clearing it on close never touches the activity's window, which is where
 * a live session holds the screen ([LiveSessionEffects]). Closing Cook mode in the middle of a live
 * session therefore leaves the session's hold standing, and the other way round. A window's flag
 * only works while that window is showing, so it lapses by itself when LIFT leaves the foreground.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CookModeScreen(recipe: Recipe, onEdit: () -> Unit, onClose: () -> Unit) {
    // The step on screen and the servings asked for, across recreation; the kit's value holds the rules.
    var index by rememberSaveable(recipe.id) { mutableStateOf(0) }
    var servings by rememberSaveable(recipe.id) { mutableStateOf<Double?>(null) }
    val start = CookMode(recipe.steps, recipe.servings)
    var mode = start.goTo(index)
    servings?.let { wanted -> mode = mode.stepServings(wanted - mode.servings) }
    var showingIngredients by rememberSaveable(recipe.id) { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        HoldScreenOn()
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize().padding(vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onClose, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_done)) }
                    Text(
                        text = recipe.name,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f).semantics { heading() }
                    )
                    TextButton(onClick = { showingIngredients = true }, colors = dclTextButtonColors()) {
                        Text(COOK_INGREDIENTS)
                    }
                }

                if (!mode.hasSteps) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.kit_cook_no_steps),
                            style = MaterialTheme.typography.headlineSmall,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = onEdit) { Text(COOK_EDIT) }
                    }
                } else {
                    CookSteps(mode = mode, onIndex = { index = it }, modifier = Modifier.weight(1f))
                }
            }
        }

        if (showingIngredients) {
            ModalBottomSheet(onDismissRequest = { showingIngredients = false }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 8.dp)
                ) {
                    Text(COOK_INGREDIENTS, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    Spacer(modifier = Modifier.height(8.dp))
                    // By one, never under one, from the recipe's own servings: the kit's stepper.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = { servings = mode.stepServings(-CookMode.SERVINGS_STEP).servings },
                            enabled = mode.servings > CookMode.MIN_SERVINGS,
                            colors = dclOutlinedButtonColors(),
                            modifier = Modifier.semantics { contentDescription = L10n.s(R.string.cook_fewer_servings) }
                        ) { Text("−") }
                        Text(
                            text = servingsLabel(mode.servings),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        OutlinedButton(
                            onClick = { servings = mode.stepServings(CookMode.SERVINGS_STEP).servings },
                            colors = dclOutlinedButtonColors(),
                            modifier = Modifier.semantics { contentDescription = L10n.s(R.string.cook_more_servings) }
                        ) { Text("+") }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    mode.ingredientLines(recipe.ingredients).forEach { line ->
                        Text(line, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 4.dp))
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

/** The steps as pages: swipe or Back and Next, a long step scrolling inside its own page. */
@Composable
private fun CookSteps(mode: CookMode, onIndex: (Int) -> Unit, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(initialPage = mode.index) { mode.steps.size }
    // A swipe lands on a page; the kit's value follows it, clamped.
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { onIndex(it) } }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = mode.stepLabel(KitWords.cookMode),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        )
        HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { page ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = mode.steps[page],
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.widthIn(max = AdaptiveLayout.READABLE_DP.dp)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = { scope.launch { pager.animateScrollToPage(mode.back().index) } },
                enabled = mode.canGoBack,
                colors = dclOutlinedButtonColors(),
                modifier = Modifier.weight(1f)
            ) { Text(COOK_BACK) }
            // Disabled on the last step: Next never wraps round to the first.
            Button(
                onClick = { scope.launch { pager.animateScrollToPage(mode.next().index) } },
                enabled = mode.canGoNext,
                modifier = Modifier.weight(1f)
            ) { Text(COOK_NEXT) }
        }
    }
}

/** The dialog window's own keep-screen-on flag, set while Cook mode shows and cleared on close. */
@Composable
private fun HoldScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

/* The words every build shows, approved 2026-11-30. */
internal val COOK_BUTTON: String get() = L10n.s(R.string.cook_mode_button)
internal val COOK_BACK: String get() = L10n.s(R.string.common_back)
internal val COOK_NEXT: String get() = L10n.s(R.string.common_next)
internal val COOK_INGREDIENTS: String get() = L10n.s(R.string.cook_ingredients)
internal val COOK_EDIT: String get() = L10n.s(R.string.common_edit)
