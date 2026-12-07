package ca.tableauvolley.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import ca.tableauvolley.AppModel
import ca.tableauvolley.data.LogoTools
import ca.tableauvolley.model.Team
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Créer ou modifier une équipe : nom, photo du logo, fond enlevé automatiquement,
 * « Le logo contient déjà le nom », aperçu télé sombre et clair.
 */
@Composable
fun TeamEditor(model: AppModel, team: Team?, onClose: (Team?) -> Unit) {
    val db = model.db
    val context = LocalContext.current
    var name by remember { mutableStateOf(team?.name ?: "") }
    var logoOnly by remember { mutableStateOf(team?.logoOnly ?: false) }
    /** Photo d'origine (pour pouvoir réajuster le fond). */
    var original by remember { mutableStateOf<Bitmap?>(null) }
    /** Logo final (fond enlevé et recadré). */
    var processed by remember { mutableStateOf<Bitmap?>(null) }
    var removeBg by remember { mutableStateOf(true) }
    var tolerance by remember { mutableFloatStateOf(35f) }
    var working by remember { mutableStateOf(false) }
    var logoRemoved by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val existingLogo = if (logoRemoved) null else db.logoFile(team)?.absolutePath
    val photoFile = remember { File(context.cacheDir, "photos").apply { mkdirs() }.let { File(it, "logo.jpg") } }
    val photoUri: Uri = remember { FileProvider.getUriForFile(context, "ca.tableauvolley.fileprovider", photoFile) }

    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) {
            original = LogoTools.load(context, photoUri)
            logoRemoved = false
        }
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            original = LogoTools.load(context, uri)
            logoRemoved = false
        }
    }

    // Refait le détourage quand la photo ou le réglage change.
    LaunchedEffect(original, removeBg, tolerance.toInt() / 5) {
        val src = original ?: return@LaunchedEffect
        working = true
        processed = withContext(Dispatchers.Default) {
            if (removeBg) LogoTools.removeBackground(src, tolerance.toInt()) else src
        }
        working = false
    }

    val previewBitmap = processed?.asImageBitmap() ?: ca.tableauvolley.data.LogoCache.get(existingLogo)

    fun save() {
        val n = name.trim().uppercase().ifEmpty { "ÉQUIPE" }
        var t = (team ?: Team(name = n)).copy(name = n, logoOnly = logoOnly)
        val p = processed
        if (p != null) t = t.copy(logo = LogoTools.save(db.logoDir, t.id, p), logoUrl = null)
        else if (logoRemoved) t = t.copy(logo = null, logoUrl = null)
        db.saveTeam(t)
        onClose(t)
    }

    Dialog(
        onDismissRequest = { onClose(null) },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Column(
            Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.94f)
                .clip(RoundedCornerShape(24.dp))
                .background(C.bg)
                .imePadding(),
        ) {
            // En-tête
            Row(
                Modifier.fillMaxWidth().background(C.white).padding(horizontal = 22.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (team == null) "CRÉER UNE ÉQUIPE" else "MODIFIER L'ÉQUIPE",
                    fontFamily = Anton, fontSize = 28.tsp, color = C.ink,
                )
                Spacer(Modifier.weight(1f))
                Btn("Annuler", { onClose(null) }, Modifier.height(48.dp).width(130.dp), fontSize = 16)
                Spacer(Modifier.width(10.dp))
                Btn(
                    "Enregistrer", { save() }, Modifier.height(48.dp).width(170.dp),
                    bg = C.green, fg = C.white, border = C.green, fontSize = 16, enabled = !working,
                )
            }
            Row(
                Modifier.weight(1f).fillMaxWidth().padding(20.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                // Colonne gauche : nom + logo
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    Label("Nom de l'équipe")
                    Spacer(Modifier.height(6.dp))
                    val shape = RoundedCornerShape(16.dp)
                    BasicTextField(
                        value = name,
                        onValueChange = { if (it.length <= 18) name = it.uppercase() },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 30.tsp, fontWeight = FontWeight.Black, color = C.ink),
                        cursorBrush = SolidColor(C.blue),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(C.white)
                            .border(BorderStroke(2.dp, C.line), shape)
                            .padding(16.dp),
                    )
                    Spacer(Modifier.height(18.dp))
                    Label("Logo")
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(230.dp)
                            .clip(shape)
                            .border(BorderStroke(2.dp, C.line), shape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Checkerboard()
                        if (previewBitmap != null) {
                            Image(
                                previewBitmap, "Logo",
                                Modifier.fillMaxSize().padding(16.dp),
                                contentScale = ContentScale.Fit,
                            )
                        } else {
                            Text("Pas de logo : le nom sera affiché", fontSize = 16.tsp, fontWeight = FontWeight.Bold, color = C.muted2)
                        }
                        if (working) {
                            Text(
                                "Détourage…",
                                Modifier.align(Alignment.TopEnd).padding(10.dp).clip(RoundedCornerShape(8.dp)).background(C.ink).padding(horizontal = 10.dp, vertical = 4.dp),
                                color = C.white, fontSize = 13.tsp, fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Btn("📷  Prendre une photo", { takePhoto.launch(photoUri) }, Modifier.weight(1f).height(54.dp), fontSize = 15)
                        Btn("🖼  Choisir une image", { pickImage.launch("image/*") }, Modifier.weight(1f).height(54.dp), fontSize = 15)
                    }
                    if (previewBitmap != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Retirer le logo",
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    original = null
                                    processed = null
                                    logoRemoved = true
                                }
                                .padding(8.dp),
                            fontSize = 14.tsp, fontWeight = FontWeight.Bold, color = C.timeout,
                        )
                    }
                    if (original != null) {
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Enlever le fond", fontSize = 16.tsp, fontWeight = FontWeight.Bold, color = C.ink)
                            Spacer(Modifier.width(10.dp))
                            Switch(removeBg, { removeBg = it }, colors = SwitchDefaults.colors(checkedTrackColor = C.green))
                        }
                        if (removeBg) {
                            Text("Ajuster le fond : glisse à droite s'il reste du fond, à gauche si le logo est mangé", fontSize = 13.tsp, color = C.muted2)
                            Slider(
                                value = tolerance,
                                onValueChange = { tolerance = it },
                                valueRange = 0f..100f,
                                colors = SliderDefaults.colors(thumbColor = C.ink, activeTrackColor = C.ink),
                            )
                        }
                    }
                }

                // Colonne droite : option du nom + aperçu télé
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(C.white)
                            .border(BorderStroke(2.dp, C.line), RoundedCornerShape(14.dp))
                            .clickable { logoOnly = !logoOnly }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(logoOnly, { logoOnly = it }, colors = CheckboxDefaults.colors(checkedColor = C.ink))
                        Column {
                            Text("Le logo contient déjà le nom", fontSize = 16.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink)
                            Text(
                                if (logoOnly) "Le logo seul est affiché, plus grand" else "Le logo et le nom en texte sont affichés",
                                fontSize = 13.tsp, color = C.muted2,
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Label("Aperçu télé")
                    Spacer(Modifier.height(8.dp))
                    TvPreviewTile(name.ifBlank { "ÉQUIPE" }, previewBitmap, logoOnly, dark = true)
                    Spacer(Modifier.height(10.dp))
                    TvPreviewTile(name.ifBlank { "ÉQUIPE" }, previewBitmap, logoOnly, dark = false)
                    if (team != null) {
                        Spacer(Modifier.height(24.dp))
                        Text(
                            "Retirer de la banque d'équipes",
                            Modifier.clip(RoundedCornerShape(8.dp)).clickable { confirmDelete = true }.padding(8.dp),
                            fontSize = 14.tsp, fontWeight = FontWeight.Bold, color = C.timeout,
                        )
                    }
                }
            }
        }
    }

    if (confirmDelete && team != null) {
        AppDialog(onDismiss = { confirmDelete = false }) {
            DialogTitle("Retirer ${team.name} ?")
            DialogText("L'équipe ne sera plus proposée pour les prochains tournois. Les matchs déjà prévus la gardent.")
            DialogButtons("Annuler", { confirmDelete = false }, "Retirer", {
                confirmDelete = false
                db.deleteTeam(team.id)
                onClose(null)
            }, rightBg = C.timeout)
        }
    }
}

