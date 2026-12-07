package ca.tableauvolley.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Outils pour les logos : charger la photo, enlever le fond, recadrer, enregistrer. */
object LogoTools {

    /** Charge une image (photo ou galerie), réduite à 900 px et bien orientée. */
    fun load(context: Context, uri: Uri): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > 1800) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        var bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        val rotation = try {
            context.contentResolver.openInputStream(uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (_: Exception) {
            0f
        }
        if (bmp != null && rotation != 0f) {
            val m = Matrix().apply { postRotate(rotation) }
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
        bmp?.let { scaleDown(it, 900) }
    } catch (_: Exception) {
        null
    }

    private fun scaleDown(b: Bitmap, maxSide: Int): Bitmap {
        val big = max(b.width, b.height)
        if (big <= maxSide) return b.copy(Bitmap.Config.ARGB_8888, true)
        val k = maxSide.toFloat() / big
        return Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true)
            .copy(Bitmap.Config.ARGB_8888, true)
    }

    /**
     * Enlève le fond : part des bords de l'image et rend transparents les pixels
     * proches de la couleur du fond. [tolerance] de 0 à 100.
     * Puis recadre serré autour du logo.
     */
    fun removeBackground(src: Bitmap, tolerance: Int): Bitmap {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)

        val bg = borderColor(px, w, h)
        val limit = 8.0 + tolerance * 1.6 // distance de couleur acceptée
        val soft = limit * 1.35

        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0
        var tail = 0
        fun push(i: Int) {
            if (!visited[i] && dist(px[i], bg) <= soft) {
                visited[i] = true
                queue[tail++] = i
            }
        }
        for (x in 0 until w) { push(x); push((h - 1) * w + x) }
        for (y in 0 until h) { push(y * w); push(y * w + w - 1) }
        while (head < tail) {
            val i = queue[head++]
            val d = dist(px[i], bg)
            val c = px[i]
            px[i] = if (d <= limit) Color.TRANSPARENT
            else {
                // Bord adouci entre le fond et le logo.
                val a = (((d - limit) / (soft - limit)) * 255).toInt().coerceIn(0, 255)
                Color.argb(a, Color.red(c), Color.green(c), Color.blue(c))
            }
            if (d > limit) continue
            val x = i % w
            val y = i / w
            if (x > 0) push(i - 1)
            if (x < w - 1) push(i + 1)
            if (y > 0) push(i - w)
            if (y < h - 1) push(i + w)
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return cropTight(out)
    }

    /** Recadre autour des pixels visibles, avec une petite marge. */
    fun cropTight(b: Bitmap): Bitmap {
        val w = b.width
        val h = b.height
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) for (x in 0 until w) {
            if (Color.alpha(px[y * w + x]) > 24) {
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }
        if (maxX < 0) return b
        val pad = (max(maxX - minX, maxY - minY) * 0.03f).toInt()
        minX = max(0, minX - pad)
        minY = max(0, minY - pad)
        maxX = min(w - 1, maxX + pad)
        maxY = min(h - 1, maxY + pad)
        return Bitmap.createBitmap(b, minX, minY, maxX - minX + 1, maxY - minY + 1)
    }

    /** Recadrage manuel : garde la zone [l,t,r,b] (de 0 à 1) de l'image. */
    fun crop(b: Bitmap, l: Float, t: Float, r: Float, bt: Float): Bitmap {
        val x0 = (l.coerceIn(0f, 1f) * b.width).toInt().coerceIn(0, b.width - 1)
        val y0 = (t.coerceIn(0f, 1f) * b.height).toInt().coerceIn(0, b.height - 1)
        val x1 = (r.coerceIn(0f, 1f) * b.width).toInt().coerceIn(x0 + 1, b.width)
        val y1 = (bt.coerceIn(0f, 1f) * b.height).toInt().coerceIn(y0 + 1, b.height)
        return Bitmap.createBitmap(b, x0, y0, x1 - x0, y1 - y0).copy(Bitmap.Config.ARGB_8888, true)
    }

    /** Charge un logo déjà enregistré (pour le réajuster). */
    fun loadFile(f: File?): Bitmap? = try {
        f?.takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.absolutePath)?.copy(Bitmap.Config.ARGB_8888, true) }
    } catch (_: Exception) {
        null
    }

    /** Enregistre le logo en PNG dans le dossier des logos ; retourne le nom du fichier. */
    fun save(dir: File, teamId: String, b: Bitmap): String {
        val name = "$teamId-${System.currentTimeMillis()}.png"
        File(dir, name).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        LogoCache.put(File(dir, name).absolutePath, b)
        return name
    }

    private fun borderColor(px: IntArray, w: Int, h: Int): Int {
        // Couleur la plus fréquente sur le contour (arrondie), pour ignorer les petits défauts.
        val counts = HashMap<Int, Int>()
        val sums = HashMap<Int, LongArray>()
        fun add(c: Int) {
            val key = (Color.red(c) / 24) * 10000 + (Color.green(c) / 24) * 100 + Color.blue(c) / 24
            counts[key] = (counts[key] ?: 0) + 1
            val s = sums.getOrPut(key) { LongArray(3) }
            s[0] += Color.red(c).toLong(); s[1] += Color.green(c).toLong(); s[2] += Color.blue(c).toLong()
        }
        val step = max(1, max(w, h) / 300)
        for (x in 0 until w step step) { add(px[x]); add(px[(h - 1) * w + x]) }
        for (y in 0 until h step step) { add(px[y * w]); add(px[y * w + w - 1]) }
        val best = counts.maxByOrNull { it.value }?.key ?: return Color.WHITE
        val n = counts[best]!!.toLong()
        val s = sums[best]!!
        return Color.rgb((s[0] / n).toInt(), (s[1] / n).toInt(), (s[2] / n).toInt())
    }

    private fun dist(a: Int, b: Int): Double {
        if (Color.alpha(a) < 20) return 0.0
        val dr = (Color.red(a) - Color.red(b)).toDouble()
        val dg = (Color.green(a) - Color.green(b)).toDouble()
        val db = (Color.blue(a) - Color.blue(b)).toDouble()
        return sqrt(dr * dr + dg * dg + db * db)
    }
}
