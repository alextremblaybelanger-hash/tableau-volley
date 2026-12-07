package ca.tableauvolley.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ca.tableauvolley.AppModel
import ca.tableauvolley.Screen
import ca.tableauvolley.cast.CastMode
import ca.tableauvolley.cast.CastStatus
import ca.tableauvolley.data.LogoCache
import ca.tableauvolley.model.LogKind
import ca.tableauvolley.model.MatchRules
import ca.tableauvolley.model.MatchState
import ca.tableauvolley.model.Phase
import ca.tableauvolley.model.Side
import ca.tableauvolley.rememberNow
import kotlinx.coroutines.delay

private enum class Ask { NONE, END_SET, SWAP, BACK_TO_WAITING, CAST, TIMEOUT_OPTIONS, PICK_MATCH, QUICK_MATCH }

private val Scrim = Color(0x66141A26)

/** Écran Match, tel que dans les maquettes validées. */
@Composable
fun MatchScreen(model: AppModel) {
    val s = model.match ?: run {
        model.screen = Screen.HOME
        return
    }
    val now = rememberNow()
    var ask by remember { mutableStateOf(Ask.NONE) }
    var pillBounds by remember { mutableStateOf(Rect.Zero) }
    var timeoutBounds by remember { mutableStateOf(Rect.Zero) }

    Box(Modifier.fillMaxSize().background(C.bg)) {
        Column(Modifier.fillMaxSize()) {
            // ---------- Barre du haut : retour à gauche, titre + pastille au centre ----------
            Box(Modifier.fillMaxWidth().height(64.dp).background(C.white).padding(horizontal = 26.dp)) {
                BackButton(if (s.tournamentId != null) "Tournois" else "Accueil", Modifier.align(Alignment.CenterStart)) { model.backFromMatch() }
                Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                    if (s.tournamentId != null && s.phase == Phase.WAITING) {
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(C.bg)
                                .border(BorderStroke(2.dp, C.line), RoundedCornerShape(12.dp))
                                .clickable { ask = Ask.PICK_MATCH }
                                .padding(horizontal = 14.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(s.matchLabel, fontFamily = Anton, fontSize = 30.tsp, letterSpacing = 2.tsp, color = C.ink)
                            Spacer(Modifier.width(8.dp))
                            Text("▾", fontSize = 18.tsp, color = C.ink)
                        }
                    } else {
                        Text(
                            if (s.phase == Phase.MATCH_OVER) "MATCH TERMINÉ" else "SET ${s.setIndex + 1}",
                            fontFamily = Anton, fontSize = 34.tsp, letterSpacing = 3.tsp, color = C.ink,
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    CastPill(model, Modifier.onGloballyPositioned { pillBounds = it.boundsInRoot() }) { ask = Ask.CAST }
                }
            }
            Box(Modifier.fillMaxWidth().height(2.dp).background(C.line2))

            Row(
                Modifier.weight(1f).padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                for ((i, side) in listOf(s.leftSide(), s.rightSide()).withIndex()) {
                    if (i == 1) CenterColumn(
                        model, s, now,
                        onEndSet = { ask = Ask.END_SET },
                        onSwap = { ask = Ask.SWAP },
                        onUndo = { if (model.undoReturnsToWaiting) ask = Ask.BACK_TO_WAITING else model.undo() },
                    )
                    TeamColumn(
                        model, s, side, now, Modifier.weight(1f),
                        onTimeoutTap = { ask = Ask.TIMEOUT_OPTIONS },
                        onTimeoutBounds = { if (s.timeoutSide == side) timeoutBounds = it },
                    )
                }
            }
        }

        // ---------- Bulles accrochées (diffusion, options du temps d'arrêt, choix du match) ----------
        when (ask) {
            Ask.CAST -> Popover(anchor = pillBounds, below = true, width = 440.dp, onDismiss = { ask = Ask.NONE }) {
                CastPopoverContent(model, onClose = { ask = Ask.NONE })
            }
            Ask.TIMEOUT_OPTIONS -> {
                if (s.timeoutSide == null) ask = Ask.NONE
                else Popover(anchor = timeoutBounds, below = false, width = 360.dp, onDismiss = { ask = Ask.NONE }, padding = 12.dp) {
                    PopButton("Terminer maintenant", C.white, C.ink, C.ink) {
                        ask = Ask.NONE
                        model.act { MatchRules.endTimeout(it) }
                    }
                    Spacer(Modifier.height(8.dp))
                    PopButton("Annuler le temps d'arrêt", C.timeout, C.white, Color(0xFFF5B5BD)) {
                        ask = Ask.NONE
                        model.act { MatchRules.cancelTimeout(it) }
                    }
                }
            }
            Ask.PICK_MATCH -> MatchPicker(model, s, onClose = { ask = Ask.NONE }, onQuick = { ask = Ask.QUICK_MATCH })
            else -> {}
        }
    }

    // ---------- Questions qui viennent du match lui-même ----------
    if (s.phase == Phase.CHOOSE_SERVER) {
        ServerDialog(s, onChoose = { side -> model.act { MatchRules.chooseServer(it, side) } }, onUndo = {
            if (model.undoReturnsToWaiting) ask = Ask.BACK_TO_WAITING else model.undo()
        })
    } else if (s.switch8Pending) {
        ModalCard(onDismiss = {}, dismissable = false) {
            ModalTitle("8 points : inverser les côtés ?")
            Spacer(Modifier.height(10.dp))
            ModalNote("Au set ${s.setIndex + 1}, les équipes changent de côté quand une équipe atteint 8 points. La télé suivra.")
            ModalButtons(
                "Continuer sans inverser", { model.act { MatchRules.answerSwitch8(it, false) } },
                "Inverser les côtés", { model.act { MatchRules.answerSwitch8(it, true) } },
            )
        }
    }

    // ---------- Questions ouvertes par le marqueur ----------
    when (ask) {
        Ask.END_SET -> EndSetDialog(s, onCancel = { ask = Ask.NONE }, onConfirm = { swap ->
            ask = Ask.NONE
            model.act { MatchRules.endSet(it, swap, System.currentTimeMillis()) }
        })
        Ask.SWAP -> ModalCard(onDismiss = { ask = Ask.NONE }) {
            ModalTitle("Inverser les côtés ?")
            Spacer(Modifier.height(10.dp))
            ModalNote("Les deux équipes changent de côté sur la tablette et sur la télé. Le pointage ne change pas.")
            ModalButtons("Annuler", { ask = Ask.NONE }, "Inverser", {
                ask = Ask.NONE
                model.act { MatchRules.swapSides(it) }
            })
        }
        Ask.BACK_TO_WAITING -> ModalCard(onDismiss = { ask = Ask.NONE }) {
            ModalTitle("Revenir en attente ?")
            Spacer(Modifier.height(10.dp))
            ModalNote("Le match n'est plus considéré comme commencé.")
            ModalButtons("Non", { ask = Ask.NONE }, "Revenir en attente", {
                ask = Ask.NONE
                model.undo()
            })
        }
        Ask.QUICK_MATCH -> QuickMatchDialog(model, s.tournamentId, onClose = { ask = Ask.NONE })
        else -> {}
    }
}

// =====================================================================
// Barre du haut
// =====================================================================

@Composable
fun BackButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(C.soft)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        Text("‹ $label", fontSize = 17.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink)
    }
}

