package com.giulio.contacts2xls.data

import android.Manifest.permission.READ_CONTACTS
import android.Manifest.permission.WRITE_CONTACTS
import android.content.ContentUris
import android.content.ContentValues
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Con la rubrica vera di un telefono o di un emulatore: quello che ci scrivono lo tolgono alla fine. */
class PhoneBookTest {

    @get:Rule
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(READ_CONTACTS, WRITE_CONTACTS)

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val phoneBook = PhoneBook(context)

    private fun named(name: String): List<Person> = runBlocking { phoneBook.people.first() }.filter { it.name == name }

    private fun add(vararg additions: Addition, destination: Account = Account.None): Added =
        runBlocking { phoneBook.add(additions.toList(), destination) }

    private fun newPerson(name: String, vararg numbers: Pair<String, String>) =
        Addition.NewPerson(name, numbers.map { (number, label) -> Entry(name, number, label) })

    @After
    fun toglieLeProve() = runBlocking {
        phoneBook.delete(phoneBook.people.first().filter { it.name.startsWith(TRIAL) })
        Unit
    }

    @Test
    fun unaPersonaNuovaSiRilegge() {
        val added = add(newPerson("$TRIAL Anna", "+39 333 1234567" to "Cellulare", "02 1234567" to "home", "0586 1234567" to "Barca"))

        assertEquals(3, added.entries.size)
        assertEquals(emptyList<Entry>(), added.refused)
        val anna = named("$TRIAL Anna").single()
        assertEquals(setOf("+39 333 1234567", "02 1234567", "0586 1234567"), anna.phones.map { it.number }.toSet())
        val types = PhoneTypes(context)
        assertEquals(setOf("Cellulare", "Casa", "Barca").map { types.parse(it) }.toSet(), anna.phones.map { types.parse(it.label) }.toSet())
    }

    @Test
    fun chiNonHaUnNumeroSiTrovaLoStesso() {
        add(newPerson("$TRIAL Fabio"))
        val fabio = named("$TRIAL Fabio").single()
        assertEquals(emptyList<Phone>(), fabio.phones)

        add(Addition.NewNumbers(fabio, listOf(Entry(fabio.name, "333 7777777"))))

        assertEquals(listOf("333 7777777"), named("$TRIAL Fabio").single().phones.map { it.number })
    }

    @Test
    fun annullareTogliSoloQuelloCheSiEraAggiunto() {
        add(newPerson("$TRIAL Bruno", "333 1111111" to ""))
        val bruno = named("$TRIAL Bruno").single()

        val added = add(
            Addition.NewNumbers(bruno, listOf(Entry(bruno.name, "02 2222222"))),
            newPerson("$TRIAL Carla", "333 3333333" to ""),
        )
        assertEquals(2, named("$TRIAL Bruno").single().phones.size)
        assertEquals(1, named("$TRIAL Carla").size)

        runBlocking { phoneBook.undo(added) }

        assertEquals(listOf("333 1111111"), named("$TRIAL Bruno").single().phones.map { it.number })
        assertEquals(emptyList<Person>(), named("$TRIAL Carla"))
    }

    @Test
    fun unNumeroNuovoInUnAltroAccountRestaLaStessaPersona() {
        val other = Account("com.giulio.prova", "prova")
        val rawContact = ContentUris.parseId(
            context.contentResolver.insert(
                RawContacts.CONTENT_URI,
                ContentValues().apply {
                    put(RawContacts.ACCOUNT_TYPE, other.type)
                    put(RawContacts.ACCOUNT_NAME, other.name)
                },
            )!!,
        )
        for ((mime, value) in listOf(StructuredName.CONTENT_ITEM_TYPE to "$TRIAL Dario", NUMBER to "333 4444444")) {
            context.contentResolver.insert(
                Data.CONTENT_URI,
                ContentValues().apply {
                    put(Data.RAW_CONTACT_ID, rawContact)
                    put(Data.MIMETYPE, mime)
                    put(Data.DATA1, value)
                },
            )
        }
        val dario = named("$TRIAL Dario").single()
        assertEquals(other, dario.phones.single().account)

        add(Addition.NewNumbers(dario, listOf(Entry(dario.name, "02 5555555"))))

        assertEquals(setOf(other, Account.None), named("$TRIAL Dario").single().phones.map { it.account }.toSet())
    }

    @Test
    fun unImportazioneInPiuGruppiArrivaTutta() {
        val many = List(50) { newPerson("$TRIAL Persona $it", "333 ${2_000_000 + it}" to "Lavoro", "02 ${3_000_000 + it}" to "Casa") }
        val progress = mutableListOf<Int>()

        val added = runBlocking { phoneBook.add(many, Account.None) { progress += it.entries.size } }

        assertEquals(50, added.newPeople)
        assertEquals(listOf(40, 80, 100), progress)
        assertEquals(50, runBlocking { phoneBook.people.first() }.count { it.name.startsWith("$TRIAL Persona") })
    }

    @Test
    fun siEliminaAncheSeQualcunoNonCePiu() {
        add(newPerson("$TRIAL Gino", "333 8888888" to ""), newPerson("$TRIAL Ida", "333 9999999" to ""))
        val people = named("$TRIAL Gino") + named("$TRIAL Ida")
        assertEquals(1, runBlocking { phoneBook.delete(people.take(1)) })

        assertEquals(1, runBlocking { phoneBook.delete(people) })

        assertEquals(emptyList<Person>(), named("$TRIAL Gino") + named("$TRIAL Ida"))
    }

    @Test
    fun siAccorgeDaSolaDeiCambiamenti() = runBlocking {
        withTimeout(20.seconds) {
            val before = phoneBook.people.first()
            assertTrue(before.none { it.name == "$TRIAL Elena" })
            var asked = false
            phoneBook.people.first { people ->
                if (!asked) add(newPerson("$TRIAL Elena", "333 6666666" to "")).also { asked = true }
                people.any { it.name == "$TRIAL Elena" }
            }
        }
        Unit
    }

    @Test
    fun laDestinazionePropostaSiPuoUsare() = runBlocking {
        val destinations = phoneBook.destinations()

        assertTrue("$destinations", destinations.default in destinations.all)
        assertEquals(1, add(newPerson("$TRIAL Fulvia", "333 7777777" to ""), destination = destinations.default).newPeople)
    }

    private companion object {
        /** Così un contatto di prova non si confonde con uno vero. */
        const val TRIAL = "Zzprova"
        const val NUMBER = "vnd.android.cursor.item/phone_v2"
    }
}
