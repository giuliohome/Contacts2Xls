package com.giulio.contacts2xls.data

import android.accounts.AccountManager
import android.content.ContentProviderOperation
import android.content.ContentProviderResult
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.OperationApplicationException
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Build.VERSION.SDK_INT
import android.os.Build.VERSION_CODES.BAKLAVA
import android.os.Build.VERSION_CODES.R
import android.os.Build.VERSION_CODES.TIRAMISU
import android.os.RemoteException
import android.provider.BaseColumns
import android.provider.ContactsContract
import android.provider.ContactsContract.AggregationExceptions
import android.provider.ContactsContract.CommonDataKinds.Phone as PhoneData
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import android.provider.ContactsContract.RawContacts.DefaultAccount.DefaultAccountAndState.DEFAULT_ACCOUNT_STATE_LOCAL
import android.provider.ContactsContract.Settings
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.withContext

/**
 * La rubrica del telefono. Per Android ogni account ha i suoi contatti, detti raw contact, e una persona è l'unione di
 * quelli che sembrano lo stesso: qui si leggono le persone, ma si scrive sempre in un account solo.
 *
 * Leggere vuole il permesso READ_CONTACTS, il resto anche WRITE_CONTACTS.
 */
class PhoneBook(private val context: Context) {

    private val resolver: ContentResolver = context.contentResolver

    /** Vero mentre l'app stessa cambia la rubrica, un gruppo alla volta: basta rileggerla alla fine. */
    private val isWriting = MutableStateFlow(false)

    // ── Leggere ─────────────────────────────────────────────────────────

    /** Le persone in ordine alfabetico, di nuovo a ogni cambiamento della rubrica. Chi non ha nemmeno un numero è in fondo. */
    val people: Flow<List<Person>> = changes()
        .conflate()
        .transform {
            isWriting.first { !it }
            emit(readPeople())
            // Durante una sincronizzazione i cambiamenti arrivano a raffica.
            delay(300.milliseconds)
        }
        .flowOn(Dispatchers.IO)

