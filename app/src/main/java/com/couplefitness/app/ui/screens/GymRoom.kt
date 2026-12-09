package com.couplefitness.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplefitness.app.data.Gym
import com.couplefitness.app.domain.Catalog
import com.couplefitness.app.domain.Game
import com.couplefitness.app.gym.Bubble
import com.couplefitness.app.gym.GymSim
import com.couplefitness.app.gym.Npc
import com.couplefitness.app.gym.NpcState
import com.couplefitness.app.gym.Visitor
import com.couplefitness.app.ui.pixel.*
import com.couplefitness.app.ui.theme.LocalAnimate
import com.couplefitness.app.ui.theme.Retro

/** Room geometry in sprite pixels: 16px tiles, a tall back wall, thin side and front walls. */
object RoomGeo {
    const val T = 16
    const val SIDE = 6
    const val WALL = 40
    const val BOTTOM = 8
    fun width(cols: Int) = cols * T + 2 * SIDE
    fun height(rows: Int) = WALL + rows * T + BOTTOM
}

/** Keeps a [GymSim] running for [gym] while it's on screen (or pre-simulated for still screenshots). */
@Composable
fun rememberGymSim(gym: Gym, visitors: List<Visitor>, seed: Long = 7L): Pair<GymSim, State<Int>> {
    val sim = remember(seed) { GymSim(gym, seed) }
    if (sim.gym != gym) sim.setGym(gym)
    val animate = LocalAnimate.current
    remember(sim) { if (!animate) sim.step(40_000); true } // still screenshots: show a busy gym
    remember(sim, visitors) { sim.setVisitors(visitors); if (!animate && visitors.isNotEmpty()) sim.step(15_000); visitors }
    val tick = remember { mutableIntStateOf(0) }
    if (animate) {
        LaunchedEffect(sim) {
            var last = withFrameNanos { it }
            while (true) {
                withFrameNanos { now ->
                    sim.step(((now - last) / 1_000_000L).coerceIn(0L, 200L))
                    last = now
                    tick.intValue++
                }
            }
        }
    }
    return sim to tick
}

/**
 * Top-down (3/4 view) gym: back wall with windows and the showcase cabinet, a tiled floor with equipment,
 * a door at the front. NPC customers and live visitors are drawn depth-sorted with the equipment.
 */
