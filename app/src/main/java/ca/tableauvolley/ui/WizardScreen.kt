package ca.tableauvolley.ui

import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ca.tableauvolley.AppModel
import ca.tableauvolley.Screen
import ca.tableauvolley.data.LogoCache
import ca.tableauvolley.model.MatchStatus
import ca.tableauvolley.model.Rules
import ca.tableauvolley.model.TMatch
import ca.tableauvolley.model.Team
import ca.tableauvolley.model.Tournament
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val Green = Color(0xFF16A34A)
private val GreenSoft = Color(0xFFF4FBF6)
private val Faint = Color(0xFF9AA3B2)
private val CbBorder = Color(0xFFC3CAD6)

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

    fun close() {
        model.screen = Screen.TOURNAMENTS
    }

    fun finish() {
        model.toast = if (model.editingIsNew) "Tournoi créé" else "Tournoi enregistré"
        close()
    }

    fun cancel() {
        // Un nouveau tournoi encore vide est effacé ; sinon tout est déjà enregistré.
        if (model.editingIsNew && t.teamIds.isEmpty() && db.matchesOf(t.id).isEmpty()) db.deleteTournament(t.id)
        close()
    }

    Column(Modifier.fillMaxSize().background(C.bg).imePadding()) {
        // ---------- Barre du haut : retour + étapes ----------
        Box(Modifier.fillMaxWidth().height(80.dp).background(C.white).padding(horizontal = 28.dp)) {
            Text(
                "‹ Tournois",
                Modifier.align(Alignment.CenterStart).clip(RoundedCornerShape(12.dp)).clickable { close() }.padding(vertical = 9.dp),
                fontSize = 17.tsp, fontWeight = FontWeight.ExtraBold, color = C.muted2,
            )
            Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("Infos", "Équipes", "Matchs").forEachIndexed { i, label ->
                    if (i > 0) Box(Modifier.width(40.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(C.line))
                    StepDot(i + 1, label, done = i < step, on = i == step) { step = i }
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

        // ---------- Bas de page ----------
        Box(Modifier.fillMaxWidth().height(2.dp).background(C.line2))
        Row(
            Modifier.fillMaxWidth().height(84.dp).background(C.white).padding(horizontal = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val left = when (step) {
                0 -> if (model.editingIsNew) "Annuler" else "‹ Tournois"
                1 -> "‹ Infos"
                else -> "‹ Équipes"
            }
            Text(
                left,
                Modifier.clip(RoundedCornerShape(12.dp)).clickable { if (step == 0) cancel() else step-- }.padding(vertical = 12.dp, horizontal = 4.dp),
                fontSize = 17.tsp, fontWeight = FontWeight.ExtraBold, color = C.muted2,
            )
            Spacer(Modifier.weight(1f))
            val (label, bg) = when (step) {
                0 -> "Suivant : Équipes ›" to C.ink
                1 -> "Suivant : Matchs ›" to C.ink
                else -> "✓ Terminer" to Green
            }
            Text(
                label,
                Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(bg)
                    .clickable { if (step < 2) step++ else finish() }
                    .padding(horizontal = 26.dp, vertical = 15.dp),
                fontSize = 18.tsp, fontWeight = FontWeight.ExtraBold, color = C.white,
            )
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

@Composable
private fun StepDot(n: Int, label: String, done: Boolean, on: Boolean, onClick: () -> Unit) {
    val color = when {
        done -> Green
        on -> C.ink
        else -> Faint
    }
    Row(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.size(30.dp).clip(CircleShape).background(
                when {
                    done -> Green
                    on -> C.ink
                    else -> C.soft
                },
            ),
            contentAlignment = Alignment.Center,
        ) {
            if (done) Ico(Ic.check, 16.dp, C.white, stroke = 3f)
            else Text("$n", fontSize = 15.tsp, fontWeight = FontWeight.ExtraBold, color = if (on) C.white else C.muted)
        }
        Text(label, fontSize = 15.tsp, fontWeight = FontWeight.ExtraBold, color = color)
    }
}

// =====================================================================
// Petits éléments communs
// =====================================================================

/** Carte blanche des maquettes (.panel). */
@Composable
fun Panel(modifier: Modifier = Modifier, title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier.clip(shape).background(C.white).border(BorderStroke(2.dp, C.line), shape).padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        if (title != null) {
            SmallCaps(title)
            Spacer(Modifier.height(10.dp))
        }
        content()
    }
}

/** Petit titre en majuscules espacées (.k). */
@Composable
fun SmallCaps(text: String, modifier: Modifier = Modifier, color: Color = C.muted) {
    Text(text, modifier, fontSize = 12.tsp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.tsp, color = color)
}

/** Champ texte : bordure bleue quand on écrit dedans. */
@Composable
fun Field(label: String, value: String, modifier: Modifier = Modifier, hint: String? = null, maxLength: Int = 60, onChange: (String) -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val shape = RoundedCornerShape(12.dp)
    Column(modifier) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(label, fontSize = 13.tsp, fontWeight = FontWeight.Bold, color = C.muted2)
            if (hint != null) Text(" $hint", fontSize = 13.tsp, fontWeight = FontWeight.SemiBold, color = Faint)
        }
        Spacer(Modifier.height(5.dp))
        BasicTextField(
            value = value,
            onValueChange = { if (it.length <= maxLength) onChange(it) },
            singleLine = true,
            interactionSource = source,
            textStyle = TextStyle(fontSize = 18.tsp, fontWeight = FontWeight.Bold, color = C.ink),
            cursorBrush = SolidColor(C.blue),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (focused) Modifier.border(BorderStroke(5.dp, C.blue.copy(alpha = 0.13f)), RoundedCornerShape(14.dp)).padding(3.dp) else Modifier.padding(3.dp))
                .clip(shape)
                .background(C.white)
                .border(BorderStroke(2.dp, if (focused) C.blue else C.line), shape)
                .padding(horizontal = 14.dp, vertical = 11.dp),
        )
    }
}

/** Ligne de règle : texte à gauche, − valeur + à droite (.rw / .st2). */
@Composable
private fun RuleRow(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 16.tsp, fontWeight = FontWeight.SemiBold, color = C.ink)
        StepSquare("−", onMinus)
        Text(value, Modifier.width(58.dp), textAlign = TextAlign.Center, fontSize = 16.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink)
        StepSquare("+", onPlus)
    }
}