    /** Un segnale subito, e uno per ogni cambiamento. */
    private fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        resolver.registerContentObserver(ContactsContract.AUTHORITY_URI, true, observer)
        trySend(Unit)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }

    private fun readPeople(): List<Person> {
        val accounts = HashMap<Long, Account>()
        // Da Android 17 l'account non si può più chiedere insieme al numero.
        read(RawContacts.CONTENT_URI, listOf(RawContacts._ID, RawContacts.ACCOUNT_TYPE, RawContacts.ACCOUNT_NAME), NOT_DELETED) { row ->
            accounts[row.getLong(0)] = accountOf(row.text(1), row.text(2))
        }
        val numbers = mutableListOf<NumberRow>()
        read(PhoneData.CONTENT_URI, NUMBER_COLUMNS, sortedBy = PhoneData.SORT_KEY_PRIMARY) { row ->
            val label = PhoneData.getTypeLabel(context.resources, row.getInt(4), row.getString(5) ?: "").toString()
            val account = accounts[row.getLong(6)] ?: Account.None
            numbers += NumberRow(row.getLong(0), row.text(1), row.text(2), Phone(row.text(3), label, account))
        }
        val others = mutableListOf<Person>()
        read(Contacts.CONTENT_URI, listOf(Contacts._ID, Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY), WITHOUT_NUMBER, Contacts.SORT_KEY_PRIMARY) { row ->
            others += Person(row.getLong(0), row.text(1), row.text(2), phones = emptyList())
        }
        return numbers.toPeople() + others
    }

    private inline fun read(uri: Uri, columns: List<String>, where: String? = null, sortedBy: String? = null, eachRow: (Cursor) -> Unit) {
        resolver.query(uri, columns.toTypedArray(), where, null, sortedBy)?.use { while (it.moveToNext()) eachRow(it) }
    }

    /**
     * Dove si può aggiungere un contatto. Uno scritto in un account che sul telefono non c'è, Android lo accetta, e lo
     * cancella appena cambia l'elenco degli account.
     */
    suspend fun destinations(): Destinations = withContext(Dispatchers.IO) {
        val writable = ContentResolver.getSyncAdapterTypes()
            .filter { it.authority == ContactsContract.AUTHORITY && it.supportsUploading() }
            .map { it.accountType }
        val accounts = AccountManager.get(context)
        val synced = accounts.accounts.filter { it.type in writable }.map { Account(it.type, it.name) }
        val chosen = defaultAccount()
        // Da Android 16, se i contatti nuovi vanno in un account sincronizzato, tenerli solo sul telefono è vietato.
        val onPhone = if (SDK_INT >= BAKLAVA && chosen in synced) emptyList() else listOf(Account.None)
        val all = synced + onPhone
        val services = accounts.authenticatorTypes.associate { it.type to context.packageManager.getText(it.packageName, it.labelId, null) }
        Destinations(all, chosen?.takeIf { it in all } ?: mostUsed(synced), services.mapValues { (type, name) -> name?.toString() ?: type })
    }

    /** Dove Android mette i contatti nuovi; null se non lo dice, come prima di Android 13. */
    private fun defaultAccount(): Account? = try {
        when {
            SDK_INT >= BAKLAVA -> RawContacts.DefaultAccount.getDefaultAccountForNewContacts(resolver).let { default ->
                val account = default.account
                when {
                    account != null -> accountOf(account.type, account.name)
                    default.state == DEFAULT_ACCOUNT_STATE_LOCAL -> Account.None
                    else -> null
                }
            }
            SDK_INT >= TIRAMISU -> @Suppress("DEPRECATION") Settings.getDefaultAccount(resolver)?.let { accountOf(it.type, it.name) }
            else -> null
        }
    } catch (_: RuntimeException) {
        null // non tutte le marche rispondono
    }

    private fun mostUsed(synced: List<Account>): Account {
        val counts = HashMap<Account, Int>()
        read(RawContacts.CONTENT_URI, listOf(RawContacts.ACCOUNT_TYPE, RawContacts.ACCOUNT_NAME), NOT_DELETED) { row ->
            counts.merge(accountOf(row.text(0), row.text(1)), 1, Int::plus)
        }
        return synced.maxByOrNull { counts[it] ?: 0 } ?: Account.None
    }

    /** Come il telefono chiama la sua memoria. Android non le dà un nome, ma qualche marca sì. */
    private val memory: Account by lazy {
        if (SDK_INT < R) Account.None else Account(RawContacts.getLocalAccountType(context).orEmpty(), RawContacts.getLocalAccountName(context).orEmpty())
    }

    /** Nel resto dell'app la memoria del telefono è sempre [Account.None]. */
    private fun accountOf(type: String, name: String): Account = Account(type, name).let { if (it == memory) Account.None else it }

    // ── Scrivere ────────────────────────────────────────────────────────

    private suspend fun <T> writing(work: suspend CoroutineScope.() -> T): T = withContext(Dispatchers.IO) {
        isWriting.value = true
        try {
            work()
        } finally {
            isWriting.value = false
        }
    }

    /**
     * Aggiunge senza toccare niente di quello che c'è. Se una riga non va, le altre si aggiungono lo stesso.
     *
     * Android ci mette quasi un decimo di secondo a persona: [onProgress] dice via via quello che è già sul telefono,
     * così chi si stanca può fermarsi e annullare.
     */
    suspend fun add(additions: List<Addition>, destination: Account, onProgress: (Added) -> Unit = {}): Added = writing {
        val types = PhoneTypes(context)
        var added = Added()
        for (batch in additions.inBatches(MOST_OPERATIONS)) {
            ensureActive()
            added += tryAdding(batch, destination, types)
                ?: batch.fold(Added()) { some, one -> some + (tryAdding(listOf(one), destination, types) ?: Added(refused = one.phones)) }
            onProgress(added)
        }
        added
    }

    /** Tutte o nessuna; null se Android ha rifiutato. */
    private fun tryAdding(additions: List<Addition>, destination: Account, types: PhoneTypes): Added? {
        val batch = Batch()
        for (addition in additions) when (addition) {
            is Addition.NewPerson -> batch.addPerson(addition.name, destination, addition.phones, types)
            is Addition.NewNumbers -> {
                // In uno stesso account, due contatti con lo stesso nome restano due: il numero va a quello che c'è già.
                val rawContacts = rawContactsOf(addition.person)
                val existing = rawContacts.entries.find { (_, account) -> account == destination }?.key
                if (existing != null) {
                    for (phone in addition.phones) batch.addPhone(phone, types) { withValue(Data.RAW_CONTACT_ID, existing) }
                } else {
                    val added = batch.addPerson(addition.person.name, destination, addition.phones, types)
                    rawContacts.keys.firstOrNull()?.let { batch.keepTogether(added, it) }
                }
            }
        }
        val results = apply(batch.operations) ?: return null
        fun idsAt(places: List<Int>) = places.mapNotNull { results[it].uri }.map { ContentUris.parseId(it) }
        return Added(
            newPeople = additions.count { it is Addition.NewPerson },
            newNumbers = additions.filterIsInstance<Addition.NewNumbers>().sumOf { it.phones.size },
            entries = additions.flatMap { it.phones },
            rawContacts = idsAt(batch.rawContacts),
            phones = idsAt(batch.phones - batch.withTheirContact),
        )
    }

    private fun rawContactsOf(person: Person): Map<Long, Account> {
        val found = LinkedHashMap<Long, Account>()
        val columns = listOf(RawContacts._ID, RawContacts.ACCOUNT_TYPE, RawContacts.ACCOUNT_NAME)
        read(RawContacts.CONTENT_URI, columns, where = "${RawContacts.CONTACT_ID}=${person.id} AND $NOT_DELETED") { row ->
            found[row.getLong(0)] = accountOf(row.text(1), row.text(2))
        }
        return found
    }

    /** Le operazioni da fare insieme. Quelle che si riferiscono a un contatto ancora da creare lo indicano con il suo posto. */
    private inner class Batch {
        val operations = ArrayList<ContentProviderOperation>()
        val rawContacts = mutableListOf<Int>()
        val phones = mutableListOf<Int>()

        /** I numeri che spariscono da soli insieme al contatto, se si annulla. */
        val withTheirContact = mutableSetOf<Int>()

        fun addPerson(name: String, destination: Account, entries: List<Entry>, types: PhoneTypes): Int {
            val place = operations.size
            rawContacts += place
            operations += ContentProviderOperation.newInsert(RawContacts.CONTENT_URI).withValues(destination.columns()).build()
            operations += ContentProviderOperation.newInsert(Data.CONTENT_URI)
                .withValueBackReference(Data.RAW_CONTACT_ID, place)
                .withValue(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE)
                .withValue(StructuredName.DISPLAY_NAME, name)
                .build()
            for (entry in entries) {
                withTheirContact += operations.size
                addPhone(entry, types) { withValueBackReference(Data.RAW_CONTACT_ID, place) }
            }
            return place
        }

        fun addPhone(entry: Entry, types: PhoneTypes, whose: ContentProviderOperation.Builder.() -> Unit) {
            val (type, label) = types.parse(entry.label)
            phones += operations.size
            operations += ContentProviderOperation.newInsert(Data.CONTENT_URI)
                .apply(whose)
                .withValue(Data.MIMETYPE, PhoneData.CONTENT_ITEM_TYPE)
                .withValue(PhoneData.NUMBER, entry.number.trim())
                .withValue(PhoneData.TYPE, type)
                .withValue(PhoneData.LABEL, label)
                .build()
        }

        /** Dice ad Android che il contatto aggiunto a [place] è la stessa persona di [rawContact]. */
        fun keepTogether(place: Int, rawContact: Long) {
            operations += ContentProviderOperation.newUpdate(AggregationExceptions.CONTENT_URI)
                .withValue(AggregationExceptions.TYPE, AggregationExceptions.TYPE_KEEP_TOGETHER)
                .withValueBackReference(AggregationExceptions.RAW_CONTACT_ID1, place)
                .withValue(AggregationExceptions.RAW_CONTACT_ID2, rawContact)
                .build()
        }
    }

    private fun Account.columns(): ContentValues {
        val account = if (isNone) memory else this
        return ContentValues().apply {
            put(RawContacts.ACCOUNT_TYPE, account.type.ifEmpty { null })
            put(RawContacts.ACCOUNT_NAME, account.name.ifEmpty { null })
        }
    }

    /** Toglie quello che un'importazione ha aggiunto, e solo quello. */
    suspend fun undo(added: Added) = writing {
        remove(RawContacts.CONTENT_URI, added.rawContacts)
        remove(Data.CONTENT_URI, added.phones)
    }

    private fun remove(uri: Uri, ids: List<Long>) {
        for (some in ids.chunked(MOST_OPERATIONS)) resolver.delete(uri, "${BaseColumns._ID} IN (${some.joinToString()})", null)
    }

    /** Elimina [people] dal telefono e dai loro account, quindi anche dagli altri dispositivi. Dice quante ne ha eliminate. */
    suspend fun delete(people: List<Person>): Int = writing {
        people.map { Contacts.getLookupUri(it.id, it.lookupKey) }.chunked(MOST_OPERATIONS).sumOf { batch ->
            val results = apply(batch.mapTo(ArrayList()) { ContentProviderOperation.newDelete(it).build() })
            // Se Android rifiuta il gruppo si prova una persona alla volta.
            results?.count { (it.count ?: 0) > 0 } ?: batch.count { deleted(it) }
        }
    }

    private fun deleted(person: Uri): Boolean = try {
        resolver.delete(person, null, null) > 0
    } catch (_: RuntimeException) {
        false
    }

    private fun apply(operations: ArrayList<ContentProviderOperation>): Array<ContentProviderResult>? = try {
        resolver.applyBatch(ContactsContract.AUTHORITY, operations)
    } catch (_: OperationApplicationException) {
        null
    } catch (_: RemoteException) {
        null
    } catch (_: RuntimeException) {
        // Un account in cui non si può scrivere, un valore che non piace, il database pieno.
        null
    }

    private fun Cursor.text(column: Int): String = getString(column).orEmpty()

    private companion object {

        val NUMBER_COLUMNS = listOf(
            PhoneData.CONTACT_ID,
            PhoneData.LOOKUP_KEY,
            PhoneData.DISPLAY_NAME_PRIMARY,
            PhoneData.NUMBER,
            PhoneData.TYPE,
            PhoneData.LABEL,
            PhoneData.RAW_CONTACT_ID,
        )

        /** Fino ad Android 10 un contatto eliminato resta qui, con un segno, finché non lo sa anche il suo account. */
        const val NOT_DELETED = "${RawContacts.DELETED}=0"

        /** Solo chi si vede nella Rubrica: un numero aggiunto a un contatto nascosto sembrerebbe perso. */
        const val WITHOUT_NUMBER = "${Contacts.HAS_PHONE_NUMBER}=0 AND ${Contacts.IN_VISIBLE_GROUP}=1"

        /** Android ne accetta 499 insieme. Molte meno, così si vede che l'importazione va avanti. */
        const val MOST_OPERATIONS = 100
    }
}

