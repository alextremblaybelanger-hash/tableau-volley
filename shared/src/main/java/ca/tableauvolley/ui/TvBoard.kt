package ca.tableauvolley.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ca.tableauvolley.model.MatchState
import ca.tableauvolley.model.Phase
import ca.tableauvolley.model.SetState
import ca.tableauvolley.model.Side

/** Couleurs du tableau télé, sombre ou clair. */
private class TvColors(dark: Boolean) {
    val bg = if (dark) Color(0xFF0B0F17) else Color.White
    val fg = if (dark) Color.White else Color(0xFF0B0F17)
    val muted = if (dark) Color(0xFF7F8AA0) else Color(0xFF5B6679)
    val gold = if (dark) Color(0xFFFFD23F) else Color(0xFFC99700)
    val usedLight = if (dark) Color(0xFF3A4558) else Color(0xFFC3CAD6)
    val chipCard = if (dark) Color.White else Color(0xFF0B0F17)
    val chipText = if (dark) Color(0xFF0B0F17) else Color.White
    val veil = if (dark) Color(0xFF0B0F17).copy(alpha = 0.55f) else Color.White.copy(alpha = 0.62f)
}

private const val SET_END_SHOW_MS = 10_000L

/**
 * Le tableau télé, dessiné sur une surface de 1920 × 1080 puis mis à l'échelle de l'écran.
 * Le même dessin servira pour le câble HDMI et pour le Fire TV.
 */
@Composable
fun TvBoard(s: MatchState, dark: Boolean, now: Long, modifier: Modifier = Modifier) {
    val c = TvColors(dark)
    BoxWithConstraints(modifier.fillMaxSize().background(c.bg), contentAlignment = Alignment.Center) {
        val k = minOf(maxWidth.value / 1920f, maxHeight.value / 1080f)
        Box(
            Modifier
                .requiredSize(1920.dp, 1080.dp)
                .graphicsLayer { scaleX = k; scaleY = k },
        ) {
            val setEnding = s.lastSetEndAt != 0L && now - s.lastSetEndAt < SET_END_SHOW_MS && s.phase != Phase.MATCH_OVER

            // 0 = tableau, 1 = fin du set, 2 = fin du match
            val view = when {
                s.phase == Phase.MATCH_OVER -> 2
                setEnding -> 1
                else -> 0
            }
            // Dernier tableau affiché : il reste figé pendant qu'il s'efface (les pointages glissent ensuite).
            val frozen = remember { mutableStateOf(s) }
            if (view == 0) frozen.value = s
            val shown = if (view == 0) s else frozen.value

            AnimatedVisibility(
                visible = view == 1,
                enter = fadeIn(tween(1)),
                exit = fadeOut(tween(500)),
            ) { SetOver(s, frozen.value, c) }
            AnimatedVisibility(
                visible = view == 2,
                enter = fadeIn(tween(1)),
                exit = fadeOut(tween(500)),
            ) { MatchOver(s, frozen.value, c) }
            AnimatedVisibility(
                visible = view == 0,
                enter = fadeIn(tween(500)) + scaleIn(tween(500), initialScale = 0.97f),
                exit = fadeOut(tween(500)),
            ) {
                Box(Modifier.fillMaxSize()) {
                    BoardWithWaiting(shown, c, now)
                }
            }

            // Temps d'arrêt : voile + contenu qui grossit en entrant et rapetisse en sortant.
            val toSide = s.timeoutSide
            val lastName = remember { mutableStateOf("") }
            val lastSide = remember { mutableStateOf(Side.A) }
            if (toSide != null) {
                lastName.value = s.name(toSide)
                lastSide.value = toSide
            }
            AnimatedVisibility(
                visible = toSide != null,
                enter = fadeIn(tween(350)),
                exit = fadeOut(tween(350)),
            ) {
                Box(Modifier.fillMaxSize().background(c.veil))
            }
            AnimatedVisibility(
                visible = toSide != null,
                modifier = Modifier.align(Alignment.Center),
                enter = fadeIn(tween(350)) + scaleIn(tween(450), initialScale = 0.6f),
                exit = fadeOut(tween(300)) + scaleOut(tween(300), targetScale = 0.6f),
            ) {
                // Garde le dernier nom pendant l'animation de sortie.
                val name = lastName.value
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("TEMPS D'ARRÊT", fontFamily = Anton, fontSize = 96.tsp, letterSpacing = 10.tsp, color = c.gold)
                    val side = toSide ?: lastSide.value
                    TeamMark(name, s.logo(side), s.logoOnly(side), logoHeight = 110.dp, fontSize = 76, color = c.fg)
                    Text(
                        formatCountdown(s.timeoutRemainingMs(now)),
                        fontFamily = Anton,
                        fontSize = 360.tsp,
                        color = c.fg,
                    )
                }
            }
        }
    }
}

