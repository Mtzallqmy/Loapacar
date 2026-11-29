package com.masalik.yemen.game

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

object RoadSplineNetwork {

    const val TOTAL_ROAD_LENGTH_M: Float = 27200f
    private const val SAMPLE_STEP_M: Float = 5f

    val REGIONS: List<RegionMeta> = listOf(
        RegionMeta(RegionId.TAIZ_HIGHLANDS, "مرتفعات تعز — جبل صبر", 0f, 2600f, 1480f, SurfaceType.ASPHALT),
        RegionMeta(RegionId.IBB_GREEN_PEAKS, "إب الخضراء — اللواء الأخضر", 2600f, 5200f, 2050f, SurfaceType.ASPHALT),
        RegionMeta(RegionId.WADI_RAYHAN, "وادي ريحان والمدرجات", 5200f, 7600f, 1780f, SurfaceType.DIRT),
        RegionMeta(RegionId.NAQIL_SAHAB, "نقيل سمارة والسحاب", 7600f, 10600f, 2650f, SurfaceType.GRAVEL),
        RegionMeta(RegionId.SANAA_HIGHLANDS, "صنعاء القديمة — باب اليمن", 10600f, 16200f, 2250f, SurfaceType.ASPHALT),
        RegionMeta(RegionId.MASALIK_DESERT, "صحراء مأرب التاريخية", 16200f, 18000f, 1120f, SurfaceType.SAND),
        RegionMeta(RegionId.SHIBAM_HADRAMOUT, "شبام حضرموت — ناطحات الطين", 18000f, 19600f, 720f, SurfaceType.DIRT),
        RegionMeta(RegionId.TIHAMA_PLAINS, "سهول تهامة وزبيد", 19600f, 20800f, 160f, SurfaceType.SAND),
        RegionMeta(RegionId.COASTAL_ROAD, "الطرق الساحلية الجنوبية", 20800f, TOTAL_ROAD_LENGTH_M, 22f, SurfaceType.ASPHALT)
    )

