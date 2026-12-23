package com.giulio.contacts2xls.data

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** I file scelti con il selettore di Android. Possono stare nel telefono o altrove, per esempio su Drive. */
class Documents(private val context: Context) {

    private val resolver: ContentResolver = context.contentResolver

    suspend fun read(uri: Uri): SheetContent = withContext(Dispatchers.IO) {
        trying(SheetProblem.CANNOT_OPEN) {
            val input = resolver.openInputStream(uri) ?: throw FileNotFoundException(uri.toString())
            input.use { readContacts(it) }
        }
    }

    /**
     * Prepara tutto in un file di passaggio, e poi lo copia in [uri]. Quello che c'era lì può rovinarlo solo un errore durante
     * la copia, per esempio se finisce lo spazio.
     */
    suspend fun write(uri: Uri, format: ExcelFormat, entries: List<Entry>) = withContext(Dispatchers.IO) {
        val draft = File.createTempFile("contacts", null, context.cacheDir)
        try {
            trying(SheetProblem.CANNOT_SAVE) {
                draft.outputStream().use { writeContacts(entries, format, isItalian(), it) }
                val wasEmpty = sizeOf(uri) == 0L
                try {
                    rewrite(uri).use { output -> draft.inputStream().use { it.copyTo(output) } }
                } catch (e: IOException) {
                    // Il selettore ha già creato il file: vuoto non serve a nessuno.
                    if (wasEmpty) DocumentsContract.deleteDocument(resolver, uri)
                    throw e
                }
            }
        } finally {
            draft.delete()
        }
    }

    /** Se il file non c'è più, il suo nome è [known]. */
    suspend fun nameOf(uri: Uri, known: String? = null): String = withContext(Dispatchers.IO) {
        query(uri, OpenableColumns.DISPLAY_NAME) { it.getString(0) } ?: known ?: uri.lastPathSegment.orEmpty().substringAfterLast('/')
    }

    /** Vero se il file è ancora al suo posto e l'app può aprirlo. */
    suspend fun exists(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        query(uri, OpenableColumns.DISPLAY_NAME) { true } ?: false
    }

    suspend fun canWrite(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        if (isHidden(uri)) return@withContext true
        val flags = query(uri, DocumentsContract.Document.COLUMN_FLAGS) { it.getInt(0) } ?: 0
        flags and DocumentsContract.Document.FLAG_SUPPORTS_WRITE != 0 && resolver.persistedUriPermissions.any { it.uri == uri && it.isWritePermission }
    }

    /**
     * Chiede ad Android di poter riaprire [uri] anche dopo un riavvio. Falso se non si può: succede con un file ricevuto
     * da un'altra app, che resta leggibile solo finché questa è aperta.
     */
    fun keep(uri: Uri): Boolean {
        for (flag in listOf(Intent.FLAG_GRANT_READ_URI_PERMISSION, Intent.FLAG_GRANT_WRITE_URI_PERMISSION)) try {
            resolver.takePersistableUriPermission(uri, flag)
        } catch (_: SecurityException) {
            // Certi file si possono solo leggere.
        }
        return isHidden(uri) || resolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
    }

    fun letGo(uri: Uri) {
        for (kept in resolver.persistedUriPermissions) if (kept.uri == uri) {
            val read = if (kept.isReadPermission) Intent.FLAG_GRANT_READ_URI_PERMISSION else 0
            val write = if (kept.isWritePermission) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0
            resolver.releasePersistableUriPermission(uri, read or write)
        }
    }

    /** Vero se sta nella cartella dell'app, che nessun gestore di file fa più vedere. Ci salvavano tutto le prime versioni. */
    fun isHidden(uri: Uri): Boolean = uri.authority == ownAuthority

    /** I file salvati dalle prime versioni dell'app, dal più recente. */
    suspend fun fromOldVersions(): List<RecentFile> = withContext(Dispatchers.IO) {
        val files = context.getExternalFilesDir(null)?.listFiles { file -> file.extension.equals("xls", ignoreCase = true) }
        files.orEmpty().sortedByDescending { it.lastModified() }.map { file ->
            val uri = FileProvider.getUriForFile(context, ownAuthority, file)
            RecentFile(uri.toString(), file.name, contacts = null, at = file.lastModified(), RecentFile.Origin.OLD_VERSION, isHidden = true)
        }
    }

    private val ownAuthority = "${context.packageName}.files"

    private fun isItalian() = context.resources.configuration.locales[0].language == "it"

    private fun sizeOf(uri: Uri): Long? = query(uri, OpenableColumns.SIZE) { if (it.isNull(0)) null else it.getLong(0) }

    private fun <T> query(uri: Uri, column: String, read: (Cursor) -> T): T? = try {
        resolver.query(uri, arrayOf(column), null, null, null)?.use { if (it.moveToFirst()) read(it) else null }
    } catch (_: RuntimeException) {
        // Chi custodisce il file è un'altra app: può non avere la colonna, o non volerne sapere più niente.
        null
    }

    /** Con «w» un file più corto può tenersi in fondo i resti di quello lungo di prima, ma non tutti accettano gli altri modi. */
    private fun rewrite(uri: Uri): OutputStream {
        var refusal: Exception? = null
        for (mode in listOf("wt", "rwt", "w")) try {
            resolver.openOutputStream(uri, mode)?.let { return it }
        } catch (e: FileNotFoundException) {
            refusal = e
        } catch (e: IllegalArgumentException) {
            refusal = e
        } catch (e: UnsupportedOperationException) {
            refusal = e
        }
        throw IOException("nessun modo per scrivere", refusal)
    }

    /** Il file lo custodisce un'altra app, che può rispondere con qualunque eccezione. */
    private inline fun <T> trying(problem: SheetProblem, block: () -> T): T = try {
        block()
    } catch (e: SheetFailed) {
        throw e
    } catch (e: IOException) {
        throw SheetFailed(problem, e)
    } catch (e: RuntimeException) {
        throw SheetFailed(problem, e)
    }
}
