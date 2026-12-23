package com.giulio.contacts2xls

import android.content.Intent
import android.net.Uri
import android.os.Build.VERSION.SDK_INT
import android.os.Build.VERSION_CODES.Q
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.giulio.contacts2xls.ui.ContactsScreen
import com.giulio.contacts2xls.ui.ContactsTheme

class MainActivity : ComponentActivity() {

    private val viewModel: ContactsViewModel by viewModels { ContactsViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition { viewModel.opening }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Sotto i tre tasti continua la schermata: il velo di Android sarebbe una terza sponda.
        if (SDK_INT >= Q) window.isNavigationBarContrastEnforced = false
        // Girando il telefono, o riaprendo l'app dalle recenti, Android riconsegna lo stesso intent. Ma quel file si è già visto.
        val isOld = savedInstanceState != null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (!isOld) receive(intent)
        setContent {
            // La prima schermata è già quella giusta, e ritrova quello che era rimasto a metà. Finché non si sa quale, c'è l'icona.
            ContactsTheme { if (!viewModel.opening) ContactsScreen(viewModel) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    /** Un foglio mandato da un'altra app. */
    private fun receive(intent: Intent) {
        val sheet = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            else -> null
        }
        if (sheet != null) viewModel.receive(sheet)
    }
}