    private val ORIGINAL_CITY_HUBS: List<YemenCityHub> = listOf(
        YemenCityHub(
            id = "city_taiz_sabir",
            nameAr = "تعز — شارع جمال وجبل صبر",
            governorateAr = "محافظة تعز",
            subtitleAr = "شوارع حجرية حيوية، أسواق شعبية ومطلات جبل صبر الشاهق",
            regionId = RegionId.TAIZ_HIGHLANDS,
            distanceM = 180f,
            altitudeM = 1480,
            mapX = 27f,
            mapY = 74f,
            defaultWeather = WeatherPreset.CLEAR,
            defaultTimeOfDay = TimeOfDayPreset.MORNING,
            highlightsAr = listOf("شارع جمال", "جبل صبر", "سوق الباب الكبير")
        ),
        YemenCityHub(
            id = "city_ibb_green",
            nameAr = "إب — المدينة القديمة والمدرجات",
            governorateAr = "محافظة إب",
            subtitleAr = "طبيعة خضراء وأمطار خفيفة ومنعطفات ضبابية ساحرة",
            regionId = RegionId.IBB_GREEN_PEAKS,
            distanceM = 3400f,
            altitudeM = 2050,
            mapX = 29f,
            mapY = 63f,
            defaultWeather = WeatherPreset.LIGHT_RAIN,
            defaultTimeOfDay = TimeOfDayPreset.AFTERNOON,
            highlightsAr = listOf("المدرجات الخضراء", "إشارات المدينة", "الجامع الكبير")
        ),
        YemenCityHub(
            id = "city_wadi_rayhan",
            nameAr = "وادي ريحان — مزارع البن اليمني",
            governorateAr = "وسط المرتفعات",
            subtitleAr = "دروب ترابية وحصوية بين مزارع البن والمياه الجارية",
            regionId = RegionId.WADI_RAYHAN,
            distanceM = 6100f,
            altitudeM = 1780,
            mapX = 33f,
            mapY = 55f,
            defaultWeather = WeatherPreset.CLOUDY,
            defaultTimeOfDay = TimeOfDayPreset.MORNING,
            highlightsAr = listOf("مدرجات البن", "سوق الوادي", "جسر ريحان")
        ),
        YemenCityHub(
            id = "city_naqil_samara",
            nameAr = "نقيل سمارة — ممر السحاب",
            governorateAr = "إب — ذمار",
            subtitleAr = "منحدرات شديدة الارتفاع، أنفاق صخرية وضباب جبلي كثيف",
            regionId = RegionId.NAQIL_SAHAB,
            distanceM = 8900f,
            altitudeM = 2650,
            mapX = 31f,
            mapY = 47f,
            defaultWeather = WeatherPreset.MOUNTAIN_FOG,
            defaultTimeOfDay = TimeOfDayPreset.DAWN,
            highlightsAr = listOf("عقبة سمارة", "نفق السحاب", "مطل القمة")
        ),
        YemenCityHub(
            id = "city_dhamar_highland",
            nameAr = "ذمار — ساحة المدينة",
            governorateAr = "محافظة ذمار",
            subtitleAr = "هضبة مفتوحة بطرق واسعة وحركة مرورية نشطة",
            regionId = RegionId.SANAA_HIGHLANDS,
            distanceM = 11400f,
            altitudeM = 2400,
            mapX = 34f,
            mapY = 42f,
            defaultWeather = WeatherPreset.CLEAR,
            defaultTimeOfDay = TimeOfDayPreset.NOON,
            highlightsAr = listOf("شارع رداع", "السوق الشعبي", "تقاطع ذمار")
        ),
        YemenCityHub(
            id = "city_sanaa_old",
            nameAr = "صنعاء القديمة — باب اليمن",
            governorateAr = "أمانة العاصمة",
            subtitleAr = "أبراج الطوب والقمريات المضيئة وسوق الملح العريق وباب اليمن",
            regionId = RegionId.SANAA_HIGHLANDS,
            distanceM = 15250f,
            altitudeM = 2250,
            mapX = 32f,
            mapY = 33f,
            defaultWeather = WeatherPreset.CLEAR,
            defaultTimeOfDay = TimeOfDayPreset.SUNSET,
            highlightsAr = listOf("باب اليمن", "القمريات", "شارع الزبيري")
        ),
        YemenCityHub(
            id = "city_marib_desert",
            nameAr = "مأرب — طريق السد والصحراء",
            governorateAr = "محافظة مأرب",
            subtitleAr = "كثبان رملية ذهبية وطرق صحراوية مفتوحة ومعالم سبأ",
            regionId = RegionId.MASALIK_DESERT,
            distanceM = 16900f,
            altitudeM = 1120,
            mapX = 48f,
            mapY = 34f,
            defaultWeather = WeatherPreset.SANDSTORM,
            defaultTimeOfDay = TimeOfDayPreset.AFTERNOON,
            highlightsAr = listOf("رمال سبأ", "سد مأرب", "واحة النخيل")
        ),
        YemenCityHub(
            id = "city_shibam_hadramout",
            nameAr = "شبام حضرموت — ناطحات الطين",
            governorateAr = "محافظة حضرموت",
            subtitleAr = "أقدم ناطحات سحاب طينية في العالم تحيط بشوارع الوادي",
            regionId = RegionId.SHIBAM_HADRAMOUT,
            distanceM = 18650f,
            altitudeM = 720,
            mapX = 72f,
            mapY = 43f,
            defaultWeather = WeatherPreset.CLEAR,
            defaultTimeOfDay = TimeOfDayPreset.SUNRISE,
            highlightsAr = listOf("أبراج شبام", "وادي حضرموت", "بساتين النخيل")
        ),
        YemenCityHub(
            id = "city_zabid_tihama",
            nameAr = "زبيد وسهل تهامة",
            governorateAr = "محافظة الحديدة",
            subtitleAr = "سهول تهامية دافئة وأسواق تقليدية مفتوحة على الساحل",
            regionId = RegionId.TIHAMA_PLAINS,
            distanceM = 20100f,
            altitudeM = 160,
            mapX = 18f,
            mapY = 58f,
            defaultWeather = WeatherPreset.CLEAR,
            defaultTimeOfDay = TimeOfDayPreset.NOON,
            highlightsAr = listOf("مدينة زبيد", "طريق النخيل", "السوق التهامي")
        ),
        YemenCityHub(
            id = "city_aden_mokha_coast",
            nameAr = "عدن والمخا — الكورنيش الساحلي",
            governorateAr = "محافظة عدن",
            subtitleAr = "كورنيش ساحلي مضاء ليلاً بمحاذاة البحر الأزرق وجبال صيرة",
            regionId = RegionId.COASTAL_ROAD,
            distanceM = 21350f,
            altitudeM = 22,
            mapX = 36f,
            mapY = 83f,
            defaultWeather = WeatherPreset.CLEAR,
            defaultTimeOfDay = TimeOfDayPreset.NIGHT,
            highlightsAr = listOf("كورنيش عدن", "ميناء المخا", "طريق البحر")
        )
    )

