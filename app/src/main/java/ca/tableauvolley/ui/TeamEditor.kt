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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import ca.tableauvolley.AppModel
import ca.tableauvolley.data.LogoCache
import ca.tableauvolley.data.LogoTools
import ca.tableauvolley.model.Team
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

private val TGreen = Color(0xFF16A34A)
private val TFaint = Color(0xFF9AA3B2)

/**
 * Fenêtre « Nouvelle équipe » / « Modifier l'équipe » : nom, logo (avant → après, fond
 * enlevé, recadrer, ajuster le fond), « Le logo contient déjà le nom », aperçu télé.
 */
@Composable
fun TeamEditor(model: AppModel, team: Team?, onClose: (Team?) -> Unit) {
    val db = model.db
    val context = LocalContext.current
    var name by remember { mutableStateOf(team?.name ?: "") }
    var logoOnly by remember { mutableStateOf(team?.logoOnly ?: false) }
    /** Image de départ (photo, image choisie ou logo déjà enregistré). */
    var original by remember { mutableStateOf<Bitmap?>(null) }
    /** Zone gardée par « Recadrer » (de 0 à 1). */
    var crop by remember { mutableStateOf(Rect(0f, 0f, 1f, 1f)) }
    /** Logo final (fond enlevé et recadré). */
    var processed by remember { mutableStateOf<Bitmap?>(null) }
    var removeBg by remember { mutableStateOf(true) }
    var tolerance by remember { mutableFloatStateOf(35f) }
    var working by remember { mutableStateOf(false) }
    /** Le logo a été changé (sinon on garde le fichier existant tel quel). */
    var logoChanged by remember { mutableStateOf(false) }
    var logoRemoved by remember { mutableStateOf(false) }
    var cropping by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val existingFile = if (logoRemoved) null else db.logoFile(team)
    val photoFile = remember { File(context.cacheDir, "photos").apply { mkdirs() }.let { File(it, "logo.jpg") } }
    val photoUri: Uri = remember { FileProvider.getUriForFile(context, "ca.tableauvolley.fileprovider", photoFile) }

    fun useImage(b: Bitmap?) {
        if (b == null) return
        original = b
        crop = Rect(0f, 0f, 1f, 1f)
        removeBg = true
        logoChanged = true
        logoRemoved = false
    }

    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) useImage(LogoTools.load(context, photoUri))
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) useImage(LogoTools.load(context, uri))
    }

    // Logo déjà enregistré : on le charge pour pouvoir le recadrer ou le réajuster.
    LaunchedEffect(Unit) {
        val f = db.logoFile(team)
        if (f != null) {
            val b = withContext(Dispatchers.IO) { LogoTools.loadFile(f) }
            if (b != null && original == null) {
                original = b
                removeBg = false
            }
        }
    }

    // Refait le recadrage et le détourage quand la photo ou un réglage change.
    LaunchedEffect(original, crop, removeBg, tolerance.toInt() / 5) {
        val src = original ?: return@LaunchedEffect
        working = true
        processed = withContext(Dispatchers.Default) {
            val c = if (crop == Rect(0f, 0f, 1f, 1f)) src else LogoTools.crop(src, crop.left, crop.top, crop.right, crop.bottom)
            if (removeBg) LogoTools.removeBackground(c, tolerance.toInt()) else c
        }
        working = false
    }

    val after: ImageBitmap? = when {
        logoRemoved -> null
        processed != null -> processed!!.asImageBitmap()
        else -> LogoCache.get(existingFile?.absolutePath)
    }
    val displayName = name.trim().uppercase().ifEmpty { "ÉQUIPE" }

    fun save() {
        val n = name.trim().uppercase().ifEmpty { "ÉQUIPE" }
        var t = (team ?: Team(name = n)).copy(name = n, logoOnly = logoOnly)
        val p = processed
        if (logoRemoved) t = t.copy(logo = null, logoUrl = null)
        else if (logoChanged && p != null) t = t.copy(logo = LogoTools.save(db.logoDir, t.id, p), logoUrl = null)
        db.saveTeam(t)
        onClose(t)
    }

    Dialog(
        onDismissRequest = { onClose(null) },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Column(
            Modifier
                .width(860.dp)
                .heightIn(max = 760.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(C.white)
                .imePadding(),
        ) {
            // En-tête
            Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (team == null) "Nouvelle équipe" else "Modifier l'équipe", Modifier.weight(1f), fontSize = 24.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink)
                Text("✕", Modifier.clip(RoundedCornerShape(10.dp)).clickable { onClose(null) }.padding(8.dp), fontSize = 22.tsp, fontWeight = FontWeight.ExtraBold, color = TFaint)
            }
            Box(Modifier.fillMaxWidth().height(2.dp).background(C.soft))

            Row(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                // ---------- Colonne gauche ----------
                Column(Modifier.weight(1f)) {
                    FieldLabel("Nom de l'équipe")
                    NameField(name) { if (it.length <= 18) name = it }

                    Spacer(Modifier.height(16.dp))
                    FieldLabel("Logo", "(optionnel)")
                    if (original == null && after == null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ToolChip("📷  Prendre une photo", Modifier.weight(1f), big = true) { takePhoto.launch(photoUri) }
                            ToolChip("🖼  Choisir une image", Modifier.weight(1f), big = true) { pickImage.launch("image/*") }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("Sans logo, le nom est affiché sur la télé.", fontSize = 13.tsp, fontWeight = FontWeight.SemiBold, color = C.muted)
                    } else {
                        // AVANT → APRÈS
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                SmallCaps("AVANT", color = C.muted)
                                val s = RoundedCornerShape(10.dp)
                                Box(
                                    Modifier.size(150.dp, 110.dp).clip(s).background(Color(0xFFF5F5F0)).border(BorderStroke(2.dp, C.line), s).padding(10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    val o = original
                                    if (o != null) Image(o.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                                }
                            }
                            Text("→", Modifier.padding(top = 18.dp), fontSize = 26.tsp, fontWeight = FontWeight.ExtraBold, color = TFaint)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                SmallCaps("APRÈS · FOND TRANSPARENT", color = C.muted)
                                val s = RoundedCornerShape(12.dp)
                                Box(
                                    Modifier.fillMaxWidth().height(150.dp).clip(s).border(BorderStroke(2.dp, C.line), s),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Checkerboard()
                                    if (after != null) Image(after, null, Modifier.fillMaxSize().padding(14.dp), contentScale = ContentScale.Fit)
                                    else Text("Pas de logo", fontSize = 15.tsp, fontWeight = FontWeight.Bold, color = C.muted2)
                                    if (working) {
                                        Text(
                                            "…",
                                            Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(8.dp)).background(C.ink).padding(horizontal = 10.dp, vertical = 2.dp),
                                            color = C.white, fontSize = 14.tsp, fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                        // Outils
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (original != null) {
                                ToolChip(if (removeBg) "✓ Fond enlevé" else "Enlever le fond", on = removeBg) {
                                    removeBg = !removeBg
                                    logoChanged = true
                                }
                                ToolChip("Recadrer") { cropping = true }
                            }
                            ToolChip("Changer") { pickImage.launch("image/*") }
                            ToolChip("📷") { takePhoto.launch(photoUri) }
                            Text(
                                "Retirer",
                                Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                                    original = null
                                    processed = null
                                    logoRemoved = true
                                    logoChanged = true
                                }.padding(8.dp),
                                fontSize = 14.tsp, fontWeight = FontWeight.ExtraBold, color = C.timeout,
                            )
                        }
                        if (original != null && removeBg) {
                            Spacer(Modifier.height(12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Text("Ajuster le fond", fontSize = 13.tsp, fontWeight = FontWeight.Bold, color = C.muted2)
                                Slider(
                                    value = tolerance,
                                    onValueChange = {
                                        tolerance = it
                                        logoChanged = true
                                    },
                                    valueRange = 0f..100f,
                                    modifier = Modifier.weight(1f),
                                    colors = SliderDefaults.colors(thumbColor = C.blue, activeTrackColor = C.blue, inactiveTrackColor = C.line),
                                )
                            }
                        }
                    }
                    // Le logo contient déjà le nom
                    Spacer(Modifier.height(12.dp))
                    val cs = RoundedCornerShape(12.dp)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(cs)
                            .background(if (logoOnly) Color(0xFFF4FBF6) else C.white)
                            .border(BorderStroke(2.dp, if (logoOnly) Color(0xFF9FDCB4) else C.line), cs)
                            .clickable { logoOnly = !logoOnly }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CheckSquare(logoOnly)
                        Text("Le logo contient déjà le nom", fontSize = 15.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink)
                    }
                }

                // ---------- Colonne droite : aperçu ----------
                Column(Modifier.width(330.dp)) {
                    FieldLabel("Aperçu sur la télé · sombre et clair")
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvPreviewTile(displayName, after, logoOnly, dark = true)
                        TvPreviewTile(displayName, after, logoOnly, dark = false)
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        if (team == null) "L'équipe sera cochée pour ce tournoi et gardée en mémoire pour les prochains."
                        else "Les changements s'appliquent à tous les tournois où l'équipe joue.",
                        fontSize = 13.tsp, fontWeight = FontWeight.SemiBold, color = C.muted, lineHeight = 18.tsp,
                    )
                }
            }

            // Pied
            Row(
                Modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, top = 16.dp, bottom = 22.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (team != null) {
                    Text(
                        "Retirer de mes équipes",
                        Modifier.clip(RoundedCornerShape(10.dp)).clickable { confirmDelete = true }.padding(8.dp),
                        fontSize = 14.tsp, fontWeight = FontWeight.ExtraBold, color = C.timeout,
                    )
                }
                Spacer(Modifier.weight(1f))
                val s = RoundedCornerShape(14.dp)
                Text(
                    "Annuler",
                    Modifier.clip(s).border(BorderStroke(2.dp, C.line), s).clickable { onClose(null) }.padding(horizontal = 26.dp, vertical = 15.dp),
                    fontSize = 17.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink,
                )
                Text(
                    if (team == null) "Créer l'équipe" else "Enregistrer",
                    Modifier.clip(s).background(if (working) TFaint else C.ink).clickable(enabled = !working) { save() }.padding(horizontal = 26.dp, vertical = 15.dp),
                    fontSize = 17.tsp, fontWeight = FontWeight.ExtraBold, color = C.white,
                )
            }
        }
    }

    val o = original
    if (cropping && o != null) {
        CropDialog(o, crop, onCancel = { cropping = false }) {
            crop = it
            logoChanged = true
            cropping = false
        }
    }

    if (confirmDelete && team != null) {
        ModalCard(onDismiss = { confirmDelete = false }) {
            ModalTitle("Retirer ${team.name} ?")
            Spacer(Modifier.height(10.dp))
            ModalNote("L'équipe ne sera plus proposée pour les prochains tournois. Les matchs déjà prévus la gardent.")
            ModalButtons("Annuler", { confirmDelete = false }, "Retirer", {
                confirmDelete = false
                db.deleteTeam(team.id)
                onClose(null)
            }, rightBg = C.timeout)
        }
    }
}

