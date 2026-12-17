package com.example.core.weather

import com.example.core.time.EpochDayUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class EgyptCity(
    val nameAr: String,
    val nameEn: String,
    val lat: Double,
    val lon: Double
)

data class EgyptGovernorate(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val cities: List<EgyptCity>
)

data class WeatherSnapshot(
    val tempCelsius: Double,
    val tempMaxCelsius: Double? = null,
    val tempMinCelsius: Double? = null,
    val emoji: String,
    val conditionAr: String,
    val conditionEn: String
)

object EgyptLocationsCatalog {
    val governorates: List<EgyptGovernorate> = listOf(
        EgyptGovernorate("cairo", "القاهرة", "Cairo", listOf(
            EgyptCity("وسط البلد", "Downtown Cairo", 30.0444, 31.2357),
            EgyptCity("مدينة نصر", "Nasr City", 30.0511, 31.3656),
            EgyptCity("مصر الجديدة", "Heliopolis", 30.0909, 31.3228),
            EgyptCity("المعادي", "Maadi", 29.9602, 31.2569),
            EgyptCity("التجمع الخامس", "New Cairo (5th Settlement)", 30.0074, 31.4913),
            EgyptCity("الرحاب", "Rehab City", 30.0597, 31.4945),
            EgyptCity("مدينتي", "Madinaty", 30.0885, 31.6442),
            EgyptCity("الشروق", "El Shorouk", 30.1213, 31.6085),
            EgyptCity("بدر", "Badr City", 30.1364, 31.7155),
            EgyptCity("العاصمة الإدارية الجديدة", "New Administrative Capital", 30.0131, 31.7375),
            EgyptCity("شبرا", "Shubra", 30.0804, 31.2464),
            EgyptCity("الزمالك", "Zamalek", 30.0609, 31.2197),
            EgyptCity("جاردن سيتي", "Garden City", 30.0369, 31.2314),
            EgyptCity("المقطم", "Mokattam", 30.0155, 31.2981),
            EgyptCity("حلوان", "Helwan", 29.8414, 31.3342),
            EgyptCity("15 مايو", "15th of May City", 29.8475, 31.3702),
            EgyptCity("التبين", "El Tebbin", 29.7848, 31.3095),
            EgyptCity("طرة", "Tura", 29.9365, 31.2673),
            EgyptCity("العباسية", "Abbassia", 30.0728, 31.2817),
            EgyptCity("حدائق القبة", "Hadayek El Kobba", 30.0933, 31.2869),
            EgyptCity("الزيتون", "Zeitoun", 30.1144, 31.3122),
            EgyptCity("الأميرية", "El Amiriya", 30.1197, 31.2939),
            EgyptCity("الزاوية الحمراء", "El Zawya El Hamra", 30.0961, 31.2692),
            EgyptCity("الشرابية", "El Sharabiya", 30.0819, 31.2581),
            EgyptCity("الساحل", "El Sahel", 30.0972, 31.2414),
            EgyptCity("روض الفرج", "Rod El Farag", 30.0758, 31.2386),
            EgyptCity("عين شمس", "Ain Shams", 30.1311, 31.3197),
            EgyptCity("المطرية", "Matariya", 30.1219, 31.3036),
            EgyptCity("المرج", "El Marg", 30.1558, 31.3378),
            EgyptCity("السلام", "El Salam City", 30.1678, 31.4044),
            EgyptCity("النزهة", "El Nozha", 30.1194, 31.3533),
            EgyptCity("الوايلي", "El Waili", 30.0686, 31.2819),
            EgyptCity("باب الشعرية", "Bab El Shaeria", 30.0564, 31.2581),
            EgyptCity("الأزبكية", "Azbakeya", 30.0544, 31.2464),
            EgyptCity("بولاق أبو العلا", "Bulaq", 30.0561, 31.2278),
            EgyptCity("عابدين", "Abdeen", 30.0419, 31.2447),
            EgyptCity("الموسكي", "Moski", 30.0497, 31.2556),
            EgyptCity("منشأة ناصر", "Manshiyat Naser", 30.0369, 31.2825),
            EgyptCity("مصر القديمة", "Old Cairo", 30.0086, 31.2319),
            EgyptCity("السيدة زينب", "Sayeda Zeinab", 30.0319, 31.2419),
            EgyptCity("الخليفة", "El Khalifa", 30.0258, 31.2611),
            EgyptCity("دار السلام", "Dar El Salam", 29.9839, 31.2439),
            EgyptCity("البساتين", "Basatin", 29.9922, 31.2739),
            EgyptCity("المعصرة", "El Maasara", 29.9089, 31.2981),
            EgyptCity("التجمع الأول", "1st Settlement", 30.0492, 31.4394),
            EgyptCity("التجمع الثالث", "3rd Settlement", 29.9945, 31.4256),
            EgyptCity("مدينة المستقبل", "Mostakbal City", 30.0853, 31.6819),
            EgyptCity("حدائق العاصمة", "Capital Gardens", 30.1194, 31.7867),
            EgyptCity("الفسطاط", "Fustat", 30.0044, 31.2367)
        )),
        EgyptGovernorate("giza", "الجيزة", "Giza", listOf(
            EgyptCity("الجيزة", "Giza", 30.0131, 31.2089),
            EgyptCity("الدقي", "Dokki", 30.0385, 31.2121),
            EgyptCity("المهندسين", "Mohandessin", 30.0561, 31.2001),
            EgyptCity("العجوزة", "Agouza", 30.0558, 31.2108),
            EgyptCity("إمبابة", "Imbaba", 30.0753, 31.2044),
            EgyptCity("الوراق", "Warraq", 30.1022, 31.2092),
            EgyptCity("أوسيم", "Osim", 30.1225, 31.1322),
            EgyptCity("كرداسة", "Kerdasa", 30.0311, 31.1061),
            EgyptCity("6 أكتوبر", "6th of October", 29.9285, 30.9188),
            EgyptCity("حدائق أكتوبر", "October Gardens", 29.9044, 30.9992),
            EgyptCity("الشيخ زايد", "Sheikh Zayed", 30.0226, 30.9760),
            EgyptCity("الهرم", "Haram", 29.9927, 31.1636),
            EgyptCity("حدائق الأهرام", "Hadayek El Ahram", 29.9722, 31.0972),
            EgyptCity("فيصل", "Faisal", 30.0086, 31.1794),
            EgyptCity("العمرانية", "Omraniya", 30.0028, 31.1964),
            EgyptCity("الطالبية", "Talbiya", 29.9986, 31.1847),
            EgyptCity("بولاق الدكرور", "Bulaq El Dakrour", 30.0278, 31.1856),
            EgyptCity("أبو النمرس", "Abu El Nomros", 29.9472, 31.2069),
            EgyptCity("الحوامدية", "Hawamdiya", 29.8981, 31.2614),
            EgyptCity("البدرشين", "Badrashein", 29.8506, 31.2672),
            EgyptCity("العياط", "El Ayyat", 29.6222, 31.2583),
            EgyptCity("الصف", "El Saff", 29.5675, 31.2814),
            EgyptCity("أطفيح", "Atfih", 29.4139, 31.2519),
            EgyptCity("منشأة القناطر", "Manshaat El Qanater", 30.1819, 31.0989),
            EgyptCity("الواحات البحرية", "Bahariya Oasis", 28.3489, 28.8650),
            EgyptCity("أكتوبر الجديدة", "New October", 29.8825, 30.8614),
            EgyptCity("زايد الجديدة", "New Sheikh Zayed", 30.0681, 30.9228),
            EgyptCity("سفنكس الجديدة", "New Sphinx", 30.1139, 30.8886)
        )),
        EgyptGovernorate("alex", "الإسكندرية", "Alexandria", listOf(
            EgyptCity("سيدي جابر", "Sidi Gaber", 31.2186, 29.9421),
            EgyptCity("سموحة", "Smouha", 31.2136, 29.9524),
            EgyptCity("محطة الرمل", "Raml Station", 31.2008, 29.9008),
            EgyptCity("المنشية", "Mansheya", 31.1986, 29.8925),
            EgyptCity("بحري / الأنفوشي", "Bahary / Anfoushi", 31.2094, 29.8825),
            EgyptCity("محرم بك", "Moharam Bek", 31.1931, 29.9158),
            EgyptCity("كرموز", "Karmouz", 31.1836, 29.8975),
            EgyptCity("الشاطبي", "Shatby", 31.2106, 29.9169),
            EgyptCity("كامب شيزار", "Camp Caesar", 31.2122, 29.9261),
            EgyptCity("الإبراهيمية", "Ibrahimiya", 31.2136, 29.9317),
            EgyptCity("سبورتنج", "Sporting", 31.2175, 29.9367),
            EgyptCity("كليوباترا", "Cleopatra", 31.2219, 29.9425),
            EgyptCity("رشدي", "Roushdy", 31.2278, 29.9497),
            EgyptCity("ستانلي", "Stanley", 31.2336, 29.9547),
            EgyptCity("جليم", "Glim", 31.2392, 29.9611),
            EgyptCity("سان ستيفانو", "San Stefano", 31.2450, 29.9669),
            EgyptCity("لوران", "Louran", 31.2489, 29.9736),
            EgyptCity("فيكتوريا", "Victoria", 31.2464, 29.9819),
            EgyptCity("سيدي بشر", "Sidi Bishr", 31.2583, 29.9886),
            EgyptCity("ميامي", "Miami", 31.2662, 29.9885),
            EgyptCity("العصافرة", "Asafra", 31.2731, 30.0044),
            EgyptCity("المندرة", "Mandara", 31.2783, 30.0114),
            EgyptCity("المنتزه", "Montaza", 31.2886, 30.0170),
            EgyptCity("المعمورة", "Maamoura", 31.2889, 30.0297),
            EgyptCity("أبو قير", "Abu Qir", 31.3208, 30.0622),
            EgyptCity("العجمي / البيطاش", "Agami / Bitash", 31.1194, 29.7867),
            EgyptCity("الهانوفيل", "Hanoville", 31.0978, 29.7606),
            EgyptCity("الدخيلة", "Dekheila", 31.1408, 29.8111),
            EgyptCity("العامرية", "Amreya", 31.0086, 29.7861),
            EgyptCity("برج العرب", "Borg El Arab", 30.8442, 29.5567),
            EgyptCity("برج العرب الجديدة", "New Borg El Arab", 30.8806, 29.5850)
        )),
        EgyptGovernorate("qalyubia", "القليوبية", "Qalyubia", listOf(
            EgyptCity("بنها", "Banha", 30.4660, 31.1848),
            EgyptCity("شبرا الخيمة", "Shubra El Kheima", 30.1286, 31.2422),
            EgyptCity("العبور", "Obour City", 30.2283, 31.4799),
            EgyptCity("العبور الجديدة", "New Obour", 30.2644, 31.5161),
            EgyptCity("قليوب", "Qalyub", 30.1795, 31.2063),
            EgyptCity("الخانكة", "Khanka", 30.2111, 31.3683),
            EgyptCity("الخصوص", "El Khosos", 30.1589, 31.3144),
            EgyptCity("القناطر الخيرية", "El Qanater El Khayreya", 30.1939, 31.1328),
            EgyptCity("شبين القناطر", "Shibin El Qanater", 30.3125, 31.3214),
            EgyptCity("طوخ", "Toukh", 30.3544, 31.2011),
            EgyptCity("قها", "Qaha", 30.2839, 31.2044),
            EgyptCity("كفر شكر", "Kafr Shukr", 30.5472, 31.2669)
        )),
        EgyptGovernorate("sharqia", "الشرقية", "Sharqia", listOf(
            EgyptCity("الزقازيق", "Zagazig", 30.5765, 31.5041),
            EgyptCity("العاشر من رمضان", "10th of Ramadan", 30.2966, 31.7418),
            EgyptCity("بلبيس", "Bilbeis", 30.4204, 31.5622),
            EgyptCity("فاقوس", "Faqous", 30.7294, 31.8035),
            EgyptCity("منيا القمح", "Minya El Qamh", 30.5142, 31.3489),
            EgyptCity("أبو حماد", "Abu Hammad", 30.5289, 31.6636),
            EgyptCity("أبو كبير", "Abu Kabir", 30.7250, 31.6714),
            EgyptCity("ههيا", "Hihya", 30.6683, 31.5906),
            EgyptCity("الحسينية", "El Husseiniya", 30.8614, 31.9183),
            EgyptCity("ديرب نجم", "Diarb Negm", 30.7528, 31.4608),
            EgyptCity("كفر صقر", "Kafr Saqr", 30.7992, 31.6247),
            EgyptCity("الإبراهيمية", "El Ibrahimiya", 30.7186, 31.5619),
            EgyptCity("مشتول السوق", "Mashtoul El Souk", 30.3586, 31.3775),
            EgyptCity("القرين", "El Qurein", 30.6106, 31.7372),
            EgyptCity("القنايات", "El Qanayat", 30.6175, 31.4631),
            EgyptCity("أولاد صقر", "Awlad Saqr", 30.9286, 31.6939),
            EgyptCity("الصالحية الجديدة", "New Salhia", 30.6406, 31.9817),
            EgyptCity("صان الحجر", "San El Hagar", 30.9772, 31.8803)
        )),
        EgyptGovernorate("dakahlia", "الدقهلية", "Dakahlia", listOf(
            EgyptCity("المنصورة", "Mansoura", 31.0409, 31.3785),
            EgyptCity("طلخا", "Talkha", 31.0539, 31.3778),
            EgyptCity("ميت غمر", "Mit Ghamr", 30.7192, 31.2624),
            EgyptCity("دكرنس", "Dekernes", 31.0894, 31.5944),
            EgyptCity("السنبلاوين", "El Sinbillawin", 30.8842, 31.4683),
            EgyptCity("بلقاس", "Belqas", 31.2133, 31.3586),
            EgyptCity("شربين", "Shirbin", 31.1964, 31.5236),
            EgyptCity("المنزلة", "El Manzala", 31.1583, 31.9369),
            EgyptCity("المطرية", "El Matariya", 31.1836, 32.0319),
            EgyptCity("الجمالية", "El Gamaliya", 31.1819, 31.8644),
            EgyptCity("أجا", "Aga", 30.9414, 31.2908),
            EgyptCity("منية النصر", "Minyat El Nasr", 31.1244, 31.6442),
            EgyptCity("ميت سلسيل", "Mit Salsil", 31.1558, 31.7975),
            EgyptCity("نبروه", "Nabaroh", 31.1225, 31.2939),
            EgyptCity("تمي الأمديد", "Tamay El Amdid", 30.9450, 31.5311),
            EgyptCity("بني عبيد", "Bani Ebeid", 31.0314, 31.6378),
            EgyptCity("الكردي", "El Kurdi", 31.1475, 31.7208),
            EgyptCity("محلة دمنة", "Mahallat Damana", 31.0575, 31.4972),
            EgyptCity("جمصة", "Gamasa", 31.4414, 31.5311)
        )),
        EgyptGovernorate("gharbia", "الغربية", "Gharbia", listOf(
            EgyptCity("طنطا", "Tanta", 30.7865, 31.0004),
            EgyptCity("المحلة الكبرى", "El Mahalla El Kubra", 30.9706, 31.1669),
            EgyptCity("زفتى", "Zefta", 30.7131, 31.2454),
            EgyptCity("كفر الزيات", "Kafr El Zayat", 30.8258, 30.8181),
            EgyptCity("السنطة", "El Santa", 30.7478, 31.1322),
            EgyptCity("بسيون", "Basyoun", 30.9358, 30.8147),
            EgyptCity("قطور", "Qutur", 30.9711, 30.9553),
            EgyptCity("سمنود", "Samannoud", 30.9625, 31.2411)
        )),
        EgyptGovernorate("monufia", "المنوفية", "Monufia", listOf(
            EgyptCity("شبين الكوم", "Shibin El Kom", 30.5503, 31.0106),
            EgyptCity("مدينة السادات", "Sadat City", 30.3694, 30.5177),
            EgyptCity("منوف", "Menouf", 30.4660, 30.9317),
            EgyptCity("أشمون", "Ashmoun", 30.2994, 30.9761),
            EgyptCity("الباجور", "El Bagour", 30.4314, 31.0342),
            EgyptCity("قويسنا", "Quesna", 30.5636, 31.1489),
            EgyptCity("بركة السبع", "Berket El Sabaa", 30.6311, 31.0772),
            EgyptCity("تلا", "Tala", 30.6808, 30.9428),
            EgyptCity("الشهداء", "El Shohada", 30.5961, 30.8986),
            EgyptCity("سرس الليان", "Sers El Lyan", 30.4408, 30.9636)
        )),
        EgyptGovernorate("beheira", "البحيرة", "Beheira", listOf(
            EgyptCity("دمنهور", "Damanhour", 31.0409, 30.4700),
            EgyptCity("كفر الدوار", "Kafr El Dawwar", 31.1338, 30.1297),
            EgyptCity("إيتاي البارود", "Itay El Barud", 30.8856, 30.6634),
            EgyptCity("رشيد", "Rashid (Rosetta)", 31.4044, 30.4164),
            EgyptCity("إدكو", "Edku", 31.3075, 30.2969),
            EgyptCity("أبو حمص", "Abu Hummus", 31.0972, 30.3119),
            EgyptCity("المحمودية", "El Mahmoudiya", 31.1839, 30.5250),
            EgyptCity("الرحمانية", "El Rahmaniya", 31.1061, 30.6425),
            EgyptCity("شبراخيت", "Shubrakhit", 31.0289, 30.7136),
            EgyptCity("الدلنجات", "El Delengat", 30.8286, 30.5378),
            EgyptCity("كوم حمادة", "Kom Hamada", 30.7611, 30.7000),
            EgyptCity("حوش عيسى", "Hosh Essa", 30.9136, 30.2894),
            EgyptCity("أبو المطامير", "Abu El Matamir", 30.9106, 30.1753),
            EgyptCity("وادي النطرون", "Wadi El Natrun", 30.3822, 30.3547),
            EgyptCity("النوبارية الجديدة", "New Nubariya", 30.6678, 30.0686),
            EgyptCity("بدر", "Badr", 30.5806, 30.7069)
        )),
        EgyptGovernorate("kafr_el_sheikh", "كفر الشيخ", "Kafr El-Sheikh", listOf(
            EgyptCity("كفر الشيخ", "Kafr El-Sheikh", 31.1107, 30.9388),
            EgyptCity("دسوق", "Desouk", 31.1327, 30.6478),
            EgyptCity("فوه", "Fuwa", 31.2039, 30.5494),
            EgyptCity("مطوبس", "Metoubes", 31.2925, 30.5236),
            EgyptCity("قلين", "Qallin", 31.0458, 30.8542),
            EgyptCity("سيدي سالم", "Sidi Salem", 31.2739, 30.7856),
            EgyptCity("سيدي غازي", "Sidi Ghazi", 31.2131, 31.0339),
            EgyptCity("الحامول", "El Hamoul", 31.3094, 31.1478),
            EgyptCity("بيلا", "Biyala", 31.1753, 31.2211),
            EgyptCity("بلطيم", "Baltim", 31.5528, 31.0933),
            EgyptCity("البرلس", "El Burullus", 31.5778, 30.9850),
            EgyptCity("الرياض", "El Reyad", 31.2367, 30.9467),
            EgyptCity("مسير", "Mesir", 31.0692, 30.9994)
        )),
        EgyptGovernorate("damietta", "دمياط", "Damietta", listOf(
            EgyptCity("دمياط", "Damietta", 31.4175, 31.8144),
            EgyptCity("دمياط الجديدة", "New Damietta", 31.4342, 31.6635),
            EgyptCity("رأس البر", "Ras El Bar", 31.5117, 31.8384),
            EgyptCity("فارسكور", "Faraskour", 31.3292, 31.7144),
            EgyptCity("الزرقا", "El Zarqa", 31.2094, 31.6358),
            EgyptCity("كفر سعد", "Kafr Saad", 31.3578, 31.6850),
            EgyptCity("كفر البطيخ", "Kafr El Battikh", 31.4047, 31.7375),
            EgyptCity("عزبة البرج", "Ezbet El Borg", 31.5039, 31.8422),
            EgyptCity("السرو", "El Sarw", 31.2478, 31.6514),
            EgyptCity("الروضة", "El Rawda", 31.3086, 31.7664),
            EgyptCity("ميت أبو غالب", "Mit Abu Ghaleb", 31.3183, 31.6472)
        )),
        EgyptGovernorate("portsaid", "بورسعيد", "Port Said", listOf(
            EgyptCity("بورسعيد", "Port Said", 31.2653, 32.3019),
            EgyptCity("بورفؤاد", "Port Fouad", 31.2414, 32.3237),
            EgyptCity("حي الشرق", "El Sharq", 31.2672, 32.3056),
            EgyptCity("حي العرب", "El Arab", 31.2636, 32.2958),
            EgyptCity("حي المناخ", "El Manakh", 31.2683, 32.2819),
            EgyptCity("حي الزهور", "El Zohour", 31.2536, 32.2756),
            EgyptCity("حي الضواحي", "El Dawahy", 31.2414, 32.2889),
            EgyptCity("حي الجنوب", "El Ganoub", 31.1489, 32.2783),
            EgyptCity("غرب بورسعيد", "West Port Said", 31.2819, 32.2144)
        )),
        EgyptGovernorate("ismailia", "الإسماعيلية", "Ismailia", listOf(
            EgyptCity("الإسماعيلية", "Ismailia", 30.5965, 32.2715),
            EgyptCity("فايد", "Fayed", 30.3264, 32.2994),
            EgyptCity("القنطرة شرق", "El Qantara Sharq", 30.8511, 32.3289),
            EgyptCity("القنطرة غرب", "El Qantara Gharb", 30.8519, 32.3036),
            EgyptCity("التل الكبير", "El Tal El Kebir", 30.5444, 31.7850),
            EgyptCity("أبو صوير", "Abu Suweir", 30.5736, 32.1039),
            EgyptCity("القصاصين", "El Qassasin", 30.5625, 31.9336)
        )),
        EgyptGovernorate("suez", "السويس", "Suez", listOf(
            EgyptCity("السويس", "Suez", 29.9668, 32.5498),
            EgyptCity("الأربعين", "El Arbaeen", 29.9742, 32.5311),
            EgyptCity("فيصل", "Faisal", 29.9886, 32.5022),
            EgyptCity("الجناين", "El Ganayen", 30.0439, 32.5567),
            EgyptCity("عتاقة", "Ataka", 29.9392, 32.4822),
            EgyptCity("العين السخنة", "Ain Sokhna", 29.5936, 32.3372),
            EgyptCity("الجلالة", "Galala City", 29.3833, 32.4833)
        )),
        EgyptGovernorate("fayoum", "الفيوم", "Fayoum", listOf(
            EgyptCity("الفيوم", "Fayoum", 29.3084, 30.8428),
            EgyptCity("الفيوم الجديدة", "New Fayoum", 29.2669, 30.9236),
            EgyptCity("سنورس", "Sinnuris", 29.4087, 30.8650),
            EgyptCity("طامية", "Tamiya", 29.4767, 30.9611),
            EgyptCity("إطسا", "Itsa", 29.2367, 30.7897),
            EgyptCity("أبشواي", "Ibshaway", 29.3586, 30.6806),
            EgyptCity("يوسف الصديق", "Yusuf El Seddik", 29.3736, 30.5586)
        )),
        EgyptGovernorate("beni_suef", "بني سويف", "Beni Suef", listOf(
            EgyptCity("بني سويف", "Beni Suef", 29.0661, 31.0994),
            EgyptCity("بني سويف الجديدة", "New Beni Suef", 29.0442, 31.1322),
            EgyptCity("الواسطى", "El Wasta", 29.3389, 31.2044),
            EgyptCity("ناصر", "Nasser", 29.1561, 31.1269),
            EgyptCity("إهناسيا", "Ihnasya", 29.0867, 30.9344),
            EgyptCity("ببا", "Biba", 28.9219, 30.9850),
            EgyptCity("سمسطا", "Sumusta", 28.9183, 30.8489),
            EgyptCity("الفشن", "El Fashn", 28.8236, 30.9006)
        )),
        EgyptGovernorate("minya", "المنيا", "Minya", listOf(
            EgyptCity("المنيا", "Minya", 28.0871, 30.7618),
            EgyptCity("المنيا الجديدة", "New Minya", 28.0964, 30.8189),
            EgyptCity("ملوي", "Mallawi", 27.7314, 30.8417),
            EgyptCity("سمالوط", "Samalut", 28.3122, 30.7100),
            EgyptCity("مطاي", "Matay", 28.4194, 30.7789),
            EgyptCity("بني مزار", "Beni Mazar", 28.4961, 30.8028),
            EgyptCity("مغاغة", "Maghagha", 28.6489, 30.8422),
            EgyptCity("العدوة", "El Edwa", 28.6989, 30.6186),
            EgyptCity("أبو قرقاص", "Abu Qurqas", 27.9314, 30.8389),
            EgyptCity("دير مواس", "Deir Mawas", 27.6383, 30.8469)
        )),
        EgyptGovernorate("asyut", "أسيوط", "Asyut", listOf(
            EgyptCity("أسيوط", "Asyut", 27.1783, 31.1859),
            EgyptCity("أسيوط الجديدة", "New Asyut", 27.2690, 31.2980),
            EgyptCity("ديروط", "Dairut", 27.5567, 30.8075),
            EgyptCity("القوصية", "El Qusiya", 27.4414, 30.8178),
            EgyptCity("منفلوط", "Manfalut", 27.3106, 30.9700),
            EgyptCity("أبنوب", "Abnub", 27.2700, 31.1511),
            EgyptCity("الفتح", "El Fath", 27.1939, 31.2367),
            EgyptCity("أبو تيج", "Abu Tig", 27.0439, 31.3208),
            EgyptCity("صدفا", "Sedfa", 26.9469, 31.3683),
            EgyptCity("الغنايم", "El Ghanayem", 26.9061, 31.3378),
            EgyptCity("ساحل سليم", "Sahel Selim", 27.0558, 31.3636),
            EgyptCity("البداري", "El Badari", 26.9922, 31.4150)
        )),
        EgyptGovernorate("sohag", "سوهاج", "Sohag", listOf(
            EgyptCity("سوهاج", "Sohag", 26.5569, 31.6948),
            EgyptCity("سوهاج الجديدة", "New Sohag", 26.4475, 31.6636),
            EgyptCity("جرجا", "Girga", 26.3383, 31.8917),
            EgyptCity("أخميم", "Akhmim", 26.5644, 31.7450),
            EgyptCity("طهطا", "Tahta", 26.7686, 31.5019),
            EgyptCity("طما", "Tema", 26.9158, 31.4342),
            EgyptCity("المراغة", "El Maragha", 26.7014, 31.6019),
            EgyptCity("جهينة", "Juhayna", 26.7372, 31.4981),
            EgyptCity("ساقلتة", "Saqulta", 26.6522, 31.6669),
            EgyptCity("المنشأة", "El Manshah", 26.4767, 31.8031),
            EgyptCity("البلينا", "El Balyana", 26.2356, 32.0022),
            EgyptCity("دار السلام", "Dar El Salam", 26.2650, 32.0544),
            EgyptCity("العسيرات", "El Usayrat", 26.4167, 31.8167),
            EgyptCity("أخميم الجديدة", "New Akhmim", 26.5833, 31.8000)
        )),
        EgyptGovernorate("qena", "قنا", "Qena", listOf(
            EgyptCity("قنا", "Qena", 26.1551, 32.7160),
            EgyptCity("قنا الجديدة", "New Qena", 26.2244, 32.7850),
            EgyptCity("نجع حمادي", "Nag Hammadi", 26.0493, 32.2414),
            EgyptCity("دشنا", "Dishna", 26.1244, 32.4769),
            EgyptCity("قوص", "Qus", 25.9136, 32.7636),
            EgyptCity("قفط", "Qift", 25.9964, 32.8169),
            EgyptCity("نقادة", "Naqada", 25.9019, 32.7250),
            EgyptCity("الوقف", "El Waqf", 26.0825, 32.3936),
            EgyptCity("فرشوط", "Farshut", 26.0547, 32.1636),
            EgyptCity("أبو تشت", "Abu Tesht", 26.1156, 32.1181)
        )),
        EgyptGovernorate("luxor", "الأقصر", "Luxor", listOf(
            EgyptCity("الأقصر", "Luxor", 25.6872, 32.6396),
            EgyptCity("طيبة الجديدة", "New Thebes", 25.7750, 32.7531),
            EgyptCity("الزينية", "El Zeiniya", 25.7369, 32.6908),
            EgyptCity("البياضية", "El Bayadiya", 25.6311, 32.6089),
            EgyptCity("القرنة", "El Qurna", 25.7314, 32.6083),
            EgyptCity("أرمنت", "Armant", 25.6222, 32.5336),
            EgyptCity("الطود", "El Tod", 25.5819, 32.5369),
            EgyptCity("إسنا", "Esna", 25.2934, 32.5540)
        )),
        EgyptGovernorate("aswan", "أسوان", "Aswan", listOf(
            EgyptCity("أسوان", "Aswan", 24.0889, 32.8998),
            EgyptCity("أسوان الجديدة", "New Aswan", 24.1869, 32.8511),
            EgyptCity("كوم أمبو", "Kom Ombo", 24.4767, 32.9461),
            EgyptCity("دراو", "Daraw", 24.4022, 32.9278),
            EgyptCity("نصر النوبة", "Nasr El Nuba", 24.5394, 32.9686),
            EgyptCity("إدفو", "Edfu", 24.9781, 32.8736),
            EgyptCity("كلابشة", "Kalabsha", 24.3000, 32.9000),
            EgyptCity("البصيلية", "El Basiliya", 25.1342, 32.7850),
            EgyptCity("السباعية", "El Sebaiya", 25.1694, 32.6714),
            EgyptCity("أبو سمبل", "Abu Simbel", 22.3469, 31.6156)
        )),
        EgyptGovernorate("red_sea", "البحر الأحمر", "Red Sea", listOf(
            EgyptCity("الغردقة", "Hurghada", 27.2579, 33.8116),
            EgyptCity("الجونة", "El Gouna", 27.3942, 33.6783),
            EgyptCity("سهل حشيش", "Sahl Hasheesh", 27.0394, 33.8825),
            EgyptCity("رأس غارب", "Ras Gharib", 28.3594, 33.0778),
            EgyptCity("سفاجا", "Safaga", 26.7492, 33.9389),
            EgyptCity("القصير", "El Quseir", 26.1039, 34.2800),
            EgyptCity("مرسى علم", "Marsa Alam", 25.0676, 34.8790),
            EgyptCity("الشلاتين", "Shalatin", 23.1333, 35.5833),
            EgyptCity("حلايب", "Halayeb", 22.2211, 36.6481),
            EgyptCity("مكادي باي", "Makadi Bay", 26.9917, 33.8961),
            EgyptCity("سوما باي", "Soma Bay", 26.8469, 33.9936)
        )),
        EgyptGovernorate("matrouh", "مطروح", "Matrouh", listOf(
            EgyptCity("مرسى مطروح", "Marsa Matrouh", 31.3543, 27.2373),
            EgyptCity("العلمين الجديدة", "New Alamein", 30.8300, 28.9500),
            EgyptCity("العلمين", "El Alamein", 30.8375, 28.9547),
            EgyptCity("سيدي عبد الرحمن", "Sidi Abdel Rahman", 30.9669, 28.7336),
            EgyptCity("الساحل الشمالي / مارينا", "North Coast / Marina", 30.8308, 28.9606),
            EgyptCity("الحمام", "El Hammam", 30.8406, 29.3922),
            EgyptCity("الضبعة", "El Dabaa", 31.0319, 28.4367),
            EgyptCity("النجيلة", "El Negaila", 31.4250, 26.5836),
            EgyptCity("سيدي براني", "Sidi Barrani", 31.6106, 25.9250),
            EgyptCity("السلوم", "Salloum", 31.5519, 25.1583),
            EgyptCity("سيوة", "Siwa Oasis", 29.2032, 25.5195)
        )),
        EgyptGovernorate("new_valley", "الوادي الجديد", "New Valley", listOf(
            EgyptCity("الخارجة", "Kharga", 25.4390, 30.5586),
            EgyptCity("الداخلة", "Dakhla", 25.4950, 29.0000),
            EgyptCity("الفرافرة", "Farafra", 27.0567, 27.9703),
            EgyptCity("باريس", "Baris", 24.6611, 30.6006),
            EgyptCity("بلاط", "Balat", 25.5658, 29.2669)
        )),
        EgyptGovernorate("north_sinai", "شمال سيناء", "North Sinai", listOf(
            EgyptCity("العريش", "Arish", 31.1321, 33.8033),
            EgyptCity("بئر العبد", "Bir El Abd", 31.0167, 33.0167),
            EgyptCity("الشيخ زويد", "Sheikh Zuweid", 31.2136, 34.1114),
            EgyptCity("رفح", "Rafah", 31.2819, 34.2414),
            EgyptCity("الحسنة", "El Hasana", 30.4636, 33.7794),
            EgyptCity("نخل", "Nakhl", 29.9089, 33.7481)
        )),
        EgyptGovernorate("south_sinai", "جنوب سيناء", "South Sinai", listOf(
            EgyptCity("شرم الشيخ", "Sharm El-Sheikh", 27.9158, 34.3300),
            EgyptCity("دهب", "Dahab", 28.5091, 34.5136),
            EgyptCity("نويبع", "Nuweiba", 29.0468, 34.6634),
            EgyptCity("طابا", "Taba", 29.4936, 34.8969),
            EgyptCity("الطور", "El Tor", 28.2417, 33.6222),
            EgyptCity("سانت كاترين", "Saint Catherine", 28.5619, 33.9494),
            EgyptCity("رأس سدر", "Ras Sudr", 29.5914, 32.7156),
            EgyptCity("أبو زنيمة", "Abu Zenima", 29.0519, 33.1036),
            EgyptCity("أبو رديس", "Abu Rudeis", 28.8936, 33.1869)
        ))
    )