/** Pastille de diffusion : gris DIFFUSER, vert LIVE, rouge DÉCONNECTÉ (icône de diffusion). */
@Composable
private fun CastPill(model: AppModel, modifier: Modifier, onClick: () -> Unit) {
    val status = model.cast?.status ?: CastStatus.OFF
    val (text, fg, bg) = when (status) {
        CastStatus.LIVE -> Triple("LIVE", C.green, C.greenBg)
        CastStatus.LOST -> Triple("DÉCONNECTÉ", C.timeout, C.redBg)
        CastStatus.OFF -> Triple("DIFFUSER", C.muted2, C.soft)
    }
    Row(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ico(Ic.cast, 16.dp, fg, stroke = 2.2f)
        Spacer(Modifier.width(7.dp))
        Text(text, fontSize = 14.tsp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.tsp, color = fg)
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
    onTimeoutBounds: (Rect) -> Unit,
) {
    val playing = s.phase == Phase.PLAYING
    val shape = RoundedCornerShape(22.dp)
    Column(modifier.fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(shape)
                .background(C.teamBg(side))
                .border(BorderStroke(3.dp, C.teamBorder(side)), shape)
                .clickable(
                    enabled = playing,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(color = C.team(side)),
                ) { model.act { MatchRules.point(it, side) } }
                .padding(16.dp),
        ) {
            val scoreSize = (maxHeight.value * 0.62f).coerceAtMost(210f)
            TeamMark(
                s.name(side), s.logo(side), s.logoOnly(side),
                logoHeight = 44.dp, fontSize = 24, color = C.ink,
                modifier = Modifier.align(Alignment.TopCenter).padding(horizontal = 54.dp),
            )
            if (s.serving == side && playing) {
                Ball(48.dp, Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp))
            }
            val score = if (s.phase == Phase.MATCH_OVER) s.setsWon(side) else s.current.score(side)
            Text(
                "$score",
                Modifier.align(Alignment.Center).graphicsLayer { alpha = if (playing || s.phase == Phase.MATCH_OVER) 1f else 0.3f },
                fontFamily = Anton,
                fontSize = scoreSize.tsp,
                color = C.team(side),
            )
            Text(
                when (s.phase) {
                    Phase.PLAYING -> "TOUCHER POUR +1"
                    Phase.MATCH_OVER -> "SETS GAGNÉS"
                    else -> "EN ATTENTE DU DÉBUT"
                },
                Modifier.align(Alignment.BottomCenter),
                fontSize = 13.tsp, fontWeight = FontWeight.Bold, letterSpacing = 1.tsp, color = C.muted,
            )
        }

        Row(Modifier.height(90.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Btn(
                "−1",
                { model.act { MatchRules.minus(it, side) } },
                Modifier.width(110.dp).fillMaxHeight(),
                fg = C.muted2, fontSize = 32,
                enabled = playing && s.current.score(side) > 0,
                shape = RoundedCornerShape(16.dp),
            )
            TimeoutButton(
                model, s, side, now,
                Modifier.weight(1f).fillMaxHeight().onGloballyPositioned { onTimeoutBounds(it.boundsInRoot()) },
                onTimeoutTap,
            )
        }
    }
}