@Composable
private fun Checkerboard() {
    Canvas(Modifier.fillMaxSize()) {
        val s = 16.dp.toPx()
        val cols = (size.width / s).toInt() + 1
        val rows = (size.height / s).toInt() + 1
        drawRect(Color.White)
        for (y in 0 until rows) for (x in 0 until cols) {
            if ((x + y) % 2 == 0) drawRect(Color(0xFFE9ECF1), Offset(x * s, y * s), Size(s, s))
        }
    }
}

@Composable
private fun TvPreviewTile(name: String, bmp: androidx.compose.ui.graphics.ImageBitmap?, logoOnly: Boolean, dark: Boolean) {
    val bg = if (dark) Color(0xFF0B0F17) else Color.White
    val fg = if (dark) Color.White else Color(0xFF0B0F17)
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .height(170.dp)
            .clip(shape)
            .background(bg)
            .border(BorderStroke(2.dp, C.line), shape)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (bmp != null) {
                val ratio = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1)).coerceIn(0.3f, 3f)
                val h = if (logoOnly) 64.dp else 44.dp
                Image(bmp, name, Modifier.height(h).width(h * ratio), contentScale = ContentScale.Fit)
                if (!logoOnly) Spacer(Modifier.width(12.dp))
            }
            if (bmp == null || !logoOnly) {
                Text(name, fontSize = 28.tsp, fontWeight = FontWeight.ExtraBold, color = fg)
            }
        }
        Text("24", fontFamily = Anton, fontSize = 64.tsp, color = fg, textAlign = TextAlign.Center)
    }
}
