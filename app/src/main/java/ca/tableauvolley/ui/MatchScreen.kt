package ca.tableauvolley.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ca.tableauvolley.AppModel
import ca.tableauvolley.Screen
import ca.tableauvolley.cast.CastMode
import ca.tableauvolley.cast.CastStatus
import ca.tableauvolley.model.LogKind
import ca.tableauvolley.model.MatchRules
import ca.tableauvolley.model.MatchState
import ca.tableauvolley.model.Phase
import ca.tableauvolley.model.SetState
import ca.tableauvolley.model.Side
import ca.tableauvolley.rememberNow

private enum class Ask { NONE, END_SET, SWAP, BACK_TO_WAITING, CAST, TIMEOUT_OPTIONS, PICK_MATCH, QUICK_MATCH }

@Composable
fun MatchScreen(model: AppModel) {
    val s = model.match ?: run {
        model.screen = Screen.HOME
        return
    }
    val now = rememberNow()
    var ask by remember { mutableStateOf(Ask.NONE) }

    Column(Modifier.fillMaxSize().background(C.bg)) {
        TopBar(
            back = if (s.tournamentId != null) "Tournois" else "Accueil",
            onBack = { model.backFromMatch() },
            center = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (s.tournamentId != null && s.phase == Phase.WAITING) {
                        // Sélecteur du match à venir
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(C.soft)
                                .clickable { ask = Ask.PICK_MATCH }
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(s.matchLabel, fontFamily = Anton, fontSize = 26.tsp, letterSpacing = 2.tsp, color = C.ink)
                            Text("  ▾", fontSize = 22.tsp, fontWeight = FontWeight.Black, color = C.ink)
                        }
                    } else {
                        Text(
                            if (s.phase == Phase.MATCH_OVER) "MATCH TERMINÉ" else "SET ${s.setIndex + 1}",
                            fontFamily = Anton,
                            fontSize = 34.tsp,
                            letterSpacing = 3.tsp,
                            color = C.ink,
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    CastPill(model) { ask = Ask.CAST }
                }
            },
        )

        Row(
            Modifier
                .weight(1f)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TeamColumn(model, s, s.leftSide(), now, Modifier.weight(1f)) { ask = Ask.TIMEOUT_OPTIONS }
            CenterColumn(model, s, now, onEndSet = { ask = Ask.END_SET }, onSwap = { ask = Ask.SWAP }, onUndo = {
                if (model.undoReturnsToWaiting) ask = Ask.BACK_TO_WAITING else model.undo()
            })
            TeamColumn(model, s, s.rightSide(), now, Modifier.weight(1f)) { ask = Ask.TIMEOUT_OPTIONS }
        }
    }

    // ---------- Questions qui viennent du match lui-même ----------

    if (s.phase == Phase.CHOOSE_SERVER) {
        ServerDialog(s, onChoose = { side -> model.act { MatchRules.chooseServer(it, side) } }, onUndo = {
            if (model.undoReturnsToWaiting) ask = Ask.BACK_TO_WAITING else model.undo()
        })
    } else if (s.switch8Pending) {
        AppDialog(onDismiss = {}, dismissable = false) {
            DialogTitle("8 points : inverser les côtés ?")
            DialogText("Au set ${s.setIndex + 1}, les équipes changent de côté quand une équipe atteint 8 points. La télé suivra.")
            DialogButtons(
                left = "Continuer sans inverser",
                onLeft = { model.act { MatchRules.answerSwitch8(it, false) } },
                right = "Inverser les côtés",
                onRight = { model.act { MatchRules.answerSwitch8(it, true) } },
            )
        }
    }

    // ---------- Questions ouvertes par le marqueur ----------

    when (ask) {
        Ask.END_SET -> EndSetDialog(s, onCancel = { ask = Ask.NONE }, onConfirm = { swap ->
            ask = Ask.NONE
            model.act { MatchRules.endSet(it, swap, System.currentTimeMillis()) }
        })
        Ask.SWAP -> AppDialog(onDismiss = { ask = Ask.NONE }) {
            DialogTitle("Inverser les côtés ?")
            DialogText("Les deux équipes changent de côté sur la tablette et sur la télé. Le pointage ne change pas.")
            DialogButtons("Annuler", { ask = Ask.NONE }, "Inverser", {
                ask = Ask.NONE
                model.act { MatchRules.swapSides(it) }
            })
        }
        Ask.BACK_TO_WAITING -> AppDialog(onDismiss = { ask = Ask.NONE }) {
            DialogTitle("Revenir en attente ?")
            DialogText("Le match n'est plus considéré comme commencé. Tu pourras le recommencer ou retourner à l'accueil.")
            DialogButtons("Non", { ask = Ask.NONE }, "Revenir en attente", {
                ask = Ask.NONE
                model.undo()
            })
        }
        Ask.CAST -> CastDialog(model, onClose = { ask = Ask.NONE })
        Ask.TIMEOUT_OPTIONS -> {
            val side = s.timeoutSide
            if (side == null) ask = Ask.NONE else AppDialog(onDismiss = { ask = Ask.NONE }) {
                DialogTitle("Temps d'arrêt · ${s.name(side)}")
                DialogText("Il reste ${formatCountdown(s.timeoutRemainingMs(now))}.")
                Btn("Terminer maintenant", {
                    ask = Ask.NONE
                    model.act { MatchRules.endTimeout(it) }
                }, Modifier.fillMaxWidth().height(58.dp), bg = C.ink, fg = C.white, border = C.ink, fontSize = 17)
                Spacer(Modifier.height(10.dp))
                Btn("Annuler le temps d'arrêt (il ne compte pas)", {
                    ask = Ask.NONE
                    model.act { MatchRules.cancelTimeout(it) }
                }, Modifier.fillMaxWidth().height(58.dp), fg = C.timeout, border = Color(0xFFF5C2C8), fontSize = 17)
                Spacer(Modifier.height(10.dp))
                Btn("Fermer", { ask = Ask.NONE }, Modifier.fillMaxWidth().height(50.dp), fontSize = 15)
            }
        }
        Ask.PICK_MATCH -> MatchPicker(
            model, s,
            onClose = { ask = Ask.NONE },
            onQuick = { ask = Ask.QUICK_MATCH },
        )
        Ask.QUICK_MATCH -> QuickMatchDialog(model, s.tournamentId, onClose = { ask = Ask.NONE })
        Ask.NONE -> {}
    }
}

