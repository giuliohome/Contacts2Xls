package com.giulio.contacts2xls

import android.Manifest.permission.READ_CONTACTS
import android.Manifest.permission.WRITE_CONTACTS
import android.net.Uri
import androidx.compose.runtime.snapshots.Snapshot
import androidx.core.content.FileProvider
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.giulio.contacts2xls.data.Account
import com.giulio.contacts2xls.data.Addition
import com.giulio.contacts2xls.data.Documents
import com.giulio.contacts2xls.data.Entry
import com.giulio.contacts2xls.data.ExcelFormat
import com.giulio.contacts2xls.data.JsonFile
import com.giulio.contacts2xls.data.Memory
import com.giulio.contacts2xls.data.OpenSheet
import com.giulio.contacts2xls.data.PhoneBook
import com.giulio.contacts2xls.data.Remembered
import com.giulio.contacts2xls.data.SheetProblem
import com.giulio.contacts2xls.data.Standing
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** L'app senza schermo, con la rubrica e i file veri: quello che un tocco nel momento sbagliato non deve rompere. */
class ContactsViewModelTest {

    @get:Rule
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(READ_CONTACTS, WRITE_CONTACTS)

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val folder = File(context.getExternalFilesDir(null), "prove").apply { mkdirs() }
    private val phoneBook = PhoneBook(context)
    private val documents = Documents(context)
    private val memory = Memory(JsonFile(File(folder, "memory.json"), Remembered.serializer()))
    private val draft = JsonFile(File(folder, "draft.json"), OpenSheet.serializer())
    private val saved = SavedStateHandle()
    private val models = ViewModelStore()

    /** Al posto dello schermo: se nessuno guarda, il confronto con la rubrica non si fa. */
    private val screen = CoroutineScope(Dispatchers.Main)

    private fun viewModel() = ContactsViewModel(phoneBook, documents, memory, draft, saved).also { model ->
        models.put("$model", model)
        model.contactsAllowed(true)
        model.compared.launchIn(screen)
    }

    private suspend fun fileWith(name: String, vararg people: String): Uri {
        val file = File(folder, name).apply { parentFile?.mkdirs() }.apply { createNewFile() }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        documents.write(uri, ExcelFormat.XLSX, people.mapIndexed { i, person -> Entry("$TRIAL $person", "333 100000$i") })
        return uri
    }

    /** Di solito è Compose che fa girare la voce quando uno stato cambia. */
    private suspend fun until(what: () -> Boolean) = withTimeout(10.seconds) {
        while (!what()) {
            Snapshot.sendApplyNotifications()
            delay(10.milliseconds)
        }
    }

    private suspend fun ContactsViewModel.openAndCompare(uri: Uri) {
        until { !opening }
        open(uri)
        until { place == Place.FILE && compared.value.isNotEmpty() && compared.value.none { it.standing == Standing.Unknown } }
        findDestinations()
    }

    private suspend fun inPhone(name: String): Int = phoneBook.people.first().filter { it.name == "$TRIAL $name" }.sumOf { it.phones.size }

    @After
    fun toglieLeProve() = runBlocking(Dispatchers.Main) {
        screen.cancel()
        models.clear()
        phoneBook.delete(phoneBook.people.first().filter { it.name.startsWith(TRIAL) })
        folder.deleteRecursively()
        Unit
    }

    @Test
    fun unToccoInRitardoNonImportaDueVolte() = runBlocking(Dispatchers.Main) {
        val model = viewModel()
        model.openAndCompare(fileWith("nuovi.xlsx", "Anna", "Bruno"))

        model.import()
        model.import()
        until { model.place == Place.ADDED }
        model.import()
        until { model.work == null }

        assertEquals(2, model.imported?.newPeople)
        assertEquals(listOf(1, 1), listOf(inPhone("Anna"), inPhone("Bruno")))
    }