@Composable
private fun TimeoutButton(model: AppModel, s: MatchState, side: Side, now: Long, modifier: Modifier, onActiveTap: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val active = s.timeoutSide == side
    val left = s.timeoutsLeft(side)
    val available = s.phase != Phase.MATCH_OVER && s.timeoutSide == null && left > 0
    val canTap = s.phase == Phase.PLAYING && s.timeoutSide == null && left > 0
    Column(
        modifier
            .then(if (active) Modifier.border(BorderStroke(5.dp, C.timeout.copy(alpha = 0.27f)), RoundedCornerShape(20.dp)).padding(5.dp) else Modifier)
            .clip(shape)
            .background(if (active || available) C.timeout else C.soft)
            .border(BorderStroke(2.dp, if (active) Color(0xFFFF8A98) else if (available) C.timeout else C.line), shape)
            .clickable(enabled = active || canTap) {
                if (active) onActiveTap() else model.act { MatchRules.timeout(it, side, System.currentTimeMillis()) }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        when {
            active -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ico(Ic.timer, 24.dp, C.white)
                    Spacer(Modifier.width(10.dp))
                    Text(formatCountdown(s.timeoutRemainingMs(now)), fontFamily = Anton, fontSize = 40.tsp, lineHeight = 42.tsp, color = C.white)
                }
                Text("TEMPS D'ARRÊT EN COURS · toucher pour options", fontSize = 11.tsp, fontWeight = FontWeight.Bold, letterSpacing = 0.5f.tsp, color = C.white.copy(alpha = 0.9f))
            }
            left <= 0 && s.phase == Phase.PLAYING -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ico(Ic.timer, 24.dp, Color(0xFFA0A8B6))
                    Spacer(Modifier.width(10.dp))
                    Text("TEMPS D'ARRÊT", fontSize = 19.tsp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFA0A8B6))
                }
                Spacer(Modifier.height(4.dp))
                Text("Plus de temps d'arrêt ce set", fontSize = 12.tsp, fontWeight = FontWeight.Bold, color = Color(0xFF8A94A6))
            }
            else -> {
                val fg = if (available) C.white else Color(0xFFA0A8B6)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ico(Ic.timer, 24.dp, fg)
                    Spacer(Modifier.width(10.dp))
                    Text("TEMPS D'ARRÊT", fontSize = 19.tsp, fontWeight = FontWeight.ExtraBold, color = fg)
                }
                Spacer(Modifier.height(8.dp))
                TimeoutLights(left = left, total = s.rules.timeoutsPerSet, on = fg, off = fg.copy(alpha = 0.33f))
            }
        }
    }
}

// =====================================================================
// Colonne du centre
// =====================================================================