// =====================================================================
// Colonne d'une équipe : carte (+1), −1 et temps d'arrêt
// =====================================================================

@Composable
private fun TeamColumn(
    model: AppModel,
    s: MatchState,
    side: Side,
    now: Long,
    modifier: Modifier,
    onTimeoutTap: () -> Unit,
) {
    val playing = s.phase == Phase.PLAYING
    val shape = RoundedCornerShape(22.dp)
    Column(modifier.fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(shape)
                .background(if (playing) C.teamBg(side) else C.teamBg(side).copy(alpha = 0.6f))
                .border(BorderStroke(3.dp, C.teamBorder(side)), shape)
                .clickable(
                    enabled = playing,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(color = C.team(side)),
                ) { model.act { MatchRules.point(it, side) } }
                .padding(16.dp),
        ) {
            val scoreSize = (maxHeight.value * 0.62f).coerceAtMost(240f)
            TeamMark(
                s.name(side), s.logo(side), s.logoOnly(side),
                logoHeight = 40.dp, fontSize = 24, color = C.ink,
                modifier = Modifier.align(Alignment.TopCenter).padding(horizontal = 50.dp),
            )
            if (s.serving == side && playing) {
                Ball(46.dp, Modifier.align(Alignment.TopEnd))
            }
            val score = if (s.phase == Phase.MATCH_OVER) s.setsWon(side) else s.current.score(side)
            Text(
                "$score",
                Modifier.align(Alignment.Center),
                fontFamily = Anton,
                fontSize = scoreSize.tsp,
                color = if (playing || s.phase == Phase.MATCH_OVER) C.team(side) else C.team(side).copy(alpha = 0.35f),
            )
            Text(
                when (s.phase) {
                    Phase.PLAYING -> "TOUCHER POUR +1"
                    Phase.MATCH_OVER -> "SETS GAGNÉS"
                    else -> "EN ATTENTE DU DÉBUT"
                },
                Modifier.align(Alignment.BottomCenter),
                fontSize = 13.tsp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.tsp,
                color = C.muted,
            )
        }

        Row(Modifier.height(90.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Btn(
                "−1",
                { model.act { MatchRules.minus(it, side) } },
                Modifier.width(110.dp).fillMaxHeight(),
                fg = C.muted2,
                fontSize = 32,
                enabled = playing && s.current.score(side) > 0,
                shape = RoundedCornerShape(16.dp),
            )
            TimeoutButton(model, s, side, now, Modifier.weight(1f).fillMaxHeight(), onTimeoutTap)
        }
    }
}

