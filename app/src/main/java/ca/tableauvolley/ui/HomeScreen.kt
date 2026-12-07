package ca.tableauvolley.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ca.tableauvolley.AppModel
import ca.tableauvolley.BuildConfig
import ca.tableauvolley.Screen
import ca.tableauvolley.model.Phase
import ca.tableauvolley.model.Side

/** Accueil : deux cartes seulement (Tournoi en noir, Match simple en blanc). */
@Composable
fun HomeScreen(model: AppModel) {
    // Un match simple revenu « en attente » (tout annulé) ne compte plus : on peut en créer un nouveau.
    val match = model.match?.takeIf { it.tournamentId == null && it.phase != Phase.WAITING }
    val inProgress = match != null
    var confirmAbandon by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(C.bg)) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                HomeCard(
                    title = "TOURNOI",
                    subtitle = "Plusieurs matchs préparés d'avance, équipes et horaire prêts",
                    dark = true,
                    badge = model.match?.takeIf { it.tournamentId != null && model.hasLiveMatch() }?.let {
                        "Match en cours · ${it.current.a} – ${it.current.b}"
                    },
                    onClick = { model.screen = Screen.TOURNAMENTS },
                )
                HomeCard(
                    title = "MATCH SIMPLE",
                    subtitle = "Deux équipes, on joue tout de suite",
                    dark = false,
                    badge = match?.let {
                        if (it.phase == Phase.MATCH_OVER) "Match terminé · ${it.setsWon(Side.A)} – ${it.setsWon(Side.B)}"
                        else "Match en cours · ${it.current.a} – ${it.current.b}"
                    },
                    onClick = { model.screen = if (inProgress || model.hasLiveMatch()) Screen.MATCH else Screen.SIMPLE_SETUP },
                )
            }
            Box(Modifier.height(56.dp), contentAlignment = Alignment.Center) {
                if (inProgress) {
                    Text(
                        "Commencer un nouveau match simple",
                        Modifier.clip(RoundedCornerShape(10.dp)).clickable { confirmAbandon = true }.padding(10.dp),
                        color = C.muted, fontSize = 16.tsp, fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Text("Version ${BuildConfig.VERSION_NAME}", Modifier.align(Alignment.BottomEnd).padding(16.dp), color = C.muted, fontSize = 12.tsp)
    }

    if (confirmAbandon) {
        ModalCard(onDismiss = { confirmAbandon = false }, width = 560.dp) {
            ModalTitle("Nouveau match ?")
            Spacer(Modifier.height(10.dp))
            ModalNote("Le match simple en cours sera effacé de la tablette.")
            ModalButtons("Garder le match", { confirmAbandon = false }, "Effacer et recommencer", {
                confirmAbandon = false
                model.abandonMatch()
                model.screen = Screen.SIMPLE_SETUP
            }, rightBg = C.timeout)
        }
    }
}

@Composable
private fun HomeCard(title: String, subtitle: String, dark: Boolean, badge: String?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Box(
        Modifier
            .width(440.dp)
            .height(300.dp)
            .clip(shape)
            .background(if (dark) C.ink else C.white)
            .then(if (dark) Modifier else Modifier.border(BorderStroke(3.dp, C.line), shape))
            .clickable(onClick = onClick)
            .padding(32.dp),
    ) {
        if (badge != null) {
            Row(
                Modifier.align(Alignment.TopStart).clip(RoundedCornerShape(20.dp)).background(C.greenBg).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(C.green))
                Spacer(Modifier.width(8.dp))
                Text(badge, color = C.green, fontSize = 14.tsp, fontWeight = FontWeight.ExtraBold)
            }
        }
        Column(Modifier.align(Alignment.BottomStart)) {
            Text(title, fontFamily = Anton, fontSize = 52.tsp, letterSpacing = 2.tsp, color = if (dark) C.white else C.ink)
            Spacer(Modifier.height(10.dp))
            Text(
                subtitle,
                fontSize = 18.tsp, fontWeight = FontWeight.SemiBold, lineHeight = 25.tsp,
                color = (if (dark) C.white else C.ink).copy(alpha = 0.75f),
            )
        }
    }
}
