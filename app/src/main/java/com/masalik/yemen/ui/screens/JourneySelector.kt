package com.masalik.yemen.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.masalik.yemen.game.*
import com.masalik.yemen.ui.theme.*

@Composable
internal fun JourneySelector(onStart: (MissionDefinition) -> Unit, modifier: Modifier = Modifier, save: SaveGameSchema = SaveGameSchema()) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val entries = YemenJourneys.all.filterNot { it == YemenJourneys.taizRoutes.last() }
    var mainRoad by rememberSaveable { mutableStateOf(false) }
    val journey = if (selected == 0 && mainRoad) YemenJourneys.taizRoutes.last() else entries[selected]
    var evening by rememberSaveable { mutableStateOf(false) }
    val m = if (selected == 0 && evening) journey.mission.copy(timeOfDayPreset = TimeOfDayPreset.SUNSET)
        else journey.mission
    val accent = when (selected) {
        0 -> if (evening) Color(0xFF9BD4DC) else Color(0xFFE8B88B)
        1 -> Color(0xFFA4D49C)
        2 -> Color(0xFFF0BB85)
        else -> Color(0xFF92DADD)
    }
    val profile = remember(journey) { journey.elevationProfile() }
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(Color(0xEF14201F)).padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text("رحلات اليمن", color = MasalikIvory, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        entries.chunked(6).forEachIndexed { row, group ->
            Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                group.forEachIndexed { index, entry ->
                    val i = row * 6 + index
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                        .background(if (selected==i) accent else Color.White.copy(alpha=.08f))
                        .selectable(selected==i, role=Role.Tab) { selected=i }
                        .padding(vertical=5.dp), contentAlignment=androidx.compose.ui.Alignment.Center) {
                        Text(if (i == 0) "تعز" else entry.place, color=if (selected==i) Color(0xFF10201A) else MasalikIvory, fontSize=12.sp)
                    }
                }
            }
        }
        if (selected == 0) {
            JourneyChoices(listOf("شارع السوق", "الشارع الرئيسي"), if (mainRoad) 1 else 0, accent) { mainRoad = it == 1 }
            JourneyChoices(listOf("صباح السوق", "غروب ممطر"), if (evening) 1 else 0, accent) { evening = it == 1 }
        }
        Text(m.titleAr, color=accent, fontSize=20.sp, fontWeight=FontWeight.Bold)
        Text(m.descriptionAr, color=MasalikIvory, fontSize=12.sp, lineHeight=17.sp)
        Canvas(Modifier.fillMaxWidth().height(38.dp)) {
            val low = profile.samples.minOf { it.second }
            val range = (profile.samples.maxOf { it.second } - low).coerceAtLeast(4f)
            fun x(metres: Float) = size.width * (1f - metres / profile.length.coerceAtLeast(1f))
            fun y(v: Float) = size.height*(.87f-.70f*(v-low)/range)
            val path = Path()
            profile.samples.forEachIndexed { i, (metres, height) ->
                if (i == 0) path.moveTo(x(metres), y(height)) else path.lineTo(x(metres), y(height))
            }
            drawPath(path,accent,style=Stroke(width=2.dp.toPx()))
            path.lineTo(0f,size.height); path.lineTo(size.width,size.height); path.close()
            drawPath(path,Brush.verticalGradient(listOf(accent.copy(alpha=.32f),Color.Transparent)))
            for ((metres, height) in profile.stops) {
                drawCircle(accent, 3.dp.toPx(), Offset(x(metres).coerceIn(3.dp.toPx(), size.width-3.dp.toPx()), y(height)))
            }
        }
        Text("طول الرحلة · ${profile.length.toInt()} م · ${m.timeOfDayPreset.labelAr} · ${RegionalEconomy.quote(m, save)} ر.ي",
            color=MasalikMuted,fontSize=10.sp)
        Button(onClick={ onStart(m) }, modifier=Modifier.fillMaxWidth(),
            colors=ButtonDefaults.buttonColors(containerColor=accent,contentColor=Color(0xFF10201A))) {
            Text("انطلق في الرحلة",fontWeight=FontWeight.Bold)
        }
    }
}

@Composable
private fun JourneyChoices(labels: List<String>, selected: Int, accent: Color, choose: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp))
        .background(Color.Black.copy(alpha=.24f)).padding(2.dp).selectableGroup(),
        horizontalArrangement=Arrangement.spacedBy(2.dp)) {
        labels.forEachIndexed { index, label ->
            val active = selected == index
            Box(Modifier.weight(1f).clip(RoundedCornerShape(7.dp))
                .background(if (active) accent.copy(alpha=.20f) else Color.Transparent)
                .selectable(active, role=Role.RadioButton) { choose(index) }.padding(vertical=6.dp),
                contentAlignment=androidx.compose.ui.Alignment.Center) {
                Text(label, color=if (active) accent else MasalikIvory, fontSize=12.sp,
                    fontWeight=if (active) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}
