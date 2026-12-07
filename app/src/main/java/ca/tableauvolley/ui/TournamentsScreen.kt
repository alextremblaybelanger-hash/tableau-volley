package ca.tableauvolley.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ca.tableauvolley.AppModel
import ca.tableauvolley.Screen
import ca.tableauvolley.data.LogoCache
import ca.tableauvolley.model.MatchStatus
import ca.tableauvolley.model.Phase
import ca.tableauvolley.model.Team
import ca.tableauvolley.model.Tournament
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val fr = Locale.CANADA_FRENCH
private val dayName = DateTimeFormatter.ofPattern("EEE", fr)
private val monthShort = DateTimeFormatter.ofPattern("MMM", fr)

/** « Sam 12 et dim 13 déc. » ou « Sam 20 déc. » */
fun datesLabel(t: Tournament): String {
    val s = runCatching { LocalDate.parse(t.start) }.getOrNull() ?: return t.start
    val e = runCatching { LocalDate.parse(t.end) }.getOrNull() ?: s
    fun d(x: LocalDate) = x.format(dayName).trimEnd('.') + " " + x.dayOfMonth
    val m = e.format(monthShort).trimEnd('.') + "."
    return when {
        !e.isAfter(s) -> d(s).replaceFirstChar { it.uppercase() } + " $m"
        e == s.plusDays(1) && e.month == s.month -> d(s).replaceFirstChar { it.uppercase() } + " et " + d(e) + " $m"
        e.month == s.month -> d(s).replaceFirstChar { it.uppercase() } + " au " + d(e) + " $m"
        else -> d(s).replaceFirstChar { it.uppercase() } + " " + s.format(monthShort).trimEnd('.') + ". au " + d(e) + " $m"
    }
}

@Composable
fun TournamentsScreen(model: AppModel) {
    val db = model.db
    var pinFor by remember { mutableStateOf<(() -> Unit)?>(null) }
    var blocked by remember { mutableStateOf(false) }

    LaunchedEffect(model.toast) {
        if (model.toast != null) {
            delay(3500)
            model.toast = null
        }
    }

    fun withPin(action: () -> Unit) {
        if (model.isUnlocked()) action() else pinFor = action
    }

    Box(Modifier.fillMaxSize().background(C.bg)) {
        Column(Modifier.fillMaxSize()) {
            TopBar(
                back = "Accueil",
                onBack = { model.screen = Screen.HOME },
                center = { Text("Tournois", fontFamily = Anton, fontSize = 34.tsp, letterSpacing = 3.tsp, color = C.ink) },
                right = {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(C.ink)
                            .clickable {
                                withPin {
                                    val t = Tournament()
                                    db.saveTournament(t)
                                    model.startEditing(t.id, isNew = true)
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) { Text("+ Nouveau tournoi", fontSize = 15.tsp, fontWeight = FontWeight.ExtraBold, color = C.white) }
                },
            )
            val list = db.liveTournaments()
            if (list.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        "Aucun tournoi pour l'instant.\nTouche « + Nouveau tournoi » pour en préparer un.",
                        textAlign = TextAlign.Center, fontSize = 18.tsp, fontWeight = FontWeight.SemiBold, color = C.muted2,
                    )
                }
            } else {
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 60.dp, vertical = 26.dp),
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
        // Message bref (« Tournoi créé »)
        model.toast?.let {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 30.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(C.ink)
                    .padding(horizontal = 24.dp, vertical = 14.dp),
            ) { Text("✓  $it", color = C.white, fontSize = 16.tsp, fontWeight = FontWeight.ExtraBold) }
        }
    }

    pinFor?.let { action ->
        PinDialog(onDismiss = { pinFor = null }, check = { model.tryPin(it) }, onSuccess = {
            pinFor = null
            action()
        })
    }

    if (blocked) {
        ModalCard(onDismiss = { blocked = false }, width = 600.dp) {
            ModalTitle("Un match est en cours")
            Spacer(Modifier.height(10.dp))
            ModalNote("Un match joue déjà sur cette tablette. Retourne au match pour le terminer, ou abandonne-le pour changer de tournoi.")
            ModalButtons("Abandonner ce match", {
                blocked = false
                model.abandonMatch()
                model.screen = Screen.TOURNAMENTS
            }, "Retourner au match", {
                blocked = false
                model.screen = Screen.MATCH
            })
        }
    }
}

