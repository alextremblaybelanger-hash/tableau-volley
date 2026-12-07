package ca.tableauvolley.cast

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import ca.tableauvolley.model.BoardJson
import ca.tableauvolley.model.MatchState
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.SessionProvider
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

/** Code d'application Google Cast (console Google Cast). */
const val CAST_APP_ID = "229AEEDF"
const val CAST_NAMESPACE = "urn:x-cast:ca.tableauvolley"

/** Donné à Google Cast au démarrage (déclaré dans le manifeste). */
class CastOptionsProvider : OptionsProvider {
    override fun getCastOptions(context: Context): CastOptions =
        CastOptions.Builder().setReceiverApplicationId(CAST_APP_ID).build()

    override fun getAdditionalSessionProviders(context: Context): List<SessionProvider>? = null
}

/**
 * Chromecast : la tablette lance la page du tableau (sur Netlify) sur le Chromecast,
 * puis lui envoie le pointage. Le Chromecast a besoin d'Internet.
 */
class Chromecast(
    context: Context,
    /** Le tableau actuel et le mode sombre, pour l'envoyer dès que le Chromecast est prêt. */
    private val current: () -> Pair<MatchState?, Boolean>,
    private val onStatus: (CastStatus) -> Unit,
) {
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    /** Renvoie le tableau toutes les 5 s (filet de sécurité ; les points partent tout de suite). */
    private val heartbeat = object : Runnable {
        override fun run() {
            if (session == null) return
            val (s, dark) = current()
            if (s != null) push(s, dark)
            main.postDelayed(this, 5000)
        }
    }

    private val router = MediaRouter.getInstance(context)
    private val selector = MediaRouteSelector.Builder()
        .addControlCategory(CastMediaControlIntent.categoryForCast(CAST_APP_ID))
        .build()
    private val castContext: CastContext? = try {
        @Suppress("DEPRECATION")
        CastContext.getSharedInstance(context)
    } catch (_: Exception) {
        null // Pas de services Google sur cet appareil
    }

    /** Chromecast trouvés (nom affiché → identifiant de la route). */
    val devices = mutableStateListOf<Pair<String, String>>()
    var connectedName by mutableStateOf<String?>(null)
        private set

    private var session: CastSession? = null
    private val sentLogos = HashSet<String>()
    private var lastState: MatchState? = null
    private var lastDark = true

    private val routerCallback = object : MediaRouter.Callback() {
        override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
        override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
        override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
    }

    private val sessionListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarted(s: CastSession, sessionId: String) = started(s)
        override fun onSessionResumed(s: CastSession, wasSuspended: Boolean) = started(s)
        override fun onSessionStartFailed(s: CastSession, error: Int) = onStatus(CastStatus.LOST)
        override fun onSessionResumeFailed(s: CastSession, error: Int) = onStatus(CastStatus.LOST)
        override fun onSessionSuspended(s: CastSession, reason: Int) = onStatus(CastStatus.LOST)
        override fun onSessionEnded(s: CastSession, error: Int) {
            main.removeCallbacks(heartbeat)
            session = null
            connectedName = null
            onStatus(CastStatus.LOST)
        }
        override fun onSessionStarting(s: CastSession) {}
        override fun onSessionEnding(s: CastSession) {}
        override fun onSessionResuming(s: CastSession, sessionId: String) {}
    }

    val available get() = castContext != null

    fun start() {
        if (castContext == null) return
        router.addCallback(selector, routerCallback, MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY)
        castContext.sessionManager.addSessionManagerListener(sessionListener, CastSession::class.java)
        castContext.sessionManager.currentCastSession?.let { started(it) }
        refresh()
    }

    fun stop() {
        router.removeCallback(routerCallback)
        castContext?.sessionManager?.removeSessionManagerListener(sessionListener, CastSession::class.java)
    }

    /** Relance la recherche des Chromecast. */
    fun rescan() {
        router.removeCallback(routerCallback)
        router.addCallback(selector, routerCallback, MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN)
        refresh()
    }

    private fun refresh() {
        val list = router.routes
            .filter { !it.isDefault && it.isEnabled && it.matchesSelector(selector) }
            .map { it.name to it.id }
        devices.clear()
        devices.addAll(list)
    }

    fun connect(routeId: String) {
        val route = router.routes.firstOrNull { it.id == routeId } ?: return
        connectedName = route.name
        onStatus(CastStatus.LOST) // passe au vert quand la session démarre
        router.selectRoute(route)
    }

    fun disconnect() {
        main.removeCallbacks(heartbeat)
        castContext?.sessionManager?.endCurrentSession(true)
        session = null
        connectedName = null
    }

    private fun started(s: CastSession) {
        session = s
        connectedName = s.castDevice?.friendlyName ?: connectedName
        sentLogos.clear()
        onStatus(CastStatus.LIVE)
        main.removeCallbacks(heartbeat)
        main.post(heartbeat) // envoie tout de suite, puis toutes les 5 s
    }

    /** Envoie le tableau (et les logos pas encore envoyés). */
    fun push(s: MatchState, dark: Boolean) {
        lastState = s
        lastDark = dark
        val cs = session ?: return
        try {
            for (path in listOf(s.logoA, s.logoB)) {
                val key = BoardJson.logoKey(path) ?: continue
                if (key in sentLogos) continue
                sentLogos += key
                val b64 = smallLogo(path!!) ?: continue
                cs.sendMessage(CAST_NAMESPACE, JSONObject().put("type", "logo").put("key", key).put("png", b64).toString())
            }
            val line = JSONObject()
                .put("type", "state")
                .put("now", System.currentTimeMillis())
                .put("dark", dark)
                .put("board", BoardJson.encode(s))
                .toString()
            cs.sendMessage(CAST_NAMESPACE, line)
        } catch (_: Exception) {
        }
    }

    /** Logo réduit pour passer dans un message Cast (limite d'environ 64 Ko). */
    private fun smallLogo(path: String): String? {
        val f = File(path)
        if (!f.exists()) return null
        var b = BitmapFactory.decodeFile(path) ?: return null
        var side = 320
        while (side >= 80) {
            val k = side.toFloat() / maxOf(b.width, b.height)
            val scaled = if (k < 1f) Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true) else b
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
            val bytes = out.toByteArray()
            if (bytes.size < 40_000) return Base64.encodeToString(bytes, Base64.NO_WRAP)
            b = scaled
            side = (side * 0.7f).toInt()
        }
        return null
    }
}
