package com.giulio.contacts2xls

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.giulio.contacts2xls.data.Account
import com.giulio.contacts2xls.data.Added
import com.giulio.contacts2xls.data.Addition
import com.giulio.contacts2xls.data.ComparedRow
import com.giulio.contacts2xls.data.Destinations
import com.giulio.contacts2xls.data.Documents
import com.giulio.contacts2xls.data.Entry
import com.giulio.contacts2xls.data.ExcelFormat
import com.giulio.contacts2xls.data.JsonFile
import com.giulio.contacts2xls.data.Memory
import com.giulio.contacts2xls.data.OpenSheet
import com.giulio.contacts2xls.data.Person
import com.giulio.contacts2xls.data.PhoneBook
import com.giulio.contacts2xls.data.PhoneIndex
import com.giulio.contacts2xls.data.RecentFile
import com.giulio.contacts2xls.data.Remembered
import com.giulio.contacts2xls.data.SheetFailed
import com.giulio.contacts2xls.data.SheetProblem
import com.giulio.contacts2xls.data.comparedWith
import com.giulio.contacts2xls.data.countPeople
import com.giulio.contacts2xls.data.toAdditions
import com.giulio.contacts2xls.data.with
import com.giulio.contacts2xls.data.without
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Le schermate. */
enum class Place {
    HOME,

    /** I contatti del telefono, per scegliere chi esportare. */
    PHONE,

    /** Gli stessi, per scegliere chi aggiungere al file aperto. */
    PHONE_TO_FILE,

    /** Un file aperto. */
    FILE,

    /** Chi è appena entrato nel telefono. */
    ADDED,

    /** Come funziona l'app. */
    ABOUT,
}

/** Un lavoro che può durare abbastanza da doverlo far vedere. */
sealed interface Work {
    /** [name] è null finché non si sa. */
    data class Opening(val name: String?) : Work
    data object Saving : Work
    data class Importing(val done: Int, val total: Int) : Work
    data object Deleting : Work
}

/** Un file che non si è riuscito ad aprire o a salvare. */
data class FileTrouble(val problem: SheetProblem, val name: String)

