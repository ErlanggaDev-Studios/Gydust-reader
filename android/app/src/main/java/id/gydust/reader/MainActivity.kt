package id.gydust.reader

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import id.gydust.reader.data.ReaderStore
import id.gydust.reader.sync.DriveSync
import id.gydust.reader.ui.GydustApp
import id.gydust.reader.ui.theme.GydustTheme

class MainActivity : ComponentActivity() {
    private lateinit var store: ReaderStore
    private lateinit var driveSync: DriveSync

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        runCatching { PDFBoxResourceLoader.init(applicationContext) }
        store = ReaderStore(applicationContext)
        driveSync = DriveSync(applicationContext, store)
        driveSync.host = java.lang.ref.WeakReference(this)
        setContent {
            val state by store.state.collectAsStateWithLifecycle()
            GydustTheme(state.settings.theme) {
                GydustApp(store, state, driveSync)
            }
        }
    }
}
