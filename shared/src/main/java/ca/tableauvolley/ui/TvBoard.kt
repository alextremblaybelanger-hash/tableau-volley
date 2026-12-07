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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.State
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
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

/** Fin du set : tout s'efface à 10 s, le nouveau tableau apparaît, fini à 11,2 s. */
private const val SET_END_OUT_S = 10f
private const val SET_END_TOTAL_MS = 11_200L

/** Courbe des maquettes validées (ease-in-out cubique), bornée entre 0 et 1. */
private fun ease(x: Float): Float = when {
    x <= 0f -> 0f
    x >= 1f -> 1f
    x < 0.5f -> 4f * x * x * x
    else -> 1f - ((-2f * x + 2f).let { it * it * it }) / 2f
}

/** Horloge qui avance à chaque image (60 i/s) seulement pendant une animation. */
@Composable
private fun rememberFrameClock(active: Boolean): State<Long> {
    val st = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active) {
        if (active) while (true) withFrameMillis { st.longValue = System.currentTimeMillis() }
    }
    return st
}

/**
 * Le tableau télé, dessiné sur une surface de 1920 × 1080 puis mis à l'échelle de l'écran.
 * Le même dessin sert pour le câble HDMI, le Fire TV et l'aperçu.
 * Les transitions ne bougent que des couches (position, échelle, opacité) : elles restent fluides.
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
            val setEnding = s.phase != Phase.MATCH_OVER && s.lastSetEndAt != 0L && now - s.lastSetEndAt < SET_END_TOTAL_MS
            // 0 = tableau, 1 = fin du set, 2 = fin du match
            val view = when {
                s.phase == Phase.MATCH_OVER -> 2
                setEnding -> 1
                else -> 0
            }
            // Dernier tableau affiché avant la fin : il s'efface pendant que les pointages glissent.
            val frozen = remember { mutableStateOf(s) }
            if (view == 0) frozen.value = s
            val endAt = if (view == 2) s.endedAt.takeIf { it != 0L } ?: s.lastSetEndAt else s.lastSetEndAt
            // Écart entre l'horloge de la tablette et celle de cet écran.
            val skew = now - System.currentTimeMillis()
            val clock = rememberFrameClock(view != 0)
            val t: () -> Float = { (clock.value + skew - endAt) / 1000f }

            when (view) {
                0 -> BoardWithWaiting(s, c, now)
                1 -> SetOverAnim(s, frozen.value, c, now, t)
                else -> MatchOverAnim(s, frozen.value, c, now, t)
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
private fun Board(s: MatchState, c: TvColors, now: Long, hideBall: Boolean, hideScores: Boolean = false) {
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
        if (!hideScores) {
            ScoreBox("${s.current.score(s.leftSide())}", SCORE_L, c)
            ScoreBox("${s.current.score(s.rightSide())}", SCORE_R, c)
        }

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
    Box(modifier.width(760.dp).height(126.dp), contentAlignment = Alignment.Center) {
        TeamMark(s.name(side), s.logo(side), s.logoOnly(side), logoHeight = 84.dp, fontSize = 64, color = c.fg)
    }
}

// Centre des pointages sur le tableau.
private const val SCORE_L = 420f
private const val SCORE_R = 1500f
private const val SCORE_TOP = 238f

/** Gros pointage : boîte fixe (le centre sert d'origine aux animations). */
@Composable
private fun ScoreBox(text: String, cx: Float, c: TvColors, modifier: Modifier = Modifier) {
    Box(
        Modifier.offset(x = (cx - 380f).dp, y = SCORE_TOP.dp).size(760.dp, 672.dp).then(modifier),
        contentAlignment = Alignment.TopCenter,
    ) {
        Text(
            text,
            Modifier.graphicsLayer {
                scaleY = 1.2f
                transformOrigin = TransformOrigin(0.5f, 0f)
            },
            fontFamily = Anton,
            fontSize = 560.tsp,
            lineHeight = 560.tsp,
            color = c.fg,
            maxLines = 1,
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
private fun TvSetChip(number: Int, set: SetState, s: MatchState, c: TvColors, height: Int, scoreSize: Int = 48, left: Side = s.leftSide(), logoK: Float = 0.36f) {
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
                logoHeight = (height * logoK).dp, fontSize = (height * 0.3f).toInt(), color = c.chipText,
            )
            Spacer(Modifier.width(16.dp))
            Text("$l – $r", fontFamily = Anton, fontSize = scoreSize.tsp, color = c.chipText)
        }
    }
}