@Composable
private fun TournamentCard(model: AppModel, t: Tournament, onOpen: () -> Unit, onEdit: () -> Unit) {
    val db = model.db
    val teams = t.teamIds.mapNotNull { db.team(it) }.filter { !it.deleted }
    val matches = db.matchesOf(t.id)
    val missingLogos = teams.count { db.logoFile(it) == null }
    val current = model.match?.takeIf { it.tournamentId == t.id && it.phase != Phase.WAITING && it.phase != Phase.MATCH_OVER }
    val finished = matches.isNotEmpty() && matches.all { it.status == MatchStatus.DONE }
    val start = runCatching { LocalDate.parse(t.start) }.getOrDefault(LocalDate.now())
    val shape = RoundedCornerShape(20.dp)

    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (finished && current == null) 0.55f else 1f }
            .then(if (current != null) Modifier.border(BorderStroke(4.dp, C.green.copy(alpha = 0.13f)), RoundedCornerShape(24.dp)).padding(4.dp) else Modifier)
            .clip(shape)
            .background(C.white)
            .border(BorderStroke(2.dp, if (current != null) C.green else C.line), shape)
            .clickable(onClick = onOpen)
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Carré de date
        Column(
            Modifier.size(84.dp).clip(RoundedCornerShape(16.dp)).background(if (current != null) C.green else if (finished) Color(0xFF7A8599) else C.ink),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("${start.dayOfMonth}", fontFamily = Anton, fontSize = 36.tsp, lineHeight = 38.tsp, color = C.white)
            Text(start.format(monthShort).trimEnd('.').uppercase(), fontSize = 13.tsp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.tsp, color = if (current != null) C.white else C.yellow)
        }
        Spacer(Modifier.width(22.dp))
        Column(Modifier.weight(1f)) {
            Text(t.name, fontSize = 24.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink)
            Text(
                listOfNotNull(
                    datesLabel(t),
                    t.place.takeIf { it.isNotBlank() },
                    "${teams.size} équipe${if (teams.size > 1) "s" else ""}",
                    "${matches.size} match${if (matches.size > 1) "s" else ""}",
                ).joinToString(" · "),
                fontSize = 16.tsp, fontWeight = FontWeight.SemiBold, color = C.muted2,
            )
        }
        // Logos qui se chevauchent
        Row(Modifier.padding(horizontal = 16.dp)) {
            teams.take(6).forEachIndexed { i, team -> LogoBubble(team, model, Modifier.offset(x = (-8 * i).dp)) }
        }
        when {
            current != null -> StatusPill("Match en cours · ${current.current.a} – ${current.current.b}", C.green, C.greenBg, dot = true)
            finished -> StatusPill("Terminé", C.muted2, C.soft)
            teams.isEmpty() || matches.isEmpty() -> StatusPill("En préparation", Color(0xFF7A5B00), Color(0xFFFFF4C7))
            missingLogos > 0 -> StatusPill("⚠ $missingLogos logo${if (missingLogos > 1) "s" else ""} manquant${if (missingLogos > 1) "s" else ""}", C.timeout, Color(0xFFFFF5F6))
            else -> StatusPill("✓ Prêt", C.green, C.greenBg)
        }
        Spacer(Modifier.width(16.dp))
        Box(
            Modifier.clip(RoundedCornerShape(12.dp)).background(C.soft).clickable(onClick = onEdit).padding(horizontal = 18.dp, vertical = 11.dp),
        ) { Text("Modifier", fontSize = 15.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink) }
    }
}

/** Logo rond (ou initiale du nom) pour la liste des tournois. */
@Composable
private fun LogoBubble(team: Team, model: AppModel, modifier: Modifier) {
    val bmp = LogoCache.get(model.db.logoFile(team)?.absolutePath)
    Box(
        modifier.size(40.dp).clip(CircleShape).background(C.white).border(BorderStroke(2.dp, C.white), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (bmp != null) {
            androidx.compose.foundation.Image(bmp, team.name, Modifier.size(36.dp), contentScale = ContentScale.Fit)
        } else {
            Box(Modifier.size(36.dp).clip(CircleShape).background(Color(0xFF9AA3B2)), contentAlignment = Alignment.Center) {
                Text(team.name.take(1), fontSize = 15.tsp, fontWeight = FontWeight.ExtraBold, color = C.white)
            }
        }
    }
}

@Composable
private fun StatusPill(text: String, fg: Color, bg: Color, dot: Boolean = false) {
    Row(
        Modifier.clip(RoundedCornerShape(20.dp)).background(bg).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(fg))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = fg, fontSize = 14.tsp, fontWeight = FontWeight.ExtraBold)
    }
}

/** NIP à 4 chiffres (1234 par défaut). */
@Composable
fun PinDialog(onDismiss: () -> Unit, check: (String) -> Boolean, onSuccess: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var forgot by remember { mutableStateOf(false) }
    ModalCard(onDismiss = onDismiss, width = 420.dp) {
        Text("Entre le NIP", fontSize = 28.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink)
        Spacer(Modifier.height(6.dp))
        Text(
            when {
                forgot -> "Le NIP par défaut est 1234 pour l'instant."
                wrong -> "NIP incorrect, réessaie"
                else -> "Pour créer, modifier ou supprimer un tournoi"
            },
            fontSize = 15.tsp, fontWeight = FontWeight.SemiBold, color = if (wrong) C.timeout else C.muted2, textAlign = TextAlign.Center,
        )
        Row(Modifier.padding(vertical = 22.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            repeat(4) { i ->
                val f = i < pin.length
                Box(
                    Modifier.size(20.dp).clip(CircleShape).background(if (f) C.ink else Color.Transparent)
                        .border(BorderStroke(3.dp, if (f) C.ink else Color(0xFFC3CAD6)), CircleShape),
                )
            }
        }
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "⌫")
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            keys.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { k ->
                        Box(
                            Modifier
                                .weight(1f)
                                .height(64.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (k.isEmpty()) Color.Transparent else C.bg)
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
                        ) { Text(k, fontSize = 28.tsp, fontWeight = FontWeight.Bold, color = C.ink) }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Annuler", Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onDismiss).padding(4.dp), fontSize = 15.tsp, fontWeight = FontWeight.ExtraBold, color = C.muted2)
            Text("NIP oublié ?", Modifier.clip(RoundedCornerShape(8.dp)).clickable { forgot = true }.padding(4.dp), fontSize = 15.tsp, fontWeight = FontWeight.ExtraBold, color = C.blue)
        }
    }
}
