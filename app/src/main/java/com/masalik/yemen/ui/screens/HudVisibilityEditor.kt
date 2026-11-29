package com.masalik.yemen.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.masalik.yemen.game.HudCustomizationSettings
import com.masalik.yemen.game.HudElementId
import com.masalik.yemen.game.HudVisibilityPreset
import com.masalik.yemen.ui.theme.*

/** Shared editor in the live driving HUD and control studio. */
@Composable
fun HudVisibilityEditor(hud: HudCustomizationSettings, onUpdate: (HudCustomizationSettings)->Unit,
                        modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement=Arrangement.spacedBy(9.dp)) {
        Text("اختر ما يظهر أثناء القيادة",color=MasalikAmberSoft,fontSize=15.sp,fontWeight=FontWeight.Black)
        Text("تُحفظ اختياراتك تلقائيًا. يبقى زر تخصيص الشاشة والإيقاف المؤقت ظاهرين دائمًا، ويمكن استعادة كل العناصر في أي وقت.",
            color=MasalikMuted,fontSize=11.sp)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            HudVisibilityPreset.entries.forEach { preset ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(MasalikCard)
                    .border(1.dp,MasalikBorder,RoundedCornerShape(10.dp))
                    .clickable { onUpdate(hud.withVisibilityPreset(preset)) }
                    .testTag("hud_preset_${preset.name.lowercase()}").padding(8.dp)) {
                    Text(preset.labelAr,color=MasalikAmberSoft,fontSize=12.sp,fontWeight=FontWeight.Bold)
                    Text(preset.descriptionAr,color=MasalikMuted,fontSize=10.sp)
                }
            }
        }
        val groups=listOf("أدوات القيادة","الاختصارات والملاحة","المعلومات والتنبيهات","المهمات والخدمات")
        groups.forEachIndexed { group,title ->
            Text(title,color=MasalikAmber,fontSize=12.sp,fontWeight=FontWeight.Bold)
            HudElementId.entries.filter { it.group==group }.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    pair.forEach { id ->
                        val visible=hud.shows(id)
                        Row(Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(MasalikCard)
                            .clickable { onUpdate(hud.withElement(id,!visible)) }.padding(horizontal=8.dp),
                            horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                            Text(id.labelAr,Modifier.weight(1f),color=MasalikIvory,fontSize=11.sp,fontWeight=FontWeight.Medium)
                            Switch(checked=visible,onCheckedChange={ onUpdate(hud.withElement(id,it)) },
                                modifier=Modifier.testTag("hud_visibility_${id.name.lowercase()}"))
                        }
                    }
                    if(pair.size==1) Box(Modifier.weight(1f))
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun HudVisibilityDialog(hud: HudCustomizationSettings, onUpdate: (HudCustomizationSettings)->Unit,
                        onClose: ()->Unit, onHideAllTemporarily: ()->Unit) {
    Dialog(onDismissRequest=onClose,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Column(Modifier.semantics { testTagsAsResourceId=true }.widthIn(max=720.dp).fillMaxWidth(.94f).fillMaxHeight(.94f)
            .clip(RoundedCornerShape(18.dp)).background(MasalikSlate)
            .border(1.dp,MasalikAmber,RoundedCornerShape(18.dp)).padding(12.dp),
            verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,
                verticalAlignment=Alignment.CenterVertically) {
                Text("تخصيص شاشة القيادة",color=MasalikAmberSoft,fontSize=17.sp,fontWeight=FontWeight.Black)
                Text("${HudElementId.entries.count { hud.shows(it) }} / ${HudElementId.entries.size}",
                    color=MasalikMuted,fontSize=11.sp)
            }
            HudVisibilityEditor(hud,onUpdate,Modifier.weight(1f).verticalScroll(rememberScrollState()))
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Button(onClick=onHideAllTemporarily,modifier=Modifier.weight(1f).testTag("hud_hide_all_temporarily"),
                    colors=ButtonDefaults.buttonColors(containerColor=MasalikObsidian,contentColor=MasalikIvory)) {
                    Text("إخفاء الكل مؤقتًا")
                }
                Button(onClick=onClose,modifier=Modifier.weight(1f).testTag("hud_visibility_close"),
                    colors=ButtonDefaults.buttonColors(containerColor=MasalikAmber,contentColor=MasalikObsidian)) {
                    Text("تم · متابعة القيادة",fontWeight=FontWeight.Bold)
                }
            }
        }
    }
}