/** Le tableau pendant le match. */
@Composable
private fun Board(s: MatchState, c: TvColors, now: Long, hideBall: Boolean) {
    Box(Modifier.fillMaxSize()) {
        // Haut : SET n + chrono
        Column(
            Modifier.align(Alignment.TopCenter).padding(top = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (s.phase == Phase.WAITING && s.matchLabel.isNotEmpty()) {
                Text(s.matchLabel, fontFamily = Anton, fontSize = 60.tsp, letterSpacing = 6.tsp, color = c.fg)
            } else Row {
                Text("SET ", fontFamily = Anton, fontSize = 72.tsp, letterSpacing = 6.tsp, color = c.fg)
                Text("${s.setIndex + 1}", fontFamily = Anton, fontSize = 72.tsp, color = c.gold)
            }
            Text(formatClock(s.elapsedMs(now)), fontFamily = Anton, fontSize = 40.tsp, letterSpacing = 3.tsp, color = c.muted)
        }

        TeamBlock(s, c, s.leftSide(), Modifier.offset(x = 40.dp, y = 112.dp))
        TeamBlock(s, c, s.rightSide(), Modifier.offset(x = 1120.dp, y = 112.dp))

        // Ballon collé à l'équipe au service
        val server = s.serving
        if (server != null && s.phase == Phase.PLAYING && !hideBall) {
            val x = if (server == s.leftSide()) 740.dp else 1040.dp
            Ball(140.dp, Modifier.offset(x = x, y = 470.dp))
        }

        // Sous chaque pointage : sets gagnés + temps d'arrêt
        MetaBlock(s, c, s.leftSide(), Modifier.offset(x = 40.dp, y = 910.dp))
        MetaBlock(s, c, s.rightSide(), Modifier.offset(x = 1120.dp, y = 910.dp))

        // Bas : sets terminés seulement
        val done = s.sets.withIndex().filter { it.value.winner != null }
        if (done.isNotEmpty()) {
            Row(
                Modifier.align(Alignment.TopCenter).offset(y = 905.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                done.forEach { (i, set) -> TvSetChip(i + 1, set, s, c, height = 88) }
            }
        }
    }
}

@Composable
private fun TeamBlock(s: MatchState, c: TvColors, side: Side, modifier: Modifier) {
    Column(modifier.width(760.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        TeamMark(
            s.name(side), s.logo(side), s.logoOnly(side),
            logoHeight = 84.dp, fontSize = 64, color = c.fg,
            modifier = Modifier.height(126.dp),
        )
        Text(
            "${s.current.score(side)}",
            Modifier.graphicsLayer {
                scaleY = 1.2f
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
            },
            fontFamily = Anton,
            fontSize = 560.tsp,
            lineHeight = 560.tsp,
            color = c.fg,
        )
    }
}

@Composable
private fun MetaBlock(s: MatchState, c: TvColors, side: Side, modifier: Modifier) {
    Row(
        modifier.width(760.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("SETS", fontSize = 24.tsp, fontWeight = FontWeight.ExtraBold, letterSpacing = 4.tsp, color = c.muted)
        Spacer(Modifier.width(16.dp))
        Box(
            Modifier
                .size(76.dp)
                .border(BorderStroke(4.dp, c.fg), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text("${s.setsWon(side)}", fontFamily = Anton, fontSize = 52.tsp, color = c.fg)
        }
        Spacer(Modifier.width(50.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            val left = s.timeoutsLeft(side)
            repeat(s.rules.timeoutsPerSet) { i ->
                if (i < left) {
                    Box(Modifier.size(24.dp).clip(RoundedCornerShape(12.dp)).background(c.fg))
                } else {
                    Box(Modifier.size(24.dp).border(BorderStroke(4.dp, c.usedLight), RoundedCornerShape(12.dp)))
                }
            }
        }
    }
}

/** Parallélogramme : numéro du set en jaune, gagnant, pointage — même angle et même hauteur des deux côtés. */
@Composable
private fun TvSetChip(number: Int, set: SetState, s: MatchState, c: TvColors, height: Int, scoreSize: Int = 48, left: Side = s.leftSide()) {
    val winner = set.winner ?: return
    val l = set.score(left)
    val r = set.score(left.other())
    val slantDp = height * 0.24f
    val slantPx = with(LocalDensity.current) { slantDp.dp.toPx() }
    Row(Modifier.height(height.dp)) {
        Box(
            Modifier.width((height * 0.95f).dp).fillMaxHeight().clip(parallelogram(slantPx)).background(Color(0xFFFFD23F)),
            contentAlignment = Alignment.Center,
        ) { Text("$number", fontFamily = Anton, fontSize = (height * 0.38f).tsp, color = Color(0xFF0B0F17)) }
        Row(
            Modifier
                .offset(x = (-slantDp + 4f).dp)
                .fillMaxHeight()
                .clip(parallelogram(slantPx))
                .background(c.chipCard)
                .padding(horizontal = (slantDp + 18f).dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TeamMark(
                s.name(winner), s.logo(winner), logoOnly = true,
                logoHeight = (height * 0.36f).dp, fontSize = (height * 0.3f).toInt(), color = c.chipText,
            )
            Spacer(Modifier.width(18.dp))
            Text("$l – $r", fontFamily = Anton, fontSize = scoreSize.tsp, color = c.chipText)
        }
    }
}

/** Le tableau, avec le voile du mode attente par-dessus. */
@Composable
private fun BoardWithWaiting(s: MatchState, c: TvColors, now: Long) {
    val waiting = s.phase == Phase.WAITING
    Board(s, c, now, hideBall = s.timeoutSide != null)
    // Mode attente : tableau assombri à moitié.
                    if (waiting || s.phase == Phase.CHOOSE_SERVER) {
                        Box(Modifier.fillMaxSize().background(c.veil), contentAlignment = Alignment.Center) {
                            if (waiting && s.hasCountdown) {
                                val left = s.countdownMs(now)
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        if (left > 0) "DÉBUT DANS" else "LE MATCH VA COMMENCER",
                                        fontFamily = Anton, fontSize = 96.tsp, letterSpacing = 10.tsp, color = c.gold,
                                    )
                                    if (left > 0) Text(formatCountdown(left), fontFamily = Anton, fontSize = 320.tsp, lineHeight = 330.tsp, color = c.fg)
                                }
                            } else {
                                Text(
                                    if (waiting) "EN ATTENTE DU DÉBUT" else "LE MATCH VA COMMENCER",
                                    fontFamily = Anton, fontSize = 110.tsp, letterSpacing = 10.tsp, color = c.gold,
                                )
                            }
                        }
                    }
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

/** Un pointage qui glisse de sa place sur le tableau vers sa place finale. */
@Composable
private fun GlideScore(
    text: String, c: TvColors, p: Float,
    fromX: Float, toX: Float, fromY: Float, toY: Float, fromSize: Float, toSize: Float, fromScaleY: Float,
    alpha: Float = 1f,
) {
    val size = lerp(fromSize, toSize, p)
    Box(Modifier.offset(x = (lerp(fromX, toX, p) - 350f).dp, y = lerp(fromY, toY, p).dp).width(700.dp)) {
        Text(
            text,
            Modifier.fillMaxWidth().graphicsLayer {
                scaleY = lerp(fromScaleY, 1f, p)
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                this.alpha = alpha
            },
            textAlign = TextAlign.Center,
            fontFamily = Anton, fontSize = size.tsp, lineHeight = size.tsp, color = c.fg,
        )
    }
}

/** Animation de 0 à 1 qui démarre après [delayMs]. */
@Composable
private fun progress(durationMs: Int, delayMs: Long = 0L, start: Float = 0f): Float {
    val a = remember { Animatable(start) }
    LaunchedEffect(Unit) {
        if (delayMs > 0) kotlinx.coroutines.delay(delayMs)
        a.animateTo(1f, tween(durationMs, easing = FastOutSlowInEasing))
    }
    return a.value
}

// Place des pointages sur le tableau (centres) et à l'écran de fin.
private const val FROM_L = 420f
private const val FROM_R = 1500f
private const val FROM_Y = 238f
private const val END_L = 640f
private const val END_R = 1280f

/** Fin du set : les pointages glissent au centre, puis « FIN DU SET n » et le gagnant apparaissent. */
@Composable
private fun SetOver(s: MatchState, prev: MatchState, c: TvColors) {
    val i = s.setIndex - 1
    val set = s.sets.getOrNull(i) ?: return
    val winner = set.winner ?: return
    val fromBoard = prev.lastSetEndAt != s.lastSetEndAt
    val left = prev.leftSide()
    val p = progress(900, start = if (fromBoard) 0f else 1f)
    val t = progress(600, delayMs = if (fromBoard) 800L else 0L)
    val t2 = progress(600, delayMs = if (fromBoard) 1100L else 0L)
    Box(Modifier.fillMaxSize().background(c.bg)) {
        Text(
            "FIN DU SET ${i + 1}",
            Modifier.fillMaxWidth().offset(y = 110.dp).graphicsLayer { alpha = t },
            textAlign = TextAlign.Center,
            fontFamily = Anton, fontSize = 110.tsp, letterSpacing = 14.tsp, color = c.gold,
        )
        Box(Modifier.fillMaxWidth().offset(y = 250.dp).graphicsLayer { alpha = t2 }, contentAlignment = Alignment.TopCenter) {
            TeamMark(s.name(winner), s.logo(winner), s.logoOnly(winner), logoHeight = 110.dp, fontSize = 84, color = c.fg)
        }
        Text(
            "–",
            Modifier.offset(x = 910.dp, y = 420.dp).width(100.dp).graphicsLayer { alpha = t },
            textAlign = TextAlign.Center,
            fontFamily = Anton, fontSize = 300.tsp, lineHeight = 300.tsp, color = c.muted,
        )
        GlideScore("${set.score(left)}", c, p, FROM_L, END_L, FROM_Y, 380f, 560f, 380f, 1.2f)
        GlideScore("${set.score(left.other())}", c, p, FROM_R, END_R, FROM_Y, 380f, 560f, 380f, 1.2f)
    }
}

/** Fin du match : même glissement, puis « FIN DU MATCH », les sets gagnés et les 3 sets. Personne n'est couronné. */
@Composable
private fun MatchOver(s: MatchState, prev: MatchState, c: TvColors) {
    val fromBoard = prev.phase != Phase.MATCH_OVER
    val left = if (fromBoard) prev.leftSide() else s.leftSide()
    val right = left.other()
    val last = prev.sets.getOrNull(prev.setIndex) ?: SetState()
    val p = progress(900, start = if (fromBoard) 0f else 1f)
    val t = progress(600, delayMs = if (fromBoard) 800L else 0L)
    val t2 = progress(600, delayMs = if (fromBoard) 1100L else 0L)
    val swap = progress(500, delayMs = if (fromBoard) 1400L else 0L) // les points laissent la place aux sets gagnés
    Box(Modifier.fillMaxSize().background(c.bg)) {
        Text(
            "FIN DU MATCH",
            Modifier.fillMaxWidth().offset(y = 100.dp).graphicsLayer { alpha = t },
            textAlign = TextAlign.Center,
            fontFamily = Anton, fontSize = 110.tsp, letterSpacing = 16.tsp, color = c.gold,
        )
        for ((side, x) in listOf(left to END_L, right to END_R)) {
            Box(Modifier.offset(x = (x - 350f).dp, y = 260.dp).width(700.dp).graphicsLayer { alpha = t2 }, contentAlignment = Alignment.TopCenter) {
                TeamMark(s.name(side), s.logo(side), s.logoOnly(side), logoHeight = 110.dp, fontSize = 72, color = c.fg)
            }
            Text(
                "${s.setsWon(side)}",
                Modifier.offset(x = (x - 350f).dp, y = 400.dp).width(700.dp).graphicsLayer { alpha = swap },
                textAlign = TextAlign.Center,
                fontFamily = Anton, fontSize = 300.tsp, lineHeight = 300.tsp, color = c.fg,
            )
        }
        Text(
            "–",
            Modifier.offset(x = 910.dp, y = 420.dp).width(100.dp).graphicsLayer { alpha = t },
            textAlign = TextAlign.Center,
            fontFamily = Anton, fontSize = 200.tsp, color = c.muted,
        )
        if (fromBoard) {
            GlideScore("${last.score(left)}", c, p, FROM_L, END_L, FROM_Y, 400f, 560f, 300f, 1.2f, alpha = 1f - swap)
            GlideScore("${last.score(right)}", c, p, FROM_R, END_R, FROM_Y, 400f, 560f, 300f, 1.2f, alpha = 1f - swap)
        }
        Row(
            Modifier.align(Alignment.TopCenter).offset(y = 820.dp).graphicsLayer { alpha = swap },
            horizontalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            s.sets.withIndex().filter { it.value.winner != null }.forEach { (i, set) ->
                TvSetChip(i + 1, set, s, c, height = 96, scoreSize = 52, left = left)
            }
        }
    }
}
