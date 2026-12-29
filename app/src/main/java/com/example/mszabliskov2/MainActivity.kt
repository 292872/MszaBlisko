package com.example.mszabliskov2

import android.Manifest
import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.io.File

/** Przechowuje stan aplikacji, także przy obracaniu telefonu. */
class MszaViewModel(app: Application) : AndroidViewModel(app) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val platform = AndroidPlatform(app)

    val model = AppModel(
        store = PreferencesStore(app),
        repository = ChurchRepository(app.filesDir, Config.DATA_URL) {
            app.assets.open("churches.json").use { it.readBytes() }
        },
        voteClient = if (Config.SUPABASE_URL.isNotBlank() && Config.SUPABASE_KEY.isNotBlank()) {
            VoteClient(Config.SUPABASE_URL, Config.SUPABASE_KEY, File(app.filesDir, "session.json"))
        } else null,
        voteCache = VoteCache(File(app.filesDir, "votes.json")),
        readPlaces = { app.assets.open("miejscowosci.txt").bufferedReader().use { it.readText() } },
        platform = platform,
        scope = scope,
        worker = Dispatchers.IO
    ).also { it.start() }

    override fun onCleared() = scope.cancel()
}

class MainActivity : ComponentActivity() {
    private lateinit var holder: MszaViewModel

    private val permission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answers ->
        holder.platform.onPermissionAnswer(answers.values.any { it })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        holder = ViewModelProvider(this)[MszaViewModel::class.java]
        holder.platform.attach(this) {
            permission.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
        paintSystemBars()
        setContent {
            BackHandler(enabled = holder.model.canGoBack) { holder.model.back() }
            MszaApp(holder.model)
        }
    }

    /** Granatowe paski systemowe pasują do ramy aplikacji; od Androida 15 rysuje je sama aplikacja. */
    @Suppress("DEPRECATION")
    private fun paintSystemBars() {
        window.statusBarColor = FRAME_COLOR
        window.navigationBarColor = FRAME_COLOR
    }

    override fun onResume() {
        super.onResume()
        holder.model.onVisible(true)
    }

    override fun onPause() {
        holder.model.onVisible(false)
        super.onPause()
    }

    override fun onDestroy() {
        holder.platform.detach(this)
        super.onDestroy()
    }

    private companion object {
        const val FRAME_COLOR = 0xFF12365F.toInt()
    }
}
