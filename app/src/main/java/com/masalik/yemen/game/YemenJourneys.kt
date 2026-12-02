package com.masalik.yemen.game

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/** Authored itineraries share coordinates with the road, scenery, and mission runner. */
data class YemenJourney(val place: String, val mission: MissionDefinition, val stops: List<RoadObjective>)

internal data class JourneyProfile(val samples: List<Pair<Float,Float>>, val stops: List<Pair<Float,Float>>,
                                   val length: Float)

internal fun YemenJourney.elevationProfile(): JourneyProfile {
    var from = MapPoint(mission.startDistanceM, 2.55f)
    var length = 0f
    val samples = mutableListOf(0f to TerrainDriving.height(from.d, from.l))
    val stopHeights = mutableListOf<Pair<Float,Float>>()
    for (stop in stops) {
        val to = MapPoint(stop.distance, stop.lane)
        val path = StreetNavigation.route(from, to)
        for (i in 1 until path.size) {
            val a = path[i - 1]
            val b = path[i]
            val metres = StreetNavigation.distanceMetres(a, b)
            if (metres < .01f) continue
            val count = kotlin.math.ceil(metres / 28f).toInt()
            for (j in 1..count) {
                val f = j.toFloat() / count
                samples += (length + metres * f) to TerrainDriving.height(a.d + (b.d-a.d)*f, a.l + (b.l-a.l)*f)
            }
            length += metres
        }
        stopHeights += samples.last()
        from = to
    }
    return JourneyProfile(samples, stopHeights, length)
}

object YemenJourneys {
    const val GATE_M = 15450f
    const val HARBOUR_M = 21640f
    const val FARM_M = 2870f
    const val TAIZ_MARKET_M = 221f
    const val SABIR_LOOKOUT_M = 2350f
    private const val MARKET_LANE = CityStreetNetwork.SIDE_STREET_OFFSET_M

    private fun trip(id: String, place: String, title: String, description: String, start: Float,
                     vehicle: VehicleId, mode: GameModeCategory, time: TimeOfDayPreset,
                     weather: WeatherPreset, vararg stops: RoadObjective): YemenJourney {
        val mission = MissionDefinition(id, title, description, mode,
            regionId = RoadSplineNetwork.getRegionAt(start).id, startDistanceM = start,
            finishDistanceM = stops.maxOf { it.distance }, targetTimeSec = 240, rewardCoins = 2400,
            rewardXp = 220, recommendedVehicleId = vehicle, weatherPreset = weather,
            timeOfDayPreset = time, cargoRequiredPct = if (mode == GameModeCategory.CARGO) 80 else 0,
            dialogueBriefAr = stops.first().label)
        return YemenJourney(place, mission, stops.toList())
    }

    private fun sabirTrip(marketStreet: Boolean): YemenJourney {
        val route = if (marketStreet)
            RoadObjective(335f, MARKET_LANE, ObjectiveKind.GATE, "تابع عبر سوق البن ثم اخرج يسارًا عند آخر التقاطع")
        else RoadObjective(315f, 2.85f, ObjectiveKind.GATE, "اخرج من السوق عند التقاطع الأول واتبع الشارع الرئيسي")
        return trip(
            if (marketStreet) "journey_taiz_market" else "journey_taiz_main",
            if (marketStreet) "سوق تعز" else "صعود صبر",
            if (marketStreet) "يوم في تعز · طريق المدرجات" else "يوم في تعز · الطريق الرئيسي",
            if (marketStreet) "اعبر سوق البن ثم اصعد بالحمولة إلى المطلّ. عُد إلى المخزن بعد التسليم."
                else "خذ الشارع الأوسع إلى المطلّ، ثم جرّب نزول صبر بالصندوق الفارغ.",
            110f, VehicleId.LC79_2024, GameModeCategory.CARGO, TimeOfDayPreset.MORNING, WeatherPreset.CLOUDY,
            RoadObjective(TAIZ_MARKET_M, MARKET_LANE, ObjectiveKind.LOAD, "مخزن البن · حمّل الأكياس من الشارع الشرقي. افرمل ولفّ تدريجيًا لحماية الشحنة"),
            route,
            if (marketStreet) RoadObjective(1380f, SabirRoad.offset(1380f)+1.7f, ObjectiveKind.GATE,
                "خذ التفريعة اليسرى واصعد طريق المدرجات إلى مطلّ صبر")
            else RoadObjective(1380f, 2.85f, ObjectiveKind.GATE, "تابع صعود المنحدر إلى مطلّ جبل صبر"),
            RoadObjective(SABIR_LOOKOUT_M, 2.85f, ObjectiveKind.UNLOAD, "مطلّ صبر · ثبّت السيارة وسلّم أكياس البن"),
            RoadObjective(1450f, -2.85f, ObjectiveKind.GATE, "استدر حين يخلو الطريق وعُد إلى السوق بالصندوق الفارغ", reverseRoute = true),
            RoadObjective(TAIZ_MARKET_M, MARKET_LANE, ObjectiveKind.PARK, "اصطف بجوار مخزن البن لإنهاء الرحلة", reverseRoute = true)
        )
    }