    fun findGovernorate(governorateName: String): EgyptGovernorate? {
        val clean = governorateName.trim()
        return governorates.firstOrNull {
            it.nameAr.equals(clean, ignoreCase = true) ||
                it.nameEn.equals(clean, ignoreCase = true) ||
                it.id.equals(clean, ignoreCase = true)
        }
    }

    fun findCity(governorateName: String, cityName: String): EgyptCity {
        val gov = findGovernorate(governorateName) ?: governorates.first()
        val cleanCity = cityName.trim()
        return gov.cities.firstOrNull {
            it.nameAr.equals(cleanCity, ignoreCase = true) ||
                it.nameEn.equals(cleanCity, ignoreCase = true)
        } ?: gov.cities.first()
    }

    fun localizeGovernorate(governorateName: String, isArabic: Boolean): String {
        val gov = findGovernorate(governorateName) ?: return governorateName
        return if (isArabic) gov.nameAr else gov.nameEn
    }

    fun localizeCity(governorateName: String, cityName: String, isArabic: Boolean): String {
        val cleanCity = cityName.trim()
        val gov = findGovernorate(governorateName)
        val city = gov?.cities?.firstOrNull {
            it.nameAr.equals(cleanCity, ignoreCase = true) ||
                it.nameEn.equals(cleanCity, ignoreCase = true)
        } ?: governorates.asSequence().flatMap { it.cities.asSequence() }.firstOrNull {
            it.nameAr.equals(cleanCity, ignoreCase = true) ||
                it.nameEn.equals(cleanCity, ignoreCase = true)
        }
        return city?.let { if (isArabic) it.nameAr else it.nameEn } ?: cityName
    }