@Composable
private fun StepSquare(text: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(C.soft).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 19.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink) }
}

/** Interrupteur simple aux couleurs de l'appli. */
@Composable
fun Toggle(on: Boolean, onChange: (Boolean) -> Unit) {
    Box(
        Modifier
            .width(54.dp)
            .height(32.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (on) Green else CbBorder)
            .clickable { onChange(!on) }
            .padding(4.dp),
    ) {
        Box(Modifier.align(if (on) Alignment.CenterEnd else Alignment.CenterStart).size(24.dp).clip(CircleShape).background(C.white))
    }
}

/** Case à cocher des maquettes (.cb). */
@Composable
fun CheckSquare(on: Boolean, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(7.dp)
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(if (on) Green else C.white)
            .border(BorderStroke(2.dp, if (on) Green else CbBorder), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (on) Ico(Ic.check, size * 0.65f, C.white, stroke = 3.2f)
    }
}

private val initialColors = listOf(
    Color(0xFFEA7A0C), Color(0xFF0891B2), Color(0xFFBE185D), Color(0xFF4D7C0F),
    Color(0xFF475569), Color(0xFF7C3AED), Color(0xFFB45309), Color(0xFF0F766E),
)

fun teamColor(name: String): Color = initialColors[(name.hashCode() and 0x7fffffff) % initialColors.size]

/** Logo de l'équipe, ou un rond de couleur avec l'initiale. */
@Composable
fun TeamBadge(model: AppModel, team: Team?, size: Dp) {
    val bmp = LogoCache.get(model.db.logoFile(team)?.absolutePath)
    if (bmp != null) {
        Image(bmp, team?.name, Modifier.size(size), contentScale = ContentScale.Fit)
    } else {
        val name = team?.name ?: "?"
        Box(Modifier.size(size).clip(CircleShape).background(teamColor(name)), contentAlignment = Alignment.Center) {
            Text(name.take(1).uppercase(), fontSize = (size.value * 0.42f).tsp, fontWeight = FontWeight.ExtraBold, color = C.white)
        }
    }
}