    val YEMEN_CITY_HUBS: List<YemenCityHub> = ORIGINAL_CITY_HUBS + listOf(
        ORIGINAL_CITY_HUBS.first { it.regionId == RegionId.COASTAL_ROAD }.copy(
            id = "city_mocha_coast", nameAr = "المخا — محطة الساحل", governorateAr = "تعز",
            subtitleAr = "محطة مستوحاة من الساحل على المسار الحالي؛ ليست نسخة جغرافية مطابقة",
            distanceM = 21050f, highlightsAr = listOf("خط ساحلي", "توصيل ركاب", "مستوحى من اليمن")
        ),
        ORIGINAL_CITY_HUBS.first { it.regionId == RegionId.TIHAMA_PLAINS }.copy(
            id = "city_hodeidah_route", nameAr = "الحديدة — طريق تهامة", governorateAr = "الحديدة",
            subtitleAr = "نقطة انطلاق مستوحاة من تهامة ضمن العالم الإجرائي الحالي",
            distanceM = 20400f, highlightsAr = listOf("سهول تهامة", "شحنات محلية", "مسار تخيلي")
        ),
        ORIGINAL_CITY_HUBS.first { it.regionId == RegionId.WADI_RAYHAN }.copy(
            id = "city_mahwit_terraces", nameAr = "المحويت — قرى المدرجات", governorateAr = "المحويت",
            subtitleAr = "حي جبلي وطرق خدمات بين المدرجات مستوحاة من المحويت",
            distanceM = 7050f, altitudeM = 1780, mapX = 22f, mapY = 37f,
            defaultWeather = WeatherPreset.MOUNTAIN_FOG,
            highlightsAr = listOf("قرى حجرية", "ممرات جبلية", "مزارع ومدرجات")
        ),
        ORIGINAL_CITY_HUBS.first { it.regionId==RegionId.TAIZ_HIGHLANDS }.copy(
            id="city_turba",nameAr="التربة — طريق الحجرية",governorateAr="تعز",distanceM=2480f,
            mapX=24f,mapY=77f,subtitleAr="حي جبلي تخيلي بمنازل حجرية وطرق حقول متصلة",highlightsAr=listOf("سوق الحجرية","مدرجات جبلية")),
        ORIGINAL_CITY_HUBS.first { it.regionId==RegionId.SHIBAM_HADRAMOUT }.copy(
            id="city_seiyun",nameAr="سيئون — حي الوادي",distanceM=19290f,mapX=75f,mapY=39f,
            subtitleAr="مستوحى من مدن وادي حضرموت وأسواقها",highlightsAr=listOf("بيوت الوادي","أسواق محلية")),
        ORIGINAL_CITY_HUBS.first { it.regionId==RegionId.COASTAL_ROAD }.copy(
            id="city_lahj",nameAr="لحج — طريق البساتين",governorateAr="لحج",distanceM=22500f,mapX=38f,mapY=77f,
            subtitleAr="حي وطرق زراعية مستوحاة من لحج على امتداد الطريق التخييلي",highlightsAr=listOf("البساتين","سوق محلي")),
        ORIGINAL_CITY_HUBS.first { it.regionId==RegionId.COASTAL_ROAD }.copy(
            id="city_ras_ara",nameAr="المضاربة ورأس العارة — طريق الساحل",governorateAr="لحج",distanceM=23950f,mapX=27f,mapY=85f,
            subtitleAr="قرى ساحلية وامتداد رملي مستوحى من رأس العارة",highlightsAr=listOf("ساحل رملي","سوق السمك")),
        ORIGINAL_CITY_HUBS.first { it.regionId==RegionId.COASTAL_ROAD }.copy(
            id="city_mukalla",nameAr="المكلا — الواجهة البحرية",governorateAr="حضرموت",distanceM=25800f,mapX=78f,mapY=65f,
            subtitleAr="حي ساحلي تخيلي مستوحى من المكلا، بأحياء تجارية وطرق كورنيش",highlightsAr=listOf("واجهة بحرية","أسواق","كورنيش"))
    )


