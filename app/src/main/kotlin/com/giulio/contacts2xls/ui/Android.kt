package com.giulio.contacts2xls.ui

import android.Manifest.permission.READ_CONTACTS
import android.Manifest.permission.WRITE_CONTACTS
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat.checkSelfPermission
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleStartEffect
import com.giulio.contacts2xls.data.ExcelFormat

// Tutto quello che si chiede ad Android: il permesso, un file da aprire, uno da creare, condividere.

/** Il permesso di usare la rubrica. */
@Stable
class ContactsPermission(private val activity: Activity, isDeniedForGood: MutableState<Boolean>) {

    internal lateinit var launcher: ManagedActivityResultLauncher<Array<String>, Map<String, Boolean>>

    /** Se si può leggere la rubrica. */
    var canRead by mutableStateOf(isGranted(READ_CONTACTS))
        private set

    /** Vero se Android non lo chiede più: da qui in poi si può dare solo dalle impostazioni. */
    var isDeniedForGood by isDeniedForGood
        private set

    private var then: (() -> Unit)? = null

    fun askToRead() = ask(READ_CONTACTS, then = null)

    /** Fa [then] se si può scrivere in rubrica, o appena lo si permette. */
    fun toWrite(then: () -> Unit) {
        if (isGranted(WRITE_CONTACTS)) then() else ask(WRITE_CONTACTS, then)
    }

    fun openSettings() {
        activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${activity.packageName}".toUri()))
    }

    /** Da chiamare ogni volta che si torna nell'app: il permesso si può cambiare anche altrove. */
    internal fun check() {
        canRead = isGranted(READ_CONTACTS)
        if (canRead) isDeniedForGood = false
    }

    private fun isGranted(permission: String) = checkSelfPermission(activity, permission) == PERMISSION_GRANTED

    private fun ask(permission: String, then: (() -> Unit)?) {
        this.then = then
        launcher.launch(arrayOf(permission))
    }

    internal fun answered(answers: Map<String, Boolean>) {
        // Senza risposte la domanda è stata interrotta, per esempio girando il telefono.
        val (permission, isGranted) = answers.entries.firstOrNull() ?: return
        check()
        if (isGranted) then?.invoke()
        // Dopo un rifiuto Android dice che si può spiegare e chiedere ancora. Se non lo dice, non mostra più niente.
        isDeniedForGood = !isGranted && !activity.shouldShowRequestPermissionRationale(permission)
        then = null
    }
}

@Composable
fun rememberContactsPermission(): ContactsPermission {
    val activity = checkNotNull(LocalActivity.current)
    val isDeniedForGood = rememberSaveable { mutableStateOf(false) }
    val permission = remember(activity) { ContactsPermission(activity, isDeniedForGood) }
    permission.launcher = rememberLauncherForActivityResult(RequestMultiplePermissions(), permission::answered)
    LifecycleStartEffect(permission) {
        permission.check()
        onStopOrDispose {}
    }
    return permission
}

/** Un file nuovo da far creare ad Android: chi usa l'app sceglie dove, e può cambiargli nome. */
class NewFile(val name: String, val format: ExcelFormat)

/** L'estensione e il tipo devono andare d'accordo, se no Android ne aggiunge un'altra in fondo al nome. */
object CreateExcel : ActivityResultContract<NewFile, Uri?>() {

    override fun createIntent(context: Context, input: NewFile): Intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
        .addCategory(Intent.CATEGORY_OPENABLE)
        .setType(input.format.mime)
        .putExtra(Intent.EXTRA_TITLE, "${input.name}.${input.format.extension}")

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? = intent?.data.takeIf { resultCode == Activity.RESULT_OK }
}

object OpenExcel : ActivityResultContract<Unit, Uri?>() {

    override fun createIntent(context: Context, input: Unit): Intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
        .addCategory(Intent.CATEGORY_OPENABLE)
        .setType("*/*")
        .putExtra(Intent.EXTRA_MIME_TYPES, TYPES)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? = intent?.data.takeIf { resultCode == Activity.RESULT_OK }

    /** Non tutti chiamano allo stesso modo un file di Excel: chi lo riceve dalla posta spesso non sa neanche che lo è. */
    private val TYPES = ExcelFormat.entries.map { it.mime }.toTypedArray() +
        arrayOf("application/excel", "application/x-excel", "application/x-msexcel", "application/octet-stream")
}

/** Com'è andata, dando un file a un'altra app. */
enum class Handover {
    DONE,

    /** Nessuna app lo sa aprire. */
    NO_APP,

    /** Non è più dov'era: chi lo sposta o lo cancella toglie anche il permesso di leggerlo. */
    NO_FILE,
}

fun Context.share(uri: Uri, name: String): Handover {
    val send = Intent(Intent.ACTION_SEND)
        .setType(ExcelFormat.named(name).mime)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, name)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // Il permesso di leggere il file viaggia con questi dati.
    send.clipData = ClipData.newRawUri(name, uri)
    return tryToStart(Intent.createChooser(send, null))
}

/** Lo apre con l'app che si usa per i fogli. */
fun Context.view(uri: Uri, name: String): Handover =
    tryToStart(Intent(Intent.ACTION_VIEW).setDataAndType(uri, ExcelFormat.named(name).mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))

/** Senza un browser, che su un telefono aziendale può mancare, non succede niente. */
fun Context.openLink(address: String) {
    tryToStart(Intent(Intent.ACTION_VIEW, address.toUri()))
}

private fun Context.tryToStart(intent: Intent): Handover = try {
    startActivity(intent)
    Handover.DONE
} catch (_: ActivityNotFoundException) {
    Handover.NO_APP
} catch (_: SecurityException) {
    Handover.NO_FILE
}