private val longDay = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.CANADA_FRENCH)
private val chipDay = DateTimeFormatter.ofPattern("EEE d", Locale.CANADA_FRENCH)
private val sumDay = DateTimeFormatter.ofPattern("EEE d MMM", Locale.CANADA_FRENCH)

private fun cap(s: String) = s.replaceFirstChar { it.uppercase() }
private fun chipLabel(d: LocalDate) = cap(d.format(chipDay).replace(".", ""))
private fun sumLabel(d: LocalDate) = cap(d.format(sumDay)).replaceFirst(".", "")

// =====================================================================
// Étape 1 : Infos
// =====================================================================

@Composable
private fun InfosStep(model: AppModel, t: Tournament) {
    val db = model.db
    var confirmDelete by remember { mutableStateOf(false) }
    fun saveRules(r: Rules) = db.saveTournament(t.copy(rules = r))
    val r = t.rules

    Row(Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 20.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Panel(Modifier.fillMaxWidth(), "TOURNOI") {
                Field("Nom du tournoi", t.name) { db.saveTournament(t.copy(name = it)) }
                Spacer(Modifier.height(12.dp))
                Field("Lieu", t.place, hint = "(optionnel)") { db.saveTournament(t.copy(place = it)) }
            }
            Panel(Modifier.fillMaxWidth(), "RÈGLES") {
                RuleRow("Points, sets 1 et 2", "${r.pointsPerSet}", { saveRules(r.copy(pointsPerSet = (r.pointsPerSet - 1).coerceAtLeast(5))) }, { saveRules(r.copy(pointsPerSet = (r.pointsPerSet + 1).coerceAtMost(50))) })
                RuleRow("Points, set 3", "${r.pointsLastSet}", { saveRules(r.copy(pointsLastSet = (r.pointsLastSet - 1).coerceAtLeast(5))) }, { saveRules(r.copy(pointsLastSet = (r.pointsLastSet + 1).coerceAtMost(50))) })
                RuleRow("Temps d'arrêt par set", "${r.timeoutsPerSet}", { saveRules(r.copy(timeoutsPerSet = (r.timeoutsPerSet - 1).coerceAtLeast(0))) }, { saveRules(r.copy(timeoutsPerSet = (r.timeoutsPerSet + 1).coerceAtMost(5))) })
                RuleRow("Durée d'un temps d'arrêt", "${r.timeoutSeconds} s", { saveRules(r.copy(timeoutSeconds = (r.timeoutSeconds - 15).coerceAtLeast(15))) }, { saveRules(r.copy(timeoutSeconds = (r.timeoutSeconds + 15).coerceAtMost(120))) })
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(2.dp).background(C.soft))
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Changer de côté à 8 au set 3", Modifier.weight(1f), fontSize = 16.tsp, fontWeight = FontWeight.SemiBold, color = C.ink)
                    Toggle(r.switchAt8) { saveRules(r.copy(switchAt8 = it)) }
                }
                RuleRow(
                    "Max. de points de suite au service",
                    if (r.maxServePoints == 0) "Non" else "${r.maxServePoints}",
                    { saveRules(r.copy(maxServePoints = (r.maxServePoints - 1).coerceAtLeast(0))) },
                    { saveRules(r.copy(maxServePoints = (r.maxServePoints + 1).coerceAtMost(15))) },
                )
            }
            if (!model.editingIsNew) {
                Text(
                    "Supprimer ce tournoi",
                    Modifier.clip(RoundedCornerShape(12.dp)).clickable { confirmDelete = true }.padding(vertical = 10.dp, horizontal = 4.dp),
                    fontSize = 15.tsp, fontWeight = FontWeight.ExtraBold, color = C.timeout,
                )
            }
        }
        Panel(Modifier.width(440.dp), "DATES") {
            DatesPicker(t) { s, e -> db.saveTournament(t.copy(start = s.toString(), end = e.toString())) }
        }
    }

    if (confirmDelete) {
        ModalCard(onDismiss = { confirmDelete = false }) {
            ModalTitle("Supprimer « ${t.name} » ?")
            Spacer(Modifier.height(10.dp))
            ModalNote("Le tournoi et son horaire seront effacés, sur toutes les tablettes. Les équipes restent en mémoire.")
            ModalButtons("Annuler", { confirmDelete = false }, "Supprimer", {
                confirmDelete = false
                db.deleteTournament(t.id)
                model.toast = "Tournoi supprimé"
                model.screen = Screen.TOURNAMENTS
            }, rightBg = C.timeout)
        }
    }
}