    fun localizeLocationLabel(
        rawLabel: String,
        governorateName: String = "",
        cityName: String = "",
        isArabic: Boolean
    ): String {
        val sep = if (isArabic) "، " else ", "
        val parts = rawLabel.split("،", ",").map { it.trim() }.filter { it.isNotBlank() }
        if (parts.size >= 2) {
            val rawCity = parts[0]
            val rawGov = parts[1]
            val locGov = findGovernorate(rawGov)
            val locCity = locGov?.cities?.firstOrNull {
                it.nameAr.equals(rawCity, ignoreCase = true) ||
                    it.nameEn.equals(rawCity, ignoreCase = true)
            }
            if (locGov != null && locCity != null) {
                return if (isArabic) "${locCity.nameAr}، ${locGov.nameAr}" else "${locCity.nameEn}, ${locGov.nameEn}"
            }
            val matchedGov = localizeGovernorate(rawGov, isArabic)
            val matchedCity = localizeCity(rawGov, rawCity, isArabic)
            return "$matchedCity$sep$matchedGov"
        }
        if (cityName.isNotBlank() || governorateName.isNotBlank()) {
            val g = localizeGovernorate(governorateName, isArabic)
            val c = localizeCity(governorateName, cityName, isArabic)
            if (c.isNotBlank() && g.isNotBlank()) return "$c$sep$g"
            return c.ifBlank { g }
        }
        return rawLabel
    }

