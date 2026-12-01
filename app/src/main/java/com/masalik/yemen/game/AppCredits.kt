package com.masalik.yemen.game

/** Sources, licences and honest status for everything bundled in the app. Shown in Settings, About. */
enum class CreditStatus(val labelAr: String) {
    OPEN_LICENSE("ترخيص مفتوح موثّق"),
    ORIGINAL("عمل أصلي للمشروع"),
    AI_GENERATED("مولّد بالذكاء الاصطناعي"),
    NEEDS_OWNER_REVIEW("يحتاج مراجعة المالك"),
    REFERENCE_ONLY("مرجع فقط، لم يُنسخ منه شيء"),
    TRADEMARK("علامات تجارية للغير")
}

data class CreditEntry(
    val categoryAr: String,
    val nameAr: String,
    val originAr: String,
    val licenseAr: String,
    val status: CreditStatus,
    val url: String? = null,
    val noteAr: String? = null,
    /** Bundled file paths this entry accounts for, relative to assets/ or res/. A path ending in "/" or "*" is a prefix. */
    val covers: List<String> = emptyList()
)

object AppCredits {
    const val CHECKED_ON = "2026-12-01"

    val entries: List<CreditEntry> = listOf(
        CreditEntry("الخامات", "أسفلت (Asphalt Floor)", "Poly Haven", "CC0 1.0 (ملك عام)", CreditStatus.OPEN_LICENSE,
            "https://polyhaven.com/a/asphalt_floor", "خريطة ألوان 1K أصلية، فوقها خطوط الحارات المرسومة محلياً. تحققت صفحة المصدر بتاريخ $CHECKED_ON.",
            listOf("materials/asphalt_floor.jpg")),
        CreditEntry("الخامات", "رصيف حجري (Cobblestone Floor 001)", "Rob Tuytel عبر Poly Haven", "CC0 1.0 (ملك عام)", CreditStatus.OPEN_LICENSE,
            "https://polyhaven.com/a/cobblestone_floor_001", "تحققت صفحة المصدر بتاريخ $CHECKED_ON.",
            listOf("materials/cobblestone_floor_001.jpg")),
        CreditEntry("الخامات", "رصيف الشوارع (Brick Pavement 02)", "Charlotte Baglioni عبر Poly Haven", "CC0 1.0 (ملك عام)", CreditStatus.OPEN_LICENSE,
            "https://polyhaven.com/a/brick_pavement_02", "صورة فوتوغرافية حقيقية للرصف، ضُغطت إلى 512 بكسل. تحققت صفحة المصدر بتاريخ $CHECKED_ON.",
            listOf("materials/brick_pavement_02.jpg")),
        CreditEntry("الخامات", "حجر جدران تعز (Rock Wall 08)", "Amal Kumar عبر Poly Haven", "CC0 1.0 (ملك عام)", CreditStatus.OPEN_LICENSE,
            "https://polyhaven.com/a/rock_wall_08", "صورة فوتوغرافية حقيقية لجدار حجري، ضُغطت إلى 512 بكسل. تحققت صفحة المصدر بتاريخ $CHECKED_ON.",
            listOf("materials/rock_wall_08.jpg")),
        CreditEntry("الخامات", "جدار طوب زبيد الداخلي (Brown Brick 02)", "Rob Tuytel عبر Poly Haven", "CC0 1.0 (ملك عام)", CreditStatus.OPEN_LICENSE,
            "https://polyhaven.com/a/brown_brick_02", "صورة فوتوغرافية حقيقية للطوب تحت النوافذ المرسومة محلياً. تحققت صفحة المصدر بتاريخ $CHECKED_ON.",
            listOf("materials/brown_brick_02.jpg")),
        CreditEntry("المجسمات", "عمود إنارة للمشاة (Street Lamp 01)", "Josh Dean عبر Poly Haven", "CC0 1.0 (ملك عام)", CreditStatus.OPEN_LICENSE,
            "https://polyhaven.com/a/street_lamp_01", "مجسم ثلاثي الأبعاد ممسوح بخامة فوتوغرافية، في حديقة شارع تعز. حُوّل بأداة art/props/import_props.py وخُفّض عدد مثلثاته. تحققت صفحة المصدر بتاريخ $CHECKED_ON.",
            listOf("props/street_lamp_01_", "props/street_lamp_01.txt")),
        CreditEntry("المجسمات", "مقعد خشبي مطلي (Painted Wooden Bench)", "Kirill Sannikov عبر Poly Haven", "CC0 1.0 (ملك عام)", CreditStatus.OPEN_LICENSE,
            "https://polyhaven.com/a/painted_wooden_bench", "مجسم ثلاثي الأبعاد ممسوح، مقاعد حديقة تعز. حُوّل بأداة art/props/import_props.py وخُفّض عدد مثلثاته. تحققت صفحة المصدر بتاريخ $CHECKED_ON.",
            listOf("props/painted_wooden_bench_", "props/painted_wooden_bench.txt")),
        CreditEntry("المجسمات", "صندوق خشبي (Wooden Crate 01)", "James Ray Cock عبر Poly Haven", "CC0 1.0 (ملك عام)", CreditStatus.OPEN_LICENSE,
            "https://polyhaven.com/a/wooden_crate_01", "مجسم ثلاثي الأبعاد ممسوح، صناديق بسطات السوق. حُوّل بأداة art/props/import_props.py وخُفّض عدد مثلثاته. تحققت صفحة المصدر بتاريخ $CHECKED_ON.",
            listOf("props/wooden_crate_01_", "props/wooden_crate_01.txt")),
        CreditEntry("المجسمات", "سلة خوص (Wicker Basket 01)", "Kuutti Siitonen عبر Poly Haven", "CC0 1.0 (ملك عام)", CreditStatus.OPEN_LICENSE,
            "https://polyhaven.com/a/wicker_basket_01", "مجسم ثلاثي الأبعاد ممسوح، سلال بسطات السوق. حُوّل بأداة art/props/import_props.py وخُفّض عدد مثلثاته. تحققت صفحة المصدر بتاريخ $CHECKED_ON.",
            listOf("props/wicker_basket_01_", "props/wicker_basket_01.txt")),
        CreditEntry("الخامات", "واجهة صنعاء القديمة (قمرية جصية على الطوب)", "ولّدها Nano Banana Pro (gemini-3-pro-image) عبر Google AI Studio بتاريخ 2026-12-01", "مخرجات ذكاء اصطناعي: Google لا تدّعي ملكيتها وفق شروط Gemini API، واستخدام تطبيق المستهلك التجاري منطقة رمادية؛ وفيها علامة SynthID", CreditStatus.AI_GENERATED,
            "https://ai.google.dev/gemini-api/terms", "تحت واجهات صنعاء. ليست صورة لمبنى حقيقي. النص الموجَّه: خامة متكررة واقعية، منظر أمامي مسطح، بلا منظور.",
            listOf("materials/ai_sanaa_qamariya.jpg")),
        CreditEntry("الخامات", "واجهة شبام الطينية (طوب لبن)", "ولّدها Nano Banana Pro (gemini-3-pro-image) عبر Google AI Studio بتاريخ 2026-12-01", "مخرجات ذكاء اصطناعي: Google لا تدّعي ملكيتها وفق شروط Gemini API، واستخدام تطبيق المستهلك التجاري منطقة رمادية؛ وفيها علامة SynthID", CreditStatus.AI_GENERATED,
            "https://ai.google.dev/gemini-api/terms", "تحت نوافذ شبام المرسومة. ليست صورة لمبنى حقيقي. النص الموجَّه: خامة متكررة واقعية، منظر أمامي مسطح، بلا منظور.",
            listOf("materials/ai_hadrami_mudbrick.jpg")),
        CreditEntry("الخامات", "واجهة تهامة الساحلية (حجر مرجاني)", "ولّدها Nano Banana Pro (gemini-3-pro-image) عبر Google AI Studio بتاريخ 2026-12-01", "مخرجات ذكاء اصطناعي: Google لا تدّعي ملكيتها وفق شروط Gemini API، واستخدام تطبيق المستهلك التجاري منطقة رمادية؛ وفيها علامة SynthID", CreditStatus.AI_GENERATED,
            "https://ai.google.dev/gemini-api/terms", "تحت نوافذ بعض واجهات تهامة (الحديدة). ليست صورة لمبنى حقيقي. النص الموجَّه: خامة متكررة واقعية، منظر أمامي مسطح، بلا منظور.",
            listOf("materials/ai_tihama_coral.jpg")),
        CreditEntry("الخامات", "واجهة عدن الاستعمارية (جص جيري)", "ولّدها Nano Banana Pro (gemini-3-pro-image) عبر Google AI Studio بتاريخ 2026-12-01", "مخرجات ذكاء اصطناعي: Google لا تدّعي ملكيتها وفق شروط Gemini API، واستخدام تطبيق المستهلك التجاري منطقة رمادية؛ وفيها علامة SynthID", CreditStatus.AI_GENERATED,
            "https://ai.google.dev/gemini-api/terms", "تحت نوافذ واجهات عدن. تتكرر فيها بقع البيج عند التبليط. ليست صورة لمبنى حقيقي. النص الموجَّه: خامة متكررة واقعية، منظر أمامي مسطح، بلا منظور.",
            listOf("materials/ai_aden_colonial.jpg")),
        CreditEntry("الخامات", "خامات الطرق الترابية والرملية والحصوية والطينية والصخرية", "ولّدها مولّد المشروع (NumPy وPillow) برمجياً", "عمل أصلي", CreditStatus.ORIGINAL,
            null, "المصدر: art/materials/build.py في المستودع.",
            listOf("materials/route_")),
        CreditEntry("الخامات", "واجهات أحياء المدن (تعز، صنعاء، إب، عدن، شبام، المحويت، مأرب، تهامة)", "رسم ألوان مولّد بالذكاء الاصطناعي ومركّب لهذه اللعبة", "لا توجد صورة فوتوغرافية لطرف ثالث فيها", CreditStatus.AI_GENERATED,
            null, "ليست صوراً حقيقية لأي مبنى. شروط استخدام مخرجات أداة التوليد لم أوثّقها بشكل مستقل، فاحتفظ بهذا في اعتبارك قبل أي نشر تجاري.",
            listOf("materials/quarter_")),
        CreditEntry("الخامات", "خامة بشرة السائق", "ولّدها مولّد المشروع", "عمل أصلي", CreditStatus.ORIGINAL,
            null, "المصدر: art/driver/build_driver_assets.py.", listOf("materials/driver_skin.jpg")),
        CreditEntry("الصوت", "حلقة صوت المحرك", "domasx2 عبر OpenGameArt (loop_0.wav)", "CC0 1.0", CreditStatus.OPEN_LICENSE,
            "https://opengameart.org/content/racing-car-engine-sound-loops",
            "الصفحة تنص على CC0 وتذكر أنها قُطعت من تسجيل ملك عام في pdsounds. أحد المعلّقين طرح سؤالاً عن الترخيص ولم أجد جواباً حاسماً. تحققت الصفحة بتاريخ $CHECKED_ON.",
            listOf("audio/engine.pcm")),
        CreditEntry("الصوت", "صوت تشغيل المحرك", "looneybits عبر OpenGameArt (generic_car_startengine.wav)", "CC0 1.0", CreditStatus.OPEN_LICENSE,
            "https://opengameart.org/content/car-engine-start-01", "تحققت صفحة المصدر بتاريخ $CHECKED_ON.", listOf("audio/start.pcm")),
        CreditEntry("الصوت", "محطات الراديو اليمني", "أسماء وترددات خيالية وموسيقى مولّدة برمجياً داخل التطبيق", "عمل أصلي", CreditStatus.ORIGINAL,
            null, "لا تسجيلات موسيقية ولا بث من الإنترنت. الأسماء لا تمثل محطات حقيقية."),
        CreditEntry("المجسمات", "مجسمات السيارات", "أشكال أصلية مولّدة برمجياً بمعاملات قابلة للتعديل", "عمل أصلي", CreditStatus.ORIGINAL,
            null, "المصدر: art/fleet. هي أشكال \"مستوحاة\" وليست نسخاً مرخّصة من أي طراز.", listOf("fleet/")),
        CreditEntry("المجسمات", "رأس السائق ورقبته", "مشتقة من المجسم الأساسي لمشروع MakeHuman", "CC0 1.0", CreditStatus.OPEN_LICENSE,
            "https://github.com/makehumancommunity/makehuman/blob/master/LICENSE.ASSETS.md",
            "تُستخدم مثلثات الرأس والرقبة فقط، مع بشرة أصلية. ملف الجسم الأصلي غير مضمّن. تحققت صفحة الترخيص بتاريخ $CHECKED_ON.",
            listOf("driver/head.mesh")),
        CreditEntry("المجسمات", "قميص السائق", "مجسم أصلي", "عمل أصلي", CreditStatus.ORIGINAL, null, null, listOf("driver/shirt.mesh")),
        CreditEntry("المجسمات", "الشوارع والمباني والأسواق والمشاة والحديقة وبقية عناصر المشهد", "هندسة برمجية مرسومة داخل التطبيق", "عمل أصلي", CreditStatus.ORIGINAL,
            null, "تخطيطات خيالية وليست مسحاً جغرافياً دقيقاً للمدن المذكورة."),
        CreditEntry("الخطوط", "Cairo", "مشروع Cairo (github.com/Gue3bara/Cairo)", "SIL Open Font License 1.1", CreditStatus.OPEN_LICENSE,
            "https://github.com/Gue3bara/Cairo", "الترخيص مقروء من بيانات الخط نفسه.", listOf("font/cairo.ttf")),
        CreditEntry("الخطوط", "JetBrains Mono", "JetBrains", "SIL Open Font License 1.1", CreditStatus.OPEN_LICENSE,
            "https://github.com/JetBrains/JetBrainsMono", "الترخيص مقروء من بيانات الخط نفسه.", listOf("font/jetbrains_mono.ttf")),
        CreditEntry("الخطوط", "Chakra Petch", "Chakra Petch Project Authors", "SIL Open Font License 1.1", CreditStatus.OPEN_LICENSE,
            "https://github.com/m4rc1e/Chakra-Petch", "الترخيص مقروء من بيانات الخط نفسه.", listOf("font/chakra_petch.ttf")),
        CreditEntry("الهوية", "أيقونة التطبيق", "ورثها المشروع من أرشيف الإصدار 3.0.0 المقدَّم", "غير موثّق", CreditStatus.NEEDS_OWNER_REVIEW,
            null, "لا يوجد سجل ملكية أو ترخيص لها في المستودع. على المالك تأكيد أنها له أو استبدالها.",
            listOf("drawable/masalik_app_icon.jpg", "drawable/ic_launcher_", "mipmap-")),
        CreditEntry("المكتبات", "AndroidX وJetpack Compose وMaterial 3 وRoom", "Google", "Apache License 2.0", CreditStatus.OPEN_LICENSE,
            "https://developer.android.com/jetpack", "الإصدارات في gradle/libs.versions.toml."),
        CreditEntry("المكتبات", "Kotlin وkotlinx.serialization", "JetBrains", "Apache License 2.0", CreditStatus.OPEN_LICENSE,
            "https://kotlinlang.org/", null),
        CreditEntry("المراجع", "اليونسكو: صنعاء القديمة وشبام وزبيد", "مواقع التراث العالمي", "للاطلاع فقط", CreditStatus.REFERENCE_ONLY,
            "https://whc.unesco.org/en/list/385", "قراءة للتوجيه الفني في طراز المباني (شبام: /list/192/، زبيد: /list/611/). لم تُنسخ صور ولا مخططات."),
        CreditEntry("المراجع", "تقارير عن عمارة عدن واليمن", "العين الإخبارية (30 سبتمبر 2024) وBBC Travel", "للاطلاع فقط", CreditStatus.REFERENCE_ONLY,
            "https://www.bbc.com/travel/article/20211004-yemens-ancient-soaring-skyscraper-cities", "سياق عام عن الشبابيك الخشبية والمباني البرجية. لا قياسات منها."),
        CreditEntry("المراجع", "مبيعات السيارات الجديدة في اليمن 2025", "Best Selling Cars Blog", "للاطلاع فقط", CreditStatus.REFERENCE_ONLY,
            "https://bestsellingcarsblog.com/2025/08/yemen-h1-2025/", "استُخدمت لاختيار أنواع المركبات. لا تمثل أسطول الطرق كاملاً."),
        CreditEntry("العلامات التجارية", "تويوتا ولاندكروزر وهايلكس وهايس وبرادو", "Toyota Motor Corporation", "علامات تجارية لأصحابها", CreditStatus.TRADEMARK,
            null, "أسماء بعض المركبات تشير وصفياً إلى طرز حقيقية، لكن المجسمات أشكال أصلية مستوحاة. لا ارتباط ولا تأييد ولا ترخيص من الشركة. للمالك أن يغيّر الأسماء قبل أي نشر عام.")
    )

    /** True when [path] (relative to assets/ or res/) is accounted for by some entry. */
    fun accountedFor(path: String): Boolean = entries.any { e ->
        e.covers.any { c -> if (c.endsWith("/") || c.endsWith("_") || c.endsWith("-")) path.startsWith(c) else path == c }
    }
}
