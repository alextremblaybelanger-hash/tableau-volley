package ca.tableauvolley.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import ca.tableauvolley.shared.R
import ca.tableauvolley.model.Side

/** Couleurs reprises des maquettes validées. */
object C {
    val bg = Color(0xFFF3F5F9)
    val white = Color.White
    val ink = Color(0xFF141A26)
    val muted = Color(0xFF7A8599)
    val muted2 = Color(0xFF5B6679)
    val line = Color(0xFFE0E5ED)
    val line2 = Color(0xFFE4E8EF)
    val soft = Color(0xFFEEF1F6)

    val blue = Color(0xFF2F7BFF)
    val blueBg = Color(0xFFEAF2FF)
    val blueBorder = Color(0xFF9CC0FF)
    val red = Color(0xFFFF3B4E)
    val redBg = Color(0xFFFFECEE)
    val redBorder = Color(0xFFFFADB5)

    val timeout = Color(0xFFE5243B)
    val green = Color(0xFF16A34A)
    val greenBg = Color(0xFFE8F7EE)
    val yellow = Color(0xFFFFD23F)
    val yellowBg = Color(0xFFFFF7D6)

    fun team(side: Side) = if (side == Side.A) blue else red
    fun teamBg(side: Side) = if (side == Side.A) blueBg else redBg
    fun teamBorder(side: Side) = if (side == Side.A) blueBorder else redBorder
}

val Anton = FontFamily(Font(R.font.anton))

/** Taille de texte en « dp » : ne grossit pas avec la taille de police du système. */
val Int.tsp: TextUnit
    @Composable @ReadOnlyComposable
    get() = with(LocalDensity.current) { this@tsp.dp.toSp() }

val Float.tsp: TextUnit
    @Composable @ReadOnlyComposable
    get() = with(LocalDensity.current) { this@tsp.dp.toSp() }

fun formatClock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val m = total / 60
    val s = total % 60
    return "%d:%02d".format(m, s)
}

/** Décompte arrondi vers le haut (0:30 → 0:01 → 0:00). */
fun formatCountdown(ms: Long): String {
    val total = ((ms + 999) / 1000).coerceAtLeast(0)
    return if (total >= 3600) "%d:%02d:%02d".format(total / 3600, (total / 60) % 60, total % 60)
    else "%d:%02d".format(total / 60, total % 60)
}
