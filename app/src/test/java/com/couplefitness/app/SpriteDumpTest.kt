package com.couplefitness.app

import com.couplefitness.app.data.MascotLook
import com.couplefitness.app.domain.Curse
import com.couplefitness.app.ui.pixel.*
import java.io.File
import org.junit.Test

/** Dev helper: writes sprite sheets to build/spritedump when DUMP_SPRITES is set. */
class SpriteDumpTest {
    private fun save(s: Sprite, name: String, scale: Int = 4) {
        // Binary PPM (magenta = transparent); convert with any image tool.
        val dir = File("build/spritedump").apply { mkdirs() }
        val out = java.io.ByteArrayOutputStream()
        out.write("P6 ${s.w * scale} ${s.h * scale} 255\n".toByteArray())
        for (y in 0 until s.h * scale) for (x in 0 until s.w * scale) {
            val c = s[x / scale, y / scale]
            if (c == 0L) { out.write(255); out.write(0); out.write(255) } else { out.write(((c shr 16) and 0xFF).toInt()); out.write(((c shr 8) and 0xFF).toInt()); out.write((c and 0xFF).toInt()) }
        }
        File(dir, "$name.ppm").writeBytes(out.toByteArray())
    }

    @Test
    fun dump() {
        if (System.getenv("DUMP_SPRITES") == null) return
        val look = MascotLook(skin = 1, hair = 0, hairStyle = 0, shirt = 0)
        val sheet = Sprite(112 * 4, 60 * 8)
        val acts = Activity.entries.filter { it.ordinal <= Activity.WADDLE.ordinal }
        acts.forEachIndexed { i, a ->
            val sc = Sprite(112, 60)
            val curse = when (a) { Activity.WADDLE, Activity.EAT -> Curse.FAT; else -> null }
            renderScene(sc, look.copy(hairStyle = i % 5, shirt = i % 7, hat = if (i == 3) 1 else 0), curse, a, i * 3, i, if (i == 6) 21 else if (i == 4) 18 else 12)
            sheet.blit(sc, (i % 4) * 112, (i / 4) * 60)
        }
        save(sheet, "scenes", 2)
        val chars = Sprite(36 * 14, 40 * 2)
        Activity.entries.forEachIndexed { i, a ->
            val c = Characters.get(look.copy(hairStyle = i % 5), false, poseFor(a, 1))
            chars.blit(c, (i % 14) * 36, (i / 14) * 40)
        }
        save(chars, "chars", 4)
    }
}