/** Calendrier : on touche la date de début puis la date de fin. */
@Composable
private fun DatesPicker(t: Tournament, onChange: (LocalDate, LocalDate) -> Unit) {
    val start = runCatching { LocalDate.parse(t.start) }.getOrDefault(LocalDate.now())
    val end = runCatching { LocalDate.parse(t.end) }.getOrDefault(start).let { if (it.isBefore(start)) start else it }
    var month by remember { mutableStateOf(YearMonth.from(start)) }
    var waitingEnd by remember { mutableStateOf(false) }

    fun tap(d: LocalDate) {
        if (!waitingEnd || d.isBefore(start)) {
            onChange(d, d)
            waitingEnd = true
        } else {
            // 14 jours au maximum.
            onChange(start, if (d.isAfter(start.plusDays(13))) start.plusDays(13) else d)
            waitingEnd = false
        }
    }

    // Résumé DÉBUT → FIN
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.bg).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column {
            Text("DÉBUT", fontSize = 11.tsp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5f.tsp, color = C.muted)
            Text(sumLabel(start), fontSize = 18.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink)
        }
        Text("→", fontSize = 18.tsp, fontWeight = FontWeight.ExtraBold, color = Faint)
        Column {
            Text("FIN", fontSize = 11.tsp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5f.tsp, color = if (waitingEnd) C.blue else C.muted)
            Text(sumLabel(end), fontSize = 18.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink)
        }
    }
    Spacer(Modifier.height(12.dp))
    // Mois
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("‹", Modifier.clip(RoundedCornerShape(10.dp)).clickable { month = month.minusMonths(1) }.padding(horizontal = 14.dp, vertical = 2.dp), fontSize = 24.tsp, fontWeight = FontWeight.ExtraBold, color = C.muted)
        Text(
            cap(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.CANADA_FRENCH))),
            Modifier.weight(1f), textAlign = TextAlign.Center,
            fontSize = 17.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink,
        )
        Text("›", Modifier.clip(RoundedCornerShape(10.dp)).clickable { month = month.plusMonths(1) }.padding(horizontal = 14.dp, vertical = 2.dp), fontSize = 24.tsp, fontWeight = FontWeight.ExtraBold, color = C.muted)
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth()) {
        listOf("L", "M", "M", "J", "V", "S", "D").forEach {
            Text(it, Modifier.weight(1f).padding(vertical = 4.dp), textAlign = TextAlign.Center, fontSize = 12.tsp, fontWeight = FontWeight.ExtraBold, color = Faint)
        }
    }
    val first = month.atDay(1)
    val offset = first.dayOfWeek.value - 1
    val cells = offset + month.lengthOfMonth()
    val today = LocalDate.now()
    for (week in 0 until (cells + 6) / 7) {
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (col in 0 until 7) {
                val i = week * 7 + col - offset
                if (i < 0 || i >= month.lengthOfMonth()) {
                    Spacer(Modifier.weight(1f))
                } else {
                    val d = month.atDay(i + 1)
                    val sel = !d.isBefore(start) && !d.isAfter(end)
                    Text(
                        "${i + 1}",
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) C.ink else Color.Transparent)
                            .then(if (d == today && !sel) Modifier.border(BorderStroke(2.dp, C.line), RoundedCornerShape(10.dp)) else Modifier)
                            .clickable { tap(d) }
                            .padding(vertical = 9.dp),
                        textAlign = TextAlign.Center,
                        fontSize = 15.tsp, fontWeight = FontWeight.Bold,
                        color = if (sel) C.white else C.ink,
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    Text(
        if (waitingEnd) "Touche maintenant la date de fin (ou la même date pour un seul jour)."
        else "Touche une date de début, puis une date de fin. Un seul jour : touche la même date deux fois.",
        fontSize = 12.tsp, fontWeight = FontWeight.SemiBold, color = C.muted, lineHeight = 17.tsp,
    )
}

// =====================================================================
// Étape 2 : Équipes
// =====================================================================

@OptIn(ExperimentalFoundationApi::class)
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

    Row(Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 20.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SmallCaps("MES ÉQUIPES · coche celles qui participent", Modifier.weight(1f))
                SearchBox(search, { search = it }, Modifier.width(280.dp))
            }
            Spacer(Modifier.height(12.dp))
            if (bank.isEmpty()) {
                Text(
                    if (search.isBlank()) "Aucune équipe pour l'instant. Crée la première avec le bouton à droite." else "Aucune équipe ne correspond.",
                    fontSize = 16.tsp, fontWeight = FontWeight.SemiBold, color = C.muted2,
                )
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 20.dp),
            ) {
                items(bank, key = { it.id }) { team ->
                    val on = team.id in t.teamIds
                    val shape = RoundedCornerShape(18.dp)
                    Box(
                        Modifier
                            .clip(shape)
                            .background(if (on) GreenSoft else C.white)
                            .border(BorderStroke(2.dp, if (on) Green else C.line), shape)
                            .combinedClickable(onClick = { toggle(team) }, onLongClick = { onEditTeam(team) })
                            .padding(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(end = 26.dp)) {
                            TeamBadge(model, team, 60.dp)
                            Text(team.name, fontSize = 18.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        CheckSquare(on, modifier = Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp))
                        if (db.logoFile(team) == null) {
                            Text(
                                "Sans logo",
                                Modifier.align(Alignment.BottomEnd).offset(x = 2.dp, y = 6.dp),
                                fontSize = 11.tsp, fontWeight = FontWeight.ExtraBold, color = C.timeout,
                            )
                        }
                    }
                }
            }
        }

        Column(Modifier.width(320.dp).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Panel(Modifier.fillMaxWidth(), "DANS CE TOURNOI (${inTournament.size})") {
                if (inTournament.isEmpty()) {
                    Text("Coche des équipes à gauche.", fontSize = 15.tsp, fontWeight = FontWeight.SemiBold, color = C.muted)
                }
                inTournament.forEach { team ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TeamBadge(model, team, 30.dp)
                        Text(team.name, Modifier.weight(1f), fontSize = 16.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("✕", Modifier.clip(CircleShape).clickable { toggle(team) }.padding(6.dp), fontSize = 16.tsp, fontWeight = FontWeight.ExtraBold, color = Faint)
                    }
                }
            }
            Text(
                "+ Créer une nouvelle équipe",
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.ink).clickable(onClick = onCreateTeam).padding(14.dp),
                textAlign = TextAlign.Center, fontSize = 16.tsp, fontWeight = FontWeight.ExtraBold, color = C.white,
            )
            Text(
                "Une nouvelle équipe est gardée en mémoire pour les prochains tournois.\nGarde le doigt sur une équipe pour la modifier.",
                Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                fontSize = 13.tsp, fontWeight = FontWeight.SemiBold, color = C.muted, lineHeight = 18.tsp,
            )
        }
    }
}