    private val otherCities = listOf(
        trip("journey_ibb_harvest", "إب", "صباح القطاف",
            "حمّل أكياس البن عند المدرجات، ثم سلّمها في الشارع الموازي لسوق إب تحت المطر.",
            2790f, VehicleId.SAQR, GameModeCategory.CARGO, TimeOfDayPreset.MORNING, WeatherPreset.LIGHT_RAIN,
            RoadObjective(FARM_M, 2.85f, ObjectiveKind.LOAD, "عند المدرجات · ثبّت السيارة وحمّل أكياس البن"),
            RoadObjective(3210f, 2.85f, ObjectiveKind.GATE, "اتبع الطريق نحو السوق"),
            RoadObjective(3400f, 34f, ObjectiveKind.UNLOAD, "ادخل الشارع الشرقي الموازي عند التقاطع وسلّم المحصول")),
        trip("journey_sanaa_gate", "صنعاء", "آخر ضوء على البوابة",
            "اصعد بالركاب من الحي القديم. اعبر القوس الحجري عند الغروب وأنزلهم قرب السوق.",
            15110f, VehicleId.MADINA, GameModeCategory.PASSENGER, TimeOfDayPreset.SUNSET, WeatherPreset.CLEAR,
            RoadObjective(15250f, 34f, ObjectiveKind.BOARD, "توقّف في الشارع الشرقي الموازي لصعود الركاب"),
            RoadObjective(GATE_M, 2.85f, ObjectiveKind.GATE, "عُد إلى الطريق الرئيسي واعبر تحت القوس"),
            RoadObjective(15610f, 2.85f, ObjectiveKind.ALIGHT, "أنزل الركاب عند سوق المساء")),
        trip("journey_aden_quay", "عدن", "موعد المراكب",
            "من الكورنيش إلى مرسى الصيادين عند الشروق. خفّف سرعتك فوق مطبّي الرصيف واصطف عند المراكب.",
            21370f, VehicleId.SAHIL, GameModeCategory.CHALLENGE, TimeOfDayPreset.SUNRISE, WeatherPreset.CLEAR,
            RoadObjective(21480f, 2.85f, ObjectiveKind.GATE, "تابع السير بمحاذاة البحر"),
            RoadObjective(21590f, 2.85f, ObjectiveKind.GATE, "اقترب من الرصيف على مهل"),
            RoadObjective(HARBOUR_M, 2.85f, ObjectiveKind.PARK, "اصطف عند المراكب وثبّت المكابح لثانيتين")),
        trip("journey_shibam_bus","شبام","خط الحافلة · وادي حضرموت",
            "استلم حافلة الخط وأضفها إلى مرآبك. خذ الركاب عبر مدخل المدينة الطينية وحافظ على راحتهم.",
            18535f,VehicleId.HAFILAT,GameModeCategory.PASSENGER,TimeOfDayPreset.AFTERNOON,WeatherPreset.CLEAR,
            RoadObjective(18570f,2.65f,ObjectiveKind.BOARD,"محطة الوادي · توقّف لصعود الركاب"),
            RoadObjective(18640f,2.65f,ObjectiveKind.BOARD,"محطة السوق · اصعد بالدفعة الثانية"),
            RoadObjective(18775f,2.65f,ObjectiveKind.ALIGHT,"محطة الحصن · أنزل الركاب")),
        trip("journey_jibla_rain","جبلة","قيادة ليلية تحت المطر",
            "اتبع علامات الطريق المبلل إلى مفرق جبلة. اعبر المعبر بهدوء ثم اصطف بجانب السوق.",
            4350f,VehicleId.MADINA,GameModeCategory.CHALLENGE,TimeOfDayPreset.NIGHT,WeatherPreset.HEAVY_RAIN,
            RoadObjective(4410f,2.65f,ObjectiveKind.GATE,"المطر كثيف · اتبع الحارة حتى المفرق"),
            RoadObjective(4498f,2.65f,ObjectiveKind.GATE,"اعبر التقاطع بعد خلوّ المعبر"),
            RoadObjective(4545f,2.65f,ObjectiveKind.PARK,"موقف جبلة · توقّف وثبّت السيارة")),
        trip("journey_mahwit_terrace","المحويت","طريق المدرجات",
            "اصعد إلى القرية في ضباب المرتفعات ثم اصطف في الساحة.",
            6860f,VehicleId.SHAHIQ,GameModeCategory.CHALLENGE,TimeOfDayPreset.MORNING,WeatherPreset.MOUNTAIN_FOG,
            RoadObjective(6950f,2.65f,ObjectiveKind.GATE,"اتبع الطريق الجبلي إلى القرية"),
            RoadObjective(7070f,2.65f,ObjectiveKind.GATE,"اعبر مفرق المدرجات"),
            RoadObjective(7175f,2.65f,ObjectiveKind.PARK,"اصطف في ساحة القرية")),
        trip("journey_marib_market","مأرب","تمور سوق مأرب",
            "حمّل الصندوق بالتمور عند السوق ثم سلّمه في مخزن الطريق الصحراوي.",
            16730f,VehicleId.SAQR,GameModeCategory.CARGO,TimeOfDayPreset.AFTERNOON,WeatherPreset.CLEAR,
            RoadObjective(16812f,2.65f,ObjectiveKind.LOAD,"حمّل صناديق التمور عند السوق"),
            RoadObjective(16980f,2.65f,ObjectiveKind.GATE,"اعبر الشارع التجاري"),
            RoadObjective(17040f,2.65f,ObjectiveKind.UNLOAD,"سلّم التمور في المخزن")),
        trip("journey_hodeidah_coast","الحديدة","خط الساحل",
            "استلم الركاب من سهل تهامة وانقلهم إلى محطة الحديدة.",
            20220f,VehicleId.HAFILAT,GameModeCategory.PASSENGER,TimeOfDayPreset.SUNSET,WeatherPreset.CLEAR,
            RoadObjective(20270f,2.65f,ObjectiveKind.BOARD,"توقّف لصعود ركاب تهامة"),
            RoadObjective(20430f,2.65f,ObjectiveKind.GATE,"تابع الطريق إلى السوق التهامي"),
            RoadObjective(20520f,2.65f,ObjectiveKind.ALIGHT,"أنزل الركاب عند محطة الحديدة"))
    )
    val taizRoutes = listOf(sabirTrip(true), sabirTrip(false))
    val all = taizRoutes + otherCities
    val byId = all.associateBy { it.mission.id }
}

object QuayHumps {
    val centers = listOf(21602f, 21618f)
    const val halfLength = 1.65f
    const val rise = .095f

    fun height(distance: Float, lane: Float, roadHalfWidth: Float): Float {
        if (distance < centers.first() - halfLength || distance > centers.last() + halfLength) return 0f
        val across = ((roadHalfWidth - abs(lane)) / .45f).coerceIn(0f, 1f)
        for (center in centers) {
            val offset = (distance - center) / halfLength
            if (abs(offset) < 1f) return across * rise * .5f * (1f + cos(offset * PI).toFloat())
        }
        return 0f
    }
}
