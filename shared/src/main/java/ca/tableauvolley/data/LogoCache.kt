package ca.tableauvolley.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

/**
 * Logos chargés en mémoire, une seule fois par fichier.
 * Sur la télé, les logos arrivent par le réseau et sont rangés sous leur clé.
 */
object LogoCache {
    private val cache = HashMap<String, ImageBitmap>()

    /** Augmente quand un logo arrive (pour redessiner le tableau). */
    val version = mutableIntStateOf(0)

    fun get(path: String?): ImageBitmap? {
        if (path == null) return null
        version.intValue // lecture : redessine quand un logo arrive
        cache[path]?.let { return it }
        val bmp = try {
            BitmapFactory.decodeFile(path)?.asImageBitmap()
        } catch (_: Exception) {
            null
        } ?: return null
        cache[path] = bmp
        return bmp
    }

    fun put(path: String, bmp: Bitmap) {
        cache[path] = bmp.asImageBitmap()
        version.intValue++
    }

    fun putBytes(key: String, bytes: ByteArray) {
        val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return
        put(key, b)
    }

    fun has(key: String) = cache.containsKey(key)
}
