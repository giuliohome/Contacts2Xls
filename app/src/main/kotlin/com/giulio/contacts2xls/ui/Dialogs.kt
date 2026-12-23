package com.giulio.contacts2xls.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.giulio.contacts2xls.FileTrouble
import com.giulio.contacts2xls.R
import com.giulio.contacts2xls.data.SheetProblem

// Le domande e le spiegazioni che si mettono davanti a tutto.

/** Il permesso di leggere la rubrica, spiegato prima di chiederlo. Sta al posto dell'elenco. */
@Composable
fun AskForContacts(permission: ContactsPermission, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.shoreColors
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, top = 12.dp, end = 20.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.permission_title), Modifier.semantics { heading() }, colors.phoneStrong, style = PhoneType.action)
        Text(stringResource(R.string.permission_text), color = colors.onPhone, style = PhoneType.number)
        if (permission.isDeniedForGood) {
            Text(stringResource(R.string.permission_settings_text), color = colors.onPhone, style = PhoneType.number)
            ToPhoneButton(stringResource(R.string.permission_settings), null, permission::openSettings, Modifier.padding(top = 8.dp), icon = R.drawable.ic_open)
        } else {
            ToPhoneButton(stringResource(R.string.permission_allow), null, permission::askToRead, Modifier.padding(top = 8.dp), icon = R.drawable.ic_tick_phone)
        }
    }
}

@Composable
fun DeleteDialog(people: Int, onDelete: () -> Unit, onDismiss: () -> Unit) = Question(
    title = pluralStringResource(R.plurals.delete_title, people, people),
    text = pluralStringResource(R.plurals.delete_text, people),
    yes = stringResource(R.string.delete),
    onYes = onDelete,
    no = stringResource(R.string.cancel),
    onNo = onDismiss,
    onDismiss = onDismiss,
)

/** Uscendo da un file cambiato e non salvato. */
@Composable
fun LeaveDialog(file: String, isWritable: Boolean, onSave: () -> Unit, onDiscard: () -> Unit, onDismiss: () -> Unit) = Question(
    title = stringResource(R.string.leave_title),
    text = stringResource(R.string.leave_text, file),
    yes = stringResource(if (isWritable) R.string.save else R.string.save_copy),
    onYes = onSave,
    no = stringResource(R.string.leave_discard),
    onNo = onDiscard,
    onDismiss = onDismiss,
)

@Composable
fun TroubleDialog(trouble: FileTrouble, onDismiss: () -> Unit) {
    val title = if (trouble.problem == SheetProblem.CANNOT_SAVE) R.string.trouble_save else R.string.trouble_open
    val text = when (trouble.problem) {
        SheetProblem.NOT_EXCEL -> R.string.trouble_not_excel
        SheetProblem.PASSWORD -> R.string.trouble_password
        SheetProblem.NO_NUMBERS -> R.string.trouble_no_numbers
        SheetProblem.CANNOT_OPEN -> R.string.trouble_cannot_open
        SheetProblem.CANNOT_SAVE -> R.string.trouble_cannot_save
    }
    Question(
        title = stringResource(title, trouble.name),
        text = stringResource(text),
        yes = stringResource(R.string.got_it),
        onYes = onDismiss,
        no = null,
        onNo = onDismiss,
        onDismiss = onDismiss,
    )
}

@Composable
fun NoViewerDialog(onDismiss: () -> Unit) = Question(
    title = stringResource(R.string.no_viewer_title),
    text = stringResource(R.string.no_viewer_text),
    yes = stringResource(R.string.got_it),
    onYes = onDismiss,
    no = null,
    onNo = onDismiss,
    onDismiss = onDismiss,
)

/** [no] non annulla: annullare si fa toccando fuori. */
@Composable
private fun Question(title: String, text: String, yes: String, onYes: () -> Unit, no: String?, onNo: () -> Unit, onDismiss: () -> Unit) {
    val colors = MaterialTheme.shoreColors
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onYes) { Text(yes, style = PhoneType.name) } },
        dismissButton = if (no == null) null else ({ TextButton(onNo) { Text(no, style = PhoneType.name) } }),
        title = { Text(title, color = colors.phoneStrong, style = PhoneType.action) },
        text = { Text(text, color = colors.onPhone, style = PhoneType.number) },
    )
}
