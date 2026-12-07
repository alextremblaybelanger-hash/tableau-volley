package ca.tableauvolley.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ca.tableauvolley.AppModel
import ca.tableauvolley.Screen
import ca.tableauvolley.model.MatchStatus
import ca.tableauvolley.model.TMatch
import ca.tableauvolley.model.Team
import ca.tableauvolley.model.Tournament
import java.time.LocalDate
import java.time.LocalTime

/** Création ou modification d'un tournoi en 3 étapes. Tout s'enregistre à chaque changement. */
@Composable
fun WizardScreen(model: AppModel) {
    val db = model.db
    val t = db.tournament(model.editingTournamentId) ?: run {
        model.screen = Screen.TOURNAMENTS
        return
    }
    var step by remember { mutableIntStateOf(0) }
    var editingTeam by remember { mutableStateOf<Team?>(null) }
    var creatingTeam by remember { mutableStateOf(false) }

    fun finish() {
        model.toast = if (model.editingIsNew) "Tournoi créé" else "Tournoi enregistré"
        model.screen = Screen.TOURNAMENTS
    }

    Column(Modifier.fillMaxSize().background(C.bg).imePadding()) {
        TopBar(
            back = "Tournois",
            onBack = { model.screen = Screen.TOURNAMENTS },
            center = {
                Text(
                    if (model.editingIsNew) "NOUVEAU TOURNOI" else "MODIFIER LE TOURNOI",
                    fontFamily = Anton, fontSize = 28.tsp, letterSpacing = 1.tsp, color = C.ink,
                )
            },
            right = {
                Text("Enregistré automatiquement", fontSize = 13.tsp, fontWeight = FontWeight.Bold, color = C.muted)
            },
        )
        // Étapes
        Row(
            Modifier.fillMaxWidth().background(C.white).padding(horizontal = 22.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            listOf("1  Infos", "2  Équipes", "3  Matchs").forEachIndexed { i, label ->
                val on = i == step
                Box(
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (on) C.ink else C.soft)
                        .clickable { step = i }
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                ) {
                    Text(label, fontSize = 16.tsp, fontWeight = FontWeight.ExtraBold, color = if (on) C.white else C.muted2)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(C.line2))

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (step) {
                0 -> InfosStep(model, t)
                1 -> TeamsStep(model, t, onEditTeam = { editingTeam = it }, onCreateTeam = { creatingTeam = true })
                else -> MatchesStep(model, t)
            }
        }

        Box(Modifier.fillMaxWidth().height(2.dp).background(C.line2))
        Row(
            Modifier.fillMaxWidth().background(C.white).padding(horizontal = 22.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (step > 0) Btn("‹ Précédent", { step-- }, Modifier.height(56.dp).width(180.dp), fontSize = 17)
            Spacer(Modifier.weight(1f))
            if (step < 2) {
                Btn("Suivant ›", { step++ }, Modifier.height(56.dp).width(200.dp), bg = C.ink, fg = C.white, border = C.ink, fontSize = 18)
            } else {
                Btn("Terminer", { finish() }, Modifier.height(56.dp).width(200.dp), bg = C.green, fg = C.white, border = C.green, fontSize = 18)
            }
        }
    }

    if (creatingTeam || editingTeam != null) {
        TeamEditor(
            model = model,
            team = editingTeam,
            onClose = { saved ->
                if (creatingTeam && saved != null) {
                    // La nouvelle équipe est cochée pour ce tournoi.
                    val cur = db.tournament(t.id)
                    if (cur != null && saved.id !in cur.teamIds) db.saveTournament(cur.copy(teamIds = cur.teamIds + saved.id))
                }
                creatingTeam = false
                editingTeam = null
            },
        )
    }
}

// =====================================================================
// Étape 1 : Infos
// =====================================================================

@Composable
private fun InfosStep(model: AppModel, t: Tournament) {
    val db = model.db
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }

    fun pickDate(current: String, onPick: (String) -> Unit) {
        val d = runCatching { LocalDate.parse(current) }.getOrDefault(LocalDate.now())
        DatePickerDialog(context, { _, y, m, day -> onPick(LocalDate.of(y, m + 1, day).toString()) }, d.year, d.monthValue - 1, d.dayOfMonth).show()
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 26.dp, vertical = 20.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Field("Nom du tournoi", t.name, Modifier.weight(1.4f)) { db.saveTournament(t.copy(name = it)) }
            Field("Lieu (optionnel)", t.place, Modifier.weight(1f)) { db.saveTournament(t.copy(place = it)) }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            DateBox("Début", t.start, Modifier.weight(1f)) {
                pickDate(t.start) { d ->
                    val end = if (LocalDate.parse(t.end).isBefore(LocalDate.parse(d))) d else t.end
                    db.saveTournament(t.copy(start = d, end = end))
                }
            }
            DateBox("Fin (plusieurs jours possible)", t.end, Modifier.weight(1f)) {
                pickDate(t.end) { d ->
                    val start = if (LocalDate.parse(d).isBefore(LocalDate.parse(t.start))) d else t.start
                    db.saveTournament(t.copy(start = start, end = d))
                }
            }
            val n = t.days().size
            Text(
                if (n > 1) "$n jours" else "1 jour",
                Modifier.width(110.dp),
                textAlign = TextAlign.Center,
                fontSize = 18.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink,
            )
        }
        Spacer(Modifier.height(16.dp))
        RulesEditor(t.rules) { db.saveTournament(t.copy(rules = it)) }
        Spacer(Modifier.height(30.dp))
        if (!model.editingIsNew || t.teamIds.isNotEmpty()) {
            Btn(
                "Supprimer ce tournoi",
                { confirmDelete = true },
                Modifier.height(50.dp).width(260.dp),
                fg = C.timeout, border = Color(0xFFF5C2C8), fontSize = 15,
            )
        }
    }

    if (confirmDelete) {
        AppDialog(onDismiss = { confirmDelete = false }) {
            DialogTitle("Supprimer « ${t.name} » ?")
            DialogText("Le tournoi et son horaire seront effacés, sur toutes les tablettes. Les équipes restent dans la banque.")
            DialogButtons("Annuler", { confirmDelete = false }, "Supprimer", {
                confirmDelete = false
                db.deleteTournament(t.id)
                model.toast = "Tournoi supprimé"
                model.screen = Screen.TOURNAMENTS
            }, rightBg = C.timeout)
        }
    }
}