@Composable
private fun TimeoutButton(
    model: AppModel,
    s: MatchState,
    side: Side,
    now: Long,
    modifier: Modifier,
    onActiveTap: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val active = s.timeoutSide == side
    val left = s.timeoutsLeft(side)
    val available = s.phase == Phase.PLAYING && s.timeoutSide == null && left > 0
    val bg = when {
        active -> C.timeout
        available -> C.timeout
        else -> C.soft
    }
    Column(
        modifier
            .clip(shape)
            .background(bg)
            .border(BorderStroke(if (active) 4.dp else 2.dp, if (active) Color(0xFFFFC2C9) else if (available) C.timeout else C.line), shape)
            .clickable(enabled = active || available) {
                if (active) onActiveTap() else model.act { MatchRules.timeout(it, side, System.currentTimeMillis()) }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        when {
            active -> {
                Text(
                    formatCountdown(s.timeoutRemainingMs(now)),
                    fontFamily = Anton,
                    fontSize = 40.tsp,
                    color = C.white,
                )
                Text("TOUCHER POUR LES OPTIONS", fontSize = 11.tsp, fontWeight = FontWeight.ExtraBold, color = C.white.copy(alpha = 0.85f), letterSpacing = 1.tsp)
            }
            left <= 0 && s.phase == Phase.PLAYING -> {
                Text("⏱  TEMPS D'ARRÊT", fontSize = 19.tsp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFA0A8B6))
                Spacer(Modifier.height(4.dp))
                Text("Plus de temps d'arrêt ce set", fontSize = 12.tsp, fontWeight = FontWeight.Bold, color = Color(0xFF8A94A6))
            }
            else -> {
                val fg = if (available) C.white else Color(0xFFA0A8B6)
                Text("⏱  TEMPS D'ARRÊT", fontSize = 19.tsp, fontWeight = FontWeight.ExtraBold, color = fg)
                Spacer(Modifier.height(8.dp))
                TimeoutLights(
                    left = left,
                    total = s.rules.timeoutsPerSet,
                    on = fg,
                    off = fg.copy(alpha = 0.33f),
                )
            }
        }
    }
}

// =====================================================================
// Colonne du centre : sets, chrono, Annuler, Fin du set, points
// =====================================================================

