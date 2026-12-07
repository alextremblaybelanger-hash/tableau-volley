package ca.tableauvolley

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import ca.tableauvolley.cast.CastManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import ca.tableauvolley.ui.HomeScreen
import ca.tableauvolley.ui.MatchScreen
import ca.tableauvolley.ui.SimpleSetupScreen
import ca.tableauvolley.ui.TournamentsScreen
import ca.tableauvolley.ui.TvPreviewScreen
import ca.tableauvolley.ui.WizardScreen
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // L'écran reste allumé : la tablette ne se met jamais en veille pendant un tournoi.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        val model = AppModel(applicationContext)
        cast = CastManager(this, model).also {
            model.cast = it
            it.start()
        }
        setContent { App(model) }
    }

    private var cast: CastManager? = null

    override fun onDestroy() {
        cast?.stop()
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}

@Composable
fun App(model: AppModel) {
    // Envoie le tableau à la télé à chaque changement.
    LaunchedEffect(model) {
        snapshotFlow { model.tvBoard() to model.tvDark }.collect { (m, dark) -> model.cast?.push(m, dark) }
    }
    // Synchronisation : toutes les 20 s, et peu après chaque changement local.
    LaunchedEffect(model) {
        val trigger = Channel<Unit>(Channel.CONFLATED)
        launch { snapshotFlow { model.db.localChanges }.collect { trigger.trySend(Unit) } }
        while (true) {
            model.sync.once()
            withTimeoutOrNull(20_000L) { trigger.receive() }
            delay(1500)
        }
    }
    // Horloge commune : termine les temps d'arrêt à 0:00.
    LaunchedEffect(model) {
        while (true) {
            model.tick(System.currentTimeMillis())
            delay(200)
        }
    }

    when (model.screen) {
        Screen.HOME -> HomeScreen(model)
        Screen.SIMPLE_SETUP -> {
            BackHandler { model.screen = Screen.HOME }
            SimpleSetupScreen(model)
        }
        Screen.MATCH -> {
            BackHandler { model.backFromMatch() }
            MatchScreen(model)
        }
        Screen.TOURNAMENTS -> {
            BackHandler { model.screen = Screen.HOME }
            TournamentsScreen(model)
        }
        Screen.WIZARD -> {
            BackHandler { model.screen = Screen.TOURNAMENTS }
            WizardScreen(model)
        }
        Screen.TV_PREVIEW -> {
            BackHandler { model.screen = Screen.MATCH }
            TvPreviewScreen(model)
        }
    }
}

/** Heure courante qui se met à jour plusieurs fois par seconde (chronos). */
@Composable
fun rememberNow(): Long {
    val state = remember { androidx.compose.runtime.mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            state.longValue = System.currentTimeMillis()
            delay(200)
        }
    }
    return state.longValue
}