@Composable
private fun CenterColumn(model: AppModel, s: MatchState, now: Long, onEndSet: () -> Unit, onSwap: () -> Unit, onUndo: () -> Unit) {
    val waiting = s.phase == Phase.WAITING
    Column(Modifier.width(236.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Sets
        CBox {
            Label("Sets", Modifier.align(Alignment.CenterHorizontally))
            Row(Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                Text("${s.setsWon(s.leftSide())}", fontFamily = Anton, fontSize = 42.tsp, lineHeight = 46.tsp, color = C.team(s.leftSide()))
                Text(" – ", fontFamily = Anton, fontSize = 42.tsp, lineHeight = 46.tsp, color = C.ink)
                Text("${s.setsWon(s.rightSide())}", fontFamily = Anton, fontSize = 42.tsp, lineHeight = 46.tsp, color = C.team(s.rightSide()))
            }
            val done = s.sets.withIndex().filter { it.value.winner != null }
            if (done.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Column(Modifier.align(Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    done.forEach { (i, set) ->
                        val w = set.winner!!
                        SetChipSmall(i + 1, s.name(w), s.logo(w), set.score(s.leftSide()), set.score(s.rightSide()))
                    }
                }
            }
        }

        if (waiting && s.hasCountdown) {
            // Début dans
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(C.yellowBg)
                    .border(BorderStroke(2.dp, C.yellow), RoundedCornerShape(16.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Label("Début dans")
                Text(formatCountdown(s.countdownMs(now)), fontFamily = Anton, fontSize = 40.tsp, lineHeight = 44.tsp, color = C.ink)
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallPill("−1 min", Modifier.weight(1f)) { model.adjust { MatchRules.shiftCountdown(it, -60_000L, System.currentTimeMillis()) } }
                    SmallPill(if (s.countdownPausedMs >= 0) "▶" else "❚❚", Modifier.weight(0.7f), dark = true) {
                        model.adjust { MatchRules.toggleCountdownPause(it, System.currentTimeMillis()) }
                    }
                    SmallPill("+1 min", Modifier.weight(1f)) { model.adjust { MatchRules.shiftCountdown(it, 60_000L, System.currentTimeMillis()) } }
                }
            }
        } else {
            CBox {
                Label("Chrono du match", Modifier.align(Alignment.CenterHorizontally))
                Text(formatClock(s.elapsedMs(now)), Modifier.align(Alignment.CenterHorizontally), fontFamily = Anton, fontSize = 28.tsp, lineHeight = 32.tsp, color = C.ink)
            }
        }

        // Annuler
        ActButton("Annuler", Ic.undo, onUndo, Modifier.height(56.dp), fontSize = 19, iconSize = 24.dp, enabled = model.canUndo)

        when (s.phase) {
            Phase.WAITING -> ActButton(
                "Commencer le match", Ic.play, { model.act { MatchRules.start(it, System.currentTimeMillis()) } },
                Modifier.height(52.dp), bg = C.green, fg = C.white, border = C.green, fontSize = 17, iconFill = true,
                enabled = s.tournamentId == null || s.matchId != null,
            )
            Phase.MATCH_OVER -> if (s.tournamentId != null) {
                ActButton("Match suivant ›", null, { model.goToNextMatch() }, Modifier.height(52.dp), bg = C.green, fg = C.white, border = C.green, fontSize = 16)
            } else {
                ActButton("Nouveau match", null, { model.abandonMatch(); model.screen = Screen.SIMPLE_SETUP }, Modifier.height(52.dp), bg = C.ink, fg = C.white, border = C.ink, fontSize = 15)
            }
            else -> ActButton(
                "Fin du set", Ic.flag, onEndSet, Modifier.height(52.dp), bg = C.ink, fg = C.white, border = C.ink, fontSize = 15,
                enabled = s.phase == Phase.PLAYING,
            )
        }
        ActButton("Inverser les côtés", Ic.swap, onSwap, Modifier.height(40.dp), fg = C.muted2, fontSize = 14, iconSize = 18.dp)

        // Points du set (le plus récent en haut)
        CBox(Modifier.weight(1f), horizontalPad = 12.dp) {
            Label("Points du set ${s.setIndex + 1}", Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(4.dp))
            val entries = s.currentLog().asReversed()
            if (entries.isEmpty()) {
                Text(
                    "Aucun point pour l'instant",
                    Modifier.fillMaxWidth().padding(top = 18.dp),
                    textAlign = TextAlign.Center, fontSize = 14.tsp, fontWeight = FontWeight.SemiBold, color = Color(0xFF9AA3B2),
                )
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    itemsIndexed(entries) { i, e ->
                        val isNew = i == 0
                        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(C.soft))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isNew) C.yellowBg else Color.Transparent)
                                .padding(horizontal = 4.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(9.dp).clip(CircleShape).background(C.team(e.side)))
                            Spacer(Modifier.width(8.dp))
                            val n = s.name(e.side).lowercase().replaceFirstChar { it.uppercase() }
                            Text(
                                if (e.kind == LogKind.SERVE_CHANGE) "Service → $n" else n,
                                Modifier.weight(1f),
                                fontSize = 14.tsp,
                                fontWeight = if (isNew) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = if (isNew) C.ink else C.muted2,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            if (e.kind == LogKind.POINT) {
                                val l = if (s.leftSide() == Side.A) e.scoreA else e.scoreB
                                val r = if (s.leftSide() == Side.A) e.scoreB else e.scoreA
                                Text("$l‑$r", fontFamily = Anton, fontSize = 18.tsp, color = C.ink)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CBox(modifier: Modifier = Modifier, horizontalPad: Dp = 10.dp, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(C.white)
            .border(BorderStroke(2.dp, C.line), shape)
            .padding(horizontal = horizontalPad, vertical = 8.dp),
        content = content,
    )
}

@Composable
private fun SmallPill(text: String, modifier: Modifier, dark: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier
            .clip(shape)
            .background(if (dark) C.ink else C.white)
            .border(BorderStroke(2.dp, if (dark) C.ink else C.line), shape)
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 13.tsp, fontWeight = FontWeight.ExtraBold, color = if (dark) C.white else C.ink) }
}

/** Bouton d'action de la colonne du centre (icône + texte). */
@Composable
private fun ActButton(
    text: String,
    icon: List<String>?,
    onClick: () -> Unit,
    modifier: Modifier,
    bg: Color = C.white,
    fg: Color = C.ink,
    border: Color = C.line,
    fontSize: Int = 15,
    iconSize: Dp = 20.dp,
    iconFill: Boolean = false,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .clip(shape)
            .background(bg)
            .border(BorderStroke(2.dp, border), shape)
            .clickable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Ico(icon, iconSize, fg, fill = iconFill)
            Spacer(Modifier.width(10.dp))
        }
        Text(text, fontSize = fontSize.tsp, fontWeight = FontWeight.ExtraBold, color = fg)
    }
}

// =====================================================================
// Bulles accrochées
// =====================================================================

/** Bulle blanche avec une pointe, accrochée sous (ou au-dessus) d'un élément. Toucher à côté la ferme. */
@Composable
private fun Popover(
    anchor: Rect,
    below: Boolean,
    width: Dp,
    onDismiss: () -> Unit,
    padding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    Box(
        Modifier
            .fillMaxSize()
            .background(Scrim)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screenW = maxWidth
        val ax = with(density) { anchor.center.x.toDp() }
        val left = (ax - width / 2).coerceIn(12.dp, screenW - width - 12.dp)
        var cardH by remember { mutableStateOf(0.dp) }
        val top = if (below) with(density) { anchor.bottom.toDp() } + 12.dp
        else with(density) { anchor.top.toDp() } - 12.dp - cardH
        Box(Modifier.offset(x = left, y = top).width(width)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .shadow(24.dp, RoundedCornerShape(20.dp))
                    .clip(RoundedCornerShape(20.dp))
                    .background(C.white)
                    .onGloballyPositioned { cardH = with(density) { it.size.height.toDp() } }
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .padding(padding),
                content = content,
            )
            // pointe vers l'élément
            Box(
                Modifier
                    .offset(x = ax - left - 9.dp, y = if (below) (-8).dp else cardH - 10.dp)
                    .size(18.dp)
                    .rotate(45f)
                    .background(C.white, RoundedCornerShape(3.dp)),
            )
        }
    }
}