@Composable
private fun CenterColumn(
    model: AppModel,
    s: MatchState,
    now: Long,
    onEndSet: () -> Unit,
    onSwap: () -> Unit,
    onUndo: () -> Unit,
) {
    Column(Modifier.width(236.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Sets
        Panel(Modifier.fillMaxWidth()) {
            Label("Sets", Modifier.align(Alignment.CenterHorizontally))
            Row(Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                Text("${s.setsWon(s.leftSide())}", fontFamily = Anton, fontSize = 40.tsp, color = C.team(s.leftSide()))
                Text("  –  ", fontFamily = Anton, fontSize = 30.tsp, color = C.ink)
                Text("${s.setsWon(s.rightSide())}", fontFamily = Anton, fontSize = 40.tsp, color = C.team(s.rightSide()))
            }
            val done = s.sets.withIndex().filter { it.value.winner != null }
            if (done.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                done.forEach { (i, set) ->
                    SetChip(i + 1, set, s, Modifier.align(Alignment.CenterHorizontally).padding(vertical = 2.dp))
                }
            }
        }

        // Chrono du match
        Panel(Modifier.fillMaxWidth()) {
            Label("Chrono du match", Modifier.align(Alignment.CenterHorizontally))
            Text(
                formatClock(s.elapsedMs(now)),
                Modifier.align(Alignment.CenterHorizontally),
                fontFamily = Anton,
                fontSize = 28.tsp,
                color = C.ink,
            )
        }

        when (s.phase) {
            Phase.WAITING -> {
                if (s.hasCountdown) CountdownBox(model, s, now)
                Btn(
                    "▶  Commencer le match",
                    { model.act { MatchRules.start(it, System.currentTimeMillis()) } },
                    Modifier.fillMaxWidth().height(if (s.hasCountdown) 80.dp else 120.dp),
                    bg = C.green, fg = C.white, border = C.green, fontSize = 19,
                    shape = RoundedCornerShape(16.dp),
                    enabled = s.tournamentId == null || s.matchId != null,
                )
            }
            else -> {
                Btn(
                    if (model.undoReturnsToWaiting) "↶  Revenir en attente" else "↶  Annuler",
                    onUndo,
                    Modifier.fillMaxWidth().height(56.dp),
                    fontSize = 19,
                    enabled = model.canUndo,
                )
                if (s.phase == Phase.MATCH_OVER) {
                    if (s.tournamentId != null) {
                        Btn(
                            "Match suivant ›",
                            { model.goToNextMatch() },
                            Modifier.fillMaxWidth().height(52.dp),
                            bg = C.green, fg = C.white, border = C.green, fontSize = 16,
                        )
                    } else {
                        Btn(
                            "Nouveau match",
                            { model.abandonMatch(); model.screen = Screen.SIMPLE_SETUP },
                            Modifier.fillMaxWidth().height(52.dp),
                            bg = C.ink, fg = C.white, border = C.ink, fontSize = 16,
                        )
                    }
                } else {
                    Btn(
                        if (s.isLastSet) "⚑  Fin du match" else "⚑  Fin du set",
                        onEndSet,
                        Modifier.fillMaxWidth().height(52.dp),
                        bg = C.ink, fg = C.white, border = C.ink, fontSize = 16,
                        enabled = s.phase == Phase.PLAYING,
                    )
                }
            }
        }
        Btn(
            "⇆  Inverser les côtés",
            onSwap,
            Modifier.fillMaxWidth().height(40.dp),
            fg = C.muted2,
            fontSize = 14,
        )

        // Points du set (le plus récent en haut)
        Panel(Modifier.fillMaxWidth().weight(1f)) {
            Label("Points du set ${s.setIndex + 1}", Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(4.dp))
            val entries = s.currentLog().asReversed()
            if (entries.isEmpty()) {
                Text(
                    "Aucun point pour l'instant",
                    Modifier.fillMaxWidth().padding(top = 10.dp),
                    textAlign = TextAlign.Center,
                    fontSize = 13.tsp,
                    color = C.muted,
                )
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    itemsIndexed(entries) { i, e ->
                        val isNew = i == 0
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isNew) C.yellowBg else Color.Transparent)
                                .padding(horizontal = 6.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(9.dp).clip(CircleShape).background(C.team(e.side)))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (e.kind == LogKind.SERVE_CHANGE) "Service → ${s.name(e.side).lowercase().replaceFirstChar { it.uppercase() }}"
                                else s.name(e.side).lowercase().replaceFirstChar { it.uppercase() },
                                Modifier.weight(1f),
                                fontSize = 14.tsp,
                                fontWeight = if (isNew) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = if (e.kind == LogKind.SERVE_CHANGE) C.muted else if (isNew) C.ink else C.muted2,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (e.kind == LogKind.POINT) {
                                val l = if (s.leftSide() == Side.A) e.scoreA else e.scoreB
                                val r = if (s.leftSide() == Side.A) e.scoreB else e.scoreA
                                Text("$l-$r", fontFamily = Anton, fontSize = 18.tsp, color = C.ink)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Panel(modifier: Modifier, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .clip(shape)
            .background(C.white)
            .border(BorderStroke(2.dp, C.line), shape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        content = content,
    )
}


/** Set terminé : numéro jaune + gagnant + pointage. */
@Composable
private fun SetChip(number: Int, set: SetState, s: MatchState, modifier: Modifier) {
    val winner = set.winner ?: return
    val l = set.score(s.leftSide())
    val r = set.score(s.rightSide())
    val slant = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.toPx() }
    Row(modifier.height(30.dp)) {
        Box(
            Modifier.width(32.dp).fillMaxHeight().clip(parallelogram(slant)).background(C.yellow),
            contentAlignment = Alignment.Center,
        ) { Text("$number", fontFamily = Anton, fontSize = 17.tsp, color = C.ink) }
        Row(
            Modifier
                .offset(x = (-6).dp)
                .fillMaxHeight()
                .clip(parallelogram(slant))
                .background(C.ink)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(C.team(winner)))
            Spacer(Modifier.width(7.dp))
            Text("$l – $r", fontFamily = Anton, fontSize = 19.tsp, color = C.white)
        }
    }
}

// =====================================================================
// Boîtes de dialogue
// =====================================================================

@Composable
private fun ServerDialog(s: MatchState, onChoose: (Side) -> Unit, onUndo: () -> Unit) {
    AppDialog(onDismiss = {}, dismissable = false, width = 620.dp) {
        DialogTitle("Set ${s.setIndex + 1} : qui sert en premier ?")
        DialogText("Le ballon passera ensuite tout seul à l'équipe qui gagne l'échange.")
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            listOf(s.leftSide(), s.rightSide()).forEach { side ->
                Btn(
                    s.name(side),
                    { onChoose(side) },
                    Modifier.weight(1f).height(110.dp),
                    bg = C.teamBg(side),
                    fg = C.team(side),
                    border = C.teamBorder(side),
                    fontSize = 24,
                    shape = RoundedCornerShape(18.dp),
                    leading = { Ball(34.dp) },
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "↶  Annuler",
            Modifier
                .align(Alignment.CenterHorizontally)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onUndo)
                .padding(10.dp),
            fontSize = 15.tsp,
            fontWeight = FontWeight.Bold,
            color = C.muted2,
        )
    }
}

@Composable
private fun EndSetDialog(s: MatchState, onCancel: () -> Unit, onConfirm: (swap: Boolean) -> Unit) {
    val winner = s.leader()
    var swap by remember { mutableStateOf(true) }
    AppDialog(onDismiss = onCancel) {
        if (winner == null) {
            DialogTitle("Égalité ${s.current.a} – ${s.current.b}")
            DialogText("On ne peut pas terminer un set à égalité. Continue de marquer les points.")
            Btn("OK", onCancel, Modifier.fillMaxWidth().height(56.dp), bg = C.ink, fg = C.white, border = C.ink, fontSize = 17)
            return@AppDialog
        }
        val w = s.current.score(winner)
        val l = s.current.score(winner.other())
        if (s.isLastSet) {
            val setsW = s.setsWon(Side.A) + if (winner == Side.A) 1 else 0
            val setsB = s.setsWon(Side.B) + if (winner == Side.B) 1 else 0
            DialogTitle("Terminer le match ?")
            DialogText("${s.name(winner)} gagne le set ${s.setIndex + 1}, $w – $l.\nRésultat en sets : ${s.nameA} $setsW – $setsB ${s.nameB}.")
            DialogButtons("Continuer le set", onCancel, "Terminer le match", { onConfirm(false) })
        } else {
            DialogTitle("Terminer le set ${s.setIndex + 1} ?")
            DialogText("${s.name(winner)} gagne le set, $w – $l.")
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(C.soft)
                    .clickable { swap = !swap }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = swap, onCheckedChange = { swap = it }, colors = CheckboxDefaults.colors(checkedColor = C.ink))
                Text("Inverser les côtés pour le set suivant", fontSize = 16.tsp, fontWeight = FontWeight.Bold, color = C.ink)
            }
            Spacer(Modifier.height(18.dp))
            DialogButtons("Continuer le set", onCancel, "Terminer le set", { onConfirm(swap) })
        }
    }
}

@Composable
private fun CastPill(model: AppModel, onClick: () -> Unit) {
    val status = model.cast?.status ?: CastStatus.OFF
    val (text, fg, bg) = when (status) {
        CastStatus.LIVE -> Triple("●  LIVE", C.white, C.green)
        CastStatus.LOST -> Triple("●  DÉCONNECTÉ", C.white, C.timeout)
        CastStatus.OFF -> Triple("▭  DIFFUSER", C.muted2, C.soft)
    }
    Row(
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, fontSize = 14.tsp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.tsp, color = fg)
    }
}

