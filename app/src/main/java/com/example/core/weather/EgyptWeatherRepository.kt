package com.example.core.weather

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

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
            EgyptCity("التجمع الخامس", "New Cairo", 30.0074, 31.4913),
            EgyptCity("شبرا", "Shubra", 30.0804, 31.2464),
            EgyptCity("حلوان", "Helwan", 29.8414, 31.3342)
        )),
        EgyptGovernorate("giza", "الجيزة", "Giza", listOf(
            EgyptCity("الجيزة", "Giza", 30.0131, 31.2089),
            EgyptCity("الدقي", "Dokki", 30.0385, 31.2121),
            EgyptCity("المهندسين", "Mohandessin", 30.0561, 31.2001),
            EgyptCity("6 أكتوبر", "6th of October", 29.9285, 30.9188),
            EgyptCity("الشيخ زايد", "Sheikh Zayed", 30.0226, 30.9760),
            EgyptCity("الهرم", "Haram", 29.9927, 31.1636)
        )),
        EgyptGovernorate("alex", "الإسكندرية", "Alexandria", listOf(
            EgyptCity("سيدي جابر", "Sidi Gaber", 31.2186, 29.9421),
            EgyptCity("سموحة", "Smouha", 31.2136, 29.9524),
            EgyptCity("المنتزه", "Montaza", 31.2886, 30.0170),
            EgyptCity("ميامي", "Miami", 31.2662, 29.9885),
            EgyptCity("برج العرب", "Borg El Arab", 30.8442, 29.5567)
        )),
        EgyptGovernorate("qalyubia", "القليوبية", "Qalyubia", listOf(
            EgyptCity("بنها", "Banha", 30.4660, 31.1848),
            EgyptCity("شبرا الخيمة", "Shubra El Kheima", 30.1286, 31.2422),
            EgyptCity("العبور", "Obour City", 30.2283, 31.4799),
            EgyptCity("قليوب", "Qalyub", 30.1795, 31.2063)
        )),
        EgyptGovernorate("sharqia", "الشرقية", "Sharqia", listOf(
            EgyptCity("الزقازيق", "Zagazig", 30.5765, 31.5041),
            EgyptCity("العاشر من رمضان", "10th of Ramadan", 30.2966, 31.7418),
            EgyptCity("بلبيس", "Bilbeis", 30.4204, 31.5622),
            EgyptCity("فاقوس", "Faqous", 30.7294, 31.8035)
        )),
        EgyptGovernorate("dakahlia", "الدقهلية", "Dakahlia", listOf(
            EgyptCity("المنصورة", "Mansoura", 31.0409, 31.3785),
            EgyptCity("طلخا", "Talkha", 31.0539, 31.3778),
            EgyptCity("ميت غمر", "Mit Ghamr", 30.7192, 31.2624),
            EgyptCity("دكرنس", "Dekernes", 31.0894, 31.5944)
        )),
        EgyptGovernorate("gharbia", "الغربية", "Gharbia", listOf(
            EgyptCity("طنطا", "Tanta", 30.7865, 31.0004),
            EgyptCity("المحلة الكبرى", "El Mahalla El Kubra", 30.9706, 31.1669),
            EgyptCity("زفتى", "Zefta", 30.7131, 31.2454)
        )),
        EgyptGovernorate("monufia", "المنوفية", "Monufia", listOf(
            EgyptCity("شبين الكوم", "Shibin El Kom", 30.5503, 31.0106),
            EgyptCity("مدينة السادات", "Sadat City", 30.3694, 30.5177),
            EgyptCity("منوف", "Menouf", 30.4660, 30.9317)
        )),
        EgyptGovernorate("beheira", "البحيرة", "Beheira", listOf(
            EgyptCity("دمنهور", "Damanhour", 31.0409, 30.4700),
            EgyptCity("كفر الدوار", "Kafr El Dawwar", 31.1338, 30.1297),
            EgyptCity("إيتاي البارود", "Itay El Barud", 30.8856, 30.6634)
        )),
        EgyptGovernorate("kafr_el_sheikh", "كفر الشيخ", "Kafr El-Sheikh", listOf(
            EgyptCity("كفر الشيخ", "Kafr El-Sheikh", 31.1107, 30.9388),
            EgyptCity("دسوق", "Desouk", 31.1327, 30.6478)
        )),
        EgyptGovernorate("damietta", "دمياط", "Damietta", listOf(
            EgyptCity("دمياط", "Damietta", 31.4175, 31.8144),
            EgyptCity("دمياط الجديدة", "New Damietta", 31.4342, 31.6635),
            EgyptCity("رأس البر", "Ras El Bar", 31.5117, 31.8384)
        )),
        EgyptGovernorate("portsaid", "بورسعيد", "Port Said", listOf(
            EgyptCity("بورسعيد", "Port Said", 31.2653, 32.3019),
            EgyptCity("بورفؤاد", "Port Fouad", 31.2414, 32.3237)
        )),
        EgyptGovernorate("ismailia", "الإسماعيلية", "Ismailia", listOf(
            EgyptCity("الإسماعيلية", "Ismailia", 30.5965, 32.2715),
            EgyptCity("فايد", "Fayed", 30.3264, 32.2994)
        )),
        EgyptGovernorate("suez", "السويس", "Suez", listOf(
            EgyptCity("السويس", "Suez", 29.9668, 32.5498),
            EgyptCity("العين السخنة", "Ain Sokhna", 29.5936, 32.3372)
        )),
        EgyptGovernorate("fayoum", "الفيوم", "Fayoum", listOf(
            EgyptCity("الفيوم", "Fayoum", 29.3084, 30.8428),
            EgyptCity("سنورس", "Sinnuris", 29.4087, 30.8650)
        )),
        EgyptGovernorate("beni_suef", "بني سويف", "Beni Suef", listOf(
            EgyptCity("بني سويف", "Beni Suef", 29.0661, 31.0994),
            EgyptCity("بني سويف الجديدة", "New Beni Suef", 29.0442, 31.1322)
        )),
        EgyptGovernorate("minya", "المنيا", "Minya", listOf(
            EgyptCity("المنيا", "Minya", 28.0871, 30.7618),
            EgyptCity("ملوي", "Mallawi", 27.7314, 30.8417)
        )),
        EgyptGovernorate("asyut", "أسيوط", "Asyut", listOf(
            EgyptCity("أسيوط", "Asyut", 27.1783, 31.1859),
            EgyptCity("أسيوط الجديدة", "New Asyut", 27.2690, 31.2980)
        )),
        EgyptGovernorate("sohag", "سوهاج", "Sohag", listOf(
            EgyptCity("سوهاج", "Sohag", 26.5569, 31.6948),
            EgyptCity("جرجا", "Girga", 26.3383, 31.8917)
        )),
        EgyptGovernorate("qena", "قنا", "Qena", listOf(
            EgyptCity("قنا", "Qena", 26.1551, 32.7160),
            EgyptCity("نجع حمادي", "Nag Hammadi", 26.0493, 32.2414)
        )),
        EgyptGovernorate("luxor", "الأقصر", "Luxor", listOf(
            EgyptCity("الأقصر", "Luxor", 25.6872, 32.6396),
            EgyptCity("إسنا", "Esna", 25.2934, 32.5540)
        )),
        EgyptGovernorate("aswan", "أسوان", "Aswan", listOf(
            EgyptCity("أسوان", "Aswan", 24.0889, 32.8998),
            EgyptCity("كوم أمبو", "Kom Ombo", 24.4767, 32.9461)
        )),
        EgyptGovernorate("red_sea", "البحر الأحمر", "Red Sea", listOf(
            EgyptCity("الغردقة", "Hurghada", 27.2579, 33.8116),
            EgyptCity("الجونة", "El Gouna", 27.3942, 33.6783),
            EgyptCity("مرسى علم", "Marsa Alam", 25.0676, 34.8790)
        )),
        EgyptGovernorate("matrouh", "مطروح", "Matrouh", listOf(
            EgyptCity("مرسى مطروح", "Marsa Matrouh", 31.3543, 27.2373),
            EgyptCity("العلمين الجديدة", "New Alamein", 30.8300, 28.9500)
        )),
        EgyptGovernorate("new_valley", "الوادي الجديد", "New Valley", listOf(
            EgyptCity("الخارجة", "Kharga", 25.4390, 30.5586),
            EgyptCity("الداخلة", "Dakhla", 25.4950, 29.0000)
        )),
        EgyptGovernorate("north_sinai", "شمال سيناء", "North Sinai", listOf(
            EgyptCity("العريش", "Arish", 31.1321, 33.8033),
            EgyptCity("بئر العبد", "Bir El Abd", 31.0167, 33.0167)
        )),
        EgyptGovernorate("south_sinai", "جنوب سيناء", "South Sinai", listOf(
            EgyptCity("شرم الشيخ", "Sharm El-Sheikh", 27.9158, 34.3300),
            EgyptCity("دهب", "Dahab", 28.5091, 34.5136),
            EgyptCity("نويبع", "Nuweiba", 29.0468, 34.6634)
        ))
    )

    fun findCity(governorateName: String, cityName: String): EgyptCity {
        val gov = governorates.firstOrNull {
            it.nameAr == governorateName || it.nameEn.equals(governorateName, ignoreCase = true)
        } ?: governorates.first()
        return gov.cities.firstOrNull {
            it.nameAr == cityName || it.nameEn.equals(cityName, ignoreCase = true)
        } ?: gov.cities.first()
    }

    fun findNearestCity(lat: Double, lon: Double): EgyptCity {
        return governorates.flatMap { it.cities }.minByOrNull { c ->
            val dLat = c.lat - lat
            val dLon = c.lon - lon
            dLat * dLat + dLon * dLon
        } ?: governorates.first().cities.first()
    }
}

