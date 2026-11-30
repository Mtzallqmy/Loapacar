package com.masalik.yemen.game

/** Original vehicles with fictional brand names. All dimensions and engine figures are game calibrations. */
internal object LivingFleet {
    enum class Body(val category: String) {
        SEDAN("سيدان"), HATCH("هاتشباك"), LUXURY("سيدان فاخرة"), CROSSOVER("كروس أوفر"),
        WAGON("دفع رباعي"), PICKUP("بيك أب"), DOUBLE_CAB("بيك أب غمارتين"), MPV("عائلية"),
        VAN("فان تجاري"), TRUCK("شاحنة نقل"), BUS("حافلة نقل")
    }
    private data class Entry(val spec: VehicleSpec, val transmission: Powertrain, val body: Body, val voice: EngineVoice)
    private data class Size(val length: Float,val width: Float,val height: Float,val wheelbase: Float,val track: Float,val radius: Float)
    private data class Motor(val hp: Int,val torque: Float,val mass: Float,val cargo: Float,val tank: Float,
                             val burn: Float,val idle: Float,val redline: Float,val hz: Float)
    private data class Tune(val brake: Float,val drag: Float,val roll: Float,val steer: Float,val final: Float,
                            val front: Float,val cg: Float,val peak: Float,val coast: Float)

    private fun make(id: VehicleId, name: String, desc: String, body: Body, s: Size, m: Motor, t: Tune,
                     drive: DrivetrainMode, color: String, price: Int, vararg gears: Float): Entry {
        val supported = when(drive) {
            DrivetrainMode.FOUR_H,DrivetrainMode.FOUR_L -> listOf(DrivetrainMode.TWO_WD,DrivetrainMode.FOUR_H,DrivetrainMode.FOUR_L)
            DrivetrainMode.AWD -> listOf(DrivetrainMode.AWD)
            DrivetrainMode.TWO_WD -> listOf(DrivetrainMode.TWO_WD)
        }
        val frontDriven = body in setOf(Body.SEDAN,Body.HATCH,Body.CROSSOVER,Body.MPV)
        val diesel = m.redline<=4600f
        val shift = (id.ordinal%7)*.008f
        val voice = if(diesel) EngineVoice(.50f-shift,.22f+shift,.14f,.08f,.06f)
            else EngineVoice(.38f-shift,.31f+shift,.20f,.08f,.03f)
        return Entry(VehicleSpec(id,name,desc,body.category,price,m.hp,m.torque,m.mass,m.cargo,m.tank,m.burn,
            m.idle,m.redline,m.hz,gears.size,t.brake,t.drag,t.roll,t.steer,s.wheelbase,s.track,s.radius,
            s.length,s.width,s.height,drive,supported,color),
            Powertrain(t.final,t.front,t.cg,frontDriven,t.peak,t.coast,gears),body,voice)
    }