@Composable
private fun SearchBox(value: String, onChange: (String) -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier.clip(shape).background(C.white).border(BorderStroke(2.dp, C.line), shape).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ico(listOf("M17 10.5a6.5 6.5 0 1 1 -13 0a6.5 6.5 0 1 1 13 0", "M15.5 15.5L20 20"), 18.dp, Faint, stroke = 2.4f)
        Spacer(Modifier.width(8.dp))
        Box {
            if (value.isEmpty()) Text("Rechercher une équipe", fontSize = 14.tsp, fontWeight = FontWeight.SemiBold, color = Faint)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(fontSize = 14.tsp, fontWeight = FontWeight.SemiBold, color = C.ink),
                cursorBrush = SolidColor(C.blue),
                modifier = Modifier.fillMaxWidth(),
            )
        }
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
    val all = db.matchesOf(t.id)
    val teams = t.teamIds.mapNotNull { db.team(it) }.filter { !it.deleted }

    var pickA by remember { mutableStateOf<String?>(null) }
    var pickB by remember { mutableStateOf<String?>(null) }
    var dayIndex by remember { mutableIntStateOf(0) }
    val day = days.getOrElse(dayIndex) { days.first() }.toString()

    /** Heure proposée : 1 h après le dernier match du jour, sinon 9 h. */
    fun proposed(d: String): LocalTime =
        all.filter { it.day == d }.maxByOrNull { it.time }?.time
            ?.let { runCatching { LocalTime.parse(it).plusHours(1) }.getOrNull() } ?: LocalTime.of(9, 0)

    var time by remember(day, all.size) { mutableStateOf(proposed(day)) }

    fun tapTeam(id: String) {
        when (id) {
            pickA -> { pickA = pickB; pickB = null }
            pickB -> pickB = null
            else -> if (pickA == null) pickA = id else pickB = id
        }
    }

    fun add() {
        val a = pickA ?: return
        val b = pickB ?: return
        db.saveMatch(TMatch(tournamentId = t.id, day = day, time = "%02d:%02d".format(time.hour, time.minute), teamA = a, teamB = b))
        pickA = null
        pickB = null
    }

    fun editTime(m: TMatch) {
        val tm = runCatching { LocalTime.parse(m.time) }.getOrDefault(LocalTime.of(9, 0))
        TimePickerDialog(context, { _, h, min -> db.saveMatch(m.copy(time = "%02d:%02d".format(h, min))) }, tm.hour, tm.minute, true).show()
    }

    Row(Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 20.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        // ---------- Ordre des matchs ----------
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            SmallCaps("ORDRE DES MATCHS (${all.size})")
            all.groupBy { it.day }.forEach { (d, list) ->
                val label = runCatching { LocalDate.parse(d).format(longDay) }.getOrDefault(d).uppercase()
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, fontSize = 13.tsp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.tsp, color = C.ink)
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f).height(2.dp).background(C.line))
                }
                list.forEach { m -> MatchRow(model, m, db.numberOf(m), onTime = { editTime(m) }, onDelete = { db.deleteMatch(m.id) }) }
            }
            Box(
                Modifier.fillMaxWidth().dashedBorder(CbBorder, 14.dp).padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (teams.size < 2) "Ajoute au moins 2 équipes à l'étape Équipes." else "Ajoute le prochain match à droite →",
                    fontSize = 16.tsp, fontWeight = FontWeight.Bold, color = C.muted,
                )
            }
            Text("Touche l'heure d'un match pour la changer.", fontSize = 13.tsp, fontWeight = FontWeight.SemiBold, color = Faint, modifier = Modifier.padding(start = 4.dp))
        }

        // ---------- Ajouter un match ----------
        val shape = RoundedCornerShape(20.dp)
        Column(
            Modifier
                .width(400.dp)
                .clip(shape)
                .background(C.white)
                .border(BorderStroke(2.dp, C.ink), shape)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SmallCaps("AJOUTER UN MATCH")
            Lab("Touche 2 équipes")
            teams.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { team ->
                        val n = when (team.id) {
                            pickA -> 1
                            pickB -> 2
                            else -> 0
                        }
                        val tshape = RoundedCornerShape(12.dp)
                        Box(Modifier.weight(1f)) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(tshape)
                                    .background(if (n > 0) C.blueBg else C.white)
                                    .border(BorderStroke(2.dp, if (n > 0) C.blue else C.line), tshape)
                                    .clickable { tapTeam(team.id) }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                TeamBadge(model, team, 44.dp)
                                Text(team.name, fontSize = 13.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (n > 0) {
                                Box(
                                    Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-8).dp).size(22.dp).clip(CircleShape).background(C.blue),
                                    contentAlignment = Alignment.Center,
                                ) { Text("$n", fontSize = 12.tsp, fontWeight = FontWeight.ExtraBold, color = C.white) }
                            }
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (pickA != null) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.bg).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    VsSide(model, db.team(pickA))
                    Text("VS", Modifier.padding(horizontal = 12.dp), fontFamily = Anton, fontSize = 16.tsp, color = Faint)
                    if (pickB != null) VsSide(model, db.team(pickB)) else Text("?", fontSize = 16.tsp, fontWeight = FontWeight.ExtraBold, color = Faint)
                }
            }
            if (days.size > 1) {
                Lab("Jour")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    days.forEachIndexed { i, d ->
                        val on = i == dayIndex
                        val dshape = RoundedCornerShape(12.dp)
                        Text(
                            chipLabel(d),
                            Modifier
                                .weight(1f)
                                .clip(dshape)
                                .background(if (on) C.ink else C.white)
                                .border(BorderStroke(2.dp, if (on) C.ink else C.line), dshape)
                                .clickable { dayIndex = i }
                                .padding(vertical = 10.dp),
                            textAlign = TextAlign.Center, fontSize = 15.tsp, fontWeight = FontWeight.ExtraBold,
                            color = if (on) C.white else C.ink, maxLines = 1,
                        )
                    }
                }
            }
            Lab("Heure prévue")
            val tshape = RoundedCornerShape(12.dp)
            Row(
                Modifier.fillMaxWidth().clip(tshape).border(BorderStroke(2.dp, C.line), tshape).padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TimeSquare("−") { time = time.minusMinutes(15) }
                Text(
                    hFormat("%02d:%02d".format(time.hour, time.minute)),
                    Modifier.weight(1f), textAlign = TextAlign.Center,
                    fontSize = 20.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink,
                )
                TimeSquare("+") { time = time.plusMinutes(15) }
            }
            val ready = pickA != null && pickB != null
            Text(
                "+ Ajouter ce match",
                Modifier
                    .padding(top = 4.dp)
                    .fillMaxWidth()
                    .alpha(if (ready) 1f else 0.35f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(C.ink)
                    .clickable(enabled = ready) { add() }
                    .padding(14.dp),
                textAlign = TextAlign.Center, fontSize = 16.tsp, fontWeight = FontWeight.ExtraBold, color = C.white,
            )
        }
    }
}