    @Test
    fun chiEntraInRubricaIntantoNonSiAggiungeDiNuovo() = runBlocking(Dispatchers.Main) {
        val model = viewModel()
        model.openAndCompare(fileWith("nuovi.xlsx", "Anna", "Bruno"))

        phoneBook.add(listOf(Addition.NewPerson("$TRIAL Anna", listOf(Entry("$TRIAL Anna", "333 1000000")))), Account.None)
        model.import()
        until { model.place == Place.ADDED }

        assertEquals(1, model.imported?.newPeople)
        assertEquals(listOf(1, 1), listOf(inPhone("Anna"), inPhone("Bruno")))
    }

    @Test
    fun annullandoSiTornaAlFileConTuttoComePrima() = runBlocking(Dispatchers.Main) {
        val model = viewModel()
        model.openAndCompare(fileWith("nuovi.xlsx", "Anna", "Bruno"))
        model.import()
        until { model.place == Place.ADDED }

        model.undoImport()
        until { model.work == null }

        assertEquals(Place.FILE, model.place)
        assertEquals(listOf(0, 0), listOf(inPhone("Anna"), inPhone("Bruno")))
        until { model.compared.value.all { it.standing == Standing.New } }
    }

    @Test
    fun mentreSiScriveNelTelefonoNonSiTornaIndietro() = runBlocking(Dispatchers.Main) {
        val model = viewModel()
        model.openAndCompare(fileWith("nuovi.xlsx", "Anna", "Bruno"))

        model.import()
        model.back()
        until { model.place == Place.ADDED }
        assertEquals(listOf(1, 1), listOf(inPhone("Anna"), inPhone("Bruno")))

        model.undoImport()
        model.back()
        until { model.work == null }
        assertEquals(Place.FILE to "nuovi.xlsx", model.place to model.sheet?.name)
        assertEquals(listOf(0, 0), listOf(inPhone("Anna"), inPhone("Bruno")))
    }

    @Test
    fun seNeApreUnoAllaVolta() = runBlocking(Dispatchers.Main) {
        val model = viewModel()
        val first = fileWith("primo.xlsx", "Anna")
        val second = fileWith("secondo.xlsx", "Bruno")
        until { !model.opening }

        model.open(first)
        model.open(second)
        until { model.place == Place.FILE && model.work == null }
        delay(300.milliseconds)

        assertEquals("primo.xlsx", model.sheet?.name)
    }

    @Test
    fun diUnFileCheNonCePiuSiDiceIlNome() = runBlocking(Dispatchers.Main) {
        val model = viewModel()
        until { !model.opening }

        model.open(Uri.parse("content://com.example.sparita/document/17"), name = "clienti.xlsx")
        until { model.trouble != null && model.work == null }

        assertEquals(FileTrouble(SheetProblem.CANNOT_OPEN, "clienti.xlsx"), model.trouble)
        assertEquals(Place.HOME, model.place)
    }

    @Test
    fun leModificheNonSiPerdonoSenzaChiedere() = runBlocking(Dispatchers.Main) {
        val model = viewModel()
        model.openAndCompare(fileWith("clienti.xlsx", "Anna", "Bruno"))
        model.remove(model.sheet!!.rows.first().id)

        model.back()
        assertTrue(model.leaving)
        assertEquals(Place.FILE, model.place)

        model.stay()
        assertFalse(model.leaving)
        assertEquals(1, model.sheet?.rows?.size)

        model.back()
        model.leave()
        assertEquals(Place.HOME, model.place)
        assertNull(model.sheet)
    }

    @Test
    fun importareNonFaDimenticareLeModifiche() = runBlocking(Dispatchers.Main) {
        val model = viewModel()
        val uri = fileWith("clienti.xlsx", "Anna", "Bruno")
        model.openAndCompare(uri)
        model.remove(model.sheet!!.rows.first().id)
        model.import()
        until { model.place == Place.ADDED }

        model.back()
        assertTrue(model.leaving)

        model.save()
        until { model.place == Place.HOME }
        assertEquals(listOf("$TRIAL Bruno"), documents.read(uri).entries.map { it.name })
    }

