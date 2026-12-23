package com.giulio.contacts2xls

import android.app.Application
import com.giulio.contacts2xls.data.Documents
import com.giulio.contacts2xls.data.JsonFile
import com.giulio.contacts2xls.data.Memory
import com.giulio.contacts2xls.data.OpenSheet
import com.giulio.contacts2xls.data.PhoneBook
import com.giulio.contacts2xls.data.Remembered
import java.io.File

/** Monta gli oggetti che vivono quanto l'app. */
class ContactsApp : Application() {

    val phoneBook by lazy { PhoneBook(this) }

    val documents by lazy { Documents(this) }

    val memory by lazy { Memory(JsonFile(file("memory.json"), Remembered.serializer())) }

    /** Il foglio che si stava modificando quando Android ha chiuso l'app. */
    val draft by lazy { JsonFile(file("draft.json"), OpenSheet.serializer()) }

    /** Fuori dal backup: i permessi sui file valgono solo su questo telefono. */
    private fun file(name: String) = File(noBackupFilesDir, name)
}