@Composable
private fun FieldLabel(text: String, small: String? = null) {
    Row(Modifier.padding(bottom = 6.dp)) {
        Text(text, fontSize = 13.tsp, fontWeight = FontWeight.Bold, color = C.muted2)
        if (small != null) Text(" $small", fontSize = 13.tsp, fontWeight = FontWeight.SemiBold, color = TFaint)
    }
}

@Composable
private fun NameField(value: String, onChange: (String) -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val shape = RoundedCornerShape(12.dp)
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        interactionSource = source,
        textStyle = TextStyle(fontSize = 18.tsp, fontWeight = FontWeight.Bold, color = C.ink),
        cursorBrush = SolidColor(C.blue),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (focused) Modifier.border(BorderStroke(5.dp, C.blue.copy(alpha = 0.13f)), RoundedCornerShape(14.dp)).padding(3.dp) else Modifier.padding(3.dp))
            .clip(shape)
            .border(BorderStroke(2.dp, if (focused) C.blue else C.line), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    )
}

@Composable
private fun ToolChip(text: String, modifier: Modifier = Modifier, on: Boolean = false, big: Boolean = false, onClick: () -> Unit) {
    val s = RoundedCornerShape(12.dp)
    Text(
        text,
        modifier
            .clip(s)
            .background(if (on) Color(0xFFF4FBF6) else C.white)
            .border(BorderStroke(2.dp, if (on) Color(0xFF9FDCB4) else C.line), s)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = if (big) 16.dp else 10.dp),
        textAlign = TextAlign.Center,
        fontSize = (if (big) 15 else 14).tsp, fontWeight = FontWeight.ExtraBold,
        color = if (on) TGreen else C.ink, maxLines = 1,
    )
}