/** Le tableau, avec le voile du mode attente par-dessus (pas pendant « Qui sert en premier ? »). */
@Composable
private fun BoardWithWaiting(s: MatchState, c: TvColors, now: Long) {
    Board(s, c, now, hideBall = s.timeoutSide != null)
    if (s.phase == Phase.WAITING) {
        Box(Modifier.fillMaxSize().background(c.veil), contentAlignment = Alignment.Center) {
            if (s.hasCountdown) {
                val left = s.countdownMs(now)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (left > 0) "DÉBUT DANS" else "LE MATCH VA COMMENCER",
                        fontFamily = Anton, fontSize = 96.tsp, letterSpacing = 10.tsp, color = c.gold,
                    )
                    if (left > 0) Text(formatCountdown(left), fontFamily = Anton, fontSize = 320.tsp, lineHeight = 330.tsp, color = c.fg)
                }
            } else {
                Text("EN ATTENTE DU DÉBUT", fontFamily = Anton, fontSize = 110.tsp, letterSpacing = 10.tsp, color = c.gold)
            }
        }
    }
}

/**
 * Fin du set (option B validée) : le tableau s'efface, les deux pointages glissent vers le centre
 * en rapetissant, le tiret apparaît, puis « FIN DU SET n » et le gagnant grossissent en haut.
 * À 10 s tout s'efface et le nouveau tableau apparaît.
 */
@Composable
private fun SetOverAnim(s: MatchState, prev: MatchState, c: TvColors, now: Long, t: () -> Float) {
    val i = s.setIndex - 1
    val set = s.sets.getOrNull(i)
    val winner = set?.winner
    if (set == null || winner == null) {
        BoardWithWaiting(s, c, now)
        return
    }
    val left = prev.leftSide()
    val u = LocalDensity.current.density
    fun out(tt: Float) = 1f - ease((tt - SET_END_OUT_S) / 0.6f)
    Box(Modifier.fillMaxSize()) {
        // Tableau sans les pointages, qui s'efface.
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - ease((t() - 0.6f) / 0.8f) }) {
            Board(prev, c, now, hideBall = false, hideScores = true)
        }
        // Pointages qui glissent.
        for ((side, cx, dir) in listOf(Triple(left, SCORE_L, 1f), Triple(left.other(), SCORE_R, -1f))) {
            ScoreBox("${set.score(side)}", cx, c, Modifier.graphicsLayer {
                val tt = t()
                val m = ease((tt - 0.8f) / 1.0f)
                val sc = 1f - 0.45f * m
                translationX = dir * 300f * m * u
                translationY = 190f * m * u
                scaleX = sc
                scaleY = sc
                alpha = out(tt)
            })
        }
        Text(
            "–",
            Modifier.fillMaxWidth().offset(y = (560f + SCORE_TOP - 202f).dp).graphicsLayer {
                val tt = t()
                alpha = ease((tt - 1.5f) / 0.4f) * out(tt)
            },
            textAlign = TextAlign.Center,
            fontFamily = Anton, fontSize = 240.tsp, lineHeight = 240.tsp, color = c.fg,
        )
        // FIN DU SET n + gagnant
        Column(
            Modifier.fillMaxWidth().offset(y = 120.dp).graphicsLayer {
                val tt = t()
                val q = ease((tt - 1.7f) / 0.7f)
                alpha = q * out(tt)
                scaleX = 0.6f + 0.4f * q
                scaleY = 0.6f + 0.4f * q
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("FIN DU SET ${i + 1}", fontFamily = Anton, fontSize = 100.tsp, letterSpacing = 14.tsp, color = c.gold)
            Spacer(Modifier.height(14.dp))
            WinnerRow(s, winner, c)
        }
        // Nouveau tableau qui apparaît.
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = ease((t() - SET_END_OUT_S - 0.4f) / 0.8f) }.background(c.bg)) {
            BoardWithWaiting(s, c, now)
        }
    }
}

