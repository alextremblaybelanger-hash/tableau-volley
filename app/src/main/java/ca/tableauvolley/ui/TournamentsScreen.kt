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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import ca.tableauvolley.AppModel
import ca.tableauvolley.Screen
import ca.tableauvolley.model.MatchStatus
import ca.tableauvolley.model.Phase
import ca.tableauvolley.model.Tournament
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val fullDate = DateTimeFormatter.ofPattern("EEE d MMMM yyyy", Locale.CANADA_FRENCH)
private val shortDate = DateTimeFormatter.ofPattern("EEE d MMM", Locale.CANADA_FRENCH)

fun datesLabel(t: Tournament): String {
    val s = runCatching { LocalDate.parse(t.start) }.getOrNull() ?: return t.start
    val e = runCatching { LocalDate.parse(t.end) }.getOrNull() ?: s
    return if (!e.isAfter(s)) s.format(fullDate).replaceFirstChar { it.uppercase() }
    else s.format(shortDate).replaceFirstChar { it.uppercase() } + " au " + e.format(fullDate)
}

@Composable
fun TournamentsScreen(model: AppModel) {
    val db = model.db
    var pinFor by remember { mutableStateOf<(() -> Unit)?>(null) }
    var blocked by remember { mutableStateOf(false) }

    // Le message « Tournoi créé » disparaît tout seul.
    LaunchedEffect(model.toast) {
        if (model.toast != null) {
            delay(3500)
            model.toast = null
        }
    }

    fun withPin(action: () -> Unit) {
        if (model.isUnlocked()) action() else pinFor = action
    }

    Column(Modifier.fillMaxSize().background(C.bg)) {
        TopBar(
            back = "Accueil",
            onBack = { model.screen = Screen.HOME },
            center = { Text("TOURNOIS", fontFamily = Anton, fontSize = 30.tsp, letterSpacing = 1.tsp, color = C.ink) },
            right = {
                Btn(
                    "+ Nouveau tournoi",
                    {
                        withPin {
                            val t = Tournament()
                            db.saveTournament(t)
                            model.startEditing(t.id, isNew = true)
                        }
                    },
                    Modifier.height(44.dp),
                    bg = C.ink, fg = C.white, border = C.ink, fontSize = 15,
                )
            },
        )

        model.toast?.let {
            Box(Modifier.fillMaxWidth().background(C.greenBg).padding(12.dp), contentAlignment = Alignment.Center) {
                Text("✓  $it", color = C.green, fontSize = 16.tsp, fontWeight = FontWeight.ExtraBold)
            }
        }

        val list = db.liveTournaments()
        if (list.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    "Aucun tournoi pour l'instant.\nTouche « + Nouveau tournoi » pour en préparer un.",
                    textAlign = TextAlign.Center,
                    fontSize = 18.tsp,
                    fontWeight = FontWeight.SemiBold,
                    color = C.muted2,
                )
            }
        } else {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 26.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(list, key = { it.id }) { t ->
                    TournamentCard(
                        model, t,
                        onOpen = { if (!model.openTournament(t.id)) blocked = true },
                        onEdit = { withPin { model.startEditing(t.id, isNew = false) } },
                    )
                }
            }
        }
    }

    pinFor?.let { action ->
        PinDialog(
            onDismiss = { pinFor = null },
            check = { model.tryPin(it) },
            onSuccess = {
                pinFor = null
                action()
            },
        )
    }

    if (blocked) {
        AppDialog(onDismiss = { blocked = false }) {
            DialogTitle("Un match est en cours")
            DialogText("Un match joue déjà sur cette tablette. Retourne au match pour le terminer, ou abandonne-le pour changer de tournoi.")
            DialogButtons(
                left = "Abandonner ce match",
                onLeft = {
                    blocked = false
                    model.abandonMatch()
                    model.screen = Screen.TOURNAMENTS
                },
                right = "Retourner au match",
                onRight = {
                    blocked = false
                    model.screen = Screen.MATCH
                },
            )
        }
    }
}