@Composable
private fun Checkerboard() {
    Canvas(Modifier.fillMaxSize()) {
        val s = 10.dp.toPx()
        val cols = (size.width / s).toInt() + 1
        val rows = (size.height / s).toInt() + 1
        drawRect(Color.White)
        for (y in 0 until rows) for (x in 0 until cols) {
            if ((x + y) % 2 == 0) drawRect(Color(0xFFE3E7EE), Offset(x * s, y * s), Size(s, s))
        }
    }
}

@Composable
private fun TvPreviewTile(name: String, bmp: ImageBitmap?, logoOnly: Boolean, dark: Boolean) {
    val bg = if (dark) Color(0xFF0B0F17) else Color.White
    val fg = if (dark) Color.White else Color(0xFF0B0F17)
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(shape)
            .background(bg)
            .then(if (dark) Modifier else Modifier.border(BorderStroke(2.dp, C.line), shape))
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (bmp != null) {
                val ratio = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1)).coerceIn(0.3f, 3f)
                val h = if (logoOnly) 64.dp else 56.dp
                Image(bmp, name, Modifier.height(h).width(h * ratio), contentScale = ContentScale.Fit)
            }
            if (bmp == null || !logoOnly) {
                Text(name, fontSize = 30.tsp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.tsp, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text("12", fontFamily = Anton, fontSize = 70.tsp, lineHeight = 72.tsp, color = fg)
    }
}