    fun localizeWeatherCondition(rawCondition: String, isArabic: Boolean): String {
        val clean = rawCondition.trim()
        if (clean.isEmpty()) return ""
        val lower = clean.lowercase(Locale.US)
        val pairs = listOf(
            "عاصفة رعدية" to "Thunderstorm",
            "غائم جزئياً" to "Partly Cloudy",
            "غائم جزئيا" to "Partly Cloudy",
            "سماء صافية" to "Clear Night",
            "معتدل" to "Fair",
            "صافي" to "Clear",
            "غائم" to "Cloudy",
            "شبورة" to "Foggy",
            "مطر" to "Rainy"
        )
        for ((ar, en) in pairs) {
            if (clean.equals(ar, ignoreCase = true) || lower == en.lowercase(Locale.US)) {
                return if (isArabic) ar else en
            }
        }
        return when {
            lower.contains("thunder") || lower.contains("storm") -> if (isArabic) "عاصفة رعدية" else "Thunderstorm"
            lower.contains("rain") || lower.contains("shower") || lower.contains("drizzle") -> if (isArabic) "مطر" else "Rainy"
            lower.contains("fog") || lower.contains("mist") || lower.contains("haze") -> if (isArabic) "شبورة" else "Foggy"
            lower.contains("partly") -> if (isArabic) "غائم جزئياً" else "Partly Cloudy"
            lower.contains("cloud") || lower.contains("overcast") -> if (isArabic) "غائم" else "Cloudy"
            lower.contains("clear night") -> if (isArabic) "سماء صافية" else "Clear Night"
            lower.contains("clear") || lower.contains("sunny") -> if (isArabic) "صافي" else "Clear"
            lower.contains("fair") -> if (isArabic) "معتدل" else "Fair"
            else -> clean
        }
    }
}