object EgyptWeatherService {
    suspend fun fetchLiveWeather(governorate: String, city: String): WeatherSnapshot? = withContext(Dispatchers.IO) {
        val loc = EgyptLocationsCatalog.findCity(governorate, city)
        fetchLiveWeatherByCoords(loc.lat, loc.lon)
    }

    suspend fun fetchLiveWeatherByCoords(lat: Double, lon: Double): WeatherSnapshot? = withContext(Dispatchers.IO) {
        runCatching {
            val endpoint = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code,is_day"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "GET"
            }
            try {
                if (conn.responseCode !in 200..299) return@withContext null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val current = JSONObject(body).getJSONObject("current")
                val temp = current.getDouble("temperature_2m")
                val code = current.optInt("weather_code", 0)
                val isDay = current.optInt("is_day", 1) == 1
                mapWmoCode(code, isDay, temp)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    suspend fun reverseGeocodeLabel(context: Context, lat: Double, lon: Double, isArabic: Boolean): String =
        withContext(Dispatchers.IO) {
            val geocoded = runCatching {
                val locale = if (isArabic) java.util.Locale("ar", "EG") else java.util.Locale.ENGLISH
                val geocoder = android.location.Geocoder(context, locale)
                @Suppress("DEPRECATION")
                val list = geocoder.getFromLocation(lat, lon, 1)
                val addr = list?.firstOrNull()
                if (addr != null) {
                    listOfNotNull(addr.locality ?: addr.subAdminArea, addr.adminArea)
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .joinToString("، ")
                } else ""
            }.getOrDefault("")
            if (geocoded.isNotBlank()) return@withContext geocoded
            val nearest = EgyptLocationsCatalog.findNearestCity(lat, lon)
            if (isArabic) nearest.nameAr else nearest.nameEn
        }

    fun openGoogleWeatherInBrowser(context: Context, city: String, governorate: String) {
        val q = listOf(city, governorate, "Egypt").filter { it.isNotBlank() }.joinToString(" ")
        val encoded = URLEncoder.encode("weather $q", "UTF-8")
        val uri = Uri.parse("https://www.google.com/search?q=$encoded")
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }
    }

    private fun mapWmoCode(code: Int, isDay: Boolean, temp: Double): WeatherSnapshot {
        return when (code) {
            0 -> WeatherSnapshot(
                temp,
                if (isDay) "☀️" else "🌙",
                if (isDay) "صافي" else "سماء صافية",
                if (isDay) "Clear" else "Clear Night"
            )
            1, 2 -> WeatherSnapshot(
                temp,
                if (isDay) "🌤️" else "🌙",
                "غائم جزئياً",
                "Partly Cloudy"
            )
            3 -> WeatherSnapshot(temp, "☁️", "غائم", "Cloudy")
            45, 48 -> WeatherSnapshot(temp, "🌫️", "شبورة", "Foggy")
            51, 53, 55, 61, 63, 65, 80, 81, 82 -> WeatherSnapshot(temp, "🌧️", "مطر", "Rainy")
            95, 96, 99 -> WeatherSnapshot(temp, "⛈️", "عاصفة رعدية", "Thunderstorm")
            else -> WeatherSnapshot(temp, if (isDay) "☀️" else "🌙", "معتدل", "Fair")
        }
    }
}