    val TRAFFIC_INTERSECTIONS: List<TrafficIntersectionDef> = listOf(
        TrafficIntersectionDef("sig_taiz_1", "تقاطع شارع جمال — تعز", 280f, 0f),
        TrafficIntersectionDef("sig_taiz_2", "جولة التحرير — تعز", 1320f, 7f),
        TrafficIntersectionDef("sig_ibb_1", "تقاطع العدين — إب", 3320f, 14f),
        TrafficIntersectionDef("sig_ibb_2", "مفرق جبلة — إب", 4480f, 4f),
        TrafficIntersectionDef("sig_mahwit", "مفرق المدرجات — المحويت", 7050f, 5f),
        TrafficIntersectionDef("sig_marib", "تقاطع سوق مأرب", 16900f, 9f),
        TrafficIntersectionDef("sig_dhamar", "تقاطع ذمار المركزي", 11460f, 11f),
        TrafficIntersectionDef("sig_sanaa_1", "جولة الزبيري — صنعاء", 14200f, 18f),
        TrafficIntersectionDef("sig_sanaa_bab", "إشارة باب اليمن — صنعاء القديمة", 15380f, 3f),
        TrafficIntersectionDef("sig_shibam", "مدخل شبام حضرموت", 18720f, 9f),
        TrafficIntersectionDef("sig_zabid", "تقاطع زبيد — تهامة", 20160f, 16f),
        TrafficIntersectionDef("sig_aden", "إشارة كورنيش عدن", 21420f, 6f),
        TrafficIntersectionDef("sig_lahj", "تقاطع سوق لحج", 22570f, 4f),
        TrafficIntersectionDef("sig_ras_ara", "تقاطع محطة الساحل", 24020f, 12f),
        TrafficIntersectionDef("sig_mukalla", "تقاطع كورنيش المكلا", 25880f, 17f)
    )

    val ROUNDABOUTS: List<RoundaboutDef> = listOf(
        RoundaboutDef("rb_taiz_qasr", "جولة القصر — تعز", 640f, 9.5f, 0),
        RoundaboutDef("rb_ibb_udayn", "جولة العدين الكبرى — إب", 3580f, 9.8f, 1),
        RoundaboutDef("rb_sanaa_misbahi", "جولة المصباحي — صنعاء", 13920f, 10.5f, 2),
        RoundaboutDef("rb_aden_caltex", "جولة كالتكس — عدن", 21220f, 10.2f, 1)
    )