object EgyptWeatherService {
    suspend fun fetchLiveWeather(governorate: String, city: String): WeatherSnapshot? = withContext(Dispatchers.IO) {
        val loc = EgyptLocationsCatalog.findCity(governorate, city)
        val govEn = EgyptLocationsCatalog.governorates.firstOrNull {
            it.nameAr == governorate || it.nameEn.equals(governorate, ignoreCase = true)
        }?.nameEn ?: governorate

        val googleSnap = fetchFromGoogleWeather(loc.nameEn, govEn)
        val meteoSnap = fetchLiveWeatherByCoords(loc.lat, loc.lon)

        if (googleSnap != null) {
            return@withContext googleSnap.copy(
                tempMaxCelsius = googleSnap.tempMaxCelsius ?: meteoSnap?.tempMaxCelsius,
                tempMinCelsius = googleSnap.tempMinCelsius ?: meteoSnap?.tempMinCelsius
            )
        }
        meteoSnap ?: fetchFromWttr(loc.nameEn)
    }

    internal suspend fun fetchFromGoogleWeather(cityEn: String, govEn: String): WeatherSnapshot? = withContext(Dispatchers.IO) {
        runCatching {
            val query = URLEncoder.encode("weather $cityEn $govEn Egypt", "UTF-8")
            val endpoint = "https://www.google.com/search?q=$query&hl=en&gl=eg"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "GET"
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                )
                setRequestProperty("Accept-Language", "en-US,en;q=0.9")
            }
            try {
                if (conn.responseCode !in 200..299) return@withContext null
                val html = conn.inputStream.bufferedReader().use { it.readText() }
                parseGoogleWeatherHtml(html)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    internal fun parseGoogleWeatherHtml(html: String): WeatherSnapshot? {
        val tempMatch = Regex("""id=["']wob_tm["'][^>]*>\s*(-?\d+(?:\.\d+)?)\s*<""").find(html)
            ?: return null
        val tempC = tempMatch.groupValues[1].toDoubleOrNull() ?: return null
        val condRaw = Regex("""id=["']wob_dc["'][^>]*>\s*([^<]+?)\s*<""").find(html)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val hiLoMatches = Regex("""class=["'][^"']*wob_t[^"']*["'][^>]*>\s*(-?\d+(?:\.\d+)?)\s*<""")
            .findAll(html)
            .mapNotNull { it.groupValues[1].toDoubleOrNull() }
            .filter { it in -25.0..60.0 }
            .take(6)
            .toList()
        val firstDayPair = if (hiLoMatches.size >= 2) hiLoMatches.take(2) else emptyList()
        val maxTemp = firstDayPair.maxOrNull()
        val minTemp = firstDayPair.minOrNull()
        return mapGoogleCondition(condRaw, tempC, maxTemp, minTemp)
    }

    private fun mapGoogleCondition(
        rawCondition: String,
        tempC: Double,
        maxTemp: Double?,
        minTemp: Double?
    ): WeatherSnapshot {
        val lower = rawCondition.lowercase(Locale.US)
        val isDay = EpochDayUtils.isDaytimeLocalHour()
        return when {
            lower.contains("thunder") || lower.contains("storm") ->
                WeatherSnapshot(tempC, maxTemp, minTemp, "⛈️", "عاصفة رعدية", "Thunderstorm")
            lower.contains("rain") || lower.contains("shower") || lower.contains("drizzle") ->
                WeatherSnapshot(tempC, maxTemp, minTemp, "🌧️", "مطر", "Rainy")
            lower.contains("fog") || lower.contains("mist") || lower.contains("haze") ->
                WeatherSnapshot(tempC, maxTemp, minTemp, "🌫️", "شبورة", "Foggy")
            lower.contains("partly") || lower.contains("mostly sunny") || lower.contains("mostly clear") ->
                WeatherSnapshot(
                    tempC,
                    maxTemp,
                    minTemp,
                    if (isDay) "🌤️" else "🌙",
                    "غائم جزئياً",
                    "Partly Cloudy"
                )
            lower.contains("cloud") || lower.contains("overcast") ->
                WeatherSnapshot(tempC, maxTemp, minTemp, "☁️", "غائم", "Cloudy")
            lower.contains("clear") || lower.contains("sunny") ->
                WeatherSnapshot(
                    tempC,
                    maxTemp,
                    minTemp,
                    if (isDay) "☀️" else "🌙",
                    if (isDay) "صافي" else "سماء صافية",
                    if (isDay) "Clear" else "Clear Night"
                )
            else ->
                WeatherSnapshot(
                    tempC,
                    maxTemp,
                    minTemp,
                    if (isDay) "☀️" else "🌙",
                    if (isDay) "معتدل" else "سماء صافية",
                    rawCondition.ifBlank { "Fair" }
                )
        }
    }

    suspend fun fetchLiveWeatherByCoords(lat: Double, lon: Double): WeatherSnapshot? = withContext(Dispatchers.IO) {
        runCatching {
            val endpoint = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min&forecast_days=1&timezone=auto"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "GET"
            }
            try {
                if (conn.responseCode !in 200..299) return@withContext null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val root = JSONObject(body)
                val current = root.getJSONObject("current")
                val temp = current.getDouble("temperature_2m")
                val code = current.optInt("weather_code", 0)
                val isDay = current.optInt("is_day", 1) == 1
                val daily = root.optJSONObject("daily")
                val maxTemp = daily?.optJSONArray("temperature_2m_max")?.optDouble(0)?.takeIf { !it.isNaN() }
                val minTemp = daily?.optJSONArray("temperature_2m_min")?.optDouble(0)?.takeIf { !it.isNaN() }
                mapWmoCode(code, isDay, temp, maxTemp, minTemp)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private suspend fun fetchFromWttr(cityEn: String): WeatherSnapshot? = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = URLEncoder.encode("$cityEn Egypt", "UTF-8")
            val conn = (URL("https://wttr.in/$encoded?format=j1").openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "GET"
            }
            try {
                if (conn.responseCode !in 200..299) return@withContext null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val root = JSONObject(body)
                val cur = root.getJSONArray("current_condition").getJSONObject(0)
                val temp = cur.getString("temp_C").toDouble()
                val wCode = cur.optString("weatherCode", "113").toIntOrNull() ?: 113
                val dayObj = root.optJSONArray("weather")?.optJSONObject(0)
                val maxTemp = dayObj?.optString("maxtempC")?.toDoubleOrNull()
                val minTemp = dayObj?.optString("mintempC")?.toDoubleOrNull()
                mapWttrCode(wCode, temp, maxTemp, minTemp)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun mapWttrCode(
        code: Int,
        temp: Double,
        maxTemp: Double? = null,
        minTemp: Double? = null
    ): WeatherSnapshot = when (code) {
        113 -> WeatherSnapshot(temp, maxTemp, minTemp, "☀️", "صافي", "Clear")
        116 -> WeatherSnapshot(temp, maxTemp, minTemp, "🌤️", "غائم جزئياً", "Partly Cloudy")
        119, 122 -> WeatherSnapshot(temp, maxTemp, minTemp, "☁️", "غائم", "Cloudy")
        143, 248, 260 -> WeatherSnapshot(temp, maxTemp, minTemp, "🌫️", "شبورة", "Foggy")
        in 200..230, in 386..395 -> WeatherSnapshot(temp, maxTemp, minTemp, "⛈️", "عاصفة رعدية", "Thunderstorm")
        in 263..359 -> WeatherSnapshot(temp, maxTemp, minTemp, "🌧️", "مطر", "Rainy")
        else -> WeatherSnapshot(temp, maxTemp, minTemp, "☀️", "معتدل", "Fair")
    }

    private fun mapWmoCode(
        code: Int,
        isDay: Boolean,
        temp: Double,
        maxTemp: Double? = null,
        minTemp: Double? = null
    ): WeatherSnapshot {
        return when (code) {
            0 -> WeatherSnapshot(
                temp,
                maxTemp,
                minTemp,
                if (isDay) "☀️" else "🌙",
                if (isDay) "صافي" else "سماء صافية",
                if (isDay) "Clear" else "Clear Night"
            )
            1, 2 -> WeatherSnapshot(
                temp,
                maxTemp,
                minTemp,
                if (isDay) "🌤️" else "🌙",
                "غائم جزئياً",
                "Partly Cloudy"
            )
            3 -> WeatherSnapshot(temp, maxTemp, minTemp, "☁️", "غائم", "Cloudy")
            45, 48 -> WeatherSnapshot(temp, maxTemp, minTemp, "🌫️", "شبورة", "Foggy")
            51, 53, 55, 61, 63, 65, 80, 81, 82 -> WeatherSnapshot(temp, maxTemp, minTemp, "🌧️", "مطر", "Rainy")
            95, 96, 99 -> WeatherSnapshot(temp, maxTemp, minTemp, "⛈️", "عاصفة رعدية", "Thunderstorm")
            else -> WeatherSnapshot(temp, maxTemp, minTemp, if (isDay) "☀️" else "🌙", "معتدل", "Fair")
        }
    }
}