@Composable
private fun PopButton(text: String, fg: Color, bg: Color, border: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .border(BorderStroke(2.dp, border), shape)
            .clickable(onClick = onClick)
            .padding(14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 17.tsp, fontWeight = FontWeight.ExtraBold, color = fg) }
}

/** « Afficher sur la télé » : un seul choix d'appareils, l'affichage, test et déconnexion. */
@Composable
private fun ColumnScope.CastPopoverContent(model: AppModel, onClose: () -> Unit) {
    val cast = model.cast
    LaunchedEffect(Unit) { cast?.startDiscovery() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("AFFICHER SUR LA TÉLÉ", Modifier.weight(1f).padding(start = 4.dp), fontSize = 12.tsp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.tsp, color = C.muted)
        if (cast != null) {
            Row(
                Modifier.clip(RoundedCornerShape(8.dp)).clickable { cast.rescan() }.padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Ico(Ic.refresh, 14.dp, C.muted, stroke = 2.4f)
                Spacer(Modifier.width(4.dp))
                Text("Actualiser", fontSize = 12.tsp, fontWeight = FontWeight.Bold, color = C.muted)
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
        if (cast != null) {
            val live = cast.status == CastStatus.LIVE
            // Fire TV / Google TV (app Tableau Télé)
            cast.tvs.forEach { name ->
                val on = cast.mode == CastMode.TV && cast.tvName == name
                DeviceRow("TV", name, if (on) (if (live) "Wi‑Fi local · connecté" else "Wi‑Fi local · connexion…") else "Wi‑Fi local · disponible", on, on && live) {
                    if (!on) cast.connectTv(name)
                }
            }
            // Chromecast
            cast.chromecast.devices.forEach { (name, id) ->
                val on = cast.mode == CastMode.CHROMECAST && cast.chromecast.connectedName == name
                DeviceRow("CC", name, if (on) (if (live) "Chromecast · connecté" else "Chromecast · connexion…") else "Chromecast · disponible", on, on && live) {
                    if (!on) cast.connectChromecast(id)
                }
            }
            if (cast.tvs.isEmpty() && cast.chromecast.devices.isEmpty()) {
                Text(
                    "Recherche des télés sur le Wi‑Fi…",
                    Modifier.padding(start = 4.dp, bottom = 10.dp),
                    fontSize = 13.tsp, fontWeight = FontWeight.SemiBold, color = C.muted2,
                )
            }
            // Câble HDMI
            val hdmiOn = cast.mode == CastMode.HDMI
            DeviceRow(
                "HDMI", "Câble HDMI",
                when {
                    hdmiOn && live -> "Câble · connecté"
                    cast.hdmiAvailable -> "Câble branché · disponible"
                    else -> "Aucun câble branché"
                },
                hdmiOn, hdmiOn && live, enabled = cast.hdmiAvailable || hdmiOn,
            ) { if (!hdmiOn) cast.startHdmi() }
        }
    }
    // Affichage
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.bg).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Affichage", Modifier.weight(1f), fontSize = 16.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink)
        Row(Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFFE6EAF0)).padding(3.dp)) {
            for ((label, dark) in listOf("Sombre" to true, "Clair" to false)) {
                val on = model.tvDark == dark
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (on) C.ink else Color.Transparent)
                        .clickable { model.chooseTvDark(dark) }
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                ) { Text(label, fontSize = 15.tsp, fontWeight = FontWeight.ExtraBold, color = if (on) C.white else C.muted2) }
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val shape = RoundedCornerShape(12.dp)
        Box(
            Modifier.weight(1f).clip(shape).border(BorderStroke(2.dp, C.line), shape).clickable { model.tvTest = true }.padding(12.dp),
            contentAlignment = Alignment.Center,
        ) { Text("Afficher un test", fontSize = 15.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink) }
        Box(
            Modifier
                .weight(1f)
                .clip(shape)
                .border(BorderStroke(2.dp, Color(0xFFF5C2C8)), shape)
                .clickable(enabled = cast?.mode != CastMode.NONE) { cast?.disconnect(); onClose() }
                .padding(12.dp),
            contentAlignment = Alignment.Center,
        ) { Text("Se déconnecter", fontSize = 15.tsp, fontWeight = FontWeight.ExtraBold, color = C.timeout) }
    }
    Text(
        "Aperçu sur la tablette ›",
        Modifier
            .align(Alignment.CenterHorizontally)
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClose(); model.screen = Screen.TV_PREVIEW }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        fontSize = 13.tsp, fontWeight = FontWeight.Bold, color = C.muted,
    )
    // Le test disparaît tout seul après 5 secondes.
    if (model.tvTest) LaunchedEffect(Unit) {
        delay(5000)
        model.tvTest = false
    }
}