@Composable
fun GymRoom(
    gym: Gym,
    sim: GymSim,
    tick: State<Int>,
    selected: Long?,
    modifier: Modifier = Modifier,
    onTile: ((Int, Int) -> Unit)? = null,
) {
    val (cols, rows) = Catalog.gridFor(gym.level)
    val w = RoomGeo.width(cols); val h = RoomGeo.height(rows)
    val staticKey = listOf(gym.level, gym.wallColor, gym.floorColor, Game.showcase(gym).map { it.itemId })
    val room: ImageBitmap = remember(staticKey) { roomSprite(gym).toImageBitmap() }
    val measurer = rememberTextMeasurer()
    val onTileState by rememberUpdatedState(onTile)
    Canvas(
        modifier
            .aspectRatio(w / h.toFloat())
            .border(3.dp, Retro.outline)
            .pointerInput(cols, rows) {
                detectTapGestures { o ->
                    val s = size.width / w.toFloat()
                    val tx = ((o.x / s - RoomGeo.SIDE) / RoomGeo.T).toInt()
                    val ty = ((o.y / s - RoomGeo.WALL) / RoomGeo.T)
                    if (ty >= 0 && tx in 0 until cols && ty.toInt() < rows) onTileState?.invoke(tx, ty.toInt())
                }
            }
    ) {
        tick.value // redraw every simulation tick
        val frame = (sim.timeMs / 125).toInt()
        val s = size.width / w
        fun img(b: ImageBitmap, x: Float, y: Float, k: Float = 1f) = drawImage(
            b, dstOffset = IntOffset((x * s).toInt(), (y * s).toInt()),
            dstSize = IntSize((b.width * s * k).toInt() + 1, (b.height * s * k).toInt() + 1), filterQuality = FilterQuality.None,
        )
        img(room, 0f, 0f)
        // Showcase glints.
        val (cabX, cabY) = showcaseOrigin(gym)
        Game.showcase(gym).forEachIndexed { i, _ ->
            if ((frame / 3 + i * 5) % 16 == 0) drawRect(Color.White.copy(alpha = 0.8f), Offset((cabX + 4 + i * GymSim.SLOT_PX) * s, (cabY + 5) * s), Size(2 * s, 2 * s))
        }

        // Depth-sorted equipment and people.
        data class D(val key: Float, val draw: () -> Unit)
        val list = mutableListOf<D>()
        for (it in gym.items) {
            val x = it.x ?: continue; val y = it.y ?: continue
            val def = Catalog.item(it.itemId)
            val base = RoomGeo.WALL + (y + 1) * RoomGeo.T
            list += D(base.toFloat()) {
                val left = RoomGeo.SIDE + x * RoomGeo.T
                drawRect(Color.Black.copy(alpha = 0.22f), Offset((left + 2) * s, (base - 5) * s), Size((def.width * RoomGeo.T - 4) * s, 4 * s))
                img(itemImage(it.itemId), left.toFloat(), (base - ItemSprites.H).toFloat())
                if (it.uid == selected) drawRect(Retro.gold, Offset(left * s, (base - RoomGeo.T) * s), Size(def.width * RoomGeo.T * s, RoomGeo.T * s), style = Stroke(1.5f * s))
                if (it.itemId == "speaker") note(this, (left + 10f + (frame % 8)) * s, (base - 30f - (frame % 12)) * s, s)
            }
        }
        for (n in sim.npcs) {
            val px = RoomGeo.SIDE + n.x * RoomGeo.T
            val py = RoomGeo.WALL + n.y * RoomGeo.T
            val onItem = n.onItemUid?.let { u -> gym.items.firstOrNull { it.uid == u }?.y }
            val key = if (onItem != null) RoomGeo.WALL + (onItem + 1) * RoomGeo.T + 0.5f else py
            list += D(key) { drawNpc(n, px, py, s, frame, ::img) }
        }
        list.sortedBy { it.key }.forEach { it.draw() }

        // Name tags last so they're never covered.
        for (n in sim.npcs) {
            val v = n.visitor ?: continue
            val px = RoomGeo.SIDE + n.x * RoomGeo.T
            val py = RoomGeo.WALL + n.y * RoomGeo.T
            val text = if (v.isMe) "SEN" else v.name
            val style = TextStyle(color = if (v.isMe) Retro.gold else Color(0xFF4CC9F0), fontSize = 9.sp, fontWeight = FontWeight.Bold, background = Color(0xCC1B1B2F))
            val layout = measurer.measure(text, style)
            drawText(layout, topLeft = Offset(px * s - layout.size.width / 2f, (py - 50 * NPC_SCALE) * s - layout.size.height))
        }

        if (selected != null) {
            for (x in 0..cols) drawRect(Color.White.copy(alpha = 0.18f), Offset((RoomGeo.SIDE + x * RoomGeo.T) * s, RoomGeo.WALL * s), Size(1.5f, rows * RoomGeo.T * s))
            for (y in 0..rows) drawRect(Color.White.copy(alpha = 0.18f), Offset(RoomGeo.SIDE * s, (RoomGeo.WALL + y * RoomGeo.T) * s), Size(cols * RoomGeo.T * s, 1.5f))
            val (dx, dy) = Catalog.doorFor(gym.level)
            drawRect(Retro.red.copy(alpha = 0.35f), Offset((RoomGeo.SIDE + dx * RoomGeo.T) * s, (RoomGeo.WALL + dy * RoomGeo.T) * s), Size(RoomGeo.T * s, RoomGeo.T * s))
        }
    }
}

/** People are drawn a bit smaller than the mascot screens' 1:1 so a busy gym stays readable. */
private const val NPC_SCALE = 0.75f

private fun DrawScope.drawNpc(n: Npc, px: Float, py: Float, s: Float, frame: Int, img: (ImageBitmap, Float, Float, Float) -> Unit) {
    val k = NPC_SCALE
    var pose = poseFor(n.activity, n.frame)
    if (n.facing == Facing.LEFT && pose.facing == Facing.RIGHT) pose = pose.copy(facing = Facing.LEFT)
    if (n.facing == Facing.FRONT && pose.facing == Facing.BACK) pose = pose.copy(facing = Facing.FRONT)
    val b = characterImage(n.look, n.fat, pose, n.frame)
    // Ground shadow.
    if (n.onItemUid == null) drawOval(Color.Black.copy(alpha = 0.25f), Offset((px - 5) * s, (py - 2) * s), Size(10 * s, 3 * s))
    if (pose.lying) img(b, px - 18 * k, py - (b.height - 1) * k, k) else img(b, px - 16 * k, py - (CHAR_H - 1) * k, k)
    val headY = if (pose.lying) py - 14 * k else py - 37 * k
    if (n.state == NpcState.FALLEN) {
        for (i in 0 until 3) {
            val a = (frame + i * 4) % 12 / 12f * 6.283f
            val sx = px - 8 + kotlin.math.cos(a) * 7; val sy = headY + 6 + kotlin.math.sin(a) * 2.5f
            star(this, sx * s, sy * s, s)
        }
    }
    val v = n.visitor
    if (v != null) {
        // Live viewer: a glowing eye badge above the head.
        val c = if (v.isMe) Retro.gold else Color(0xFF4CC9F0)
        val cy = headY - 6 + if ((frame / 4) % 2 == 0) 0 else -1
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(px * s, (cy - 5) * s); lineTo((px + 5) * s, cy * s); lineTo(px * s, (cy + 5) * s); lineTo((px - 5) * s, cy * s); close()
        }
        drawPath(path, Color(0xFF1B1B2F)); drawPath(path, c, style = Stroke(1.2f * s))
        drawOval(Color.White, Offset((px - 2.5f) * s, (cy - 1.5f) * s), Size(5 * s, 3 * s))
        drawRect(Color(0xFF1B1B2F), Offset((px - 0.8f) * s, (cy - 0.8f) * s), Size(1.6f * s, 1.6f * s))
    }
    n.bubble?.let { bubble(this, it, px + 7, headY - 4, s, frame) }
}

