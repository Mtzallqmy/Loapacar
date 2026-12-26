package com.masalik.yemen.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.masalik.yemen.game.*
import com.masalik.yemen.ui.theme.*
import kotlin.math.roundToInt

@Composable
internal fun MountainCupCard(save: SaveGameSchema, start: (MissionDefinition) -> Unit) {
    var selected by rememberSaveable { mutableStateOf(0) }
    val track = MountainCup.tracks[selected]
    val best = save.missionBestTimesSec[track.id]
    val length = track.finishDistanceM - track.startDistanceM
    val heights = remember(track.id) {
        List(81) { RoadSplineNetwork.sampleAt(track.startDistanceM + length * it / 80f).y }
    }
    val delta = (heights.last() - heights.first()).roundToInt()
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.fillMaxWidth().background(MasalikObsidian.copy(alpha = .94f), shape)
        .border(1.dp, MasalikSky.copy(alpha = .36f), shape).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text("كأس الجبال", color = MasalikIvory, fontWeight = FontWeight.Black, fontSize = 17.sp)
            Text("الذهبية · ${track.targetTimeSec} ث", color = MasalikAmber, fontSize = 12.sp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf("صبر", "ريحان", "سمارة", "الصعود").forEachIndexed { index, name ->
                val active = selected == index
                Box(Modifier.weight(1f).height(48.dp)
                    .background(if (active) MasalikSky else MasalikBorder, RoundedCornerShape(10.dp))
                    .testTag("cup_track_$index").selectable(active, role = Role.Tab) { selected = index },
                    contentAlignment = Alignment.Center) {
                    Text(name, color = if (active) MasalikObsidian else MasalikIvory,
                        fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Text("${length.toInt()} م · ${if (delta >= 0) "صعود" else "نزول"} ${kotlin.math.abs(delta)} م · ${track.weatherPreset.labelAr} · ${track.timeOfDayPreset.labelAr}",
            color = MasalikIvory, fontSize = 11.sp)
        Canvas(Modifier.fillMaxWidth().height(48.dp)) {
            val low = heights.minOrNull()!!
            val range = (heights.maxOrNull()!! - low).coerceAtLeast(1f)
            val pad = 5.dp.toPx()
            fun point(i: Int) = Offset(size.width - pad - (size.width - 2 * pad) * i / 80f,
                size.height - pad - (heights[i] - low) / range * (size.height - pad * 2))
            val line = Path()
            heights.indices.forEach { i ->
                val p = point(i)
                if (i == 0) line.moveTo(p.x, p.y) else line.lineTo(p.x, p.y)
            }
            drawPath(line, MasalikSky, style = Stroke(width = 2.dp.toPx()))
            line.lineTo(pad, size.height)
            line.lineTo(size.width - pad, size.height)
            line.close()
            drawPath(line, Brush.verticalGradient(listOf(MasalikSky.copy(alpha = .38f), MasalikSky.copy(alpha = 0f))))
            for (i in 0..80 step 20) drawCircle(if (i == 0) MasalikEmerald else MasalikAmber, 3.dp.toPx(), point(i))
        }
        if (selected == 0 || selected == 3) {
            Text("طريق صبر · © OpenStreetMap contributors · ODbL 1.0", color = MasalikIvory, fontSize = 10.sp)
            Text("openstreetmap.org/copyright · Mapzen Terrain", color = MasalikMuted, fontSize = 10.sp)
        }
        Text(if (best == null) "اعبر البوابات الأربع بالترتيب وسجّل أول زمن لك"
            else "أفضل زمن  ${MountainCup.clock(best)}  ·  ${MountainCup.medal(best, track.targetTimeSec)}",
            color = if (best == null) MasalikMuted else MasalikEmerald, fontSize = 12.sp)
        Button(onClick = { start(track) }, modifier = Modifier.fillMaxWidth().testTag("cup_start"),
            colors = ButtonDefaults.buttonColors(containerColor = MasalikAmber, contentColor = MasalikObsidian)) {
            Text("ابدأ تحدّي ${track.titleAr}", fontWeight = FontWeight.Bold)
        }
    }
}
