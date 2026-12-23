package com.giulio.contacts2xls.ui

import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.giulio.contacts2xls.R
import com.giulio.contacts2xls.data.Entry
import kotlinx.coroutines.launch

/** Una riga del foglio da correggere, o da scrivere se [entry] è null. È del file: verde e squadrata. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RowEditor(entry: Entry?, onDone: (Entry) -> Unit, onRemove: (() -> Unit)?, onDismiss: () -> Unit) {
    val colors = MaterialTheme.shoreColors
    val scope = rememberCoroutineScope()
    val state = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val name = rememberTextFieldState(entry?.name.orEmpty())
    val number = rememberTextFieldState(entry?.number.orEmpty())
    val label = rememberTextFieldState(entry?.label.orEmpty())
    val nameFocus = remember { FocusRequester() }
    val numberFocus = remember { FocusRequester() }

    fun close(then: () -> Unit) {
        scope.launch { state.hide() }.invokeOnCompletion {
            then()
            onDismiss()
        }
    }

    fun done() {
        val edited = (entry ?: Entry("", "")).copy(name = name.trimmed(), number = number.trimmed(), label = label.trimmed())
        close { if (edited != entry && (edited.name + edited.number).isNotEmpty()) onDone(edited) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        shape = FileShape,
        containerColor = colors.file,
        contentColor = colors.onFile,
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.fileLine) },
        properties = ModalBottomSheetProperties(isAppearanceLightStatusBars = false, isAppearanceLightNavigationBars = false),
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (entry == null) R.string.editor_new else R.string.editor_edit),
                    Modifier.weight(1f).semantics { heading() },
                    style = FileType.title,
                )
                if (onRemove != null) TextTap(stringResource(R.string.row_remove), FileType.note, { close(onRemove) }, color = colors.onFile, icon = R.drawable.ic_remove)
            }
            Field(name, stringResource(R.string.field_name), KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next), Modifier.focusRequester(nameFocus))
            Field(number, stringResource(R.string.field_number), KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next), Modifier.focusRequester(numberFocus))
            Field(label, stringResource(R.string.field_label), KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), onDone = ::done)
            UsualTypes { label.setTextAndPlaceCursorAtEnd(it) }
            ToFileButton(stringResource(R.string.done), note = null, ::done, icon = R.drawable.ic_tick_file)
        }
        // Il cursore va subito su quello che manca. Se non manca niente, la tastiera coprirebbe la riga per nulla.
        LaunchedEffect(Unit) {
            if (name.text.isBlank()) nameFocus.requestFocus() else if (number.text.isBlank()) numberFocus.requestFocus()
        }
    }
}

private fun TextFieldState.trimmed() = text.trim().toString()

/** Una casella del foglio in cui si scrive, con sopra il titolo della sua colonna. */
@Composable
private fun Field(state: TextFieldState, title: String, keyboard: KeyboardOptions, modifier: Modifier = Modifier, onDone: (() -> Unit)? = null) {
    val colors = MaterialTheme.shoreColors
    BasicTextField(
        state,
        modifier.fillMaxWidth(),
        textStyle = PhoneType.name.copy(color = colors.onFile),
        keyboardOptions = keyboard,
        onKeyboardAction = if (onDone == null) null else ({ onDone() }),
        lineLimits = TextFieldLineLimits.SingleLine,
        cursorBrush = SolidColor(colors.onFile),
        decorator = { field ->
            Column(
                Modifier
                    .heightIn(min = 60.dp)
                    .background(colors.fileRaised, FileShape)
                    .border(1.5.dp, colors.onFileSoft, FileShape)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                Arrangement.Center,
            ) {
                Text(title, color = colors.onFileSoft, style = FileType.note)
                field()
            }
        },
    )
}

/** I tipi di numero più comuni, con i nomi che gli dà Android. */
@Composable
private fun UsualTypes(onPick: (String) -> Unit) {
    val resources = LocalResources.current
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (type in listOf(Phone.TYPE_MOBILE, Phone.TYPE_HOME, Phone.TYPE_WORK)) {
            val name = Phone.getTypeLabel(resources, type, "").toString()
            TextTap(name, FileType.name, { onPick(name) }, color = MaterialTheme.shoreColors.onFile)
        }
    }
}