private fun bubble(d: DrawScope, b: Bubble, x: Float, y: Float, s: Float, frame: Int) = with(d) {
    if (b == Bubble.NOTE) { note(this, (x + frame % 4) * s, (y - frame % 6) * s, s); return@with }
    if (b == Bubble.SWEAT) { drawRect(Color(0xFF4CC9F0), Offset((x - 4) * s, (y + 6 + frame % 3) * s), Size(2 * s, 3 * s)); return@with }
    drawRect(Color(0xFF1B1B2F), Offset((x - 1) * s, (y - 9) * s), Size(11 * s, 10 * s))
    drawRect(Color.White, Offset(x * s, (y - 8) * s), Size(9 * s, 8 * s))
    drawRect(Color.White, Offset((x + 1) * s, (y - 1) * s), Size(2 * s, 2 * s))
    val c = when (b) { Bubble.HEART -> Color(0xFFE63946); Bubble.STAR -> Color(0xFFFFB703); Bubble.THUMBS -> Color(0xFF2A9D8F); else -> Color(0xFF1B1B2F) }
    when (b) {
        Bubble.WOW -> { drawRect(c, Offset((x + 4) * s, (y - 7) * s), Size(1.5f * s, 4 * s)); drawRect(c, Offset((x + 4) * s, (y - 2) * s), Size(1.5f * s, 1.2f * s)) }
        Bubble.HEART -> {
            drawRect(c, Offset((x + 2) * s, (y - 6) * s), Size(2 * s, 2 * s)); drawRect(c, Offset((x + 5) * s, (y - 6) * s), Size(2 * s, 2 * s))
            drawRect(c, Offset((x + 2) * s, (y - 5) * s), Size(5 * s, 2 * s)); drawRect(c, Offset((x + 3) * s, (y - 3) * s), Size(3 * s, 1 * s)); drawRect(c, Offset((x + 4) * s, (y - 2) * s), Size(1 * s, 1 * s))
        }
        Bubble.STAR -> star(this, (x + 4.5f) * s, (y - 4) * s, s * 1.3f, c)
        Bubble.THUMBS -> { drawRect(c, Offset((x + 3) * s, (y - 7) * s), Size(2 * s, 3 * s)); drawRect(c, Offset((x + 2) * s, (y - 4) * s), Size(5 * s, 3 * s)) }
        else -> Unit
    }
}

private fun star(d: DrawScope, cx: Float, cy: Float, s: Float, c: Color = Color(0xFFFFD166)) = with(d) {
    drawRect(c, Offset(cx - 0.5f * s, cy - 2 * s), Size(s, 4 * s))
    drawRect(c, Offset(cx - 2 * s, cy - 0.5f * s), Size(4 * s, s))
}

private fun note(d: DrawScope, x: Float, y: Float, s: Float) = with(d) {
    val c = Color(0xFFFF70A6)
    drawRect(c, Offset(x, y), Size(s, 5 * s)); drawRect(c, Offset(x, y), Size(3 * s, s)); drawRect(c, Offset(x - 2 * s, y + 4 * s), Size(3 * s, 2 * s))
}

/** Top-left of the showcase cabinet, in room pixels. */
private fun showcaseOrigin(gym: Gym): Pair<Int, Int> {
    val (cols, _) = Catalog.gridFor(gym.level)
    val slots = Catalog.showcaseSlots(gym.level)
    val cabW = slots * GymSim.SLOT_PX + 4
    val (from, _) = GymSim.showcaseColumns(cols, gym.level)
    val x = RoomGeo.SIDE + from * RoomGeo.T + ((((cabW + 15) / 16) * 16 - cabW) / 2)
    return x to 4
}