/** Recadrer : on déplace les coins (ou tout le cadre) avec le doigt. */
@Composable
private fun CropDialog(bmp: Bitmap, initial: Rect, onCancel: () -> Unit, onDone: (Rect) -> Unit) {
    val img = remember(bmp) { bmp.asImageBitmap() }
    var r by remember { mutableStateOf(initial) }
    val handle = with(LocalDensity.current) { 44.dp.toPx() }
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.width(760.dp).clip(RoundedCornerShape(26.dp)).background(C.white).padding(horizontal = 28.dp, vertical = 22.dp),
        ) {
            Text("Recadrer le logo", fontSize = 24.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink)
            Text("Glisse les coins pour garder seulement le logo. Glisse le milieu pour déplacer le cadre.", fontSize = 14.tsp, fontWeight = FontWeight.SemiBold, color = C.muted)
            Spacer(Modifier.height(14.dp))
            BoxWithConstraints(
                Modifier.fillMaxWidth().height(440.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF2A303C)),
            ) {
                val boxW = constraints.maxWidth.toFloat()
                val boxH = constraints.maxHeight.toFloat()
                val k = minOf(boxW / img.width, boxH / img.height) * 0.94f
                val iw = img.width * k
                val ih = img.height * k
                val ox = (boxW - iw) / 2
                val oy = (boxH - ih) / 2
                Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit, alignment = Alignment.Center)
                Canvas(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(iw, ih) {
                            var mode = -1 // 0..3 coins, 4 = déplacer
                            detectDragGestures(
                                onDragStart = { p ->
                                    val corners = listOf(
                                        Offset(ox + r.left * iw, oy + r.top * ih), Offset(ox + r.right * iw, oy + r.top * ih),
                                        Offset(ox + r.left * iw, oy + r.bottom * ih), Offset(ox + r.right * iw, oy + r.bottom * ih),
                                    )
                                    val near = corners.indexOfFirst { abs(it.x - p.x) < handle && abs(it.y - p.y) < handle }
                                    mode = when {
                                        near >= 0 -> near
                                        p.x in (ox + r.left * iw)..(ox + r.right * iw) && p.y in (oy + r.top * ih)..(oy + r.bottom * ih) -> 4
                                        else -> -1
                                    }
                                },
                                onDrag = { change, d ->
                                    change.consume()
                                    val dx = d.x / iw
                                    val dy = d.y / ih
                                    val min = 0.08f
                                    r = when (mode) {
                                        0 -> r.copy(left = (r.left + dx).coerceIn(0f, r.right - min), top = (r.top + dy).coerceIn(0f, r.bottom - min))
                                        1 -> r.copy(right = (r.right + dx).coerceIn(r.left + min, 1f), top = (r.top + dy).coerceIn(0f, r.bottom - min))
                                        2 -> r.copy(left = (r.left + dx).coerceIn(0f, r.right - min), bottom = (r.bottom + dy).coerceIn(r.top + min, 1f))
                                        3 -> r.copy(right = (r.right + dx).coerceIn(r.left + min, 1f), bottom = (r.bottom + dy).coerceIn(r.top + min, 1f))
                                        4 -> {
                                            val mx = dx.coerceIn(-r.left, 1f - r.right)
                                            val my = dy.coerceIn(-r.top, 1f - r.bottom)
                                            Rect(r.left + mx, r.top + my, r.right + mx, r.bottom + my)
                                        }
                                        else -> r
                                    }
                                },
                            )
                        },
                ) {
                    val l = ox + r.left * iw
                    val t = oy + r.top * ih
                    val rr = ox + r.right * iw
                    val b = oy + r.bottom * ih
                    val shade = Color(0x99000000)
                    drawRect(shade, Offset(0f, 0f), Size(size.width, t))
                    drawRect(shade, Offset(0f, b), Size(size.width, size.height - b))
                    drawRect(shade, Offset(0f, t), Size(l, b - t))
                    drawRect(shade, Offset(rr, t), Size(size.width - rr, b - t))
                    drawRect(Color.White, Offset(l, t), Size(rr - l, b - t), style = Stroke(3.dp.toPx()))
                    val hs = 22.dp.toPx()
                    listOf(Offset(l, t), Offset(rr, t), Offset(l, b), Offset(rr, b)).forEach {
                        drawRect(Color.White, Offset(it.x - hs / 2, it.y - hs / 2), Size(hs, hs))
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Tout garder",
                    Modifier.clip(RoundedCornerShape(10.dp)).clickable { r = Rect(0f, 0f, 1f, 1f) }.padding(8.dp),
                    fontSize = 15.tsp, fontWeight = FontWeight.ExtraBold, color = C.muted2,
                )
                Spacer(Modifier.weight(1f))
                val s = RoundedCornerShape(14.dp)
                Text("Annuler", Modifier.clip(s).border(BorderStroke(2.dp, C.line), s).clickable(onClick = onCancel).padding(horizontal = 26.dp, vertical = 15.dp), fontSize = 17.tsp, fontWeight = FontWeight.ExtraBold, color = C.ink)
                Text("✓ Recadrer", Modifier.clip(s).background(C.ink).clickable { onDone(r) }.padding(horizontal = 26.dp, vertical = 15.dp), fontSize = 17.tsp, fontWeight = FontWeight.ExtraBold, color = C.white)
            }
        }
    }
}