@Composable
private fun DeviceRow(icon: String, title: String, subtitle: String, selected: Boolean, live: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.5f }
            .clip(shape)
            .background(if (selected) Color(0xFFF4FBF6) else C.white)
            .border(BorderStroke(2.dp, if (selected) C.green else C.line), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)).background(if (selected) C.green else if (enabled) C.ink else Color(0xFF8A94A6)),
            contentAlignment = Alignment.Center,
        ) { Text(icon, fontSize = 12.tsp, fontWeight = FontWeight.ExtraBold, color = C.white) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, fontSize = 13.tsp, fontWeight = FontWeight.SemiBold, color = C.muted2)
        }
        when {
            live -> Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(C.green))
                Spacer(Modifier.width(6.dp))
                Text("LIVE", fontSize = 13.tsp, fontWeight = FontWeight.ExtraBold, color = C.green)
            }
            selected -> Text("…", fontSize = 13.tsp, fontWeight = FontWeight.ExtraBold, color = C.muted2)
            enabled -> Text("Choisir", fontSize = 13.tsp, fontWeight = FontWeight.ExtraBold, color = C.blue)
        }
    }
}

/** Choisir le match (panneau sous la barre du haut). */
@Composable
private fun BoxScope.MatchPicker(model: AppModel, s: MatchState, onClose: () -> Unit, onQuick: () -> Unit) {
    val tid = s.tournamentId ?: return
    val list = model.upcoming(tid)
    Box(
        Modifier
            .fillMaxSize()
            .padding(top = 64.dp)
            .background(Scrim)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
    )
    Column(
        Modifier
            .align(Alignment.TopCenter)
            .offset(y = 70.dp)
            .width(640.dp)
            .shadow(24.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(C.white)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .padding(16.dp),
    ) {
        Text("CHOISIR LE MATCH", Modifier.padding(start = 6.dp, top = 2.dp, bottom = 10.dp), fontSize = 12.tsp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.tsp, color = C.muted)
        Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
            list.forEach { m ->
                val elsewhere = model.liveElsewhere(m)
                val selected = m.id == s.matchId
                val a = model.db.team(m.teamA)
                val b = model.db.team(m.teamB)
                val shape = RoundedCornerShape(14.dp)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .graphicsLayer { alpha = if (elsewhere) 0.45f else 1f }
                        .clip(shape)
                        .background(if (selected) Color(0xFFF4FBF6) else C.white)
                        .border(BorderStroke(2.dp, if (selected) C.green else C.soft), shape)
                        .clickable(enabled = !elsewhere) {
                            onClose()
                            if (!selected) model.loadWaiting(m)
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("#${model.db.numberOf(m)}", Modifier.width(44.dp), fontFamily = Anton, fontSize = 20.tsp, color = C.muted)
                    Text(hFormat(m.time), Modifier.width(78.dp), fontSize = 16.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink)
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        TeamMark(a?.name ?: "?", model.db.logoFile(a)?.absolutePath, false, 30.dp, 17, C.ink)
                        Text("vs", Modifier.padding(horizontal = 10.dp), fontFamily = Anton, fontSize = 17.tsp, color = Color(0xFF9AA3B2))
                        TeamMark(b?.name ?: "?", model.db.logoFile(b)?.absolutePath, false, 30.dp, 17, C.ink)
                    }
                    when {
                        selected -> Ico(Ic.check, 22.dp, C.green, stroke = 3f)
                        elsewhere -> Text("En cours · autre tablette", fontSize = 12.tsp, fontWeight = FontWeight.Bold, color = C.muted2)
                    }
                }
            }
            if (list.isEmpty()) {
                Text("Aucun match à venir dans l'horaire.", Modifier.padding(6.dp), fontSize = 15.tsp, color = C.muted2)
            }
        }
        // + Match rapide (pointillé)
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .dashedBorder(Color(0xFFC3CAD6), 14.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onQuick)
                .padding(14.dp),
            contentAlignment = Alignment.Center,
        ) { Text("+ Match rapide (choisir 2 équipes)", fontSize = 16.tsp, fontWeight = FontWeight.ExtraBold, color = C.blue) }
    }
}

