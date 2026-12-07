package ca.tableauvolley.cast

import android.app.Presentation
import android.content.Context
import android.hardware.display.DisplayManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.Display
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import ca.tableauvolley.AppModel
import ca.tableauvolley.model.BoardJson
import ca.tableauvolley.model.MatchState
import ca.tableauvolley.rememberNow
import ca.tableauvolley.ui.TvBoard
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.File
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicReference

enum class CastMode { NONE, HDMI, TV, CHROMECAST }

/** Gris : DIFFUSER · vert : LIVE · rouge : DÉCONNECTÉ */
enum class CastStatus { OFF, LIVE, LOST }

/**
 * Envoie le tableau à la télé :
 *  - par câble HDMI (deuxième écran de la tablette, API Presentation) ;
 *  - ou sans fil vers l'app « Tableau Télé » d'un Fire TV / Google TV sur le même Wi‑Fi.
 */
class CastManager(private val activity: ComponentActivity, private val model: AppModel) {
    private val prefs = activity.getSharedPreferences("tableau", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())

    var mode by mutableStateOf(CastMode.NONE)
        private set
    var status by mutableStateOf(CastStatus.OFF)
        private set

    /** Télés trouvées sur le Wi‑Fi (nom donné à chaque appareil). */
    val tvs = mutableStateListOf<String>()
    var tvName by mutableStateOf<String?>(null)
        private set
    var hdmiAvailable by mutableStateOf(false)
        private set
    var searching by mutableStateOf(false)
        private set

    /** Chromecast (Google Cast), si les services Google sont présents. */
    val chromecast = Chromecast(activity, { model.tvBoard() to model.tvDark }) { st -> if (mode == CastMode.CHROMECAST) status = st }

    fun connectChromecast(routeId: String) {
        stopHdmi()
        stopTv()
        mode = CastMode.CHROMECAST
        prefs.edit().remove("castMode").apply()
        chromecast.connect(routeId)
    }

    /** « Rechercher à nouveau » : relance la recherche des télés et des Chromecast. */
    fun rescan() {
        if (discovering) {
            try {
                nsd.stopServiceDiscovery(discovery)
            } catch (_: Exception) {
            }
            discovering = false
        }
        found.clear()
        tvs.clear()
        startDiscovery()
        chromecast.rescan()
    }

    // =================================================================
    // Câble HDMI
    // =================================================================

    private val displays = activity.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    private var presentation: Presentation? = null

