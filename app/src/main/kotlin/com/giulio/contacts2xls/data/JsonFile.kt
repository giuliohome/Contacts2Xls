package com.giulio.contacts2xls.data

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Un oggetto salvato in un file, per ritrovarlo alla prossima apertura. La copia buona è quella in memoria: se il file
 * manca, è rovinato o il telefono non riesce a scriverlo, l'app va avanti lo stesso.
 */
class JsonFile<T : Any>(private val file: File, private val serializer: KSerializer<T>) {

    /** Una cosa alla volta: chi cancella deve trovare finita la scrittura di prima, che se no lo rifarebbe comparire. */
    private val turn = Mutex()

    suspend fun read(): T? = withContext(Dispatchers.IO) {
        try {
            SavedJson.decodeFromString(serializer, file.readText())
        } catch (_: IOException) {
            null
        } catch (_: SerializationException) {
            null
        }
    }

    /** Scrive di fianco e poi scambia i file: se l'app viene chiusa a metà resta quello di prima. */
    suspend fun write(value: T): Unit = inTurn {
        val draft = file.resolveSibling("${file.name}.tmp")
        try {
            draft.writeText(SavedJson.encodeToString(serializer, value))
            Files.move(draft.toPath(), file.toPath(), REPLACE_EXISTING, ATOMIC_MOVE)
        } catch (_: IOException) {
            draft.delete()
        }
    }

    suspend fun delete(): Unit = inTurn { file.delete() }

    private suspend fun inTurn(work: () -> Unit) = turn.withLock { withContext(Dispatchers.IO) { work() } }
}

private val SavedJson = Json { ignoreUnknownKeys = true }