    val SPEED_RADARS: List<SpeedRadarDef> = listOf(
        SpeedRadarDef("rad_taiz_jamal", "رادار ساهر — شارع جمال تعز", 420f, 80),
        SpeedRadarDef("rad_ibb_blvd", "رادار ساهر — بوليفارد إب", 3200f, 80),
        SpeedRadarDef("rad_dhamar_hwy", "رادار ساهر — طريق ذمار السريع", 11780f, 100),
        SpeedRadarDef("rad_sanaa_hadda", "رادار ساهر — شارع حدة صنعاء", 13680f, 90),
        SpeedRadarDef("rad_aden_corniche", "رادار ساهر — كورنيش عدن", 21040f, 80)
    )

    val WORLD_POIS: List<WorldPoi> = listOf(
        WorldPoi("poi_fuel_taiz", "محطة صبر للوقود", "fuel", 520f, 9.5f, RegionId.TAIZ_HIGHLANDS),
        WorldPoi("poi_work_taiz", "ورشة تعز للصيانة", "workshop", 1620f, -9.5f, RegionId.TAIZ_HIGHLANDS),
        WorldPoi("poi_wash_ibb", "مغسلة إب الخضراء", "car_wash", 3650f, 9.5f, RegionId.IBB_GREEN_PEAKS),
        WorldPoi("poi_fuel_ibb", "محطة اللواء الأخضر", "fuel", 4820f, -9.5f, RegionId.IBB_GREEN_PEAKS),
        WorldPoi("poi_work_wadi", "ورشة وادي ريحان", "workshop", 6380f, 9.5f, RegionId.WADI_RAYHAN),
        WorldPoi("poi_work_mahwit", "ورشة المدرجات", "workshop", 7130f, 9.5f, RegionId.WADI_RAYHAN),
        WorldPoi("poi_fuel_naqil", "محطة نقيل سمارة", "fuel", 8400f, 9.5f, RegionId.NAQIL_SAHAB),
        WorldPoi("poi_wash_naqil", "مغسلة السحاب", "car_wash", 9950f, -9.5f, RegionId.NAQIL_SAHAB),
        WorldPoi("poi_fuel_dhamar", "محطة ذمار", "fuel", 11650f, 9.5f, RegionId.SANAA_HIGHLANDS),
        WorldPoi("poi_work_sanaa", "ورشة صنعاء التراثية", "workshop", 13650f, -9.5f, RegionId.SANAA_HIGHLANDS),
        WorldPoi("poi_fuel_sanaa", "محطة باب اليمن", "fuel", 14950f, 9.5f, RegionId.SANAA_HIGHLANDS),
        WorldPoi("poi_landmark_bab", "بوابة باب اليمن التاريخية", "landmark", 15450f, 0f, RegionId.SANAA_HIGHLANDS),
        WorldPoi("poi_wash_sanaa", "مغسلة القمرية", "car_wash", 15850f, -9.5f, RegionId.SANAA_HIGHLANDS),
        WorldPoi("poi_fuel_marib", "محطة مأرب الصحراوية", "fuel", 17150f, 9.5f, RegionId.MASALIK_DESERT),
        WorldPoi("poi_work_shibam", "ورشة شبام حضرموت", "workshop", 18480f, -9.5f, RegionId.SHIBAM_HADRAMOUT),
        WorldPoi("poi_fuel_shibam", "محطة وادي حضرموت", "fuel", 19150f, 9.5f, RegionId.SHIBAM_HADRAMOUT),
        WorldPoi("poi_wash_tihama", "مغسلة زبيد", "car_wash", 20320f, 9.5f, RegionId.TIHAMA_PLAINS),
        WorldPoi("poi_fuel_aden", "محطة كورنيش عدن", "fuel", 21120f, -9.5f, RegionId.COASTAL_ROAD),
        WorldPoi("poi_work_aden", "ورشة ميناء عدن", "workshop", 21700f, 9.5f, RegionId.COASTAL_ROAD),
        WorldPoi("poi_fuel_lahj", "محطة بساتين لحج", "fuel", 22610f, -9.5f, RegionId.COASTAL_ROAD),
        WorldPoi("poi_work_ras_ara", "ورشة الساحل", "workshop", 24100f, -9.5f, RegionId.COASTAL_ROAD),
        WorldPoi("poi_fuel_mukalla", "محطة المكلا", "fuel", 26080f, 9.5f, RegionId.COASTAL_ROAD)
    )