class ContactsViewModel(
    private val phoneBook: PhoneBook,
    private val documents: Documents,
    private val memory: Memory,
    private val draft: JsonFile<OpenSheet>,
    private val saved: SavedStateHandle,
) : ViewModel() {

    /** Vero finché non si sa da dove cominciare: intanto resta l'icona. */
    var opening by mutableStateOf(true)
        private set

    var place by mutableStateOf(Place.HOME)
        private set

    var work by mutableStateOf<Work?>(null)
        private set

    var trouble by mutableStateOf<FileTrouble?>(null)
        private set

    val remembered: StateFlow<Remembered?> = memory.remembered

    // ── Muoversi ────────────────────────────────────────────────────────

    fun go(to: Place) {
        // Per aggiungere al file si ricomincia a scegliere: chi era scelto prima doveva andare altrove.
        if (to == Place.PHONE_TO_FILE) choose(emptySet())
        place = to
    }

    /** Che cosa c'è prima di qui; null se si esce dall'app. */
    private val behind: Place?
        get() = when (place) {
            Place.HOME -> null
            Place.PHONE_TO_FILE -> Place.FILE
            Place.FILE, Place.ADDED -> if (isVisit) null else Place.HOME
            Place.PHONE, Place.ABOUT -> Place.HOME
        }

    /** Dove porta subito il gesto «indietro»; null se esce dall'app, o se prima c'è qualcosa da chiedere o da finire. */
    val wayBack: Place? get() = behind.takeIf { !holdsChanges && !isWriting }

    /** Vero se il file aperto l'ha mandato un'altra app: finito con quello, si torna da lei. */
    private var isVisit: Boolean
        get() = saved[VISIT] ?: false
        set(value) { saved[VISIT] = value }

    /** Vero quando la visita è finita. */
    var isOver by mutableStateOf(false)
        private set

    /** Vero mentre si chiede che cosa fare delle modifiche non salvate. */
    var leaving by mutableStateOf(false)
        private set

    /** Se tornando indietro adesso si perderebbe qualcosa. */
    private val holdsChanges: Boolean get() = behind != Place.FILE && sheet?.isModified == true

    /** Se nel telefono sta entrando, o uscendo, quello che si vede: andandosene ora non lo si potrebbe più annullare. */
    private val isWriting: Boolean get() = work is Work.Importing || work is Work.Deleting && place == Place.ADDED

    fun back() {
        if (place == Place.HOME || isWriting) return
        if (holdsChanges) leaving = true else leave()
    }

    fun stay() {
        leaving = false
        arrived = null
    }

    /** Lascia quello che c'è, senza chiedere niente. */
    fun leave() {
        leaving = false
        query = ""
        val arrived = arrived
        val behind = behind
        when {
            arrived != null -> {
                this.arrived = null
                viewModelScope.launch { read(arrived, knownName = null, isVisit = true) }
            }
            behind == null -> endVisit()
            else -> {
                if (behind == Place.HOME) closeFile()
                place = behind
            }
        }
    }

    private fun endVisit() {
        closeFile()
        viewModelScope.launch {
            // Prima di uscire: se no la prossima volta ricompare questo file.
            draft.delete()
            isOver = true
        }
    }

    private fun closeFile() {
        sheet = null
        justSaved = null
        imported = null
        isVisit = false
    }

    // ── Il telefono ─────────────────────────────────────────────────────

    private val allowed = MutableStateFlow(false)

    /** Da chiamare ogni volta che si torna nell'app: il permesso si può cambiare anche dalle impostazioni. */
    fun contactsAllowed(yes: Boolean) {
        allowed.value = yes
    }

    /** Tutti, anche chi non ha un numero: per dire che cosa è nuovo bisogna sapere chi c'è già. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val everyone: StateFlow<List<Person>?> = allowed
        .flatMapLatest { if (it) phoneBook.people else flowOf(null) }
        .stateIn(viewModelScope, WhileSeen, null)

    /** Chi ha almeno un numero, e quindi può andare in un file. null finché la rubrica non si può leggere. */
    val people: StateFlow<List<Person>?> = everyone
        .map { everyone -> everyone?.filter { it.phones.isNotEmpty() } }
        .stateIn(viewModelScope, WhileSeen, null)

    /** Chi è scelto, per id. */
    var chosen by mutableStateOf(saved.get<LongArray>(CHOSEN)?.toSet().orEmpty())
        private set

    var query by mutableStateOf("")
        private set

    fun search(text: String) {
        query = text
    }

    fun choose(people: Set<Long>) {
        chosen = people
        saved[CHOSEN] = people.toLongArray()
    }

    /**
     * Chi finisce nel file: tutti, se non si è scelto nessuno. Una persona cancellata nel frattempo non conta più. Se
     * Android ha chiuso l'app mentre si sceglieva la cartella, la rubrica è ancora da leggere.
     */
    private suspend fun chosenPeople(): List<Person> {
        val people = people.filterNotNull().first()
        return people.filter { it.id in chosen }.ifEmpty { people }
    }

    /** Toglie dal telefono solo chi è scelto davvero. */
    fun deleteChosen() {
        val people = people.value.orEmpty().filter { it.id in chosen }
        if (people.isEmpty() || work != null) return
        work = Work.Deleting
        viewModelScope.launch {
            phoneBook.delete(people)
            choose(emptySet())
            work = null
        }
    }

    // ── Il file ─────────────────────────────────────────────────────────

    var sheet by mutableStateOf<OpenSheet?>(null)
        private set

    /** Quanti contatti si sono appena salvati; null se il file è solo aperto. */
    var justSaved by mutableStateOf<Int?>(null)
        private set

    private val index: Flow<PhoneIndex?> = everyone.map { everyone -> everyone?.let { PhoneIndex(it) } }

    /** Le righe del file accanto al telefono. */
    val compared: StateFlow<List<ComparedRow>> = withPhone({ sheet }) { sheet, phone -> sheet?.comparedWith(phone) }

    /** Un elenco che dipende da [what] e dalla rubrica, da rifare quando cambiano. */
    private fun <T, R> withPhone(what: () -> T, compute: (T, PhoneIndex?) -> List<R>?): StateFlow<List<R>> =
        combine(snapshotFlow(what), index) { value, phone -> compute(value, phone).orEmpty() }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, WhileSeen, emptyList())

    /** [name] è come si chiamava il file l'ultima volta, se si sa. */
    fun open(uri: Uri, name: String? = null) {
        if (work == null) whenFree { read(uri, name, isVisit = false) }
    }

    /** Un file arrivato mentre in quello aperto c'erano modifiche da salvare: aspetta che si decida. */
    private var arrived: Uri? = null

    /** Un file mandato da un'altra app, che può arrivare in qualunque momento. */
    fun receive(uri: Uri) = whenFree {
        if (sheet?.isModified == true) {
            arrived = uri
            leaving = true
        } else {
            read(uri, knownName = null, isVisit = true)
        }
    }

    /**
     * Fa [what] appena non c'è altro in corso. Quello che arriva da un'altra app non si può rimandare a dopo, e può
     * arrivare quando questa è appena ripartita: Android la chiude, se gli serve posto, anche mentre si sceglie una cartella.
     */
    private fun whenFree(what: suspend () -> Unit) {
        viewModelScope.launch {
            starting.join()
            while (work != null) snapshotFlow { work }.first { it == null }
            what()
        }
    }

    private suspend fun read(uri: Uri, knownName: String?, isVisit: Boolean) {
        // Subito: se il file non è nel telefono, anche solo per il nome può volerci un po'.
        work = Work.Opening(knownName)
        val name = documents.nameOf(uri, knownName)
        work = Work.Opening(name)
        try {
            val content = documents.read(uri)
            val keepable = documents.keep(uri)
            val writable = content.ours && documents.canWrite(uri)
            closeFile()
            sheet = OpenSheet.of(uri.toString(), name, ExcelFormat.named(name), writable, content.entries, System.currentTimeMillis())
            this.isVisit = isVisit
            if (keepable) remember(uri, name, content.entries.countPeople(), RecentFile.Origin.OPENED)
            place = Place.FILE
        } catch (e: SheetFailed) {
            cannotOpen(uri, name, e.problem)
        } finally {
            work = null
        }
    }

    private suspend fun cannotOpen(uri: Uri, name: String, problem: SheetProblem) {
        trouble = FileTrouble(problem, name)
        if (!documents.exists(uri)) forget(uri.toString())
    }

    /** Un file che non si è potuto dare a un'altra app, perché intanto è stato spostato o cancellato. */
    fun lost(uri: Uri, name: String) {
        viewModelScope.launch { cannotOpen(uri, name, SheetProblem.CANNOT_OPEN) }
    }

    fun forget(uri: String) {
        documents.letGo(uri.toUri())
        viewModelScope.launch { memory.update { it.without(uri) } }
    }

    fun settle() {
        trouble = null
    }

    fun use(format: ExcelFormat) {
        viewModelScope.launch { memory.update { it.copy(format = format) } }
    }

    /** Scrive nel file nuovo [uri] chi è scelto, o tutti. Poi ci si ritrova dentro il file. */
    fun export(uri: Uri) = whenFree {
        saving(uri) { name ->
            val people = chosenPeople()
            val entries = people.flatMap { it.entries }
            val format = ExcelFormat.named(name)
            documents.write(uri, format, entries)
            closeFile()
            sheet = OpenSheet.of(uri.toString(), name, format, writable = true, entries, System.currentTimeMillis())
            justSaved = people.size
            choose(emptySet())
            query = ""
            place = Place.FILE
            people.size
        }
    }

    /** Salva le modifiche nel file aperto. */
    fun save() {
        // Un altro tocco mentre salva non serve.
        if (work == null) sheet?.let { saveIn(it.uri.toUri()) }
    }

    /** Salva le modifiche in [uri]. Se è un file nuovo, d'ora in poi si lavora su quello. */
    fun saveIn(uri: Uri) = whenFree {
        val changed = sheet ?: return@whenFree
        saving(uri) { name ->
            val format = ExcelFormat.named(name)
            documents.write(uri, format, changed.entries)
            sheet = changed.savedAs(uri.toString(), name, format)
            changed.entries.countPeople()
        }
    }

    /** [write] dice quanti contatti ha scritto. */
    private suspend fun saving(uri: Uri, write: suspend (name: String) -> Int) {
        work = Work.Saving
        val name = documents.nameOf(uri)
        try {
            val contacts = write(name)
            if (documents.keep(uri)) remember(uri, name, contacts, RecentFile.Origin.SAVED)
        } catch (e: SheetFailed) {
            // Se si stava uscendo si resta: le modifiche sono ancora solo qui.
            stay()
            trouble = FileTrouble(e.problem, name)
            // Spostato, cancellato o senza più spazio: d'ora in poi le modifiche vanno in un altro file.
            sheet = sheet?.let { if (it.uri == uri.toString()) it.copy(writable = false) else it }
        } finally {
            work = null
        }
        // Si stava uscendo, e prima si è voluto salvare.
        if (leaving) leave()
    }

    private suspend fun remember(uri: Uri, name: String, contacts: Int, origin: RecentFile.Origin) {
        memory.update { it.with(RecentFile(uri.toString(), name, contacts, System.currentTimeMillis(), origin, documents.isHidden(uri))) }
    }

    // ── Le righe ────────────────────────────────────────────────────────

    fun edit(id: Int, entry: Entry) = change { it.edited(id, entry) }

    fun remove(id: Int) = change { it.without(id) }

    fun add(entries: List<Entry>) = change { it.plus(entries) }

    fun decide(ids: Collection<Int>, toImport: Boolean) = change { it.deciding(ids, toImport) }

    /** Rimette dov'era una riga tolta per sbaglio. */
    fun putBack(row: OpenSheet.Row, at: Int) = change { it.returning(row, at) }

    /** Aggiunge al file chi è scelto nel telefono. */
    fun addChosen() {
        if (place != Place.PHONE_TO_FILE) return
        add(people.value.orEmpty().filter { it.id in chosen }.flatMap { it.entries })
        choose(emptySet())
        leave()
    }

    private fun change(how: (OpenSheet) -> OpenSheet) {
        sheet = sheet?.let(how)
        if (sheet?.isModified == true) justSaved = null
    }

    // ── Importare ───────────────────────────────────────────────────────

    var destinations by mutableStateOf<Destinations?>(null)
        private set

    /** Com'è andata l'ultima importazione. */
    var imported by mutableStateOf<Added?>(null)
        private set

    /** Chi è entrato nel telefono, o ci ha un numero in più. */
    val newcomers: StateFlow<List<Person>> = withPhone({ imported }) { added, phone -> added?.let { phone?.peopleIn(it.entries) } }

    private var importing: Job? = null

    suspend fun findDestinations() {
        destinations = phoneBook.destinations()
    }

    fun sendTo(account: Account) {
        viewModelScope.launch { memory.update { it.copy(destination = account) } }
    }

    /**
     * Prima di scrivere si rilegge la rubrica: il confronto sullo schermo può essere vecchio di un istante, e chi entra
     * due volte poi va tolto a mano.
     */
    fun import() {
        val sheet = sheet ?: return
        val destination = destinations?.preferring(remembered.value?.destination) ?: return
        if (place != Place.FILE || work != null) return
        work = Work.Importing(0, compared.value.toAdditions().phones())
        importing = viewModelScope.launch {
            var soFar = Added()
            try {
                val additions = withContext(Dispatchers.Default) { sheet.comparedWith(PhoneIndex(phoneBook.people.first())).toAdditions() }
                val total = additions.phones()
                phoneBook.add(additions, destination) {
                    soFar = it
                    work = Work.Importing(it.entries.size + it.refused.size, total)
                }
            } finally {
                // Anche se ci si è fermati a metà: quello che è entrato si può ancora togliere.
                work = null
                if (soFar != Added()) {
                    imported = soFar
                    place = Place.ADDED
                }
            }
        }
    }

    private fun List<Addition>.phones(): Int = sumOf { it.phones.size }

    /** Si ferma dopo il gruppo di contatti che sta scrivendo. */
    fun stopImporting() {
        importing?.cancel()
    }

    fun undoImport() {
        val added = imported ?: return
        if (work != null) return
        work = Work.Deleting
        viewModelScope.launch {
            phoneBook.undo(added)
            work = null
            imported = null
            place = Place.FILE
        }
    }

    // ── All'avvio ───────────────────────────────────────────────────────

    /** Finché dura non si sa ancora se era rimasto aperto un file. */
    private val starting: Job

    // In fondo: comincia subito, e tutto quello che usa deve già esserci.
    init {
        starting = viewModelScope.launch {
            memory.open()
            val old = documents.fromOldVersions()
            memory.update { it.withOldFiles(old) }
            val before = saved.get<Place>(PLACE)
            val unfinished = draft.read()?.takeIf { it.isModified || before == Place.FILE || before == Place.PHONE_TO_FILE }
            if (unfinished != null) {
                sheet = unfinished
                place = Place.FILE
            } else if (before == Place.PHONE) {
                place = before
            }
            opening = false
        }
        viewModelScope.launch {
            // Prima si ritrova quello che c'era, poi si comincia a ricordare: al contrario lo si cancellerebbe.
            starting.join()
            launch { snapshotFlow { place }.collect { saved[PLACE] = it } }
            snapshotFlow { sheet }.conflate().collect { sheet ->
                if (sheet == null) draft.delete() else draft.write(sheet)
                // Mentre si scrive, una bozza ogni tanto basta.
                delay(500.milliseconds)
            }
        }
    }

    companion object {
        private const val PLACE = "place"
        private const val VISIT = "visit"
        private const val CHOSEN = "chosen"

        /** Girando il telefono lo schermo si rifà da capo: per così poco non si rilegge la rubrica. */
        private val WhileSeen = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000)

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as ContactsApp
                ContactsViewModel(app.phoneBook, app.documents, app.memory, app.draft, createSavedStateHandle())
            }
        }
    }
}

/** I file delle prime versioni si aggiungono in fondo, una volta sola: dopo, chi li toglie dall'elenco non li rivede. */
private fun Remembered.withOldFiles(old: List<RecentFile>): Remembered =
    if (sawOldFiles) this else copy(files = files + old, sawOldFiles = true)