/** The static part of the room: walls, windows, the showcase cabinet with extreme gear, the floor and the door. */
fun roomSprite(gym: Gym): Sprite {
    val (cols, rows) = Catalog.gridFor(gym.level)
    val w = RoomGeo.width(cols); val h = RoomGeo.height(rows)
    val s = Sprite(w, h)
    val wall = Catalog.wallColors[gym.wallColor.mod(Catalog.wallColors.size)]
    val wallTop = darken(darken(wall))
    val floor = Catalog.floorColors[gym.floorColor.mod(Catalog.floorColors.size)]
    val W = RoomGeo.WALL; val T = RoomGeo.T; val SD = RoomGeo.SIDE

    // Back wall: cap, bricks, skirting.
    s.rect(0, 0, w, W, wall)
    s.rect(0, 0, w, 4, wallTop)
    for (y in 6 until W - 3 step 5) {
        s.hline(0, y, w, darken(wall))
        val off = if ((y / 5) % 2 == 0) 0 else 6
        for (x in off until w step 12) s.vline(x, y + 1, 4, darken(wall))
    }
    s.rect(0, W - 4, w, 4, darken(darken(wall)))
    s.hline(0, W - 4, w, lighten(wall))

    // Windows either side of the showcase.
    val (cabX, cabY) = showcaseOrigin(gym)
    val slots = Catalog.showcaseSlots(gym.level)
    val cabW = slots * GymSim.SLOT_PX + 4
    var wx = SD + 6
    while (wx + 22 < cabX - 4) { window(s, wx, 9); wx += 30 }
    wx = cabX + cabW + 8
    while (wx + 22 < w - SD - 2) { window(s, wx, 9); wx += 30 }

    // Showcase cabinet with the extreme gear.
    val cabH = W - 2 - cabY
    s.rect(cabX - 2, cabY - 2, cabW + 4, cabH + 3, 0xFF3B2414L)
    s.rect(cabX, cabY, cabW, cabH - 2, 0xFF9DC4E0L)
    s.hline(cabX, cabY + cabH - 4, cabW, P.GOLD)
    for ((i, item) in Game.showcase(gym).withIndex()) {
        val sx = cabX + 2 + i * GymSim.SLOT_PX
        s.blit(ItemSprites.of(item.itemId), sx + 1, cabY + cabH - 4 - 25)
    }
    for (i in 1 until slots) s.vline(cabX + 2 + i * GymSim.SLOT_PX - 1, cabY, cabH - 3, 0xFF3B2414L)
    s.line(cabX + 2, cabY + 8, cabX + 8, cabY + 2, 0xFFCDE6F5L)

    // Floor tiles.
    for (ty in 0 until rows) for (tx in 0 until cols) {
        val c = if ((tx + ty) % 2 == 0) floor else darken(floor).let { mix(floor, it, 0.4) }
        val x0 = SD + tx * T; val y0 = W + ty * T
        s.rect(x0, y0, T, T, c)
        s.hline(x0, y0, T, lighten(c).let { mix(c, it, 0.4) })
        s.set(x0 + 4 + (tx * 7 + ty * 3) % 8, y0 + 5 + (tx + ty * 5) % 7, darken(c))
    }
    // Shadow cast by the back wall.
    for (x in SD until w - SD) { s.set(x, W, darken(floor)); if (x % 2 == 0) s.set(x, W + 1, darken(floor)) }

    // Side walls (seen from above) and the front wall with the door gap.
    s.rect(0, 4, SD, h - 4, wallTop); s.vline(SD - 1, W, h - W, darken(wallTop))
    s.rect(w - SD, 4, SD, h - 4, wallTop); s.vline(w - SD, W, h - W, darken(wallTop))
    val by = h - RoomGeo.BOTTOM
    s.rect(0, by, w, RoomGeo.BOTTOM, wallTop); s.hline(0, by, w, darken(wallTop))
    val (dx, dy) = Catalog.doorFor(gym.level)
    val doorX = SD + dx * T
    s.rect(doorX, by, T, RoomGeo.BOTTOM, floor)
    s.rect(doorX + 1, W + dy * T + 4, T - 2, T - 4 + RoomGeo.BOTTOM - 2, 0xFF9D0208L)
    s.rect(doorX + 2, W + dy * T + 5, T - 4, T - 6 + RoomGeo.BOTTOM - 2, 0xFFC1121FL)
    s.vline(doorX - 1, by, RoomGeo.BOTTOM, P.GOLD); s.vline(doorX + T, by, RoomGeo.BOTTOM, P.GOLD)
    return s
}

private fun window(s: Sprite, x: Int, y: Int) {
    s.rect(x - 1, y - 1, 24, 18, P.DBROWN)
    s.rect(x, y, 22, 16, 0xFF8ECAE6L)
    s.rect(x, y + 10, 22, 6, 0xFF52B788L)
    s.disc(x + 16, y + 4, 2, P.YELLOW)
    s.hline(x + 2, y + 3, 5, P.WHITE); s.hline(x + 4, y + 2, 3, P.WHITE)
    s.vline(x + 11, y, 16, P.DBROWN); s.hline(x, y + 8, 22, P.DBROWN)
}