// =====================================================================
// Boîtes de dialogue (style des maquettes)
// =====================================================================

@Composable
fun ModalCard(onDismiss: () -> Unit, dismissable: Boolean = true, width: Dp = 640.dp, content: @Composable ColumnScope.() -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = dismissable, dismissOnClickOutside = dismissable, usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .width(width)
                .clip(RoundedCornerShape(26.dp))
                .background(C.white)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 34.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

@Composable
fun ModalTitle(text: String) {
    Text(text, fontSize = 30.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink, textAlign = TextAlign.Center)
}

@Composable
fun ModalNote(text: String) {
    Text(text, fontSize = 16.tsp, fontWeight = FontWeight.SemiBold, color = C.muted2, textAlign = TextAlign.Center)
}

@Composable
fun ModalButtons(left: String, onLeft: () -> Unit, right: String, onRight: () -> Unit, rightBg: Color = C.ink) {
    Spacer(Modifier.height(22.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val shape = RoundedCornerShape(14.dp)
        Box(
            Modifier.weight(1f).clip(shape).border(BorderStroke(2.dp, C.line), shape).clickable(onClick = onLeft).padding(18.dp),
            contentAlignment = Alignment.Center,
        ) { Text(left, fontSize = 18.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink, textAlign = TextAlign.Center) }
        Box(
            Modifier.weight(1f).clip(shape).background(rightBg).clickable(onClick = onRight).padding(18.dp),
            contentAlignment = Alignment.Center,
        ) { Text(right, fontSize = 18.tsp, fontWeight = FontWeight.ExtraBold, color = C.white, textAlign = TextAlign.Center) }
    }
}

@Composable
private fun WinnerLine(name: String, logo: String?, text: String) {
    Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        val bmp = LogoCache.get(logo)
        if (bmp != null) {
            androidx.compose.foundation.Image(bmp, name, Modifier.size(52.dp), contentScale = ContentScale.Fit)
            Spacer(Modifier.width(14.dp))
        }
        Text(text, fontSize = 20.tsp, fontWeight = FontWeight.Bold, color = Color(0xFF3B4456))
    }
}

@Composable
private fun ServerDialog(s: MatchState, onChoose: (Side) -> Unit, onUndo: () -> Unit) {
    ModalCard(onDismiss = {}, dismissable = false) {
        ModalTitle("Set ${s.setIndex + 1} : qui sert en premier ?")
        Spacer(Modifier.height(8.dp))
        ModalNote("Le ballon passera ensuite tout seul à l'équipe qui gagne l'échange.")
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            listOf(s.leftSide(), s.rightSide()).forEach { side ->
                val shape = RoundedCornerShape(18.dp)
                Row(
                    Modifier
                        .weight(1f)
                        .height(110.dp)
                        .clip(shape)
                        .background(C.teamBg(side))
                        .border(BorderStroke(2.dp, C.teamBorder(side)), shape)
                        .clickable { onChoose(side) },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Ball(34.dp)
                    Spacer(Modifier.width(10.dp))
                    TeamMark(s.name(side), s.logo(side), s.logoOnly(side), 36.dp, 22, C.team(side))
                }
            }
        }
        Row(
            Modifier.padding(top = 14.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onUndo).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Ico(Ic.undo, 16.dp, C.muted2)
            Spacer(Modifier.width(6.dp))
            Text("Annuler", fontSize = 15.tsp, fontWeight = FontWeight.Bold, color = C.muted2)
        }
    }
}