@Composable
private fun CastDialog(model: AppModel, onClose: () -> Unit) {
    val cast = model.cast
    androidx.compose.runtime.LaunchedEffect(Unit) { cast?.startDiscovery() }
    AppDialog(onDismiss = onClose, width = 520.dp) {
        Label("Diffuser le tableau")
        Spacer(Modifier.height(12.dp))
        CastOption("Aperçu sur la tablette", "Voir le tableau télé en plein écran", enabled = true) {
            onClose()
            model.screen = Screen.TV_PREVIEW
        }
        if (cast != null) {
            val hdmiOn = cast.mode == CastMode.HDMI
            CastOption(
                if (hdmiOn) "Câble HDMI · ${if (cast.status == CastStatus.LIVE) "LIVE" else "déconnecté"}" else "Câble HDMI",
                if (cast.hdmiAvailable) "Télé branchée par câble à la tablette"
                else "Aucun câble détecté. Certaines tablettes (comme la Tab A9+) ne sortent pas la vidéo.",
                enabled = cast.hdmiAvailable || hdmiOn,
                selected = hdmiOn,
            ) {
                cast.startHdmi()
                onClose()
            }
            Spacer(Modifier.height(4.dp))
            Label("Télés sans fil (Fire TV, Google TV)")
            Spacer(Modifier.height(8.dp))
            if (cast.tvs.isEmpty()) {
                Text(
                    if (cast.searching) "Recherche des télés sur le Wi‑Fi…" else "Aucune télé trouvée.",
                    fontSize = 14.tsp, fontWeight = FontWeight.SemiBold, color = C.muted2,
                )
                Text(
                    "L'app « Tableau Télé » doit être ouverte sur la télé, et la télé sur le même Wi‑Fi que la tablette.",
                    fontSize = 13.tsp, color = C.muted,
                )
                Spacer(Modifier.height(10.dp))
            }
            cast.tvs.forEach { name ->
                val on = cast.mode == CastMode.TV && cast.tvName == name
                CastOption(
                    "📺  $name",
                    if (on) (if (cast.status == CastStatus.LIVE) "Connectée · LIVE" else "Connexion…") else "Toucher pour diffuser",
                    enabled = true,
                    selected = on,
                ) {
                    cast.connectTv(name)
                    onClose()
                }
            }
            if (cast.chromecast.available) {
                Spacer(Modifier.height(4.dp))
                Label("Chromecast (demande Internet)")
                Spacer(Modifier.height(8.dp))
                if (cast.chromecast.devices.isEmpty()) {
                    Text("Aucun Chromecast trouvé pour l'instant.", fontSize = 14.tsp, fontWeight = FontWeight.SemiBold, color = C.muted2)
                    Spacer(Modifier.height(10.dp))
                }
                cast.chromecast.devices.forEach { (name, id) ->
                    val on = cast.mode == CastMode.CHROMECAST && cast.chromecast.connectedName == name
                    CastOption(
                        "📡  $name",
                        if (on) (if (cast.status == CastStatus.LIVE) "Connecté · LIVE" else "Connexion… (le tableau se charge)") else "Toucher pour diffuser",
                        enabled = true,
                        selected = on,
                    ) {
                        cast.connectChromecast(id)
                        onClose()
                    }
                }
            }
            Btn("↻  Rechercher à nouveau", { cast.rescan() }, Modifier.fillMaxWidth().height(46.dp), fontSize = 15)
            Spacer(Modifier.height(10.dp))
            if (cast.mode != CastMode.NONE) {
                Btn("Déconnecter la télé", { cast.disconnect() }, Modifier.fillMaxWidth().height(48.dp), fg = C.timeout, border = Color(0xFFF5C2C8), fontSize = 15)
                Spacer(Modifier.height(10.dp))
            }
        }
        Label("Affichage télé")
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val dark = model.tvDark
            Btn("Sombre", { model.chooseTvDark(true) }, Modifier.weight(1f).height(48.dp),
                bg = if (dark) C.ink else C.white, fg = if (dark) C.white else C.ink, border = if (dark) C.ink else C.line)
            Btn("Clair", { model.chooseTvDark(false) }, Modifier.weight(1f).height(48.dp),
                bg = if (!dark) C.ink else C.white, fg = if (!dark) C.white else C.ink, border = if (!dark) C.ink else C.line)
        }
    }
}

