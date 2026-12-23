package com.giulio.contacts2xls.data

/** Un numero come lo dà Android, con la persona a cui appartiene. */
data class NumberRow(val contactId: Long, val lookupKey: String, val name: String, val phone: Phone)

/**
 * Raccoglie i numeri per persona, nell'ordine in cui arrivano. Lo stesso numero salvato in due account, per esempio
 * Google e WhatsApp, conta una volta: resta il primo.
 */
fun List<NumberRow>.toPeople(): List<Person> = groupBy { it.contactId }.map { (id, rows) ->
    val phones = mutableListOf<Phone>()
    for (row in rows) {
        val number = Dialed.of(row.phone.number)
        val known = phones.any { it.number == row.phone.number || number != null && Dialed.of(it.number)?.sameAs(number) == true }
        if (!known) phones += row.phone
    }
    Person(id, rows.first().lookupKey, rows.first().name, phones)
}
