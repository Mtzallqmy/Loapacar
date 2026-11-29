package com.masalik.yemen.game

/** Art-direction profiles, inspired by documented regional forms, not surveyed city geometry. */
data class CityArchitectureProfile(
    val minFloors: Int,
    val floorVariants: Int,
    val buildingWidthM: Float,
    val gypsumTrim: Boolean = false,
    val woodenScreens: Boolean = false,
    val courtyardWalls: Boolean = false
)

enum class StreetFront(val labelAr: String,val opens: Float,val closes: Float,val ink: Int) {
    HOME("منزل",0f,0f,0x3E554E), MARKET("سوق شعبي",6f,22f,0x386B52),
    BAKERY("مخبز",5f,21f,0x9A6336), GROCERY("مواد غذائية",7f,23f,0x315D75),
    PHARMACY("صيدلية",7f,23f,0x1F775F), CAFE("مطعم ومقهى",8f,23f,0x795236),
    MALL("مركز تجاري",9f,22f,0x355A72), SCHOOL("مدرسة",7f,15f,0x46596F),
    HOTEL("فندق",0f,24f,0x775F3B), CLINIC("مركز صحي",0f,24f,0x336777),
    WORKSHOP("ورشة سيارات",7f,18f,0x515257), FISH("سوق الأسماك",5f,15f,0x25717D),
    COFFEE("بن وبهارات",7f,21f,0x855039);
    fun open(hour:Float) = CityLife.clock(hour) in opens..<closes
}

object CityArchitectureCatalog {
    fun streetFront(region:RegionId,hash:Int,boulevard:Boolean):StreetFront = when(hash%14) {
        0,1,2,3,4,5 -> StreetFront.HOME
        6 -> StreetFront.BAKERY
        7 -> StreetFront.GROCERY
        8 -> StreetFront.PHARMACY
        9 -> if(boulevard) StreetFront.MALL else StreetFront.MARKET
        10 -> if(region in listOf(RegionId.COASTAL_ROAD,RegionId.TIHAMA_PLAINS)) StreetFront.FISH else StreetFront.COFFEE
        11 -> StreetFront.CAFE
        12 -> if(boulevard) StreetFront.HOTEL else StreetFront.WORKSHOP
        else -> if(boulevard) StreetFront.CLINIC else StreetFront.SCHOOL
    }
    fun profile(region: RegionId): CityArchitectureProfile = when (region) {
        RegionId.SANAA_HIGHLANDS -> CityArchitectureProfile(4, 3, 8.5f, gypsumTrim = true)
        RegionId.SHIBAM_HADRAMOUT -> CityArchitectureProfile(5, 3, 7.0f)
        RegionId.TIHAMA_PLAINS -> CityArchitectureProfile(1, 2, 11.0f, courtyardWalls = true)
        RegionId.COASTAL_ROAD -> CityArchitectureProfile(2, 3, 10.0f, woodenScreens = true)
        RegionId.TAIZ_HIGHLANDS -> CityArchitectureProfile(3, 3, 9.0f)
        RegionId.WADI_RAYHAN -> CityArchitectureProfile(2, 2, 7.5f, courtyardWalls = true)
        RegionId.MASALIK_DESERT -> CityArchitectureProfile(1, 2, 12f, courtyardWalls = true)
        RegionId.IBB_GREEN_PEAKS -> CityArchitectureProfile(2, 3, 8.0f)
        else -> CityArchitectureProfile(1, 2, 9.0f)
    }
}