@Composable
private fun CastOption(title: String, subtitle: String, enabled: Boolean, selected: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .clip(shape)
            .border(BorderStroke(if (selected) 3.dp else 2.dp, if (selected) C.green else C.line), shape)
            .background(if (selected) Color(0xFFF4FBF6) else C.white)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(14.dp),
    ) {
        Text(title, fontSize = 16.tsp, fontWeight = FontWeight.ExtraBold, color = if (enabled) C.ink else C.muted)
        Text(subtitle, fontSize = 13.tsp, fontWeight = FontWeight.SemiBold, color = C.muted2)
    }
}

// =====================================================================
// Mode attente d'un tournoi : décompte, choix du match, match rapide
// =====================================================================

@Composable
private fun CountdownBox(model: AppModel, s: MatchState, now: Long) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(C.yellowBg)
            .border(BorderStroke(2.dp, C.yellow), shape)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Label("Début dans", color = Color(0xFF9A6700))
        Text(formatCountdown(s.countdownMs(now)), fontFamily = Anton, fontSize = 40.tsp, color = C.ink)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Btn("−1 min", { model.adjust { MatchRules.shiftCountdown(it, -60_000L, System.currentTimeMillis()) } }, Modifier.weight(1f).height(40.dp), fontSize = 13)
            Btn(if (s.countdownPausedMs >= 0) "▶" else "❚❚", { model.adjust { MatchRules.toggleCountdownPause(it, System.currentTimeMillis()) } }, Modifier.width(46.dp).height(40.dp), fontSize = 13)
            Btn("+1 min", { model.adjust { MatchRules.shiftCountdown(it, 60_000L, System.currentTimeMillis()) } }, Modifier.weight(1f).height(40.dp), fontSize = 13)
        }
    }
}

