package com.masalik.yemen.game

import kotlin.math.abs
import kotlin.math.roundToInt

/** Timed stages on the city network and the mapped Sabir ascent. Gold is the target, not a timeout. */
object MountainCup {
    private fun trial(key: String, title: String, start: Float, finish: Float, gold: Int,
                      weather: WeatherPreset, time: TimeOfDayPreset, reward: Int) =
        MissionDefinition(
            id = "cup_$key", titleAr = title,
            descriptionAr = "اعبر البوابات الأربع بالترتيب. الذهبية خلال $gold ثانية.",
            category = GameModeCategory.CHALLENGE, regionId = RoadSplineNetwork.getRegionAt(start).id,
            startDistanceM = start, finishDistanceM = finish, targetTimeSec = gold,
            rewardCoins = reward, rewardXp = reward / 10, recommendedVehicleId = VehicleId.SHAHIQ,
            weatherPreset = weather, timeOfDayPreset = time,
            dialogueBriefAr = "$title · أربع بوابات · الذهبية $gold ث · اضغط للإخفاء"
        )

    val tracks = listOf(
        trial("sabir_osm", "طريق جبل صبر", 15f, 2400f, 180, WeatherPreset.CLEAR, TimeOfDayPreset.SUNSET, 850),
        trial("rayhan", "نزول وادي ريحان", 5300f, 7450f, 135, WeatherPreset.LIGHT_RAIN, TimeOfDayPreset.MORNING, 1650),
        trial("samara", "ضباب سمارة", 7700f, 10500f, 185, WeatherPreset.MOUNTAIN_FOG, TimeOfDayPreset.DAWN, 2250),
        trial("sabir_long", "صعود صبر الكبير", Ascent.START+25f, Ascent.END-25f, 1100, WeatherPreset.CLEAR, TimeOfDayPreset.MORNING, 6200)
    )

    fun includes(m: MissionDefinition) = tracks.any { it.id == m.id }

    fun medal(seconds: Float, gold: Int) = when {
        seconds <= gold -> "ذهبية"
        seconds <= gold * 1.25f -> "فضية"
        else -> "برونزية"
    }

    fun clock(seconds: Float): String {
        val tenths = (seconds * 10).roundToInt()
        return "${tenths / 600}:" + ((tenths / 10) % 60).toString().padStart(2, '0') + "." + tenths % 10
    }

    fun gates(m: MissionDefinition) = (1..4).map { index ->
        RoadObjective(m.startDistanceM + (m.finishDistanceM - m.startDistanceM) * index / 4f,
            2.55f, ObjectiveKind.GATE, if (index == 4) "خط النهاية" else "البوابة $index من 4")
    }

    // Positive heading turns toward the road's right vector (cos h, -sin h).
    // Scan existing cached samples without allocating interpolated points on every HUD tick.
    fun cue(distance: Float, finish: Float): String {
        val road = RoadSplineNetwork.getAllSamples()
        val step = road[1].distanceM - road[0].distanceM
        val start = (distance / step).roundToInt().coerceIn(0, road.lastIndex)
        val end = (minOf(distance + 160f, finish) / step).toInt().coerceAtMost(road.lastIndex)
        val span = (40f / step).roundToInt()
        for (i in start..(end - span)) {
            val diff = road[i + span].headingRad - road[i].headingRad
            val turn = kotlin.math.atan2(kotlin.math.sin(diff),kotlin.math.cos(diff))
            if (abs(turn) < .16f) continue
            val side = if (turn > 0) "يمين" else "يسار"
            val ahead = ((i - start) * step).roundToInt()
            return if (ahead < 15) "$side الآن" else "$side بعد $ahead م"
        }
        return "تابع المسار"
    }
}
