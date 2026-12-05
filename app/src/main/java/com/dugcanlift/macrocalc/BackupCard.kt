package com.dugcanlift.macrocalc

import com.dugcanlift.macrocalc.ui.theme.dclCardBorder
import com.dugcanlift.macrocalc.ui.theme.dclOutlinedButtonColors
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dugcanlift.macrocalc.data.BackupStore
import com.dugcanlift.macrocalc.data.todayKey
import androidx.compose.ui.res.stringResource

/**
 * Save the log to a file, and read one back.
 *
 * This app has no account and nothing in the cloud — Android's own Auto Backup
 * is switched off in the manifest for exactly that reason — so a file the user
 * keeps is the only thing standing between them and a lost training history.
 * It is also the only way to move a log to a new phone.
 *
 * The file is the same format the web version of LIFT writes, so a backup taken
 * in a browser restores here and the other way round.
 */
@Composable
fun BackupCard(onRestored: () -> Unit = {}) {
    val context = LocalContext.current
    // Results go to the app's snackbar, which TalkBack announces and which stays
    // up long enough to read a sentence; a restore's outcome is one.
    val feedback = LocalAppFeedback.current

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val result = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(BackupStore.build(context).toByteArray())
            } ?: error("could not open that location")
        }
        feedback.show(
            L10n.s(if (result.isSuccess) R.string.backup_saved else R.string.backup_save_failed),
            long = result.isFailure
        )
    }

    val loadLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()

        if (text == null) {
            feedback.show(L10n.s(R.string.backup_read_failed), long = true)
            return@rememberLauncherForActivityResult
        }

        val outcome = BackupStore.restore(context, text)
        val message = when {
            !outcome.ok -> outcome.problem ?: L10n.s(R.string.backup_not_lift)
            outcome.added == 0 -> L10n.s(R.string.backup_restored_nothing)
            else -> L10n.p(R.plurals.backup_restored_added, outcome.added, outcome.added)
        }
        feedback.show(message, long = true)
        // The goal and coach details are held in screen state read once at
        // launch; without this the dashboard kept saying "No goal set yet"
        // after a restore that had just set one, until the app restarted.
        if (outcome.ok) onRestored()
    }

    Text(stringResource(R.string.backup_your_data), style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(8.dp))

    Card(Modifier.fillMaxWidth(), border = dclCardBorder()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.backup_intro),
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(12.dp))

            OutlinedButton(
                onClick = { saveLauncher.launch("lift-${todayKey()}.json") },
                modifier = Modifier.fillMaxWidth(),
                colors = dclOutlinedButtonColors()
            ) { Text(stringResource(R.string.backup_save_file)) }

            Spacer(Modifier.height(8.dp))

            OutlinedButton(
                onClick = { loadLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                modifier = Modifier.fillMaxWidth(),
                colors = dclOutlinedButtonColors()
            ) { Text(stringResource(R.string.backup_restore_file)) }

            // Training history in from another app, and out as a spreadsheet, beside the backup
            // buttons as LIFT iPhone has them in Your data.
            WorkoutCsvButtons()

            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.backup_restore_note),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
