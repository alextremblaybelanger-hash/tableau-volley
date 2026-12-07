package ca.tableauvolley.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ca.tableauvolley.AppModel
import ca.tableauvolley.Screen
import ca.tableauvolley.model.Rules
import ca.tableauvolley.model.Side

@Composable
fun SimpleSetupScreen(model: AppModel) {
    val (lastA, lastB) = remember { model.lastNames() }
    val last = remember { model.lastRules() }
    var nameA by remember { mutableStateOf(lastA) }
    var nameB by remember { mutableStateOf(lastB) }
    var pts by remember { mutableIntStateOf(last.pointsPerSet) }
    var ptsLast by remember { mutableIntStateOf(last.pointsLastSet) }
    var tos by remember { mutableIntStateOf(last.timeoutsPerSet) }
    var toSec by remember { mutableIntStateOf(last.timeoutSeconds) }
    var sw8 by remember { mutableStateOf(last.switchAt8) }
    var maxServe by remember { mutableIntStateOf(last.maxServePoints) }

    Column(Modifier.fillMaxSize().background(C.bg).imePadding()) {
        TopBar(
            back = "Accueil",
            onBack = { model.screen = Screen.HOME },
            center = {
                Text("MATCH SIMPLE", fontFamily = Anton, fontSize = 30.tsp, letterSpacing = 1.tsp, color = C.ink)
            },
        )
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 26.dp, vertical = 20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NameCard(Side.A, "Équipe 1 · gauche", nameA, { nameA = it }, Modifier.weight(1f))
                Text("VS", fontFamily = Anton, fontSize = 40.tsp, color = Color(0xFF9AA3B2), modifier = Modifier.padding(horizontal = 18.dp))
                NameCard(Side.B, "Équipe 2 · droite", nameB, { nameB = it }, Modifier.weight(1f))
            }
            Spacer(Modifier.height(18.dp))
            RulesPanel {
                Label("Règles")
                Spacer(Modifier.width(20.dp))
                Stepper("Sets 1 et 2", "$pts", { pts = (pts - 1).coerceAtLeast(5) }, { pts = (pts + 1).coerceAtMost(50) })
                Stepper("Set 3", "$ptsLast", { ptsLast = (ptsLast - 1).coerceAtLeast(5) }, { ptsLast = (ptsLast + 1).coerceAtMost(50) })
                Stepper("Temps d'arrêt", "$tos", { tos = (tos - 1).coerceAtLeast(0) }, { tos = (tos + 1).coerceAtMost(5) })
                Stepper("Durée", "$toSec s", { toSec = (toSec - 15).coerceAtLeast(15) }, { toSec = (toSec + 15).coerceAtMost(120) })
            }
            Spacer(Modifier.height(12.dp))
            RulesPanel {
                Label("Catégorie")
                Spacer(Modifier.width(20.dp))
                Text("Changer de côté à 8 au set 3", fontSize = 16.tsp, fontWeight = FontWeight.Bold, color = C.ink)
                Spacer(Modifier.width(10.dp))
                Switch(
                    checked = sw8,
                    onCheckedChange = { sw8 = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = C.green),
                )
                Spacer(Modifier.width(36.dp))
                Stepper(
                    "Max. de points de suite au service",
                    if (maxServe == 0) "Non" else "$maxServe",
                    { maxServe = (maxServe - 1).coerceAtLeast(0) },
                    { maxServe = (maxServe + 1).coerceAtMost(15) },
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(C.line2))
        Box(
            Modifier
                .fillMaxWidth()
                .background(C.white)
                .padding(horizontal = 22.dp, vertical = 14.dp),
        ) {
            Btn(
                "▶  Commencer le match",
                onClick = {
                    model.newSimpleMatch(
                        nameA.trim().ifEmpty { "ÉQUIPE 1" }.uppercase(),
                        nameB.trim().ifEmpty { "ÉQUIPE 2" }.uppercase(),
                        Rules(
                            pointsPerSet = pts,
                            pointsLastSet = ptsLast,
                            timeoutsPerSet = tos,
                            timeoutSeconds = toSec,
                            switchAt8 = sw8,
                            maxServePoints = maxServe,
                        ),
                    )
                },
                modifier = Modifier.align(Alignment.CenterEnd).height(64.dp).width(320.dp),
                bg = C.green,
                fg = C.white,
                border = C.green,
                fontSize = 21,
                shape = RoundedCornerShape(16.dp),
            )
        }
    }
}

@Composable
private fun NameCard(side: Side, label: String, value: String, onChange: (String) -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier
            .height(230.dp)
            .clip(shape)
            .background(if (side == Side.A) Color(0xFFF1F6FF) else Color(0xFFFFF4F5))
            .border(BorderStroke(3.dp, C.teamBorder(side)), shape)
            .padding(20.dp),
    ) {
        Label(label)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            BasicTextField(
                value = value,
                onValueChange = { if (it.length <= 18) onChange(it.uppercase()) },
                singleLine = true,
                textStyle = TextStyle(
                    fontSize = 54.tsp,
                    fontWeight = FontWeight.Black,
                    color = C.ink,
                    textAlign = TextAlign.Center,
                ),
                cursorBrush = SolidColor(C.team(side)),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Text(
            "Touche le nom pour le changer",
            Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            fontSize = 14.tsp,
            fontWeight = FontWeight.SemiBold,
            color = C.muted,
        )
    }
}

@Composable
private fun RulesPanel(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(C.white)
            .border(BorderStroke(2.dp, C.line), shape)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 26.dp)) {
        Text(label, fontSize = 16.tsp, fontWeight = FontWeight.Bold, color = C.ink)
        Spacer(Modifier.width(10.dp))
        SmallSquare("−", onMinus)
        Text(
            value,
            Modifier.width(56.dp),
            textAlign = TextAlign.Center,
            fontSize = 18.tsp,
            fontWeight = FontWeight.ExtraBold,
            color = C.ink,
        )
        SmallSquare("+", onPlus)
    }
}

@Composable
private fun SmallSquare(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(C.soft)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 22.tsp, fontWeight = FontWeight.Black, color = C.ink)
    }
}
