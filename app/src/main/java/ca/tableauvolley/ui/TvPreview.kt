package ca.tableauvolley.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ca.tableauvolley.AppModel
import ca.tableauvolley.Screen
import ca.tableauvolley.rememberNow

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