@Composable
private fun MatchPicker(model: AppModel, s: MatchState, onClose: () -> Unit, onQuick: () -> Unit) {
    val tid = s.tournamentId ?: return
    val list = model.upcoming(tid)
    AppDialog(onDismiss = onClose, width = 640.dp) {
        DialogTitle("Choisir le match")
        LazyColumn(Modifier.fillMaxWidth().height(420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(list) { _, m ->
                val elsewhere = model.liveElsewhere(m)
                val selected = m.id == s.matchId
                val a = model.db.team(m.teamA)
                val b = model.db.team(m.teamB)
                val shape = RoundedCornerShape(14.dp)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(if (selected) C.blueBg else if (elsewhere) C.soft else C.white)
                        .border(BorderStroke(2.dp, if (selected) C.blue else C.line), shape)
                        .clickable(enabled = !elsewhere) {
                            onClose()
                            model.loadWaiting(m)
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        model.matchLabel(m).removePrefix("MATCH "),
                        Modifier.width(170.dp),
                        fontSize = 15.tsp, fontWeight = FontWeight.ExtraBold,
                        color = if (elsewhere) C.muted else C.ink,
                    )
                    TeamMark(a?.name ?: "?", model.db.logoFile(a)?.absolutePath, a?.logoOnly == true, 28.dp, 16, if (elsewhere) C.muted else C.ink, Modifier.weight(1f))
                    Text("vs", Modifier.padding(horizontal = 8.dp), fontSize = 14.tsp, fontWeight = FontWeight.Bold, color = C.muted)
                    TeamMark(b?.name ?: "?", model.db.logoFile(b)?.absolutePath, b?.logoOnly == true, 28.dp, 16, if (elsewhere) C.muted else C.ink, Modifier.weight(1f))
                    if (elsewhere) Text("AUTRE TABLETTE", fontSize = 11.tsp, fontWeight = FontWeight.ExtraBold, color = C.muted)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Btn("+ Match rapide", onQuick, Modifier.weight(1f).height(54.dp), fg = C.blue, border = C.blueBorder, fontSize = 16)
            Btn("Fermer", onClose, Modifier.weight(1f).height(54.dp), fontSize = 16)
        }
    }
}

/** Choisir 2 équipes du tournoi à la main. */
@Composable
private fun QuickMatchDialog(model: AppModel, tournamentId: String?, onClose: () -> Unit) {
    val t = model.db.tournament(tournamentId) ?: return
    val teams = t.teamIds.mapNotNull { model.db.team(it) }.filter { !it.deleted }
    var first by remember { mutableStateOf<String?>(null) }
    AppDialog(onDismiss = onClose, width = 640.dp) {
        DialogTitle("Match rapide")
        DialogText(if (first == null) "Touche la première équipe." else "Touche la deuxième équipe.")
        LazyColumn(Modifier.fillMaxWidth().height(380.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(teams) { _, team ->
                val on = first == team.id
                val shape = RoundedCornerShape(14.dp)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .clip(shape)
                        .background(if (on) C.blueBg else C.white)
                        .border(BorderStroke(2.dp, if (on) C.blue else C.line), shape)
                        .clickable {
                            val a = first
                            when {
                                a == null -> first = team.id
                                a == team.id -> first = null
                                else -> {
                                    onClose()
                                    model.quickMatch(t.id, a, team.id)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    TeamMark(team.name, model.db.logoFile(team)?.absolutePath, team.logoOnly, 34.dp, 18, C.ink)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Btn("Annuler", onClose, Modifier.fillMaxWidth().height(52.dp), fontSize = 16)
    }
}