/** Gli account in cui si può scrivere, e quello da proporre. [Account.None] è la memoria del telefono. */
data class Destinations(
    val all: List<Account>,
    val default: Account,
    /** Come si chiama ogni tipo di account: «Google» per «com.google». */
    val services: Map<String, String>,
) {
    /** [account], che si era scelto l'ultima volta, se sul telefono c'è ancora. */
    fun preferring(account: Account?): Account = account?.takeIf { it in all } ?: default
}

/** Com'è andata un'importazione, e quello che serve per annullarla. */
data class Added(
    val newPeople: Int = 0,
    /** I numeri in più di chi c'era già. */
    val newNumbers: Int = 0,
    /** Le righe del foglio che adesso sono nel telefono. */
    val entries: List<Entry> = emptyList(),
    /** Quelle che Android non ha voluto. */
    val refused: List<Entry> = emptyList(),
    /** I raw contact creati, con dentro i loro numeri. */
    val rawContacts: List<Long> = emptyList(),
    /** I numeri aggiunti a contatti che c'erano già. */
    val phones: List<Long> = emptyList(),
) {
    operator fun plus(other: Added) = Added(
        newPeople + other.newPeople,
        newNumbers + other.newNumbers,
        entries + other.entries,
        refused + other.refused,
        rawContacts + other.rawContacts,
        phones + other.phones,
    )
}