/** Logo de 150 et nom en 96, côte à côte. */
@Composable
private fun WinnerRow(s: MatchState, side: Side, c: TvColors) {
    val bmp = ca.tableauvolley.data.LogoCache.get(s.logo(side))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(40.dp)) {
        if (bmp != null) {
            val ratio = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1)).coerceIn(0.3f, 3f)
            val h = if (s.logoOnly(side)) 190.dp else 150.dp
            Image(bmp, s.name(side), Modifier.height(h).width(h * ratio), contentScale = ContentScale.Fit)
        }
        if (bmp == null || !s.logoOnly(side)) {
            Text(s.name(side), fontSize = 96.tsp, fontWeight = FontWeight.ExtraBold, letterSpacing = 3.tsp, color = c.fg, maxLines = 1)
        }
    }
}

/** Logo de 200 au-dessus du nom en 70 (fin du match). */
@Composable
private fun TeamColumn(s: MatchState, side: Side, c: TvColors) {
    val bmp = ca.tableauvolley.data.LogoCache.get(s.logo(side))
    Column(Modifier.width(420.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        if (bmp != null) {
            val ratio = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1)).coerceIn(0.3f, 2.1f)
            val h = if (s.logoOnly(side)) 240.dp else 200.dp
            Image(bmp, s.name(side), Modifier.height(h).width(h * ratio), contentScale = ContentScale.Fit)
        }
        if (bmp == null || !s.logoOnly(side)) {
            Text(
                s.name(side), fontSize = 70.tsp, fontWeight = FontWeight.ExtraBold, letterSpacing = 3.tsp, color = c.fg,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Fin du match (validée) : même départ que la fin du set, puis les pointages filent vers le bas
 * en disparaissant et le résultat apparaît : FIN DU MATCH, les deux équipes, 2 – 1, les 3 sets.
 * Personne n'est couronné.
 */
@Composable
private fun MatchOverAnim(s: MatchState, prev: MatchState, c: TvColors, now: Long, t: () -> Float) {
    val left = s.leftSide()
    val right = left.other()
    val last = s.sets.getOrNull(s.setIndex) ?: SetState()
    val u = LocalDensity.current.density
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - ease((t() - 0.6f) / 0.8f) }) {
            Board(prev, c, now, hideBall = false, hideScores = true)
        }
        for ((side, cx, isLeft) in listOf(Triple(left, SCORE_L, true), Triple(right, SCORE_R, false))) {
            ScoreBox("${last.score(side)}", cx, c, Modifier.graphicsLayer {
                val tt = t()
                val m = ease((tt - 0.8f) / 1.0f)
                val k = ease((tt - 2.6f) / 0.7f)
                val sc = (1f - 0.45f * m) * (1f - 0.8f * k)
                translationX = (if (isLeft) 300f * m + 380f * k else -300f * m - 120f * k) * u
                translationY = (190f * m + 250f * k) * u
                scaleX = sc
                scaleY = sc
                alpha = 1f - k
            })
        }
        Text(
            "–",
            Modifier.fillMaxWidth().offset(y = (560f + SCORE_TOP - 202f).dp).graphicsLayer {
                val tt = t()
                alpha = ease((tt - 1.5f) / 0.4f) * (1f - ease((tt - 2.6f) / 0.7f))
            },
            textAlign = TextAlign.Center,
            fontFamily = Anton, fontSize = 240.tsp, lineHeight = 240.tsp, color = c.fg,
        )
        // Résultat
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val q = ease((t() - 2.7f) / 0.8f)
                alpha = q
                scaleX = 0.85f + 0.15f * q
                scaleY = 0.85f + 0.15f * q
            },
        ) {
            Text(
                "FIN DU MATCH",
                Modifier.fillMaxWidth().offset(y = 110.dp),
                textAlign = TextAlign.Center,
                fontFamily = Anton, fontSize = 110.tsp, letterSpacing = 16.tsp, color = c.gold,
            )
            Row(
                Modifier.fillMaxWidth().offset(y = 330.dp),
                horizontalArrangement = Arrangement.spacedBy(70.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TeamColumn(s, left, c)
                Text("${s.setsWon(left)} – ${s.setsWon(right)}", fontFamily = Anton, fontSize = 300.tsp, lineHeight = 300.tsp, color = c.fg)
                TeamColumn(s, right, c)
            }
            Row(
                Modifier.align(Alignment.TopCenter).offset(y = 800.dp),
                horizontalArrangement = Arrangement.spacedBy(26.dp),
            ) {
                s.sets.withIndex().filter { it.value.winner != null }.forEach { (i, set) ->
                    TvSetChip(i + 1, set, s, c, height = 96, scoreSize = 56, left = left, logoK = 0.6f)
                }
            }
        }
    }
}