    private fun hdmiDisplay(): Display? =
        displays.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION).firstOrNull()

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {
            hdmiAvailable = hdmiDisplay() != null
            if (mode == CastMode.HDMI) showHdmi()
        }

        override fun onDisplayRemoved(displayId: Int) {
            hdmiAvailable = hdmiDisplay() != null
            if (mode == CastMode.HDMI && presentation?.display?.displayId == displayId) {
                presentation = null
                status = CastStatus.LOST
            }
        }

        override fun onDisplayChanged(displayId: Int) {}
    }

    fun startHdmi() {
        stopTv()
        if (mode == CastMode.CHROMECAST) chromecast.disconnect()
        mode = CastMode.HDMI
        prefs.edit().putString("castMode", "HDMI").apply()
        showHdmi()
    }

    private fun showHdmi() {
        val d = hdmiDisplay()
        if (d == null) {
            status = CastStatus.LOST
            return
        }
        if (presentation?.display?.displayId == d.displayId) return
        presentation?.dismiss()
        val p = Presentation(activity, d)
        val view = ComposeView(activity).apply {
            setViewTreeLifecycleOwner(activity)
            setViewTreeSavedStateRegistryOwner(activity)
            setContent {
                val s = model.tvBoard()
                val now = rememberNow()
                if (s != null) TvBoard(s, model.tvDark, now)
            }
        }
        p.setContentView(view)
        p.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        try {
            p.show()
            presentation = p
            status = CastStatus.LIVE
        } catch (_: Exception) {
            status = CastStatus.LOST
        }
    }

    private fun stopHdmi() {
        presentation?.dismiss()
        presentation = null
    }

    // =================================================================
    // Sans fil : Fire TV / Google TV
    // =================================================================

    private val nsd = activity.getSystemService(Context.NSD_SERVICE) as NsdManager
    private var discovering = false
    private val found = HashMap<String, NsdServiceInfo>()
    private var resolving = false

    private val discovery = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(serviceType: String) {
            main.post { searching = true }
        }

        override fun onDiscoveryStopped(serviceType: String) {
            main.post { searching = false }
        }

        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
            discovering = false
            main.post { searching = false }
        }

        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}

        override fun onServiceFound(info: NsdServiceInfo) {
            main.post {
                found[info.serviceName] = info
                if (info.serviceName !in tvs) tvs.add(info.serviceName)
                // Reconnexion automatique à la télé choisie.
                if (mode == CastMode.TV && info.serviceName == tvName && status != CastStatus.LIVE) resolveAndConnect(info.serviceName)
            }
        }

        override fun onServiceLost(info: NsdServiceInfo) {
            main.post {
                found.remove(info.serviceName)
                tvs.remove(info.serviceName)
            }
        }
    }

    fun startDiscovery() {
        if (discovering) return
        discovering = true
        try {
            nsd.discoverServices(BoardJson.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discovery)
        } catch (_: Exception) {
            discovering = false
        }
    }

    fun connectTv(name: String) {
        stopHdmi()
        if (mode == CastMode.CHROMECAST) chromecast.disconnect()
        mode = CastMode.TV
        tvName = name
        prefs.edit().putString("castMode", "TV").putString("tvName", name).apply()
        status = CastStatus.LOST
        resolveAndConnect(name)
    }

    @Suppress("DEPRECATION")
    private fun resolveAndConnect(name: String) {
        val info = found[name] ?: return
        if (resolving) return
        resolving = true
        try {
            nsd.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    main.post { resolving = false }
                }

                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                    val host = serviceInfo.host?.hostAddress
                    val port = serviceInfo.port
                    main.post {
                        resolving = false
                        if (host != null && mode == CastMode.TV) {
                            link?.close()
                            link = Link(host, port).also { it.start() }
                        }
                    }
                }
            })
        } catch (_: Exception) {
            resolving = false
        }
    }

    private var link: Link? = null

    private fun stopTv() {
        link?.close()
        link = null
    }

    /** Une connexion vers la télé : envoie le dernier tableau, les logos, et un signal chaque seconde. */
    private inner class Link(private val host: String, private val port: Int) : Thread("tele") {
        @Volatile
        private var running = true
        private val latest = AtomicReference<String?>(null)
        private val sentLogos = HashSet<String>()
        private var socket: Socket? = null

        fun close() {
            running = false
            try {
                socket?.close()
            } catch (_: Exception) {
            }
            interrupt()
        }

        fun offer(line: String) {
            latest.set(line)
            synchronized(this) { (this as java.lang.Object).notifyAll() }
        }

        override fun run() {
            var failures = 0
            while (running) {
                try {
                    val s = Socket()
                    s.connect(InetSocketAddress(host, port), 4000)
                    s.tcpNoDelay = true
                    socket = s
                    val out = BufferedWriter(OutputStreamWriter(s.getOutputStream(), Charsets.UTF_8))
                    sentLogos.clear()
                    main.post { status = CastStatus.LIVE }
                    failures = 0
                    pushNow()
                    var lastSent: String? = null
                    while (running) {
                        // Logos du match en cours, une seule fois par connexion.
                        val m = model.match
                        if (m != null) for (path in listOf(m.logoA, m.logoB)) {
                            val key = BoardJson.logoKey(path) ?: continue
                            if (key in sentLogos) continue
                            val f = File(path!!)
                            if (f.exists()) {
                                val b64 = Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)
                                out.write(JSONObject().put("type", "logo").put("key", key).put("png", b64).toString())
                                out.newLine()
                            }
                            sentLogos += key
                        }
                        val line = latest.get()
                        if (line != null && line !== lastSent) {
                            out.write(line)
                            lastSent = line
                        } else {
                            out.write(JSONObject().put("type", "ping").put("now", System.currentTimeMillis()).toString())
                        }
                        out.newLine()
                        out.flush()
                        synchronized(this) {
                            if (latest.get() === lastSent) (this as java.lang.Object).wait(1000)
                        }
                    }
                } catch (_: InterruptedException) {
                    break
                } catch (_: Exception) {
                    if (!running) break
                    failures++
                    main.post { status = CastStatus.LOST }
                    try {
                        socket?.close()
                    } catch (_: Exception) {
                    }
                    if (failures >= 3) {
                        // L'adresse de la télé a peut-être changé : on la cherche à nouveau.
                        main.post { tvName?.let { if (mode == CastMode.TV) resolveAndConnect(it) } }
                        break
                    }
                    try {
                        Thread.sleep(2000)
                    } catch (_: InterruptedException) {
                        break
                    }
                }
            }
        }
    }

    /** Appelé à chaque changement du match ou de l'affichage. */
    fun push(s: MatchState?, dark: Boolean) {
        if (s == null) return
        if (mode == CastMode.CHROMECAST) chromecast.push(s, dark)
        val l = link ?: return
        val line = JSONObject()
            .put("type", "state")
            .put("now", System.currentTimeMillis())
            .put("dark", dark)
            .put("board", BoardJson.encode(s))
            .toString()
        l.offer(line)
    }

    private fun pushNow() = main.post { push(model.tvBoard(), model.tvDark) }

    // =================================================================
    // Commun
    // =================================================================

    fun disconnect() {
        stopHdmi()
        stopTv()
        if (mode == CastMode.CHROMECAST) chromecast.disconnect()
        mode = CastMode.NONE
        status = CastStatus.OFF
        prefs.edit().remove("castMode").apply()
    }

    fun start() {
        displays.registerDisplayListener(displayListener, main)
        hdmiAvailable = hdmiDisplay() != null
        startDiscovery()
        chromecast.start()
        when (prefs.getString("castMode", null)) {
            "HDMI" -> if (hdmiAvailable) startHdmi()
            "TV" -> prefs.getString("tvName", null)?.let {
                mode = CastMode.TV
                tvName = it
                status = CastStatus.LOST
            }
        }
    }

    fun stop() {
        displays.unregisterDisplayListener(displayListener)
        chromecast.stop()
        stopHdmi()
        stopTv()
        if (discovering) {
            try {
                nsd.stopServiceDiscovery(discovery)
            } catch (_: Exception) {
            }
            discovering = false
        }
    }
}
