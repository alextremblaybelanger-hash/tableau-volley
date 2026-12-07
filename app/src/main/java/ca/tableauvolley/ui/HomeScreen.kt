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
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ca.tableauvolley.AppModel
import ca.tableauvolley.BuildConfig
import ca.tableauvolley.Screen
import ca.tableauvolley.model.Phase

@Composable
fun HomeScreen(model: AppModel) {
    // Un match simple revenu « en attente » (tout annulé) ne compte plus : on peut en créer un nouveau.
    val match = model.match?.takeIf { it.tournamentId == null && it.phase != Phase.WAITING }
    val inProgress = match != null
    var confirmAbandon by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(C.bg)) {
        Row(
            Modifier.align(Alignment.Center).padding(40.dp),
            horizontalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            HomeCard(
                title = "Tournoi",
                subtitle = "Équipes et matchs préparés à l'avance",
                enabled = true,
                onClick = { model.screen = Screen.TOURNAMENTS },
                badge = model.match?.takeIf { it.tournamentId != null && model.hasLiveMatch() }?.let {
                    "● Match en cours · ${it.current.a} – ${it.current.b}"
                },
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                HomeCard(
                    title = "Match simple",
                    subtitle = "Taper deux noms et commencer",
                    enabled = true,
                    onClick = {
                        model.screen = if (inProgress || model.hasLiveMatch()) Screen.MATCH else Screen.SIMPLE_SETUP
                    },
                    badge = match?.let {
                        if (it.phase == Phase.MATCH_OVER) "● Match terminé · ${it.setsWon(ca.tableauvolley.model.Side.A)} – ${it.setsWon(ca.tableauvolley.model.Side.B)}"
                        else "● Match en cours · ${it.current.a} – ${it.current.b}"
                    },
                )
                if (inProgress) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "Commencer un nouveau match",
                        color = C.muted2,
                        fontSize = 15.tsp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { confirmAbandon = true }
                            .padding(10.dp),
                    )
                }
            }
        }
        Text(
            "Version ${BuildConfig.VERSION_NAME}",
            Modifier.align(Alignment.BottomEnd).padding(16.dp),
            color = C.muted,
            fontSize = 12.tsp,
        )
    }

    if (confirmAbandon) {
        AppDialog(onDismiss = { confirmAbandon = false }) {
            DialogTitle("Nouveau match ?")
            DialogText("Le match en cours sera effacé de la tablette.")
            DialogButtons(
                left = "Garder le match",
                onLeft = { confirmAbandon = false },
                right = "Effacer et recommencer",
                onRight = {
                    confirmAbandon = false
                    model.abandonMatch()
                    model.screen = Screen.SIMPLE_SETUP
                },
                rightBg = C.timeout,
            )
        }
    }
}

@Composable
private fun HomeCard(
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit,
    badge: String? = null,
) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        Modifier
            .width(400.dp)
            .height(300.dp)
            .clip(shape)
            .background(C.white)
            .border(BorderStroke(2.dp, C.line), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(30.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            title.uppercase(),
            fontFamily = Anton,
            fontSize = 48.tsp,
            letterSpacing = 2.tsp,
            color = if (enabled) C.ink else Color(0xFFB4BBC7),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            subtitle,
            fontSize = 16.tsp,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) C.muted2 else Color(0xFFB4BBC7),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (badge != null) {
            Spacer(Modifier.height(18.dp))
            Row(
                Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(C.greenBg)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(badge, color = C.green, fontSize = 14.tsp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

