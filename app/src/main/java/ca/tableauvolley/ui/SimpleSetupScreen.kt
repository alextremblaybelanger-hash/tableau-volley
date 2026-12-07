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
    var rules by remember { mutableStateOf(last) }

    Column(Modifier.fillMaxSize().background(C.bg).imePadding()) {
        TopBar(
            back = "Accueil",
            onBack = { model.screen = Screen.HOME },
            center = {
                Text("MATCH SIMPLE", fontFamily = Anton, fontSize = 32.tsp, letterSpacing = 2.tsp, color = C.ink)
            },
        )
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 40.dp, vertical = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NameCard(Side.A, "Équipe 1 · gauche", nameA, { nameA = it }, Modifier.weight(1f))
                Text("VS", fontFamily = Anton, fontSize = 40.tsp, color = Color(0xFF9AA3B2), modifier = Modifier.padding(horizontal = 18.dp))
                NameCard(Side.B, "Équipe 2 · droite", nameB, { nameB = it }, Modifier.weight(1f))
            }
            Spacer(Modifier.height(18.dp))
            RulesEditor(rules) { rules = it }
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(C.line2))
        Box(
            Modifier
                .fillMaxWidth()
                .background(C.white)
                .height(96.dp)
                .padding(horizontal = 28.dp),
        ) {
            Btn(
                "▶  Commencer le match",
                onClick = {
                    model.newSimpleMatch(
                        nameA.trim().ifEmpty { "ÉQUIPE 1" }.uppercase(),
                        nameB.trim().ifEmpty { "ÉQUIPE 2" }.uppercase(),
                        rules,
                    )
                },
                modifier = Modifier.align(Alignment.CenterEnd).height(64.dp).width(330.dp),
                bg = C.green,
                fg = C.white,
                border = C.green,
                fontSize = 20,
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
            .background(if (side == Side.A) Color(0xFFF3F7FF) else Color(0xFFFFF5F6))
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
                    fontSize = 56.tsp,
                    fontWeight = FontWeight.ExtraBold,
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

/** Règles du match sur une ligne (maquette « Match simple »), règles de catégorie en dessous. */
@Composable
fun RulesEditor(r: Rules, onChange: (Rules) -> Unit) {
    RulesPanel {
        Label("RÈGLES")
        Stepper("Sets 1 et 2", "${r.pointsPerSet}", { onChange(r.copy(pointsPerSet = (r.pointsPerSet - 1).coerceAtLeast(5))) }, { onChange(r.copy(pointsPerSet = (r.pointsPerSet + 1).coerceAtMost(50))) })
        Stepper("Set 3", "${r.pointsLastSet}", { onChange(r.copy(pointsLastSet = (r.pointsLastSet - 1).coerceAtLeast(5))) }, { onChange(r.copy(pointsLastSet = (r.pointsLastSet + 1).coerceAtMost(50))) })
        Stepper("Temps d'arrêt", "${r.timeoutsPerSet}", { onChange(r.copy(timeoutsPerSet = (r.timeoutsPerSet - 1).coerceAtLeast(0))) }, { onChange(r.copy(timeoutsPerSet = (r.timeoutsPerSet + 1).coerceAtMost(5))) })
        Stepper("Durée", "${r.timeoutSeconds} s", { onChange(r.copy(timeoutSeconds = (r.timeoutSeconds - 15).coerceAtLeast(15))) }, { onChange(r.copy(timeoutSeconds = (r.timeoutSeconds + 15).coerceAtMost(120))) })
    }
    Spacer(Modifier.height(12.dp))
    RulesPanel {
        Label("CATÉGORIE")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Changer de côté à 8 au set 3", fontSize = 15.tsp, fontWeight = FontWeight.Bold, color = Color(0xFF3B4456))
            Toggle(r.switchAt8) { onChange(r.copy(switchAt8 = it)) }
        }
        Stepper(
            "Max. de points de suite au service",
            if (r.maxServePoints == 0) "Non" else "${r.maxServePoints}",
            { onChange(r.copy(maxServePoints = (r.maxServePoints - 1).coerceAtLeast(0))) },
            { onChange(r.copy(maxServePoints = (r.maxServePoints + 1).coerceAtMost(15))) },
        )
    }
}

@Composable
fun RulesPanel(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(C.white)
            .border(BorderStroke(2.dp, C.line), shape)
            .padding(horizontal = 22.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(34.dp),
        content = content,
    )
}

@Composable
fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 15.tsp, fontWeight = FontWeight.Bold, color = Color(0xFF3B4456))
        Spacer(Modifier.width(10.dp))
        SmallSquare("−", onMinus)
        Text(value, Modifier.width(48.dp), textAlign = TextAlign.Center, fontSize = 16.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink)
        SmallSquare("+", onPlus)
    }
}

@Composable
fun SmallSquare(text: String, onClick: () -> Unit) {
    // Zone tactile de 44 dp, carré visible de 32 dp.
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(C.soft), contentAlignment = Alignment.Center) {
            Text(text, fontSize = 17.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink)
        }
    }
}