@Composable
private fun TournamentCard(model: AppModel, t: Tournament, onOpen: () -> Unit, onEdit: () -> Unit) {
    val db = model.db
    val teams = t.teamIds.mapNotNull { db.team(it) }.filter { !it.deleted }
    val matches = db.matchesOf(t.id)
    val missingLogos = teams.count { db.logoFile(it) == null }
    val current = model.match?.takeIf { it.tournamentId == t.id }
    val shape = RoundedCornerShape(22.dp)

    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(C.white)
            .border(BorderStroke(2.dp, if (current != null) C.green else C.line), shape)
            .clickable(onClick = onOpen)
            .padding(horizontal = 24.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(t.name, fontSize = 26.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink)
            Spacer(Modifier.height(2.dp))
            Text(
                datesLabel(t) + if (t.place.isNotBlank()) " · ${t.place}" else "",
                fontSize = 16.tsp, fontWeight = FontWeight.SemiBold, color = C.muted2,
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val done = matches.count { it.status == MatchStatus.DONE }
                Text(
                    "${teams.size} équipes · ${matches.size} matchs" + if (done > 0) " · $done joués" else "",
                    fontSize = 15.tsp, fontWeight = FontWeight.Bold, color = C.muted,
                )
                Spacer(Modifier.width(16.dp))
                teams.take(8).forEach {
                    Box(Modifier.padding(end = 6.dp)) {
                        TeamMark(it.name, db.logoFile(it)?.absolutePath, logoOnly = true, logoHeight = 22.dp, fontSize = 12, color = C.muted2)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            when {
                current != null && current.phase != Phase.WAITING && current.phase != Phase.MATCH_OVER ->
                    StatusPill("● Match en cours · ${current.current.a} – ${current.current.b}", C.green, C.greenBg)
                teams.isEmpty() || matches.isEmpty() -> StatusPill("En préparation", C.muted2, C.soft)
                missingLogos > 0 -> StatusPill("⚠ $missingLogos logo${if (missingLogos > 1) "s" else ""} manquant${if (missingLogos > 1) "s" else ""}", Color(0xFF9A6700), C.yellowBg)
                else -> StatusPill("✓ Prêt", C.green, C.greenBg)
            }
        }
        Btn("Modifier", onEdit, Modifier.height(52.dp).width(140.dp), fontSize = 16)
    }
}

@Composable
private fun StatusPill(text: String, fg: Color, bg: Color) {
    Box(
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Text(text, color = fg, fontSize = 14.tsp, fontWeight = FontWeight.ExtraBold)
    }
}

/** NIP à 4 chiffres (1234 par défaut). */
@Composable
fun PinDialog(onDismiss: () -> Unit, check: (String) -> Boolean, onSuccess: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    AppDialog(onDismiss = onDismiss, width = 380.dp) {
        Text(
            "NIP de l'organisateur",
            Modifier.align(Alignment.CenterHorizontally),
            fontSize = 22.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink,
        )
        Text(
            if (wrong) "NIP incorrect, réessaie" else "Pour créer, modifier ou supprimer un tournoi",
            Modifier.align(Alignment.CenterHorizontally),
            fontSize = 14.tsp, fontWeight = FontWeight.SemiBold, color = if (wrong) C.timeout else C.muted2,
        )
        Spacer(Modifier.height(16.dp))
        Row(Modifier.align(Alignment.CenterHorizontally), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(4) { i ->
                Box(
                    Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(if (i < pin.length) C.ink else C.line),
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "⌫")
        keys.chunked(3).forEach { row ->
            Row(Modifier.align(Alignment.CenterHorizontally), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { k ->
                    Box(
                        Modifier
                            .padding(vertical = 6.dp)
                            .size(width = 90.dp, height = 62.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (k.isEmpty()) Color.Transparent else C.soft)
                            .clickable(enabled = k.isNotEmpty()) {
                                wrong = false
                                if (k == "⌫") pin = pin.dropLast(1)
                                else if (pin.length < 4) {
                                    pin += k
                                    if (pin.length == 4) {
                                        if (check(pin)) onSuccess() else {
                                            wrong = true
                                            pin = ""
                                        }
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(k, fontSize = 26.tsp, fontWeight = FontWeight.Bold, color = C.ink)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Annuler",
            Modifier
                .align(Alignment.CenterHorizontally)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onDismiss)
                .padding(10.dp),
            fontSize = 15.tsp, fontWeight = FontWeight.Bold, color = C.muted2,
        )
    }
}