    @Test
    fun seIlFileNonCePiuLeModificheVannoInUnAltro() = runBlocking(Dispatchers.Main) {
        val model = viewModel()
        model.openAndCompare(fileWith("sparita/clienti.xlsx", "Anna", "Bruno"))
        model.remove(model.sheet!!.rows.first().id)
        File(folder, "sparita").deleteRecursively()

        model.save()
        until { model.trouble != null && model.work == null }
        assertEquals(SheetProblem.CANNOT_SAVE, model.trouble?.problem)
        assertFalse("non si riprova dove non si può", model.sheet!!.writable)

        model.saveIn(fileWith("copia.xlsx"))
        until { model.work == null }
        assertEquals("copia.xlsx" to false, model.sheet?.name to model.sheet?.isModified)
    }

    @Test
    fun seNonSiRiesceASalvareSiRestaSulFileCambiato() = runBlocking(Dispatchers.Main) {
        val model = viewModel()
        val other = fileWith("altro.xlsx", "Carla")
        model.openAndCompare(fileWith("sparita/clienti.xlsx", "Anna", "Bruno"))
        model.remove(model.sheet!!.rows.first().id)
        File(folder, "sparita").deleteRecursively()

        model.receive(other)
        until { model.leaving }
        model.save()
        until { model.trouble != null && model.work == null }
        assertFalse(model.leaving)

        // Neanche dopo: il file arrivato si dimentica, come quando si sceglie di restare.
        model.go(Place.PHONE_TO_FILE)
        model.back()
        delay(300.milliseconds)
        assertEquals("clienti.xlsx" to 1, model.sheet?.name to model.sheet?.rows?.size)
    }

    @Test
    fun unFileMandatoDaUnAltraAppAspettaCheSiDecida() = runBlocking(Dispatchers.Main) {
        val model = viewModel()
        val other = fileWith("altro.xlsx", "Carla")
        model.openAndCompare(fileWith("clienti.xlsx", "Anna", "Bruno"))
        model.remove(model.sheet!!.rows.first().id)

        model.receive(other)
        until { model.leaving }
        assertEquals("clienti.xlsx", model.sheet?.name)

        model.leave()
        until { model.sheet?.name == "altro.xlsx" && model.work == null }
        assertFalse(model.isOver)

        // Finito con quello, si torna all'app che l'ha mandato.
        model.back()
        until { model.isOver }
        assertNull(draft.read())
    }

    @Test
    fun seAndroidChiudeLAppSiRiprendeDalFoglioAperto() = runBlocking(Dispatchers.Main) {
        val first = viewModel()
        first.openAndCompare(fileWith("clienti.xlsx", "Anna", "Bruno"))
        val second = reopened(first)
        assertEquals(Place.FILE to first.sheet, second.place to second.sheet)

        second.remove(second.sheet!!.rows.first().id)
        val third = reopened(second)
        assertEquals(Place.FILE to second.sheet, third.place to third.sheet)
        third.back()
        assertTrue(third.leaving)

        third.leave()
        assertEquals(Place.HOME to null, reopened(third).let { it.place to it.sheet })
    }

    @Test
    fun seAndroidChiudeLAppMentreSiSceglieLaCartellaLaCopiaSiScriveLoStesso() = runBlocking(Dispatchers.Main) {
        val first = viewModel()
        first.openAndCompare(fileWith("clienti.xlsx", "Anna", "Bruno"))
        first.remove(first.sheet!!.rows.first().id)
        val copy = fileWith("copia.xlsx")
        close(first)

        // La risposta del selettore arriva subito, quando il foglio è ancora da rileggere.
        val second = viewModel()
        second.saveIn(copy)
        until { second.sheet?.name == "copia.xlsx" && second.work == null }

        assertEquals(listOf("$TRIAL Bruno"), documents.read(copy).entries.map { it.name })
    }

    /** L'app di nuovo aperta, dopo che Android l'ha chiusa per fare posto. */
    private suspend fun reopened(model: ContactsViewModel): ContactsViewModel {
        close(model)
        return viewModel().also { until { !it.opening } }
    }

    private suspend fun close(model: ContactsViewModel) {
        withTimeout(10.seconds) {
            while (draft.read() != model.sheet) {
                Snapshot.sendApplyNotifications()
                delay(50.milliseconds)
            }
        }
        models.clear()
    }

    private companion object {
        /** Così un contatto di prova non si confonde con uno vero. */
        const val TRIAL = "Zzprova"
    }
}