    // Precomputed samples every 5m for O(1) lookup on the GL thread.
    private val cachedSamples: Array<RoadSample> by lazy { buildSplineSamples() }

    fun getAllSamples(): Array<RoadSample> = cachedSamples

    fun getRegionAt(distanceM: Float): RegionMeta {
        val d = distanceM.coerceIn(0f, TOTAL_ROAD_LENGTH_M - 1f)
        return REGIONS.firstOrNull { d >= it.startM && d < it.endM } ?: REGIONS.last()
    }

    fun sampleAt(distanceM: Float): RoadSample {
        val clamped = distanceM.coerceIn(0f, TOTAL_ROAD_LENGTH_M)
        val exactIdx = clamped / SAMPLE_STEP_M
        val i0 = floor(exactIdx).toInt().coerceIn(0, cachedSamples.lastIndex)
        val i1 = (i0 + 1).coerceAtMost(cachedSamples.lastIndex)
        val t = (exactIdx - i0).coerceIn(0f, 1f)
        if (i0 == i1 || t < 0.001f) return cachedSamples[i0]
        val a = cachedSamples[i0]
        val b = cachedSamples[i1]
        var dh = b.headingRad - a.headingRad
        if (dh > PI) dh -= (2.0 * PI).toFloat()
        if (dh < -PI) dh += (2.0 * PI).toFloat()
        val heading = a.headingRad + dh * t
        return a.copy(
            distanceM = clamped,
            x = a.x + (b.x - a.x) * t,
            y = a.y + (b.y - a.y) * t,
            z = a.z + (b.z - a.z) * t,
            headingRad = heading,
            rightX = cos(heading),
            rightZ = -sin(heading),
            widthM = a.widthM + (b.widthM - a.widthM) * t,
            gradePct = a.gradePct + (b.gradePct - a.gradePct) * t
        )
    }

    fun terrainHeightAt(worldX: Float, worldZ: Float, roadSample: RoadSample, lateralOffsetM: Float): Float {
        val absLat = abs(lateralOffsetM)
        val district = CityStreetNetwork.districtAt(roadSample.distanceM)
        val cityFlatten = if (district != null) {
            val longitudinal=((180f-abs(roadSample.distanceM-district.centerM))/18f).coerceIn(0f,1f)
            val lateral=((60f-absLat)/16f).coerceIn(0f,1f)
            longitudinal*lateral
        } else 0f
        val terraceFlatten = if (roadSample.distanceM in SabirRoad.start..SabirRoad.end && lateralOffsetM < 0f) {
            ((lateralOffsetM-(SabirRoad.offset(roadSample.distanceM)-SabirRoad.halfWidth-13f))/8f).coerceIn(0f,1f)
        } else 0f
        val flatten=maxOf(cityFlatten,terraceFlatten,RegionalRoads.terrainBlend(roadSample.distanceM,lateralOffsetM))
        if (flatten>=.999f) return roadSample.y
        val roadHalf = roadSample.widthM * 0.5f + 3.4f
        if (absLat <= roadHalf + 0.5f) return roadSample.y

        val distOut = (absLat - roadHalf).coerceAtLeast(0f)
        val blend = (distOut / 14f).coerceIn(0f, 1f)
        val hillWave = sin(worldX * 0.017f) * cos(worldZ * 0.015f) * 14f +
            sin(worldX * 0.043f + worldZ * 0.031f) * 4.5f

        val profileDelta = when (roadSample.regionId) {
            RegionId.TAIZ_HIGHLANDS, RegionId.IBB_GREEN_PEAKS -> {
                // Dramatic Yemeni terraced mountain slopes (rise on one side, valley drop on other)
                val terrace = if (lateralOffsetM < 0f) distOut * 0.36f else -distOut * 0.14f
                terrace + hillWave * 0.45f
            }
            RegionId.NAQIL_SAHAB -> {
                val cliff = if (lateralOffsetM < 0f) distOut * 0.48f else -distOut * 0.28f
                cliff + hillWave * 0.55f
            }
            RegionId.WADI_RAYHAN -> {
                distOut * 0.18f + hillWave * 0.35f
            }
            RegionId.SANAA_HIGHLANDS, RegionId.SHIBAM_HADRAMOUT -> {
                if (roadSample.isUrbanStreet) 0.1f else distOut * 0.16f + hillWave * 0.25f
            }
            RegionId.MASALIK_DESERT, RegionId.TIHAMA_PLAINS -> {
                // Flowing sand dunes
                sin(worldX * 0.025f + worldZ * 0.02f) * 5.5f + distOut * 0.04f
            }
            RegionId.COASTAL_ROAD -> {
                if (lateralOffsetM > 0f) -distOut * 0.12f else distOut * 0.26f
            }
        }
        return roadSample.y + profileDelta * blend * (1f-flatten)
    }

