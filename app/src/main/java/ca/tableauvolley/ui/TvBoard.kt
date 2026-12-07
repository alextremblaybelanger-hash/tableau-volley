package ca.tableauvolley.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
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
import ca.tableauvolley.AppModel
import ca.tableauvolley.Screen
import ca.tableauvolley.model.MatchState
import ca.tableauvolley.model.Phase
import ca.tableauvolley.model.SetState
import ca.tableauvolley.model.Side
import ca.tableauvolley.rememberNow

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
            val waiting = s.phase == Phase.WAITING

            when {
                s.phase == Phase.MATCH_OVER -> MatchOver(s, c)
                setEnding -> SetOver(s, c)
                else -> {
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

/** Parallélogramme : numéro du set en jaune, gagnant, pointage. */
@Composable
private fun TvSetChip(number: Int, set: SetState, s: MatchState, c: TvColors, height: Int, scoreSize: Int = 48) {
    val winner = set.winner ?: return
    val l = set.score(s.leftSide())
    val r = set.score(s.rightSide())
    val slant = height * 0.25f
    Row(Modifier.height(height.dp)) {
        Box(
            Modifier.width((height * 0.8f).dp).fillMaxHeight().clip(parallelogram(slant * 2.6f)).background(Color(0xFFFFD23F)),
            contentAlignment = Alignment.Center,
        ) { Text("$number", fontFamily = Anton, fontSize = (height * 0.36f).tsp, color = Color(0xFF0B0F17)) }
        Row(
            Modifier
                .offset(x = (-6).dp)
                .fillMaxHeight()
                .clip(parallelogram(slant * 2.6f))
                .background(c.chipCard)
                .padding(horizontal = 34.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TeamMark(
                s.name(winner), s.logo(winner), logoOnly = true,
                logoHeight = (height * 0.45f).dp, fontSize = (height * 0.3f).toInt(), color = c.chipText,
            )
            Spacer(Modifier.width(18.dp))
            Text("$l – $r", fontFamily = Anton, fontSize = scoreSize.tsp, color = c.chipText)
        }
    }
}

/** Fin du set : les deux pointages au centre, « FIN DU SET n » et le gagnant. */
@Composable
private fun SetOver(s: MatchState, c: TvColors) {
    val i = s.setIndex - 1
    val set = s.sets.getOrNull(i) ?: return
    val winner = set.winner ?: return
    // Les côtés viennent peut-être d'être inversés : on montre l'ordre du set terminé si possible.
    val l = set.score(s.leftSide())
    val r = set.score(s.rightSide())
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("FIN DU SET ${i + 1}", fontFamily = Anton, fontSize = 110.tsp, letterSpacing = 14.tsp, color = c.gold)
        Spacer(Modifier.height(10.dp))
        TeamMark(s.name(winner), s.logo(winner), s.logoOnly(winner), logoHeight = 110.dp, fontSize = 84, color = c.fg)
        Text("$l – $r", fontFamily = Anton, fontSize = 380.tsp, lineHeight = 400.tsp, color = c.fg)
    }
}

/** Fin du match : sets gagnés et les 3 sets, personne n'est couronné. */
@Composable
private fun MatchOver(s: MatchState, c: TvColors) {
    Box(Modifier.fillMaxSize()) {
        Text(
            "FIN DU MATCH",
            Modifier.align(Alignment.TopCenter).offset(y = 110.dp),
            fontFamily = Anton, fontSize = 110.tsp, letterSpacing = 16.tsp, color = c.gold,
        )
        Row(
            Modifier.align(Alignment.TopCenter).offset(y = 330.dp),
            horizontalArrangement = Arrangement.spacedBy(70.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.width(560.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                TeamMark(s.name(s.leftSide()), s.logo(s.leftSide()), s.logoOnly(s.leftSide()), logoHeight = 110.dp, fontSize = 72, color = c.fg)
                Text("${s.setsWon(s.leftSide())}", fontFamily = Anton, fontSize = 300.tsp, lineHeight = 300.tsp, color = c.fg)
            }
            Text("–", fontFamily = Anton, fontSize = 200.tsp, color = c.muted)
            Column(Modifier.width(560.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                TeamMark(s.name(s.rightSide()), s.logo(s.rightSide()), s.logoOnly(s.rightSide()), logoHeight = 110.dp, fontSize = 72, color = c.fg)
                Text("${s.setsWon(s.rightSide())}", fontFamily = Anton, fontSize = 300.tsp, lineHeight = 300.tsp, color = c.fg)
            }
        }
        Row(
            Modifier.align(Alignment.TopCenter).offset(y = 820.dp),
            horizontalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            s.sets.withIndex().filter { it.value.winner != null }.forEach { (i, set) ->
                TvSetChip(i + 1, set, s, c, height = 96, scoreSize = 52)
            }
        }
    }
}

/** Aperçu télé en plein écran sur la tablette. */
@Composable
fun TvPreviewScreen(model: AppModel) {
    val s = model.match
    val now = rememberNow()
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (s != null) TvBoard(s, model.tvDark, now)
        Row(
            Modifier.align(Alignment.TopStart).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PreviewButton("‹ Retour au match") { model.screen = Screen.MATCH }
            PreviewButton(if (model.tvDark) "Mode clair" else "Mode sombre") { model.chooseTvDark(!model.tvDark) }
        }
    }
}

@Composable
private fun PreviewButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0x99141A26))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(text, color = Color.White, fontSize = 16.tsp, fontWeight = FontWeight.ExtraBold)
    }
}