@Composable
private fun Lab(text: String) {
    Text(text, fontSize = 13.tsp, fontWeight = FontWeight.Bold, color = C.muted2)
}

@Composable
private fun TimeSquare(text: String, onClick: () -> Unit) {
    Box(
        Modifier.width(44.dp).height(40.dp).clip(RoundedCornerShape(10.dp)).background(C.soft).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 22.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink) }
}

@Composable
private fun VsSide(model: AppModel, team: Team?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TeamBadge(model, team, 40.dp)
        Text(team?.name ?: "?", fontSize = 16.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MatchRow(model: AppModel, m: TMatch, number: Int, onTime: () -> Unit, onDelete: () -> Unit) {
    val db = model.db
    val played = m.status == MatchStatus.DONE
    val live = m.status == MatchStatus.LIVE
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(if (played) 0.6f else 1f)
            .clip(shape)
            .background(C.white)
            .border(BorderStroke(2.dp, if (live) Green else C.line), shape)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("⋮⋮", fontSize = 15.tsp, fontWeight = FontWeight.Black, letterSpacing = (-2).tsp, color = Color(0xFFB7C0CF))
        Text("#$number", Modifier.width(34.dp), fontFamily = Anton, fontSize = 18.tsp, color = C.muted)
        Text(
            hFormat(m.time),
            Modifier.width(76.dp).clip(RoundedCornerShape(8.dp)).clickable(enabled = !played && !live, onClick = onTime).padding(vertical = 8.dp),
            fontSize = 15.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink,
        )
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            val a = db.team(m.teamA)
            val b = db.team(m.teamB)
            TeamBadge(model, a, 30.dp)
            Text(a?.name ?: "?", fontSize = 17.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Text("VS", Modifier.padding(horizontal = 6.dp), fontFamily = Anton, fontSize = 15.tsp, color = Faint)
            TeamBadge(model, b, 30.dp)
            Text(b?.name ?: "?", fontSize = 17.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        }
        when {
            played -> Text("${m.setsA} – ${m.setsB}", fontFamily = Anton, fontSize = 18.tsp, color = C.muted2)
            live -> Text("EN COURS", fontSize = 12.tsp, fontWeight = FontWeight.ExtraBold, color = Green)
            else -> Text("✕", Modifier.clip(CircleShape).clickable(onClick = onDelete).padding(8.dp), fontSize = 16.tsp, fontWeight = FontWeight.ExtraBold, color = Faint)
        }
    }
}
