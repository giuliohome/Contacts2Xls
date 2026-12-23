package com.giulio.contacts2xls.data

import kotlinx.serialization.Serializable

/** Un nome con un numero: una riga del foglio. Chi ha due numeri occupa due righe. */
@Serializable
data class Entry(
    val name: String,
    val number: String,
    /** Che numero è, a parole: «Cellulare», «Lavoro», o quello che ha scritto chi l'ha salvato. */
    val label: String = "",
    /** L'account da cui viene. Si scrive nel foglio, ma non decide dove finisce un contatto importato. */
    val account: Account = Account.None,
)

/** Di quante persone parlano queste righe: chi ha due numeri ne occupa due. */
fun List<Entry>.countPeople(): Int = distinctBy { it.name.asKey() }.size

/** Dove il telefono tiene un contatto: un tipo, come «com.google», e un nome, di solito un indirizzo email. */
@Serializable
data class Account(val type: String, val name: String) {

    val isNone: Boolean get() = type.isEmpty() && name.isEmpty()

    companion object {
        /** Non si sa, o la memoria del telefono: Android la indica senza tipo e senza nome. */
        val None = Account("", "")
    }
}

/** Una persona nella rubrica del telefono. Android può averla messa insieme da più account. */
data class Person(
    val id: Long,
    /** Insieme all'id dice ad Android chi è: se intanto uno dei due è cambiato, non si elimina la persona sbagliata. */
    val lookupKey: String,
    val name: String,
    /** Può non averne: chi è in rubrica solo con un indirizzo email c'è lo stesso. */
    val phones: List<Phone>,
) {
    /** Le sue righe nel foglio. */
    val entries: List<Entry> get() = phones.map { Entry(name, it.number, it.label, it.account) }
}

data class Phone(val number: String, val label: String, val account: Account)
