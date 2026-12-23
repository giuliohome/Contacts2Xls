package com.giulio.contacts2xls.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/** Quello che l'app ricorda da una volta all'altra. I contatti no: quelli stanno solo nel telefono e nei file. */
@Serializable
data class Remembered(
    /** Dal più recente. */
    val files: List<RecentFile> = emptyList(),
    /** Dove mettere i contatti importati; null finché non lo si sceglie. */
    val destination: Account? = null,
    val format: ExcelFormat = ExcelFormat.XLSX,
    /** Se i file delle prime versioni sono già stati messi nell'elenco. */
    val sawOldFiles: Boolean = false,
)

/** Un file aperto o salvato con l'app. */
@Serializable
data class RecentFile(
    val uri: String,
    val name: String,
    /** Quante righe aveva l'ultima volta; null se non lo si è ancora aperto. */
    val contacts: Int?,
    /** Quando, in millisecondi dal 1970. */
    val at: Long,
    val origin: Origin,
    /** Se sta nella cartella dell'app, che nessun gestore di file fa più vedere: lo si ritrova solo qui. */
    val isHidden: Boolean = false,
) {
    enum class Origin { SAVED, OPENED, OLD_VERSION }
}

/** Oltre, l'elenco non serve più a ritrovare un file. */
private const val MOST_FILES = 12

/** I file più vecchi escono dall'elenco, tranne quelli che si ritrovano solo lì. */
fun Remembered.with(file: RecentFile): Remembered {
    val all = listOf(file) + files.filter { it.uri != file.uri }
    return copy(files = all - all.filterNot { it.isHidden }.drop(MOST_FILES).toSet())
}

fun Remembered.without(uri: String): Remembered = copy(files = files.filter { it.uri != uri })

class Memory(private val file: JsonFile<Remembered>) {

    private val oneAtATime = Mutex()
    private val current = MutableStateFlow<Remembered?>(null)

    /** null finché non si è letto il file. */
    val remembered: StateFlow<Remembered?> = current.asStateFlow()

    suspend fun open() = oneAtATime.withLock {
        if (current.value == null) current.value = file.read() ?: Remembered()
    }

    suspend fun update(change: (Remembered) -> Remembered) = oneAtATime.withLock {
        val before = current.value ?: file.read() ?: Remembered()
        val after = change(before)
        current.value = after
        if (after != before) file.write(after)
    }
}
