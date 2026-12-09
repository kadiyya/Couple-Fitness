package com.couplefitness.app.ui.pixel

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

/** Converts a sprite to a bitmap once; draw it with FilterQuality.None for crisp pixels. */
fun Sprite.toImageBitmap(): ImageBitmap {
    val ints = IntArray(w * h) { px[it].toInt() }
    return Bitmap.createBitmap(ints, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** Re-usable frame buffer for sprites redrawn every animation frame (scenes). */
class FrameBuffer(val w: Int, val h: Int) {
    private val ints = IntArray(w * h)
    private val bmp: Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val image: ImageBitmap = bmp.asImageBitmap()

    fun upload(s: Sprite): ImageBitmap {
        for (i in ints.indices) ints[i] = s.px[i].toInt()
        bmp.setPixels(ints, 0, w, 0, 0, w, h)
        image.prepareToDraw()
        return image
    }
}

/** Small LRU of sprite → bitmap conversions, keyed by anything with a stable equals. */
object BitmapCache {
    private val map = object : LinkedHashMap<Any, ImageBitmap>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Any, ImageBitmap>?) = size > 600
    }

    @Synchronized
    fun get(key: Any, make: () -> Sprite): ImageBitmap = map.getOrPut(key) { make().toImageBitmap() }
}

/** Character bitmap for a pose (gym NPCs, visitors); cached so each pose is converted once. */
fun characterImage(look: com.couplefitness.app.data.MascotLook, fat: Boolean, pose: Pose, frame: Int): ImageBitmap =
    BitmapCache.get(CharKey(look, fat, pose, frame % 8)) { Characters.get(look, fat, pose, frame) }

fun itemImage(id: String): ImageBitmap = BitmapCache.get("item:$id") { ItemSprites.of(id) }
