package ca.tableauvolley.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Barre du haut commune : retour à gauche, titre au centre, action à droite. */
@Composable
fun TopBar(
    back: String?,
    onBack: () -> Unit,
    center: @Composable () -> Unit,
    right: @Composable RowScope.() -> Unit = {},
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(64.dp)
            .background(C.white)
            .padding(horizontal = 26.dp),
    ) {
        if (back != null) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .clip(RoundedCornerShape(12.dp))
                    .background(C.soft)
                    .clickable(onClick = onBack)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            ) {
                Text("‹ $back", fontSize = 17.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink)
            }
        }
        Box(Modifier.align(Alignment.Center)) { center() }
        Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically, content = right)
    }
    Box(Modifier.fillMaxWidth().height(2.dp).background(C.line2))
}

/** Bouton arrondi des maquettes. */
@Composable
fun Btn(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    bg: Color = C.white,
    fg: Color = C.ink,
    border: Color = C.line,
    fontSize: Int = 16,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(14.dp),
    leading: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier
            .clip(shape)
            .background(if (enabled) bg else C.soft)
            .border(BorderStroke(2.dp, if (enabled) border else C.line), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text,
            color = if (enabled) fg else Color(0xFFA0A8B6),
            fontSize = fontSize.tsp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun Label(text: String, modifier: Modifier = Modifier, color: Color = C.muted) {
    Text(
        text.uppercase(),
        modifier = modifier,
        color = color,
        fontSize = 12.tsp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 2.tsp,
    )
}

/** Boîte de dialogue blanche aux coins arrondis. */
@Composable
fun AppDialog(
    onDismiss: () -> Unit,
    dismissable: Boolean = true,
    width: Dp = 520.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = dismissable,
            dismissOnClickOutside = dismissable,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Column(
            Modifier
                .width(width)
                .clip(RoundedCornerShape(24.dp))
                .background(C.white)
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
                .padding(24.dp),
            content = content,
        )
    }
}

@Composable
fun DialogTitle(text: String) {
    Text(text, fontSize = 26.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink)
    Spacer(Modifier.height(10.dp))
}

@Composable
fun DialogText(text: String) {
    Text(text, fontSize = 16.tsp, color = C.muted2, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(18.dp))
}

/** Deux boutons en bas d'une boîte de dialogue. */
@Composable
fun DialogButtons(
    left: String,
    onLeft: () -> Unit,
    right: String,
    onRight: () -> Unit,
    rightBg: Color = C.ink,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Btn(left, onLeft, Modifier.weight(1f).height(58.dp), fontSize = 17)
        Btn(right, onRight, Modifier.weight(1f).height(58.dp), bg = rightBg, fg = C.white, border = rightBg, fontSize = 17)
    }
}

// ---------- Ballon de volleyball (noir et blanc) ----------

private val ballPaths = listOf(
    "M12 12a8 8 0 0 0 8 4",
    "M7.5 13.5a12 12 0 0 0 8.5 6.5",
    "M12 12a8 8 0 0 0 -7.464 4.928",
    "M12.951 7.353a12 12 0 0 0 -9.88 4.111",
    "M12 12a8 8 0 0 0 -.536 -8.928",
    "M15.549 15.147a12 12 0 0 0 1.38 -10.502",
)

@Composable
fun Ball(size: Dp, modifier: Modifier = Modifier) {
    val paths: List<Path> = remember { ballPaths.map { PathParser().parsePathString(it).toPath() } }
    Canvas(modifier.size(size)) {
        val k = this.size.width / 24f
        scale(k, k, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            drawCircle(Color.White, radius = 9f, center = androidx.compose.ui.geometry.Offset(12f, 12f))
            val stroke = Stroke(width = 1.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawCircle(Color(0xFF111111), radius = 9f, center = androidx.compose.ui.geometry.Offset(12f, 12f), style = stroke)
            paths.forEach { drawPath(it, Color(0xFF111111), style = stroke) }
        }
    }
}

/** Petites lumières des temps d'arrêt (pleines = restants). */
@Composable
fun TimeoutLights(left: Int, total: Int, on: Color, off: Color, size: Dp = 12.dp, gap: Dp = 8.dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
        repeat(total) { i ->
            Box(
                Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(if (i < left) on else off),
            )
        }
    }
}

/**
 * Logo et/ou nom d'une équipe.
 * Logo « avec le nom » : logo seul, plus grand. Pas de logo : le nom seul.
 */