@Composable
fun Field(label: String, value: String, modifier: Modifier, onChange: (String) -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .clip(shape)
            .background(C.white)
            .border(BorderStroke(2.dp, C.line), shape)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Label(label)
        Spacer(Modifier.height(4.dp))
        BasicTextField(
            value = value,
            onValueChange = { if (it.length <= 60) onChange(it) },
            singleLine = true,
            textStyle = TextStyle(fontSize = 22.tsp, fontWeight = FontWeight.Bold, color = C.ink),
            cursorBrush = SolidColor(C.blue),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DateBox(label: String, date: String, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .clip(shape)
            .background(C.white)
            .border(BorderStroke(2.dp, C.line), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Label(label)
        Spacer(Modifier.height(4.dp))
        Text(
            "📅  " + AppModel.dayShort(date).replaceFirstChar { it.uppercase() } + " " + date.take(4),
            fontSize = 20.tsp, fontWeight = FontWeight.Bold, color = C.ink,
        )
    }
}

// =====================================================================
// Étape 2 : Équipes
// =====================================================================

@Composable
private fun TeamsStep(model: AppModel, t: Tournament, onEditTeam: (Team) -> Unit, onCreateTeam: () -> Unit) {
    val db = model.db
    var search by remember { mutableStateOf("") }
    val bank = db.liveTeams().filter { search.isBlank() || it.name.contains(search.trim(), ignoreCase = true) }
    val inTournament = t.teamIds.mapNotNull { db.team(it) }.filter { !it.deleted }

    fun toggle(team: Team) {
        val cur = db.tournament(t.id) ?: return
        db.saveTournament(cur.copy(teamIds = if (team.id in cur.teamIds) cur.teamIds - team.id else cur.teamIds + team.id))
    }

    Row(Modifier.fillMaxSize().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(Modifier.weight(1.6f).fillMaxHeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label("Banque d'équipes · touche pour ajouter ou retirer")
                Spacer(Modifier.weight(1f))
                SearchBox(search, { search = it }, Modifier.width(260.dp))
            }
            Spacer(Modifier.height(10.dp))
            LazyVerticalGrid(
                columns = GridCells.Adaptive(190.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 20.dp),
            ) {
                item {
                    val shape = RoundedCornerShape(18.dp)
                    Column(
                        Modifier
                            .height(150.dp)
                            .clip(shape)
                            .border(BorderStroke(2.dp, C.blueBorder), shape)
                            .background(C.blueBg)
                            .clickable(onClick = onCreateTeam),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text("+", fontSize = 44.tsp, fontWeight = FontWeight.Black, color = C.blue)
                        Text("Créer une équipe", fontSize = 16.tsp, fontWeight = FontWeight.ExtraBold, color = C.blue)
                    }
                }
                items(bank, key = { it.id }) { team ->
                    val on = team.id in t.teamIds
                    val shape = RoundedCornerShape(18.dp)
                    Box(
                        Modifier
                            .height(150.dp)
                            .clip(shape)
                            .background(if (on) Color(0xFFF4FBF6) else C.white)
                            .border(BorderStroke(if (on) 3.dp else 2.dp, if (on) C.green else C.line), shape)
                            .clickable { toggle(team) }
                            .padding(12.dp),
                    ) {
                        TeamMark(
                            team.name, db.logoFile(team)?.absolutePath, team.logoOnly,
                            logoHeight = 56.dp, fontSize = 17, color = C.ink,
                            modifier = Modifier.align(Alignment.Center),
                        )
                        if (on) {
                            Box(
                                Modifier.align(Alignment.TopStart).size(28.dp).clip(CircleShape).background(C.green),
                                contentAlignment = Alignment.Center,
                            ) { Text("✓", color = C.white, fontSize = 16.tsp, fontWeight = FontWeight.Black) }
                        }
                        Text(
                            "Modifier",
                            Modifier
                                .align(Alignment.BottomEnd)
                                .clip(RoundedCornerShape(8.dp))
                                .background(C.soft)
                                .clickable { onEditTeam(team) }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            fontSize = 13.tsp, fontWeight = FontWeight.Bold, color = C.muted2,
                        )
                        if (db.logoFile(team) == null) {
                            Text(
                                "Sans logo",
                                Modifier.align(Alignment.BottomStart).padding(4.dp),
                                fontSize = 12.tsp, fontWeight = FontWeight.Bold, color = C.muted,
                            )
                        }
                    }
                }
            }
        }

        // Résumé « Dans ce tournoi »
        val shape = RoundedCornerShape(20.dp)
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(shape)
                .background(C.white)
                .border(BorderStroke(2.dp, C.line), shape)
                .padding(16.dp),
        ) {
            Text("Dans ce tournoi (${inTournament.size})", fontSize = 20.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink)
            Spacer(Modifier.height(10.dp))
            if (inTournament.isEmpty()) {
                Text("Touche des équipes à gauche pour les ajouter.", fontSize = 15.tsp, color = C.muted2)
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(inTournament, key = { it.id }) { team ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(C.soft)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TeamMark(team.name, db.logoFile(team)?.absolutePath, team.logoOnly, 32.dp, 16, C.ink, Modifier.weight(1f))
                        Text(
                            "✕",
                            Modifier.clip(CircleShape).clickable { toggle(team) }.padding(8.dp),
                            fontSize = 16.tsp, fontWeight = FontWeight.Black, color = C.muted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchBox(value: String, onChange: (String) -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier
            .clip(shape)
            .background(C.white)
            .border(BorderStroke(2.dp, C.line), shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        if (value.isEmpty()) Text("🔍  Rechercher", fontSize = 15.tsp, color = C.muted)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(fontSize = 15.tsp, fontWeight = FontWeight.SemiBold, color = C.ink),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// =====================================================================
// Étape 3 : Matchs
// =====================================================================

@Composable
private fun MatchesStep(model: AppModel, t: Tournament) {
    val db = model.db
    val context = LocalContext.current
    val days = t.days()
    var dayIndex by remember { mutableIntStateOf(0) }
    val day = days.getOrElse(dayIndex) { days.first() }.toString()
    var first by remember { mutableStateOf<String?>(null) }
    val teams = t.teamIds.mapNotNull { db.team(it) }.filter { !it.deleted }
    val all = db.matchesOf(t.id)

    /** Heure proposée : 1 h après le dernier match du jour, sinon 9 h. */
    fun proposedTime(): String {
        val last = all.filter { it.day == day }.maxByOrNull { it.time }?.time
        val next = last?.let { runCatching { LocalTime.parse(it).plusHours(1) }.getOrNull() } ?: LocalTime.of(9, 0)
        return "%02d:%02d".format(next.hour, next.minute)
    }

    fun tapTeam(id: String) {
        val a = first
        when {
            a == null -> first = id
            a == id -> first = null
            else -> {
                db.saveMatch(TMatch(tournamentId = t.id, day = day, time = proposedTime(), teamA = a, teamB = id))
                first = null
            }
        }
    }

    fun editTime(m: TMatch) {
        val tm = runCatching { LocalTime.parse(m.time) }.getOrDefault(LocalTime.of(9, 0))
        TimePickerDialog(context, { _, h, min -> db.saveMatch(m.copy(time = "%02d:%02d".format(h, min))) }, tm.hour, tm.minute, true).show()
    }

    Row(Modifier.fillMaxSize().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight()) {
            if (days.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    days.forEachIndexed { i, d ->
                        val on = i == dayIndex
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (on) C.ink else C.white)
                                .border(BorderStroke(2.dp, if (on) C.ink else C.line), RoundedCornerShape(12.dp))
                                .clickable { dayIndex = i }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(AppModel.dayShort(d.toString()).replaceFirstChar { it.uppercase() }, fontSize = 15.tsp, fontWeight = FontWeight.ExtraBold, color = if (on) C.white else C.ink)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            Label(if (first == null) "Touche 2 équipes pour ajouter un match" else "Touche la 2e équipe")
            Spacer(Modifier.height(4.dp))
            Text("Heure proposée : ${proposedTime().replace(":", " h ")}", fontSize = 15.tsp, fontWeight = FontWeight.Bold, color = C.muted2)
            Spacer(Modifier.height(10.dp))
            if (teams.size < 2) {
                Text("Ajoute au moins 2 équipes à l'étape Équipes.", fontSize = 16.tsp, color = C.muted2)
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(170.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(teams, key = { it.id }) { team ->
                    val on = first == team.id
                    val shape = RoundedCornerShape(16.dp)
                    Box(
                        Modifier
                            .height(100.dp)
                            .clip(shape)
                            .background(if (on) C.blueBg else C.white)
                            .border(BorderStroke(if (on) 3.dp else 2.dp, if (on) C.blue else C.line), shape)
                            .clickable { tapTeam(team.id) }
                            .padding(10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        TeamMark(team.name, db.logoFile(team)?.absolutePath, team.logoOnly, 40.dp, 16, C.ink)
                    }
                }
            }
        }

        // Horaire, séparé par jour
        val shape = RoundedCornerShape(20.dp)
        Column(
            Modifier
                .weight(1.1f)
                .fillMaxHeight()
                .clip(shape)
                .background(C.white)
                .border(BorderStroke(2.dp, C.line), shape)
                .padding(16.dp),
        ) {
            Text("Horaire (${all.size} matchs)", fontSize = 20.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink)
            Text("Touche l'heure pour la changer", fontSize = 13.tsp, fontWeight = FontWeight.SemiBold, color = C.muted)
            Spacer(Modifier.height(8.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val byDay = all.groupBy { it.day }
                byDay.forEach { (d, list) ->
                    if (days.size > 1) {
                        item(key = "day-$d") {
                            Text(
                                AppModel.dayShort(d).uppercase(),
                                Modifier.padding(top = 8.dp, bottom = 2.dp),
                                fontSize = 13.tsp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.tsp, color = C.muted,
                            )
                        }
                    }
                    items(list, key = { it.id }) { m ->
                        val played = m.status == MatchStatus.DONE
                        val a = db.team(m.teamA)
                        val b = db.team(m.teamB)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (played) C.soft else Color(0xFFF7F9FC))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("#${db.numberOf(m)}", Modifier.width(40.dp), fontSize = 15.tsp, fontWeight = FontWeight.ExtraBold, color = C.muted)
                            Text(
                                m.time.replace(":", " h "),
                                Modifier
                                    .width(78.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = !played) { editTime(m) }
                                    .padding(vertical = 4.dp),
                                fontSize = 15.tsp, fontWeight = FontWeight.ExtraBold, color = if (played) C.muted else C.blue,
                            )
                            Text(
                                "${a?.name ?: "?"}  vs  ${b?.name ?: "?"}",
                                Modifier.weight(1f),
                                fontSize = 15.tsp, fontWeight = FontWeight.Bold,
                                color = if (played) C.muted else C.ink,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            when {
                                played -> Text("${m.setsA} – ${m.setsB}", fontFamily = Anton, fontSize = 18.tsp, color = C.muted2)
                                m.status == MatchStatus.LIVE -> Text("EN COURS", fontSize = 12.tsp, fontWeight = FontWeight.ExtraBold, color = C.green)
                                else -> Text(
                                    "✕",
                                    Modifier.clip(CircleShape).clickable { db.deleteMatch(m.id) }.padding(8.dp),
                                    fontSize = 15.tsp, fontWeight = FontWeight.Black, color = C.muted,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