    private val entries = listOf(
        make(VehicleId.TARHAL_300,"الترحال 300","دفع رباعي فاخر مستوحى من سيارات الرحلات الكبيرة",Body.WAGON,
            Size(4.98f,1.98f,1.94f,2.85f,1.66f,.41f),Motor(305,650f,2640f,630f,110f,.62f,720f,4400f,35f),
            Tune(23700f,.40f,365f,34f,3.31f,.54f,.82f,.42f,119f),DrivetrainMode.FOUR_H,"#ACB1B3",14900,4.92f,3.16f,2.20f,1.60f,1.25f,1f,.80f,.64f),
        make(VehicleId.MURTAFAAT_SPORT,"المرتفعات سبورت","دفع رباعي عائلي بهيكل انسيابي وسبع سرعات",Body.WAGON,
            Size(4.79f,1.86f,1.83f,2.745f,1.55f,.385f),Motor(198,460f,2085f,600f,80f,.49f,760f,4300f,39f),
            Tune(18900f,.39f,335f,37f,3.72f,.55f,.73f,.45f,108f),DrivetrainMode.FOUR_H,"#686B61",6800,4.40f,2.88f,1.92f,1.38f,1f,.81f,.65f),
        make(VehicleId.MADINA_COMPACT,"المدينة كومباكت","سيدان اقتصادية للمدن والطرقات المعبدة",Body.SEDAN,
            Size(4.62f,1.78f,1.44f,2.70f,1.53f,.31f),Motor(137,173f,1310f,320f,50f,.26f,780f,6400f,58f),
            Tune(14300f,.28f,228f,39f,3.94f,.62f,.49f,.60f,54f),DrivetrainMode.TWO_WD,"#D2D6D7",1600,3.88f,2.15f,1.43f,1.08f,.86f,.69f),
        make(VehicleId.SAFEER,"السفير","سيدان كبيرة مريحة ذات ثماني سرعات",Body.LUXURY,
            Size(4.89f,1.84f,1.45f,2.825f,1.59f,.335f),Motor(205,252f,1630f,380f,61f,.35f,740f,6600f,52f),
            Tune(17200f,.27f,254f,37f,3.46f,.59f,.51f,.57f,72f),DrivetrainMode.AWD,"#263847",7200,4.70f,3.02f,2.08f,1.55f,1.21f,1f,.79f,.65f),
        make(VehicleId.WAHA_CROSS,"الواحة كروس","كروس أوفر عائلية مرتفعة بدفع كلي دائم",Body.CROSSOVER,
            Size(4.51f,1.865f,1.66f,2.68f,1.61f,.35f),Motor(180,265f,1660f,450f,56f,.33f,780f,6100f,55f),
            Tune(17800f,.33f,277f,38f,3.83f,.57f,.63f,.52f,77f),DrivetrainMode.AWD,"#48635A",5900,4.12f,2.58f,1.72f,1.23f,.94f,.71f,.58f),
        make(VehicleId.YASMIN,"الياسمين","سيدان انسيابية بخمس سرعات واستجابة خفيفة",Body.SEDAN,
            Size(4.68f,1.825f,1.42f,2.72f,1.57f,.315f),Motor(151,191f,1395f,320f,47f,.27f,760f,6500f,57f),
            Tune(15100f,.29f,235f,38f,4.02f,.61f,.47f,.60f,59f),DrivetrainMode.TWO_WD,"#F2E7DD",2200,3.67f,2.08f,1.34f,1.02f,.78f),
        make(VehicleId.KUTHBAN_V6,"الكثبان V6","دفع رباعي كبير للمناطق الرملية",Body.WAGON,
            Size(5.25f,2.03f,1.97f,3.07f,1.72f,.445f),Motor(365,560f,2720f,700f,140f,.74f,710f,6000f,46f),
            Tune(24600f,.45f,393f,34f,3.43f,.52f,.86f,.51f,116f),DrivetrainMode.FOUR_H,"#D5BF9A",15800,4.85f,3.20f,2.20f,1.62f,1.21f,1f,.82f),
        make(VehicleId.RIF_PICKUP,"الريف بيك أب","غمارة واحدة وصندوق طويل لخدمة الحقول",Body.PICKUP,
            Size(5.12f,1.79f,1.74f,3.05f,1.51f,.365f),Motor(158,340f,1870f,920f,76f,.46f,720f,4200f,37f),
            Tune(17700f,.46f,315f,36f,4.30f,.56f,.73f,.44f,108f),DrivetrainMode.FOUR_H,"#B7BAAA",3300,4.38f,2.47f,1.55f,1f,.79f),
        make(VehicleId.NASIM_HATCH,"النسيم هاتش","هاتشباك خفيفة للأزقة والمواقف الضيقة",Body.HATCH,
            Size(3.92f,1.70f,1.49f,2.49f,1.49f,.295f),Motor(107,137f,1050f,240f,42f,.23f,800f,6600f,62f),
            Tune(11900f,.31f,197f,41f,4.17f,.63f,.46f,.63f,47f),DrivetrainMode.TWO_WD,"#AC4B47",1000,3.55f,2.05f,1.34f,1f,.81f),
        make(VehicleId.JAWLA_MPV,"الجولة العائلية","مركبة سبعة مقاعد لنقل الأسر والرحلات",Body.MPV,
            Size(4.54f,1.81f,1.76f,2.78f,1.56f,.335f),Motor(161,230f,1700f,560f,58f,.36f,750f,5900f,49f),
            Tune(16900f,.34f,285f,38f,3.99f,.59f,.68f,.56f,84f),DrivetrainMode.TWO_WD,"#8294A2",5100,4.01f,2.36f,1.58f,1.17f,.88f,.69f),
        make(VehicleId.NAQL_DOUBLE_CAB,"النقل دبل","بيك أب غمارتين وصندوق حمولة متوسط",Body.DOUBLE_CAB,
            Size(5.39f,1.91f,1.85f,3.19f,1.65f,.395f),Motor(218,520f,2250f,1010f,82f,.51f,735f,4500f,36f),
            Tune(20500f,.44f,351f,35f,3.98f,.55f,.80f,.43f,122f),DrivetrainMode.FOUR_H,"#405B70",7200,4.51f,2.61f,1.68f,1.13f,.87f,.69f),
        make(VehicleId.QIMMA_WAGON,"القمة الطويلة","ستيشن جبلي طويل لرحلات القرى",Body.WAGON,
            Size(5.08f,1.94f,2.04f,3.03f,1.64f,.435f),Motor(241,490f,2460f,750f,120f,.61f,700f,4800f,42f),
            Tune(22100f,.47f,387f,34f,4.11f,.52f,.89f,.48f,128f),DrivetrainMode.FOUR_H,"#72796A",9100,4.61f,2.76f,1.71f,1.19f,.89f,.72f),
        make(VehicleId.SUQ_DELIVERY,"السوق للتوصيل","فان مغلق بباب خلفي لنقل البضائع",Body.VAN,
            Size(4.92f,1.91f,2.15f,3.01f,1.65f,.345f),Motor(149,320f,1980f,1000f,70f,.42f,720f,4300f,38f),
            Tune(18600f,.39f,332f,36f,4.27f,.55f,.82f,.41f,125f),DrivetrainMode.TWO_WD,"#E8E3D8",4900,4.33f,2.53f,1.61f,1.13f,.86f,.71f),
        make(VehicleId.QAFILA_TRUCK,"قافلة البضائع","شاحنة توزيع بمحورين وصندوق تجاري",Body.TRUCK,
            Size(6.95f,2.23f,2.77f,3.84f,1.92f,.47f),Motor(240,770f,4850f,3650f,155f,.76f,650f,3900f,30f),
            Tune(34500f,.61f,598f,33f,4.72f,.49f,1.09f,.37f,177f),DrivetrainMode.TWO_WD,"#7C8C9B",16800,5.24f,3.29f,2.19f,1.55f,1.16f,.88f),
        make(VehicleId.AMANA_BUS,"حافلة الأمانة","حافلة مدينة لنقل الركاب على الخطوط المحلية",Body.BUS,
            Size(7.12f,2.33f,2.89f,4.05f,2.03f,.46f),Motor(235,690f,5410f,2350f,170f,.79f,680f,4100f,32f),
            Tune(36600f,.57f,620f,32f,4.62f,.52f,1.12f,.40f,164f),DrivetrainMode.TWO_WD,"#DAE0D3",18400,5.08f,3.09f,2.04f,1.48f,1.10f,.84f),
        make(VehicleId.RIM_COUPE,"الريم كوبيه","سيدان رياضية منخفضة بثماني سرعات وانطلاقة قوية",Body.SEDAN,
            Size(4.72f,1.87f,1.36f,2.78f,1.60f,.335f),Motor(285,380f,1585f,300f,58f,.44f,780f,7000f,56f),
            Tune(19800f,.27f,246f,36f,3.58f,.56f,.44f,.66f,66f),DrivetrainMode.TWO_WD,"#B3262F",11800,4.71f,3.14f,2.11f,1.67f,1.29f,1f,.84f,.69f),
        make(VehicleId.AFAQ_CROSS,"الأفق كروس","كروس أوفر حديثة فاخرة بدفع كلي دائم وتسع سرعات",Body.CROSSOVER,
            Size(4.76f,1.92f,1.68f,2.85f,1.64f,.365f),Motor(248,370f,1920f,500f,68f,.42f,760f,6300f,52f),
            Tune(20400f,.31f,300f,37f,3.64f,.55f,.66f,.55f,88f),DrivetrainMode.AWD,"#E6E4DF",9800,4.69f,3.04f,2.07f,1.59f,1.21f,1f,.82f,.70f,.58f),
        make(VehicleId.RIDGE_DESERT,"ريدج الصحراء","بيك أب غمارتين مجهز للكثبان بقفل تفاضلي ومسار عريض",Body.DOUBLE_CAB,
            Size(5.33f,2.02f,1.92f,3.22f,1.72f,.42f),Motor(272,600f,2410f,980f,90f,.55f,735f,4700f,38f),
            Tune(21800f,.46f,372f,35f,3.73f,.54f,.84f,.45f,126f),DrivetrainMode.FOUR_H,"#C9A56A",10400,4.45f,2.74f,1.80f,1.26f,.95f,.76f,.62f)
    )
    private val byId = entries.associateBy { it.spec.id }
    val specs get() = entries.map { it.spec }
    fun bodyOf(id: VehicleId): Body? = byId[id]?.body
    fun powertrain(id: VehicleId): Powertrain = byId.getValue(id).transmission
    fun voice(id: VehicleId): EngineVoice? = byId[id]?.voice
}
