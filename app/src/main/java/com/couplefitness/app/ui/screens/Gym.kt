package com.couplefitness.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplefitness.app.AppModel
import com.couplefitness.app.data.AppState
import com.couplefitness.app.data.ChestTier
import com.couplefitness.app.data.Gym
import com.couplefitness.app.data.Rarity
import com.couplefitness.app.domain.Catalog
import com.couplefitness.app.domain.Game
import com.couplefitness.app.domain.GymItemDef
import com.couplefitness.app.ui.pixel.*
import com.couplefitness.app.ui.theme.PixelPanel
import com.couplefitness.app.ui.theme.Retro
import com.couplefitness.app.ui.theme.rememberFrame
import kotlinx.coroutines.delay

fun rarityColor(r: Rarity) = when (r) {
    Rarity.COMMON -> Color(0xFFB0B0C0)
    Rarity.RARE -> Color(0xFF4CC9F0)
    Rarity.EPIC -> Color(0xFFC77DFF)
    Rarity.EXTREME -> Color(0xFFFF9F1C)
}

@Composable
fun GymScreen(model: AppModel, state: AppState) {
    val gym = state.gym
    var selected by remember { mutableStateOf<Long?>(null) }
    var opening by remember { mutableStateOf<ChestTier?>(null) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("SALONUM", style = MaterialTheme.typography.titleLarge, color = Retro.gold)
                Text("${Catalog.levelNames[gym.level]} · Seviye ${gym.level + 1}", color = Retro.dim, fontSize = 12.sp)
            }
            Text("${state.points} puan", color = Retro.gold, fontWeight = FontWeight.Bold)
        }

        GymCanvas(gym, selected, Modifier.fillMaxWidth().testTag("gymCanvas")) { x, y ->
            val sel = selected
            if (sel != null) {
                if (Game.canPlace(gym, sel, x, y)) { model.place(sel, x, y); selected = null }
            } else selected = Game.itemAt(gym, x, y)?.uid
        }

        val selItem = gym.items.firstOrNull { it.uid == selected }
        if (selItem != null) {
            val def = Catalog.item(selItem.itemId)
            PixelPanel(Modifier.fillMaxWidth(), color = Retro.panel2, padding = 6.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (selItem.x == null) "${def.name}: yerleştirmek için zemine dokun" else "${def.name}: taşımak için yeni yere dokun",
                        Modifier.weight(1f), fontSize = 12.sp,
                    )
                    if (selItem.x != null) TextButton({ model.storeItem(selItem.uid); selected = null }) { Text("Depoya") }
                    TextButton({ selected = null }) { Text("İptal") }
                }
            }
        }

        // Chests
        PixelPanel(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("SANDIKLARIN", fontWeight = FontWeight.Bold)
                if (state.chests.isEmpty()) Text("3 gün üst üste en az 2 görev yap ya da mağazadan sandık al.", color = Retro.dim, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChestTier.entries.forEach { t ->
                        val n = state.chests.count { it == t }
                        Column(
                            Modifier.weight(1f).border(2.dp, Retro.outline).background(Retro.panel2)
                                .clickable(enabled = n > 0) { opening = t }.padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            SpriteImage(ItemSprites.chest(t), Modifier.size(40.dp))
                            Text("${t.label.substringBefore(' ')} x$n", fontSize = 11.sp)
                            if (n > 0) Text("AÇ", color = Retro.gold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Storage
        val stored = gym.items.filter { it.x == null && !Catalog.item(it.itemId).isExtreme }
        PixelPanel(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("DEPO (${stored.size})", fontWeight = FontWeight.Bold)
                if (stored.isEmpty()) Text("Sandıktan çıkan ya da mağazadan alınan eşyalar burada bekler.", color = Retro.dim, fontSize = 12.sp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(stored, key = { it.uid }) { it2 ->
                        val def = Catalog.item(it2.itemId)
                        Column(
                            Modifier.width(72.dp).border(2.dp, if (selected == it2.uid) Retro.gold else rarityColor(def.rarity))
                                .background(Retro.panel2).clickable { selected = it2.uid }.padding(4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            SpriteImage(ItemSprites.of(def.id), Modifier.size(width = 56.dp, height = 36.dp))
                            Text(def.name, fontSize = 9.sp, textAlign = TextAlign.Center, maxLines = 2)
                        }
                    }
                }
            }
        }
        val extremes = gym.items.filter { Catalog.item(it.itemId).isExtreme }
        if (extremes.size > Catalog.showcaseSlots(gym.level)) {
            Text("Vitrin dolu! ${extremes.size - Catalog.showcaseSlots(gym.level)} ekstrem eşya için salonu büyüt.", color = Retro.dim, fontSize = 12.sp)
        }
    }

    opening?.let { t -> ChestOpenDialog(t, model) { opening = null } }
}

/** Draws the room: wall with showcase on top, tiled floor below; reports taps as floor tiles. */
@Composable
fun GymCanvas(gym: Gym, selected: Long?, modifier: Modifier = Modifier, onTile: (Int, Int) -> Unit) {
    val (cols, rows) = Catalog.gridFor(gym.level)
    val wallTiles = 2.6f
    val frame = rememberFrame(400)
    val onTileState by rememberUpdatedState(onTile)
    Canvas(
        modifier
            .aspectRatio(cols / (rows + wallTiles))
            .border(3.dp, Retro.outline)
            .pointerInput(cols, rows) {
                detectTapGestures { o ->
                    val tile = size.width / cols.toFloat()
                    val fy = o.y - wallTiles * tile
                    if (fy >= 0) onTileState((o.x / tile).toInt(), (fy / tile).toInt())
                }
            }
    ) {
        val tile = size.width / cols
        val px = tile / 16f
        val wallH = wallTiles * tile
        val wall = Color(Catalog.wallColors[gym.wallColor].toInt())
        val floor = Color(Catalog.floorColors[gym.floorColor].toInt())
        // Wall with brick pattern
        drawRect(wall, size = Size(size.width, wallH))
        val brickH = px * 6
        var y = 0f; var r = 0
        while (y < wallH) {
            drawRect(Color.Black.copy(alpha = 0.18f), Offset(0f, y), Size(size.width, px))
            var x = if (r % 2 == 0) 0f else px * 12
            while (x < size.width) { drawRect(Color.Black.copy(alpha = 0.18f), Offset(x, y), Size(px, brickH)); x += px * 24 }
            y += brickH; r++
        }
        drawRect(Color.Black.copy(alpha = 0.35f), Offset(0f, wallH - px * 3), Size(size.width, px * 3)) // skirting

        // Showcase cabinet with extreme gear
        val slots = Catalog.showcaseSlots(gym.level)
        val slotW = tile * 0.9f
        val caseW = slots * slotW + px * 4
        val cx = (size.width - caseW) / 2
        val cy = px * 4
        val caseH = wallH - px * 10
        drawRect(Color(0xFF3B2414), Offset(cx - px * 2, cy - px * 2), Size(caseW + px * 4, caseH + px * 4))
        drawRect(Color(0xFFBDE0FE).copy(alpha = 0.35f), Offset(cx, cy), Size(caseW, caseH))
        val shown = Game.showcase(gym)
        for (i in 0 until slots) {
            val sx = cx + px * 2 + i * slotW
            drawRect(Color(0xFF3B2414), Offset(sx + slotW - px, cy), Size(px, caseH))
            val item = shown.getOrNull(i) ?: continue
            val sp = ItemSprites.of(item.itemId)
            val cell = minOf((slotW - px * 2) / sp.w, (caseH - px * 2) / sp.h)
            drawSprite(sp, Offset(sx + (slotW - sp.w * cell) / 2, cy + (caseH - sp.h * cell) / 2), cell)
            if ((frame + i) % 6 == 0) drawRect(Color.White.copy(alpha = 0.7f), Offset(sx + px * 2, cy + px * 2), Size(px * 2, px * 2)) // glint
        }
        drawRect(Color(0xFFFFD166), Offset(cx, cy + caseH - px * 2), Size(caseW, px)) // shelf light

        // Floor
        for (ty in 0 until rows) for (tx in 0 until cols) {
            val c = if ((tx + ty) % 2 == 0) floor else lerpColor(floor, Color.Black, 0.12f)
            drawRect(c, Offset(tx * tile, wallH + ty * tile), Size(tile + 1, tile + 1))
        }
        // Items (back rows first)
        gym.items.filter { it.x != null && it.y != null }.sortedBy { it.y }.forEach { it2 ->
            val sp = ItemSprites.of(it2.itemId)
            val ox = it2.x!! * tile
            val oy = wallH + it2.y!! * tile
            drawRect(Color.Black.copy(alpha = 0.2f), Offset(ox + px * 2, oy + tile - px * 3), Size(sp.w * px - px * 4, px * 2))
            drawSprite(sp, Offset(ox, oy), px)
            if (it2.uid == selected) {
                drawRect(Color(0xFFFFB703), Offset(ox, oy), Size(sp.w * px, tile), style = Stroke(px * 1.5f))
            }
        }
        if (selected != null) drawGridHints(cols, rows, tile, wallH)
    }
}

private fun DrawScope.drawGridHints(cols: Int, rows: Int, tile: Float, top: Float) {
    for (x in 0..cols) drawRect(Color.White.copy(alpha = 0.15f), Offset(x * tile, top), Size(1.5f, rows * tile))
    for (y in 0..rows) drawRect(Color.White.copy(alpha = 0.15f), Offset(0f, top + y * tile), Size(cols * tile, 1.5f))
}

private fun lerpColor(a: Color, b: Color, t: Float) = Color(
    a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, 1f,
)

@Composable
private fun ChestOpenDialog(tier: ChestTier, model: AppModel, onDone: () -> Unit) {
    var item by remember { mutableStateOf<GymItemDef?>(null) }
    var shaking by remember { mutableStateOf(true) }
    val frame = rememberFrame(80)
    LaunchedEffect(tier) {
        delay(900)
        item = model.openChest(tier)
        shaking = false
    }
    AlertDialog(
        onDismissRequest = { if (!shaking) onDone() },
        title = { Text(tier.label, color = Retro.gold) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val it2 = item
                if (shaking || it2 == null) {
                    val dx = if (frame % 2 == 0) (-4).dp else 4.dp
                    SpriteImage(ItemSprites.chest(tier), Modifier.offset(x = dx).size(96.dp))
                    Text("Açılıyor…")
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        SpriteImage(ItemSprites.chest(tier, open = true), Modifier.size(64.dp).offset(y = 40.dp))
                        SpriteImage(ItemSprites.of(it2.id), Modifier.size(width = 120.dp, height = 90.dp).offset(y = (-20).dp))
                    }
                    Spacer(Modifier.height(30.dp))
                    Text(it2.name, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(it2.rarity.label, color = rarityColor(it2.rarity), fontWeight = FontWeight.Bold)
                    if (it2.isExtreme) Text("EKSTREM EŞYA! Salonunun vitrinine kondu.", color = rarityColor(Rarity.EXTREME), textAlign = TextAlign.Center)
                    else Text("Depoya eklendi. Salonuna yerleştir!", color = Retro.dim)
                }
            }
        },
        confirmButton = { if (!shaking) TextButton(onDone) { Text("Süper!") } },
    )
}
