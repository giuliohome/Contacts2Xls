package com.giulio.contacts2xls.ui

import androidx.compose.runtime.Immutable
import com.giulio.contacts2xls.data.ComparedRow
import com.giulio.contacts2xls.data.Outcome
import com.giulio.contacts2xls.data.Standing
import com.giulio.contacts2xls.data.countPeople
import com.giulio.contacts2xls.data.isImportable
import com.giulio.contacts2xls.data.outcome

/** Un pezzo dell'elenco nella schermata del file: il titolo di un gruppo, o una riga del foglio. */
@Immutable
sealed interface SheetItem {
    /** Quello da cui l'elenco lo riconosce anche quando si sposta. */
    val key: Any

    data class Title(val outcome: Outcome, val rows: List<ComparedRow>) : SheetItem {
        override val key get() = outcome

        /** Di solito si contano le persone; dei numeri nuovi e delle righe da controllare, le righe. */
        val count: Int = when (outcome) {
            Outcome.NEW, Outcome.PRESENT, Outcome.UNKNOWN -> rows.map { it.entry }.countPeople()
            Outcome.NEW_NUMBER, Outcome.TO_CHECK -> rows.size
        }

        /** Le righe che si possono scegliere. */
        val importable: List<ComparedRow> = rows.filter { it.standing.isImportable }
    }

    data class Line(val row: ComparedRow) : SheetItem {
        // Finché non si sa in che gruppo va ha un'altra chiave: quando ci va, l'elenco deve restare dov'è e non seguirla.
        override val key get() = if (row.standing == Standing.Unknown) -row.id else row.id
    }
}

/** Raggruppa le righe per quello che succederà importando. Dentro un gruppo resta l'ordine del foglio. */
fun List<ComparedRow>.grouped(): List<SheetItem> {
    val groups = groupBy { it.standing.outcome }
    return Outcome.entries.flatMap { outcome ->
        val rows = groups[outcome].orEmpty()
        if (rows.isEmpty()) emptyList() else listOf(SheetItem.Title(outcome, rows)) + rows.map { SheetItem.Line(it) }
    }
}

/** Il gruppo di quello che sta in cima, se in cima c'è [index]. Un titolo che si vede ancora non è ancora passato. */
fun List<SheetItem>.titleAt(index: Int): SheetItem.Title? =
    take(index.coerceAtLeast(1)).filterIsInstance<SheetItem.Title>().lastOrNull()

// ── La terra ────────────────────────────────────────────────────────────
// Una riga che si importa la copre la terra del telefono. Di chi c'è già copre solo il numero, che sta sotto il nome.

/** Se la terra tocca il bordo di sopra. */
val SheetItem?.startsAshore: Boolean get() = this is SheetItem.Line && row.chosen && row.standing !is Standing.NewNumber

/** Se la terra tocca il bordo di sotto. */
val SheetItem?.endsAshore: Boolean get() = this is SheetItem.Line && row.chosen
