package com.giulio.contacts2xls.ui

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.giulio.contacts2xls.R
import com.giulio.contacts2xls.data.Account
import com.giulio.contacts2xls.data.Added
import com.giulio.contacts2xls.data.Addition
import com.giulio.contacts2xls.data.Destinations
import com.giulio.contacts2xls.data.Outcome
import com.giulio.contacts2xls.data.RecentFile
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// Le frasi che dipendono da più di una cosa.

/** «214 contatti, salvato oggi». */
@Composable
fun RecentFile.story(): String {
    val contacts = contacts
    if (origin == RecentFile.Origin.OLD_VERSION || contacts == null) return stringResource(R.string.recent_old)
    val story = if (origin == RecentFile.Origin.SAVED) R.string.recent_saved else R.string.recent_opened
    return stringResource(story, pluralStringResource(R.plurals.contacts, contacts, contacts), dayName(at))
}

@Composable
private fun dayName(at: Long): String {
    val zone = ZoneId.systemDefault()
    val now = System.currentTimeMillis()
    return when (daysAgo(at, now, zone)) {
        0L -> stringResource(R.string.today)
        1L -> stringResource(R.string.yesterday)
        else -> {
            val locale = LocalConfiguration.current.locales[0]
            val day = dayOf(at, zone)
            val pattern = DateFormat.getBestDateTimePattern(locale, if (day.year == dayOf(now, zone).year) "dMMMM" else "dMMMMy")
            // In italiano «il 9», ma «l'8» e «l'11».
            val phrase = if (day.dayOfMonth == 8 || day.dayOfMonth == 11) R.string.on_day_vowel else R.string.on_day
            stringResource(phrase, day.format(DateTimeFormatter.ofPattern(pattern, locale)))
        }
    }
}

/** «nuovi» e «entrano in rubrica»: come si chiama un gruppo di righe, e che cosa gli succede importando. */
@Composable
@ReadOnlyComposable
fun Outcome.words(count: Int): Pair<String, String> {
    val (name, fate) = when (this) {
        Outcome.NEW -> R.plurals.outcome_new to R.plurals.group_new_note
        Outcome.NEW_NUMBER -> R.plurals.outcome_number to R.plurals.group_number_note
        Outcome.TO_CHECK -> R.plurals.outcome_check to R.plurals.group_check_note
        Outcome.PRESENT -> R.plurals.outcome_present to R.plurals.group_present_note
        Outcome.UNKNOWN -> R.plurals.outcome_unknown to R.plurals.group_unknown_note
    }
    return pluralStringResource(name, count) to pluralStringResource(fate, count)
}

/** «11 nuovi e 3 numeri»: che cosa entra nel telefono importando. */
@Composable
@ReadOnlyComposable
fun List<Addition>.summary(): String {
    val people = count { it is Addition.NewPerson }
    val numbers = sumOf { if (it is Addition.NewNumbers) it.phones.size else 0 }
    return both(
        if (people > 0) pluralStringResource(R.plurals.import_new, people, people) else null,
        if (numbers > 0) pluralStringResource(R.plurals.import_numbers, numbers, numbers) else null,
    )
}

/** «12 contatti e 3 numeri»: che cosa è entrato nel telefono. */
@Composable
@ReadOnlyComposable
fun Added.summary(): String = both(
    if (newPeople > 0) pluralStringResource(R.plurals.added_people, newPeople, newPeople) else null,
    if (newNumbers > 0) pluralStringResource(R.plurals.import_numbers, newNumbers, newNumbers) else null,
)

/** Il servizio di un account, come «Google». */
@Composable
@ReadOnlyComposable
fun Destinations.serviceOf(account: Account): String =
    if (account.isNone) stringResource(R.string.account_phone) else services[account.type] ?: account.name

/** Come si chiama un account: basta il servizio, se non ce n'è un altro uguale. */
@Composable
@ReadOnlyComposable
fun Destinations.nameOf(account: Account): String = when {
    account.isNone || account.type !in services -> serviceOf(account)
    all.count { it.type == account.type } > 1 -> account.name
    else -> stringResource(R.string.account_of, serviceOf(account))
}

@Composable
@ReadOnlyComposable
private fun both(a: String?, b: String?): String = if (a != null && b != null) stringResource(R.string.and, a, b) else a ?: b.orEmpty()

/** Il nome proposto per un file nuovo, senza estensione: «contatti-22-dicembre». */
@Composable
@ReadOnlyComposable
fun newFileName(): String {
    val today = LocalDate.now().inFileName(stringResource(R.string.new_file_day), LocalConfiguration.current.locales[0])
    return stringResource(R.string.new_file_name, today)
}
