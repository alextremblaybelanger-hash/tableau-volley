package ca.tableauvolley.tv

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Base64
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ca.tableauvolley.data.LogoCache
import ca.tableauvolley.model.BoardJson
import ca.tableauvolley.model.MatchState
import ca.tableauvolley.ui.Anton
import ca.tableauvolley.ui.Ball
import ca.tableauvolley.ui.TvBoard
import ca.tableauvolley.ui.tsp
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException

/**
 * Tableau Télé : attend une tablette sur le Wi‑Fi et affiche le tableau qu'elle envoie.
 * Si la connexion coupe, le dernier pointage reste affiché.
 */
class TvActivity : ComponentActivity() {
    private val main = Handler(Looper.getMainLooper())

    private var board by mutableStateOf<MatchState?>(null)
    private var dark by mutableStateOf(true)
    private var connected by mutableStateOf(false)
    private var tvName by mutableStateOf("")

    private var server: ServerSocket? = null
    private var client: Socket? = null
    private var nsd: NsdManager? = null
    private var registration: NsdManager.RegistrationListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        tvName = deviceName()
        setContent { Screen() }
        startServer()
    }

    override fun onDestroy() {
        stopServer()
        super.onDestroy()
    }

    /** Nom donné à l'appareil dans ses réglages (ex. « Terrain 1 »). */
    private fun deviceName(): String {
        val n = runCatching { Settings.Global.getString(contentResolver, "device_name") }.getOrNull()
            ?: runCatching { Settings.Secure.getString(contentResolver, "bluetooth_name") }.getOrNull()
        return n?.takeIf { it.isNotBlank() } ?: Build.MODEL
    }

    @Composable
    private fun Screen() {
        val now = rememberNow()
        val b = board
        Box(Modifier.fillMaxSize().background(if (dark) Color(0xFF0B0F17) else Color.White)) {
            if (b == null) Waiting() else TvBoard(b, dark, now)
            // Petit point discret quand la tablette n'est plus connectée.
            if (b != null && !connected) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(18.dp)
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE5243B)),
                )
            }
        }
    }

    @Composable
    private fun Waiting() {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Ball(120.dp)
            Spacer(Modifier.height(30.dp))
            Text(tvName.uppercase(), fontFamily = Anton, fontSize = 72.tsp, letterSpacing = 4.tsp, color = Color.White)
            Spacer(Modifier.height(8.dp))
            Text(
                "En attente d'une tablette",
                fontSize = 30.tsp, fontWeight = FontWeight.Bold, color = Color(0xFF8692A8),
            )
            Spacer(Modifier.height(30.dp))
            Text(
                "Sur la tablette : DIFFUSER, puis choisis « $tvName ».\nLa tablette et la télé doivent être sur le même Wi‑Fi.",
                textAlign = TextAlign.Center,
                fontSize = 22.tsp, color = Color(0xFF5B6679),
            )
        }
    }

    // =================================================================
    // Réseau
    // =================================================================

    private fun startServer() {
        Thread {
            try {
                val ss = ServerSocket(0)
                server = ss
                main.post { register(ss.localPort) }
                while (!ss.isClosed) {
                    val s = ss.accept()
                    // Une seule tablette à la fois : la plus récente remplace l'autre.
                    try {
                        client?.close()
                    } catch (_: Exception) {
                    }
                    client = s
                    Thread { read(s) }.start()
                }
            } catch (_: Exception) {
            }
        }.start()
    }

    private fun read(s: Socket) {
        try {
            s.soTimeout = 6000
            main.post { connected = true }
            val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
            while (true) {
                val line = try {
                    reader.readLine()
                } catch (_: SocketTimeoutException) {
                    break
                } ?: break
                handle(line)
            }
        } catch (_: Exception) {
        } finally {
            try {
                s.close()
            } catch (_: Exception) {
            }
            main.post { if (client === s || client?.isClosed != false) connected = false }
        }
    }

    private fun handle(line: String) {
        val o = try {
            JSONObject(line)
        } catch (_: Exception) {
            return
        }
        when (o.optString("type")) {
            "logo" -> {
                val key = o.optString("key")
                val bytes = try {
                    Base64.decode(o.optString("png"), Base64.DEFAULT)
                } catch (_: Exception) {
                    return
                }
                main.post { LogoCache.putBytes(key, bytes) }
            }
            "state" -> {
                val shift = System.currentTimeMillis() - o.optLong("now", System.currentTimeMillis())
                val b = o.optJSONObject("board") ?: return
                val st = try {
                    BoardJson.decode(b, shift)
                } catch (_: Exception) {
                    return
                }
                val d = o.optBoolean("dark", true)
                main.post {
                    board = st
                    dark = d
                    connected = true
                }
            }
            else -> main.post { connected = true }
        }
    }

    private fun register(port: Int) {
        val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        multicastLock = wifi?.createMulticastLock("tableau")?.apply {
            setReferenceCounted(false)
            acquire()
        }
        val info = NsdServiceInfo().apply {
            serviceName = tvName
            serviceType = BoardJson.SERVICE_TYPE
            setPort(port)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
                // Android peut ajouter « (2) » si le nom existe déjà sur le réseau.
                main.post { tvName = serviceInfo.serviceName ?: tvName }
            }

            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
        }
        registration = listener
        nsd = (getSystemService(Context.NSD_SERVICE) as NsdManager).also {
            it.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    private fun stopServer() {
        try {
            registration?.let { nsd?.unregisterService(it) }
        } catch (_: Exception) {
        }
        try {
            server?.close()
            client?.close()
        } catch (_: Exception) {
        }
        multicastLock?.release()
    }
}

@Composable
private fun rememberNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(200)
        }
    }
    return now
}