@Composable
fun TeamMark(
    name: String,
    logoPath: String?,
    logoOnly: Boolean,
    logoHeight: Dp,
    fontSize: Int,
    color: Color,
    modifier: Modifier = Modifier,
    maxLogoRatio: Float = 3f,
) {
    val bmp = ca.tableauvolley.data.LogoCache.get(logoPath)
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (bmp != null) {
            val ratio = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1)).coerceIn(0.3f, maxLogoRatio)
            val h = if (logoOnly) logoHeight * 1.5f else logoHeight
            androidx.compose.foundation.Image(
                bitmap = bmp,
                contentDescription = name,
                modifier = Modifier.height(h).width(h * ratio),
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            )
            if (!logoOnly) Spacer(Modifier.width(logoHeight * 0.25f))
        }
        if (bmp == null || !logoOnly) {
            Text(
                name,
                fontSize = fontSize.tsp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.tsp,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Forme de parallélogramme (style bulletin de sport). */
fun parallelogram(slant: Float) = androidx.compose.foundation.shape.GenericShape { size, _ ->
    moveTo(slant, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width - slant, size.height)
    lineTo(0f, size.height)
    close()
}

// ---------- Icônes (traits, comme dans les maquettes) ----------

object Ic {
    val cast = listOf("M3 8V6a2 2 0 0 1 2 -2h14a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-6", "M3 12a8 8 0 0 1 8 8", "M3 16a4 4 0 0 1 4 4", "M3.5 19.5h0.01")
    val undo = listOf("M9 14L4 9l5 -5", "M4 9h11a5 5 0 0 1 0 10h-3")
    val flag = listOf("M5 21V4", "M5 4h12l-2 4 2 4H5")
    val swap = listOf("M7 4L3 8l4 4", "M3 8h14", "M17 20l4 -4 -4 -4", "M21 16H7")
    val timer = listOf("M20 13a8 8 0 1 1 -16 0a8 8 0 1 1 16 0", "M12 9v4l2 2", "M9 2h6")
    val check = listOf("M5 12.5l4.5 4.5L19 7.5")
    val play = listOf("M7 5v14l11 -7z")
    val back = listOf("M21 12H9", "M14 6l-6 6 6 6", "M9 12h0")
    val refresh = listOf("M20 11a8 8 0 1 0 -2.3 5.6", "M20 4v7h-7")
}

/** Icône dessinée en traits, sur une grille de 24. */
@Composable
fun Ico(paths: List<String>, size: Dp, color: Color, stroke: Float = 2.5f, modifier: Modifier = Modifier, fill: Boolean = false) {
    val parsed: List<Path> = remember(paths) { paths.map { PathParser().parsePathString(it).toPath() } }
    Canvas(modifier.size(size)) {
        val k = this.size.width / 24f
        scale(k, k, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            val st = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
            parsed.forEach {
                if (fill) drawPath(it, color)
                drawPath(it, color, style = st)
            }
        }
    }
}

/** Parallélogramme d'un set (tablette) : numéro jaune + logo du gagnant + pointage, sur fond foncé. */
@Composable
fun SetChipSmall(number: Int, winnerName: String, winnerLogo: String?, left: Int, right: Int, modifier: Modifier = Modifier) {
    val slant = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.toPx() }
    Row(modifier.height(30.dp)) {
        Box(
            Modifier.width(38.dp).fillMaxHeight().clip(parallelogram(slant)).background(C.yellow),
            contentAlignment = Alignment.Center,
        ) { Text("$number", fontFamily = Anton, fontSize = 18.tsp, color = C.ink) }
        Row(
            Modifier
                .offset(x = (-6).dp)
                .fillMaxHeight()
                .clip(parallelogram(slant))
                .background(C.ink)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val bmp = ca.tableauvolley.data.LogoCache.get(winnerLogo)
            if (bmp != null) {
                androidx.compose.foundation.Image(bmp, winnerName, Modifier.size(22.dp), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
                Spacer(Modifier.width(8.dp))
            }
            Text("$left – $right", fontFamily = Anton, fontSize = 20.tsp, color = C.white)
        }
    }
}

/** Format des heures des maquettes : « 10 h 30 ». */
fun hFormat(hhmm: String): String {
    val p = hhmm.split(":")
    if (p.size < 2) return hhmm
    return "${p[0].toIntOrNull() ?: p[0]} h ${p[1]}"
}