@Composable
private fun EndSetDialog(s: MatchState, onCancel: () -> Unit, onConfirm: (swap: Boolean) -> Unit) {
    val winner = s.leader()
    var swap by remember { mutableStateOf(true) }
    ModalCard(onDismiss = onCancel) {
        if (winner == null) {
            ModalTitle("Égalité ${s.current.a} – ${s.current.b}")
            Spacer(Modifier.height(10.dp))
            ModalNote("On ne peut pas terminer un set à égalité. Continue de marquer les points.")
            Spacer(Modifier.height(22.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.ink).clickable(onClick = onCancel).padding(18.dp),
                contentAlignment = Alignment.Center,
            ) { Text("OK", fontSize = 18.tsp, fontWeight = FontWeight.ExtraBold, color = C.white) }
            return@ModalCard
        }
        val l = s.current.score(s.leftSide())
        val r = s.current.score(s.rightSide())
        if (s.isLastSet) {
            val wonL = s.setsWon(s.leftSide()) + if (winner == s.leftSide()) 1 else 0
            val wonR = s.setsWon(s.rightSide()) + if (winner == s.rightSide()) 1 else 0
            ModalTitle("Terminer le match ?")
            Text("$wonL – $wonR", Modifier.padding(top = 10.dp), fontFamily = Anton, fontSize = 96.tsp, lineHeight = 100.tsp, color = C.ink)
            val detail = s.sets.mapIndexed { i, x ->
                val a = if (i == s.setIndex) l else x.score(s.leftSide())
                val b = if (i == s.setIndex) r else x.score(s.rightSide())
                "$a‑$b"
            }.joinToString(" · ")
            Text(detail, fontSize = 16.tsp, fontWeight = FontWeight.SemiBold, color = C.muted2)
            ModalButtons("Continuer le set", onCancel, "Terminer le match", { onConfirm(false) }, rightBg = C.green)
            Text(
                if (s.tournamentId != null) "Le résultat est enregistré et le prochain match passe en attente." else "Le résultat reste affiché sur la télé.",
                Modifier.padding(top = 12.dp),
                fontSize = 14.tsp, fontWeight = FontWeight.SemiBold, color = C.muted,
            )
        } else {
            ModalTitle("Terminer le set ${s.setIndex + 1} ?")
            WinnerLine(s.name(winner), s.logo(winner), "${s.name(winner).lowercase().replaceFirstChar { it.uppercase() }} gagne le set")
            Text("$l – $r", Modifier.padding(top = 4.dp), fontFamily = Anton, fontSize = 96.tsp, lineHeight = 100.tsp, color = C.ink)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(C.bg)
                    .clickable { swap = !swap }
                    .padding(14.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (swap) C.ink else C.white)
                        .border(BorderStroke(2.dp, if (swap) C.ink else C.line), RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center,
                ) { if (swap) Ico(Ic.check, 18.dp, C.white, stroke = 3f) }
                Spacer(Modifier.width(12.dp))
                Text("Inverser les côtés pour le set ${s.setIndex + 2}", fontSize = 18.tsp, fontWeight = FontWeight.Bold, color = C.ink)
            }
            ModalButtons("Continuer le set", onCancel, "Terminer le set", { onConfirm(swap) })
        }
    }
}

/** Choisir 2 équipes du tournoi à la main. */
@Composable
private fun QuickMatchDialog(model: AppModel, tournamentId: String?, onClose: () -> Unit) {
    val t = model.db.tournament(tournamentId) ?: return
    val teams = t.teamIds.mapNotNull { model.db.team(it) }.filter { !it.deleted }
    var first by remember { mutableStateOf<String?>(null) }
    ModalCard(onDismiss = onClose) {
        ModalTitle("Match rapide")
        Spacer(Modifier.height(8.dp))
        ModalNote(if (first == null) "Touche la première équipe." else "Touche la deuxième équipe.")
        Spacer(Modifier.height(16.dp))
        Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            teams.forEach { team ->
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
                ) { TeamMark(team.name, model.db.logoFile(team)?.absolutePath, team.logoOnly, 34.dp, 18, C.ink) }
            }
        }
        Spacer(Modifier.height(16.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(BorderStroke(2.dp, C.line), RoundedCornerShape(14.dp)).clickable(onClick = onClose).padding(16.dp),
            contentAlignment = Alignment.Center,
        ) { Text("Annuler", fontSize = 17.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink) }
    }
}

/** Bordure en pointillé. */
fun Modifier.dashedBorder(color: Color, radius: Dp, width: Dp = 2.dp): Modifier = this.drawBehind {
    val w = width.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(w / 2, w / 2),
        size = Size(size.width - w, size.height - w),
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(width = w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))),
    )
}
