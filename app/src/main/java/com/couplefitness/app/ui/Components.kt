package com.couplefitness.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplefitness.app.data.MascotLook
import com.couplefitness.app.domain.Curse
import com.couplefitness.app.data.MainTask
import com.couplefitness.app.ui.pixel.*
import com.couplefitness.app.ui.theme.Retro
import com.couplefitness.app.ui.theme.rememberFrame

/** Picks the playlist for a mascot that only knows its mood (0–2). */
fun moodActivities(mood: Int, curse: Curse?, hour: Int): List<Activity> = when {
    curse != null -> activitiesFor(emptySet(), curse, hour)
    mood >= 2 -> listOf(Activity.CHEER, Activity.WALK, Activity.LIFT, Activity.DRINK, Activity.RUN)
    mood == 1 -> activitiesFor(setOf(MainTask.WATER, MainTask.SLEEP), null, hour)
    else -> listOf(Activity.IDLE, Activity.WALK, Activity.SAD, Activity.DRINK)
}

/**
 * A pixel world with the mascot doing [act]; re-rendered every frame into one reused bitmap.
 * [sceneW] x [sceneH] are logical pixels; the canvas keeps their aspect ratio.
 */
@Composable
fun PixelScene(
    look: MascotLook,
    curse: Curse?,
    act: Activity,
    seed: Int,
    hour: Int,
    sceneW: Int,
    sceneH: Int,
    frame: Int,
    modifier: Modifier = Modifier,
) {
    val sprite = remember(sceneW, sceneH) { Sprite(sceneW, sceneH) }
    val buffer = remember(sceneW, sceneH) { FrameBuffer(sceneW, sceneH) }
    Canvas(modifier.aspectRatio(sceneW / sceneH.toFloat())) {
        renderScene(sprite, look, curse, act, frame, seed, hour)
        drawImage(
            buffer.upload(sprite),
            dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt()),
            filterQuality = FilterQuality.None,
        )
    }
}

/** Which activity of [acts] is showing: changes every ~4 s, tap skips ahead. */
@Composable
fun rememberActivity(acts: List<Activity>, seed: Int, frame: Int, manual: Int): Activity =
    acts[Math.floorMod(frame / 32 + seed + manual, acts.size)]

/**
 * The red box with a mascot living in its little world. Friends and previews use this; the home screen's
 * own mascot uses the bigger [HeroMascot].
 */
@Composable
fun MascotBox(
    look: MascotLook,
    curse: Curse?,
    mood: Int,
    name: String,
    size: Dp,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
    badge: String? = null,
    /** Emoji speech bubble (a friend's reaction), shown in the top-left corner. */
    bubble: String? = null,
    acts: List<Activity>? = null,
    seed: Int = 0,
    hour: Int = 12,
    onClick: (() -> Unit)? = null,
) {
    val frame = rememberFrame(125)
    var manual by remember { mutableIntStateOf(0) }
    val playlist = acts ?: moodActivities(mood, curse, hour)
    val act = rememberActivity(playlist, seed, frame, manual)
    // The whole tile (box + name) is the touch target.
    Column(
        modifier.width(size + 8.dp).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier.clickable { manual++ }),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(size).border(3.dp, if (highlight) Retro.gold else Retro.red).padding(3.dp)) {
            if (size < 64.dp) {
                SpriteImage(portrait(look), Modifier.fillMaxSize())
            } else {
                PixelScene(look, curse, act, seed, hour, 48, 48, frame, Modifier.fillMaxSize())
            }
            if (bubble != null) {
                Text(
                    bubble,
                    Modifier.align(Alignment.TopStart).padding(2.dp).background(Color.White).border(2.dp, Retro.outline).padding(horizontal = 2.dp),
                    fontSize = 14.sp,
                )
            }
            if (badge != null) {
                Text(
                    badge,
                    Modifier.align(Alignment.TopEnd).background(Retro.outline).padding(horizontal = 3.dp),
                    color = Retro.gold, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
        if (name.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                name,
                style = MaterialTheme.typography.labelMedium,
                color = if (curse != null) Retro.red else Retro.ink,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Full-width hero card for my own mascot: a big scrolling nature scene where it walks, runs,
 * lifts and drinks water (or suffers its nickname). Tap to see the next activity.
 */
@Composable
fun HeroMascot(
    look: MascotLook,
    curse: Curse?,
    done: Set<MainTask>,
    name: String,
    hour: Int,
    modifier: Modifier = Modifier,
    acts: List<Activity>? = null,
) {
    val frame = rememberFrame(125)
    var manual by remember { mutableIntStateOf(0) }
    val playlist = acts ?: activitiesFor(done, curse, hour)
    val act = rememberActivity(playlist, 0, frame, manual)
    Box(
        modifier.fillMaxWidth().border(3.dp, Retro.red).padding(3.dp).clickable { manual++ }.testTag("heroMascot"),
    ) {
        PixelScene(look, curse, act, 3, hour, 112, 60, frame, Modifier.fillMaxWidth())
        Text(
            name,
            Modifier.align(Alignment.TopStart).padding(4.dp).background(Retro.outline.copy(alpha = 0.8f)).padding(horizontal = 6.dp, vertical = 2.dp),
            color = if (curse != null) Retro.red else Retro.gold, fontWeight = FontWeight.Bold, fontSize = 14.sp,
        )
        Text(
            "${done.size}/4",
            Modifier.align(Alignment.TopEnd).padding(4.dp).background(Retro.outline).padding(horizontal = 6.dp, vertical = 2.dp),
            color = if (done.size >= 2) Retro.green else Retro.gold, fontWeight = FontWeight.Bold, fontSize = 13.sp,
        )
        Text(
            "${act.emoji} ${act.label}",
            Modifier.align(Alignment.BottomStart).padding(4.dp).background(Retro.outline.copy(alpha = 0.75f)).padding(horizontal = 6.dp, vertical = 2.dp),
            color = Color.White, fontSize = 11.sp,
        )
        Text(
            "▶",
            Modifier.align(Alignment.BottomEnd).padding(4.dp).background(Retro.outline.copy(alpha = 0.75f)).padding(horizontal = 6.dp, vertical = 2.dp),
            color = Retro.gold, fontSize = 11.sp,
        )
    }
}

@Composable
fun StatChip(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier.border(2.dp, Retro.outline).background(Retro.panel2).padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, color = color, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(label, color = Retro.dim, fontSize = 10.sp)
    }
}

/** Blocky progress bar made of segments. */
@Composable
fun PixelBar(progress: Float, color: Color, modifier: Modifier = Modifier, segments: Int = 20) {
    val filled = (progress.coerceIn(0f, 1f) * segments).toInt()
    Row(modifier.height(10.dp).border(2.dp, Retro.outline).background(Retro.outline).padding(2.dp), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
        repeat(segments) { i ->
            Box(Modifier.weight(1f).fillMaxHeight().background(if (i < filled) color else Retro.panel2))
        }
    }
}
