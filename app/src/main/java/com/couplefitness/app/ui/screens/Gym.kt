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
import com.couplefitness.app.data.Friend
import com.couplefitness.app.gym.GymSim
import com.couplefitness.app.gym.Visitor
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

        val visitors by model.myGymVisitors.collectAsState()
        DisposableEffect(Unit) { model.gymOpened(true); onDispose { model.gymOpened(false) } }
        val (sim, tick) = rememberGymSim(gym, visitors)
        GymRoom(gym, sim, tick, selected, Modifier.fillMaxWidth().testTag("gymCanvas")) { x, y ->
            val sel = selected
            if (sel != null) {
                if (Game.canPlace(gym, sel, x, y)) { model.place(sel, x, y); selected = null }
            } else selected = Game.itemAt(gym, x, y)?.uid
        }
        GymStats(sim, tick, visitors)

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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("DEPO (${stored.size})", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (stored.isNotEmpty()) TextButton({ model.autoArrangeGym() }) { Text("Otomatik yerleştir") }
                }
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

/** "3 müşteri · 👁 Ayşe izliyor" line under the room. */
@Composable
private fun GymStats(sim: GymSim, tick: State<Int>, visitors: List<Visitor>) {
    val customers by remember(sim) { derivedStateOf { tick.value; sim.npcs.count { !it.isVisitor } } }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("🏃 $customers müşteri · kapasite ${sim.capacity}", fontSize = 12.sp, color = Retro.dim, modifier = Modifier.weight(1f))
        if (visitors.isNotEmpty()) {
            Text(
                "👁 " + visitors.joinToString { it.name } + " izliyor",
                Modifier.background(Retro.outline).padding(horizontal = 6.dp, vertical = 2.dp).testTag("liveVisitors"),
                color = Color(0xFF4CC9F0), fontSize = 12.sp, fontWeight = FontWeight.Bold,
            )
        }
    }
    if (sim.capacity == 0) Text("Salona ekipman yerleştir: her alet yeni müşteri getirir!", color = Retro.gold, fontSize = 12.sp)
}

/** Full-screen visit to a friend's gym; I walk around in it (and they see me if they're a real friend). */
@Composable
fun FriendGymDialog(model: AppModel, friend: Friend, gym: Gym, onClose: () -> Unit) {
    val me = model.state.collectAsState().value.profile
    DisposableEffect(friend.id) { model.visitFriendGym(friend); onDispose { model.visitFriendGym(null) } }
    val visitors = remember(me) { listOfNotNull(me?.let { Visitor("me", it.name, it.look, isMe = true) }) }
    val (sim, tick) = rememberGymSim(gym, visitors, seed = friend.id + 11)
    androidx.compose.ui.window.Dialog(onClose, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        PixelPanel(Modifier.fillMaxWidth().padding(8.dp).testTag("friendGym")) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${friend.name}'in salonu", style = MaterialTheme.typography.titleMedium, color = Retro.gold)
                Text("${Catalog.levelNames[gym.level]} · ${gym.items.count { it.x != null }} alet", fontSize = 12.sp, color = Retro.dim)
                GymRoom(gym, sim, tick, null, Modifier.fillMaxWidth())
                val ext = gym.items.filter { Catalog.item(it.itemId).isExtreme }
                if (ext.isNotEmpty()) Text("Vitrin: " + ext.joinToString { Catalog.item(it.itemId).name }, fontSize = 12.sp, color = rarityColor(Rarity.EXTREME))
                Text(
                    if (friend.remoteUid != null) "👁 Sen de salonda bir karakter olarak görünüyorsun; ${friend.name} seni görebilir."
                    else "👁 Salonda sarı simgeyle dolaşan sensin.",
                    fontSize = 11.sp, color = Retro.dim,
                )
                TextButton(onClose, Modifier.align(Alignment.End)) { Text("Kapat") }
            }
        }
    }
}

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
