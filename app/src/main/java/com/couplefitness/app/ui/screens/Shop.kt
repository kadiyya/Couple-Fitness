package com.couplefitness.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplefitness.app.AppModel
import com.couplefitness.app.data.AppState
import com.couplefitness.app.data.ChestTier
import com.couplefitness.app.data.Rarity
import com.couplefitness.app.domain.Catalog
import com.couplefitness.app.domain.Cosmetics
import com.couplefitness.app.data.MascotLook
import com.couplefitness.app.ui.pixel.mascotSprite
import androidx.compose.ui.platform.testTag
import com.couplefitness.app.ui.pixel.ItemSprites
import com.couplefitness.app.ui.pixel.SpriteImage
import com.couplefitness.app.ui.theme.PixelPanel
import com.couplefitness.app.ui.theme.Retro

@Composable
fun ShopScreen(model: AppModel, state: AppState) {
    val gym = state.gym
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("MAĞAZA", style = MaterialTheme.typography.titleLarge, color = Retro.gold, modifier = Modifier.weight(1f))
            Text("${state.points} puan", color = Retro.gold, fontWeight = FontWeight.Bold)
        }

        Section("Maskot aksesuarları") {
            Text("Aldığın aksesuar maskotuna takılır; Profil'den değiştirebilirsin. Arkadaşların da görür!", fontSize = 11.sp, color = Retro.dim)
            Cosmetics.all.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { c ->
                        val owned = c.id in state.cosmetics
                        val look = (state.profile?.look ?: MascotLook()).let {
                            if (c.slot == Cosmetics.Slot.HAT) it.copy(hat = c.index, glasses = 0) else it.copy(glasses = c.index, hat = 0)
                        }
                        Column(
                            Modifier.weight(1f).border(2.dp, if (owned) Retro.green else Retro.outline).background(Retro.panel2)
                                .clickable(enabled = !owned && state.points >= c.price) { model.buyCosmetic(c.id) }.padding(4.dp)
                                .testTag("cosmetic_${c.id}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            SpriteImage(mascotSprite(look, null, 1, 0), Modifier.size(44.dp))
                            Text(c.name, fontSize = 9.sp, textAlign = TextAlign.Center, maxLines = 2, minLines = 2)
                            Text(if (owned) "Sende ✓" else "${c.price}", color = if (owned) Retro.green else if (state.points >= c.price) Retro.gold else Retro.dim, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        Section("Sandıklar") {
            Text("Ekstrem eşya (yamaç paraşütü, wingsuit…) şansı: Bronz %2 · Gümüş %6 · Altın %15", fontSize = 11.sp, color = Retro.dim)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChestTier.entries.forEach { t ->
                    BuyTile(Modifier.weight(1f), t.label, t.price, state.points >= t.price, { SpriteImage(ItemSprites.chest(t), Modifier.size(40.dp)) }) { model.buyChest(t) }
                }
            }
        }

        Section("Salonu büyüt") {
            if (gym.level >= Catalog.maxLevel) Text("Salonun en büyük boyutta! 🏟", color = Retro.dim)
            else {
                val cost = Catalog.upgradeCosts[gym.level]
                val (c, r) = Catalog.gridFor(gym.level + 1)
                Text("${Catalog.levelNames[gym.level]} → ${Catalog.levelNames[gym.level + 1]} ($c×$r zemin, ${Catalog.showcaseSlots(gym.level + 1)} vitrin yeri)", fontSize = 12.sp)
                Button({ model.upgradeGym() }, enabled = state.points >= cost) { Text("$cost puan") }
            }
        }

        Section("Duvar boyası (${Catalog.COLOR_PRICE} puan)") {
            ColorRow(Catalog.wallColors, gym.wallColor, gym.ownedWallColors) { model.wall(it) }
        }
        Section("Zemin (${Catalog.COLOR_PRICE} puan)") {
            ColorRow(Catalog.floorColors, gym.floorColor, gym.ownedFloorColors) { model.floor(it) }
        }

        Section("Ekipman") {
            Catalog.items.filter { it.rarity != Rarity.EXTREME }.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { def ->
                        val price = def.shopPrice!!
                        BuyTile(Modifier.weight(1f), def.name, price, state.points >= price, {
                            SpriteImage(ItemSprites.of(def.id), Modifier.size(width = 64.dp, height = 40.dp))
                        }, border = rarityColor(def.rarity)) { model.buyItem(def.id) }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    PixelPanel(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title.uppercase(), fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun BuyTile(
    modifier: Modifier, name: String, price: Int, affordable: Boolean,
    icon: @Composable () -> Unit, border: Color = Retro.outline, onBuy: () -> Unit,
) {
    Column(
        modifier.border(2.dp, border).background(Retro.panel2).clickable(enabled = affordable, onClick = onBuy).padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        icon()
        Text(name, fontSize = 10.sp, textAlign = TextAlign.Center, maxLines = 2, minLines = 2)
        Text("$price", color = if (affordable) Retro.gold else Retro.dim, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}

@Composable
private fun ColorRow(colors: List<Long>, current: Int, owned: Set<Int>, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        colors.forEachIndexed { i, c ->
            Box(
                Modifier.size(36.dp).border(if (i == current) 3.dp else 2.dp, if (i == current) Retro.gold else Retro.outline)
                    .background(Color(c.toInt())).clickable { onPick(i) },
                contentAlignment = Alignment.Center,
            ) { if (i !in owned) Text("🔒", fontSize = 12.sp) }
        }
    }
}
