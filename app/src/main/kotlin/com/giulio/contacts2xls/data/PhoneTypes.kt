package com.giulio.contacts2xls.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.provider.ContactsContract.CommonDataKinds.Phone
import java.util.Locale

/**
 * Che numero è: nel foglio sta scritto a parole, Android vuole un codice. Le parole si riconoscono nella lingua del
 * telefono, in inglese e in italiano, perché il file può venire da un altro telefono.
 */
class PhoneTypes(context: Context) {

    private val byName: Map<String, Int> = buildMap {
        val languages = listOf(context.resources, context.resourcesIn(Locale.ENGLISH), context.resourcesIn(Locale.ITALIAN))
        for (resources in languages) for (type in TYPES) putIfAbsent(resources.getString(Phone.getTypeLabelResource(type)).asKey(), type)
    }

    /** Il codice, e il nome se non è uno di quelli di Android. Senza niente scritto è un cellulare, come fa la Rubrica. */
    fun parse(text: String): Pair<Int, String?> {
        if (text.isBlank()) return Phone.TYPE_MOBILE to null
        val type = byName[text.asKey()] ?: return Phone.TYPE_CUSTOM to text.trim()
        return type to null
    }

    private companion object {
        /** Tutti quelli di Android tranne il primo, che vuol dire «personalizzato». */
        val TYPES = Phone.TYPE_HOME..Phone.TYPE_MMS

        @SuppressLint("AppBundleLocaleChanges") // sono parole di Android, che le ha sempre in tutte le lingue
        fun Context.resourcesIn(language: Locale): Resources =
            createConfigurationContext(Configuration(resources.configuration).apply { setLocale(language) }).resources
    }
}