    private fun isUrbanCorridor(d: Float): Boolean {
        return d in 0f..1850f || d in 2400f..2580f ||
            d in 3050f..4850f ||
            d in 6840f..7280f ||
            d in 11100f..12050f ||
            d in 13400f..16100f ||
            d in 16660f..17220f ||
            d in 18250f..19400f ||
            d in 19850f..20550f ||
            d in 20900f..21920f || d in 22200f..22800f ||
            d in 23680f..24180f || d in 25300f..26350f
    }

    /** Modern Yemeni commercial avenues & waterfront boulevards (glass towers, palm medians, bright LED avenues). */
    private fun isModernBoulevardCorridor(d: Float): Boolean {
        return d in 0f..820f ||           // Modern Taiz Jamal Boulevard & Al-Hawban
            d in 3050f..3950f ||          // Modern Ibb University / Green City Avenue
            d in 13400f..14700f ||        // Modern Sana'a Hadda & Zubairi Towers
            d in 20900f..21920f || d in 25350f..25950f // Coastal boulevards
    }

    private fun buildSplineSamples(): Array<RoadSample> {
        val count = (TOTAL_ROAD_LENGTH_M / SAMPLE_STEP_M).toInt() + 1
        val xs = FloatArray(count)
        val ys = FloatArray(count)
        val zs = FloatArray(count)
        val curvatures = FloatArray(count)

        var curX = 0f
        var curZ = 0f
        var heading = 0f

        for (i in 0 until count) {
            val d = i * SAMPLE_STEP_M
            val urban = isUrbanCorridor(d)
            val modern = isModernBoulevardCorridor(d)
            val region = getRegionAt(d)

            // Realistic sweeping avenues in modern cities + dramatic hairpin switchbacks in highlands & Naqil Samara
            val curvature = when {
                modern -> sin(d * 0.0024f) * 0.0018f + cos(d * 0.0011f) * 0.0009f
                urban -> sin(d * 0.0032f) * 0.0024f
                region.id == RegionId.NAQIL_SAHAB ->
                    sin(d * 0.0095f) * 0.0098f + cos(d * 0.0042f) * 0.0048f
                region.id in listOf(RegionId.TAIZ_HIGHLANDS, RegionId.IBB_GREEN_PEAKS, RegionId.WADI_RAYHAN) ->
                    sin(d * 0.0068f) * 0.0064f + cos(d * 0.0028f) * 0.0030f
                else -> sin(d * 0.0038f) * 0.0032f + cos(d * 0.0017f) * 0.0015f
            }
            curvatures[i] = curvature
            heading += curvature * SAMPLE_STEP_M
            heading = heading.coerceIn(-1.38f, 1.38f)

            xs[i] = curX
            zs[i] = curZ
            curX += sin(heading) * SAMPLE_STEP_M
            curZ += cos(heading) * SAMPLE_STEP_M

            // Elevation curve mimicking Taiz -> Ibb -> Naqil Samara (peak) -> Sana'a -> Marib -> Shibam -> Aden sea level
            val y = when {
                d < 2600f -> 60f + (d / 2600f) * 28f + sin(d * 0.004f) * 3.5f
                d < 5200f -> 88f + ((d - 2600f) / 2600f) * 34f + sin(d * 0.005f) * 4.0f
                d < 7600f -> 122f - ((d - 5200f) / 2400f) * 18f + cos(d * 0.006f) * 3.0f
                d < 10600f -> 104f + ((d - 7600f) / 3000f) * 78f + sin(d * 0.007f) * 4.5f
                d < 16200f -> 182f - ((d - 10600f) / 5600f) * 36f + sin(d * 0.0025f) * 2.2f
                d < 18000f -> 146f - ((d - 16200f) / 1800f) * 62f
                d < 19600f -> 84f - ((d - 18000f) / 1600f) * 34f
                d < 20800f -> 50f - ((d - 19600f) / 1200f) * 38f
                d <= 22000f -> 12f - ((d - 20800f) / 1200f) * 6f
                else -> 6f + 2.3f*sin((d-22000f)*.005f) + 1.6f*(1f-cos((d-22000f)*.002f))
            }
            // The climb rises progressively from the city and blends back into the Ibb approach.
            val climb = ((d - 430f) / 1920f).coerceIn(0f, 1f)
            val exit = ((d - 2350f) / 1390f).coerceIn(0f, 1f)
            val elevation = 102f * climb * climb * (3f - 2f * climb) * (1f - exit * exit * (3f - 2f * exit))
            ys[i] = y + elevation
        }

        return Array(count) { i ->
            val d = i * SAMPLE_STEP_M
            val nextIdx = (i + 1).coerceAtMost(count - 1)
            val prevIdx = (i - 1).coerceAtLeast(0)
            val dx = xs[nextIdx] - xs[prevIdx]
            val dz = zs[nextIdx] - zs[prevIdx]
            val dy = ys[nextIdx] - ys[prevIdx]
            val horiz = sqrt(dx * dx + dz * dz).coerceAtLeast(0.01f)
            val hRad = atan2(dx, dz)
            val gradePct = ((dy / horiz) * 100f).coerceIn(-16f, 16f)

            val region = getRegionAt(d)
            val urban = isUrbanCorridor(d)
            val modern = isModernBoulevardCorridor(d)
            val hasTunnel = d in 8620f..8760f || d in 9640f..9770f
            val hasBridge = d in 6020f..6160f || d in 17420f..17560f

            val surface = when {
                urban || hasTunnel || hasBridge -> SurfaceType.ASPHALT
                region.id == RegionId.WADI_RAYHAN && (d % 400f) > 260f -> SurfaceType.MUD
                region.id == RegionId.NAQIL_SAHAB && (d % 500f) > 360f -> SurfaceType.ROCK
                else -> region.defaultSurface
            }

            val nearRoundabout = ROUNDABOUTS.any { abs(it.distanceM - d) < 22f }
            val width = when {
                nearRoundabout -> 18.4f
                modern -> 13.4f
                urban -> 11.6f
                else -> 9.8f
            }
            val bankRad = (curvatures[i] * 6.5f).coerceIn(-0.075f, 0.075f)

            RoadSample(
                distanceM = d,
                x = xs[i],
                y = ys[i],
                z = zs[i],
                headingRad = hRad,
                rightX = cos(hRad),
                rightZ = -sin(hRad),
                widthM = width,
                gradePct = gradePct,
                surface = surface,
                regionId = region.id,
                regionNameAr = region.nameAr,
                chunkId = (d / 1000f).toInt(),
                isUrbanStreet = urban,
                isModernBoulevard = modern,
                curvatureRadPerM = curvatures[i],
                bankAngleRad = bankRad,
                hasTunnel = hasTunnel,
                hasBridge = hasBridge
            )
        }
    }
}
