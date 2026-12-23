package com.example.ui.stickers

import android.content.Context
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

enum class StickerAnimStyle {
    PULSE,
    FLOAT_BOUNCE,
    WIGGLE,
    ORBIT_SPARKLE
}

data class StickerPackInfo(
    val id: String,
    val titleAr: String,
    val titleEn: String,
    val badgeEmoji: String
)

data class RomanticSticker(
    val id: String,
    val packId: String,
    val emoji: String,
    val labelAr: String,
    val labelEn: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val animStyle: StickerAnimStyle,
    val keywords: List<String>,
    val isAnimatedEmojiOnly: Boolean = false,
    val assetPathAr: String? = null,
    val assetPathEn: String? = null,
    val isAnimatedWebp: Boolean = false,
    val characters: List<String> = emptyList()
) {
    val isAnimatedCategory: Boolean
        get() = isAnimatedWebp || isAnimatedEmojiOnly || packId != RomanticStickerCatalog.PACK_BAYNANA_STATIC
}

object RomanticStickerCatalog {
    const val PACK_BAYNANA_ANIMATED = "baynana_animated"
    const val PACK_BAYNANA_STATIC = "baynana_static"

    val stickerPacks: List<StickerPackInfo> = listOf(
        StickerPackInfo(PACK_BAYNANA_ANIMATED, "بيبو ونونا (متحركة)", "Bebo & Nona (Animated)", "✨"),
        StickerPackInfo(PACK_BAYNANA_STATIC, "بيبو ونونا (ثابتة)", "Bebo & Nona (Static)", "🐾"),
        StickerPackInfo("hearts", "قلوب رومانسية", "Sweet Hearts", "💖"),
        StickerPackInfo("bears", "دبدوب العسل", "Mochi Bears", "🧸"),
        StickerPackInfo("bunnies", "أرنوب الدلع", "Milky Bunnies", "🐰"),
        StickerPackInfo("cats", "قطط كيوت", "Cozy Cats", "🐱"),
        StickerPackInfo("egyptian", "إيموجي مصري", "Egyptian Vibes", "🥰")
    )

    private val loadLock = Any()

    @Volatile
    private var loadedAssetStickers: List<RomanticSticker> = emptyList()

    private val _stickersState = MutableStateFlow<List<RomanticSticker>>(emptyList())
    val stickersState: StateFlow<List<RomanticSticker>> = _stickersState.asStateFlow()

    fun ensureLoaded(context: Context): List<RomanticSticker> {
        val current = loadedAssetStickers
        if (current.isNotEmpty()) {
            if (_stickersState.value.size <= legacyStickers.size) {
                _stickersState.value = current + legacyStickers
            }
            return allStickers
        }
        synchronized(loadLock) {
            if (loadedAssetStickers.isNotEmpty()) return allStickers
            val appCtx = context.applicationContext ?: context
            val parsed = runCatching {
                val jsonText = appCtx.assets.open("stickers/stickers.json").bufferedReader().use { it.readText() }
                val root = JSONObject(jsonText)
                val arr = root.optJSONArray("stickers") ?: return@runCatching emptyList()
                buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id").trim()
                        if (id.isEmpty()) continue
                        val type = obj.optString("type", "static").trim().lowercase()
                        val isAnim = type == "animated"
                        val packId = if (isAnim) PACK_BAYNANA_ANIMATED else PACK_BAYNANA_STATIC
                        val captionAr = obj.optString("caption_ar", id).trim()
                        val captionEn = obj.optString("caption_en", id).trim()
                        val charsArr = obj.optJSONArray("characters")
                        val characters = buildList {
                            if (charsArr != null) {
                                for (c in 0 until charsArr.length()) {
                                    val ch = charsArr.optString(c).trim().lowercase()
                                    if (ch.isNotEmpty()) add(ch)
                                }
                            }
                        }
                        val pathAr = obj.optJSONObject("ar")?.optString("webp")?.takeIf { it.isNotBlank() }
                        val pathEn = obj.optJSONObject("en")?.optString("webp")?.takeIf { it.isNotBlank() }
                        val fallbackEmoji = inferStickerEmoji(captionAr, captionEn, isAnim)
                        val kw = buildKeywords(captionAr, captionEn, characters, fallbackEmoji)
                        add(
                            RomanticSticker(
                                id = id,
                                packId = packId,
                                emoji = fallbackEmoji,
                                labelAr = captionAr.ifBlank { captionEn },
                                labelEn = captionEn.ifBlank { captionAr },
                                primaryHex = if (isAnim) 0xFFD95376 else 0xFFC84B6E,
                                secondaryHex = if (isAnim) 0xFFFFE5EE else 0xFFFFF0F4,
                                animStyle = if (isAnim) StickerAnimStyle.ORBIT_SPARKLE else StickerAnimStyle.PULSE,
                                keywords = kw,
                                isAnimatedEmojiOnly = false,
                                assetPathAr = pathAr,
                                assetPathEn = pathEn,
                                isAnimatedWebp = isAnim,
                                characters = characters
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
            if (parsed.isNotEmpty()) {
                loadedAssetStickers = parsed
            }
            _stickersState.value = loadedAssetStickers + legacyStickers
        }
        return allStickers
    }

    private fun inferStickerEmoji(ar: String, en: String, isAnim: Boolean): String {
        val text = "$ar $en".lowercase()
        return when {
            text.contains("بحبك") || text.contains("love") || text.contains("قلب") || text.contains("heart") -> "💖"
            text.contains("حضن") || text.contains("hug") -> "🫂"
            text.contains("بوس") || text.contains("kiss") -> "😘"
            text.contains("صباح") || text.contains("morning") -> "☀️"
            text.contains("تصبح") || text.contains("night") || text.contains("نوم") || text.contains("sleep") -> "🌙"
            text.contains("قهوة") || text.contains("coffee") || text.contains("شاي") -> "☕"
            text.contains("وحش") || text.contains("miss") || text.contains("مفتقد") -> "🥺"
            text.contains("اسف") || text.contains("آسف") || text.contains("حقك") || text.contains("sorry") -> "🙏"
            text.contains("هههه") || text.contains("ضحك") || text.contains("haha") || text.contains("lol") -> "😂"
            text.contains("مبروك") || text.contains("عيد") || text.contains("party") || text.contains("yay") -> "🎉"
            text.contains("جعان") || text.contains("أكل") || text.contains("اكل") || text.contains("hungry") || text.contains("food") -> "🍕"
            isAnim -> "✨"
            else -> "🐾"
        }
    }

    private fun buildKeywords(
        ar: String,
        en: String,
        characters: List<String>,
        emoji: String
    ): List<String> {
        val words = LinkedHashSet<String>()
        if (ar.isNotBlank()) words.add(ar)
        if (en.isNotBlank()) words.add(en)
        words.add(emoji)
        val splitRegex = Regex("[\\s,،!؟?.\"'()]+")
        ar.split(splitRegex).filter { it.length >= 2 }.forEach { words.add(it) }
        en.split(splitRegex).filter { it.length >= 2 }.forEach { words.add(it) }
        if ("omar" in characters) {
            words.add("omar")
            words.add("عمر")
        }
        if ("layla" in characters) {
            words.add("layla")
            words.add("ليلى")
        }
        return words.toList()
    }

    private val legacyStickers: List<RomanticSticker> = listOf(
        // ======================== Hearts pack (قلوب رومانسية) ========================
        RomanticSticker(
            id = "stk_love_you",
            packId = "hearts",
            emoji = "💖",
            labelAr = "بحبك موت",
            labelEn = "Love You Lots!",
            primaryHex = 0xFFE56B82,
            secondaryHex = 0xFFFFD6DE,
            animStyle = StickerAnimStyle.PULSE,
            keywords = listOf("بحبك", "بعشقك", "love", "heart", "قلب", "قلبي", "حبيبي", "حبيبتي", "💖", "💗", "❤️", "❤", "♥", "💕", "🩷")
        ),
        RomanticSticker(
            id = "stk_miss_you",
            packId = "hearts",
            emoji = "🥺💗",
            labelAr = "وحشتني قوي",
            labelEn = "Miss You",
            primaryHex = 0xFFC9788B,
            secondaryHex = 0xFFFCE4DF,
            animStyle = StickerAnimStyle.FLOAT_BOUNCE,
            keywords = listOf("وحشتني", "وحشتيني", "اشتقتلك", "miss", "مفتقدك", "فينك", "🥺")
        ),
        RomanticSticker(
            id = "stk_kiss",
            packId = "hearts",
            emoji = "😘",
            labelAr = "أحلى بوسة",
            labelEn = "Sending Kiss",
            primaryHex = 0xFFDF687F,
            secondaryHex = 0xFFFFE0E6,
            animStyle = StickerAnimStyle.PULSE,
            keywords = listOf("بوسة", "kiss", "muah", "مواه", "أمواه", "😘", "💋")
        ),
        RomanticSticker(
            id = "stk_thank_you",
            packId = "hearts",
            emoji = "💐💝",
            labelAr = "تسلملي يا غالي",
            labelEn = "Thank You Love",
            primaryHex = 0xFFD96F8B,
            secondaryHex = 0xFFFFEBF0,
            animStyle = StickerAnimStyle.ORBIT_SPARKLE,
            keywords = listOf("شكرا", "شكراً", "تسلم", "تسلمي", "thanks", "thank", "مرسي", "🙏", "💐")
        ),
        RomanticSticker(
            id = "stk_heart_forever",
            packId = "hearts",
            emoji = "♾️💞",
            labelAr = "لآخر العمر سوا",
            labelEn = "Forever With You",
            primaryHex = 0xFFD65A7C,
            secondaryHex = 0xFFFFE3EC,
            animStyle = StickerAnimStyle.ORBIT_SPARKLE,
            keywords = listOf("العمر", "forever", "معاك", "دايما", "دائما", "سوا", "💞")
        ),
        RomanticSticker(
            id = "stk_heart_eyes_love",
            packId = "hearts",
            emoji = "😍💘",
            labelAr = "خطف قلبي",
            labelEn = "Stole My Heart",
            primaryHex = 0xFFE65178,
            secondaryHex = 0xFFFFDDE6,
            animStyle = StickerAnimStyle.PULSE,
            keywords = listOf("قلبي", "خطف", "عسل", "crush", "adore", "😍", "💘")
        ),
        RomanticSticker(
            id = "stk_heart_letter",
            packId = "hearts",
            emoji = "💌🌹",
            labelAr = "جواب حب ليك",
            labelEn = "Love Letter",
            primaryHex = 0xFFD6607E,
            secondaryHex = 0xFFFFE6EE,
            animStyle = StickerAnimStyle.FLOAT_BOUNCE,
            keywords = listOf("جواب", "رسالة", "حب", "letter", "rose", "ورد", "💌", "🌹")
        ),
        RomanticSticker(
            id = "stk_heart_fire",
            packId = "hearts",
            emoji = "❤️‍🔥✨",
            labelAr = "قلبي بيولع حب",
            labelEn = "Heart on Fire",
            primaryHex = 0xFFE14B5A,
            secondaryHex = 0xFFFFE0DF,
            animStyle = StickerAnimStyle.PULSE,
            keywords = listOf("نار", "حب", "fire", "passion", "بعشقك", "❤️‍🔥")
        ),
        RomanticSticker(
            id = "stk_heart_couple",
            packId = "hearts",
            emoji = "🫶💖",
            labelAr = "أنا وإنت بس",
            labelEn = "Just You & Me",
            primaryHex = 0xFFCF5C84,
            secondaryHex = 0xFFFFE8F1,
            animStyle = StickerAnimStyle.WIGGLE,
            keywords = listOf("احنا", "إحنا", "couple", "together", "مع بعض", "🫶")
        ),
        RomanticSticker(
            id = "stk_heart_bouquet",
            packId = "hearts",
            emoji = "🌹❤️",
            labelAr = "وردة لأجمل قمر",
            labelEn = "Rose for You",
            primaryHex = 0xFFCC4B66,
            secondaryHex = 0xFFFFDFE6,
            animStyle = StickerAnimStyle.ORBIT_SPARKLE,
            keywords = listOf("وردة", "ورد", "flower", "bouquet", "قمر", "🌹")
        ),
        RomanticSticker(
            id = "stk_heart_ring",
            packId = "hearts",
            emoji = "💍💗",
            labelAr = "نصيبي الحلو",
            labelEn = "My Better Half",
            primaryHex = 0xFFC7738E,
            secondaryHex = 0xFFFFF0F5,
            animStyle = StickerAnimStyle.ORBIT_SPARKLE,
            keywords = listOf("نصيبي", "خطوبة", "جواز", "ring", "engaged", "زوجي", "مراتي", "💍")
        ),
        RomanticSticker(
            id = "stk_heart_ribbon",
            packId = "hearts",
            emoji = "💝🎀",
            labelAr = "أحلى هدية في حياتي",
            labelEn = "Best Gift Ever",
            primaryHex = 0xFFE06C94,
            secondaryHex = 0xFFFFEAF2,
            animStyle = StickerAnimStyle.FLOAT_BOUNCE,
            keywords = listOf("هدية", "gift", "مفاجأة", "حياتي", "🎀", "💝")
        ),
        RomanticSticker("stk_heart_sparkle_duo", "hearts", "💖✨", "قلبي بينبضلك", "Heart Beats for You", 0xFFE65B88, 0xFFFFE4EE, StickerAnimStyle.PULSE, listOf("نبض", "قلبي", "بحبك", "beat", "💖")),
        RomanticSticker("stk_heart_hug_me", "hearts", "🤗❤️", "حضنك أماني", "Safe in Your Hug", 0xFFD85E79, 0xFFFFE6EC, StickerAnimStyle.WIGGLE, listOf("أمان", "حضن", "safe", "hug", "🤗")),
        RomanticSticker("stk_heart_lock", "hearts", "🔐💗", "إنت قفل قلبي", "Key to My Heart", 0xFFC75D83, 0xFFFFEBF2, StickerAnimStyle.ORBIT_SPARKLE, listOf("مفتاح", "قفل", "lock", "key", "🔐")),
        RomanticSticker("stk_heart_crescent", "hearts", "🌙💞", "يا قمر ليالي", "Moon of My Nights", 0xFFB86694, 0xFFF5E6F5, StickerAnimStyle.FLOAT_BOUNCE, listOf("قمر", "ليل", "moon", "night", "🌙")),
        RomanticSticker("stk_heart_sunshine", "hearts", "☀️💖", "إنت شمس حياتي", "My Sunshine", 0xFFE5865E, 0xFFFFEEE2, StickerAnimStyle.ORBIT_SPARKLE, listOf("شمس", "صباح", "sunshine", "☀️")),
        RomanticSticker("stk_heart_crown", "hearts", "👑❤️", "تاج راسي", "My King / Queen", 0xFFD99546, 0xFFFFF3DC, StickerAnimStyle.ORBIT_SPARKLE, listOf("تاج", "ملكي", "ملكتي", "crown", "👑")),
        RomanticSticker("stk_heart_balloon", "hearts", "🎈💗", "حبنا طاير في السما", "Floating in Love", 0xFFE0648B, 0xFFFFE5EE, StickerAnimStyle.FLOAT_BOUNCE, listOf("طاير", "سما", "بالون", "balloon", "🎈")),
        RomanticSticker("stk_heart_butterflies", "hearts", "🦋💞", "فراشات في قلبي", "Butterflies", 0xFFCC68A6, 0xFFFDE8F6, StickerAnimStyle.WIGGLE, listOf("فراشات", "butterfly", "مبسوط", "🦋")),
        RomanticSticker("stk_heart_tulip", "hearts", "🌷💖", "زهرة قلبي", "Heart Tulip", 0xFFDE668E, 0xFFFFE9F1, StickerAnimStyle.FLOAT_BOUNCE, listOf("زهرة", "توليب", "ورد", "tulip", "🌷")),
        RomanticSticker("stk_heart_shooting_star", "hearts", "🌠💗", "إنت أمنيتي الوحيدة", "My Only Wish", 0xFF8C66B2, 0xFFEEE6FA, StickerAnimStyle.ORBIT_SPARKLE, listOf("أمنية", "نجمة", "wish", "star", "🌠")),
        RomanticSticker("stk_heart_hands", "hearts", "🤝❤️", "إيدي في إيدك", "Hand in Hand", 0xFFD86C7E, 0xFFFFE8EC, StickerAnimStyle.PULSE, listOf("إيدك", "سوا", "hand", "🤝")),
        RomanticSticker("stk_heart_rainbow", "hearts", "🌈💖", "لونت دنيتي", "You Color My World", 0xFFD972A0, 0xFFFFEDF6, StickerAnimStyle.ORBIT_SPARKLE, listOf("لون", "دنيتي", "rainbow", "🌈")),
        RomanticSticker("stk_heart_candy", "hearts", "🍬💗", "أحلى من السكر", "Sweeter Than Candy", 0xFFE2729C, 0xFFFFECF4, StickerAnimStyle.WIGGLE, listOf("سكر", "حلو", "candy", "sweet", "🍬")),
        RomanticSticker("stk_heart_chocolate", "hearts", "🍫❤️", "أحلى شوكولاتة", "Sweet Chocolate", 0xFF9C604E, 0xFFF6E7E2, StickerAnimStyle.PULSE, listOf("شوكولاتة", "chocolate", "حلو", "🍫")),
        RomanticSticker("stk_heart_music", "hearts", "🎶💞", "إنت أغنية عمري", "Song of My Heart", 0xFFC75E8C, 0xFFFFE6F1, StickerAnimStyle.WIGGLE, listOf("أغنية", "موسيقى", "song", "music", "🎶")),
        RomanticSticker("stk_heart_home", "hearts", "🏡❤️", "إنت بيتي وأماني", "You Are My Home", 0xFFCF6A73, 0xFFFFE9E9, StickerAnimStyle.PULSE, listOf("بيتي", "وطني", "home", "🏡")),
        RomanticSticker("stk_heart_smile", "hearts", "😊💓", "ضحكتك بالدنيا", "Your Smile Means All", 0xFFE3788C, 0xFFFFECF0, StickerAnimStyle.FLOAT_BOUNCE, listOf("ضحكتك", "ابتسامة", "smile", "😊")),
        RomanticSticker("stk_heart_infinity_kiss", "hearts", "😘♾️", "بوسات ملهاش آخر", "Endless Kisses", 0xFFE0567B, 0xFFFFE2EA, StickerAnimStyle.PULSE, listOf("بوسات", "مواه", "kisses", "😘")),
        // ======================== Bears pack (دبدوب العسل) ========================
        RomanticSticker(
            id = "stk_warm_hug",
            packId = "bears",
            emoji = "🧸🫂",
            labelAr = "حضن دافي",
            labelEn = "Bear Hug",
            primaryHex = 0xFFD08C72,
            secondaryHex = 0xFFFFE7DD,
            animStyle = StickerAnimStyle.WIGGLE,
            keywords = listOf("حضن", "احضنك", "hug", "دفا", "cuddle", "تعبان", "تعبانة", "برد", "🫂", "🧸")
        ),
        RomanticSticker(
            id = "stk_bear_sorry",
            packId = "bears",
            emoji = "🧸🌷",
            labelAr = "حقك عليا",
            labelEn = "Bear Apology",
            primaryHex = 0xFFAE8376,
            secondaryHex = 0xFFF6E8E2,
            animStyle = StickerAnimStyle.WIGGLE,
            keywords = listOf("اسف", "آسف", "اسفة", "آسفة", "حقك", "sorry", "زعلان", "زعلانة", "سامحني", "🌷")
        ),
        RomanticSticker(
            id = "stk_bear_ok",
            packId = "bears",
            emoji = "🐻👌",
            labelAr = "حاضر يا روحي",
            labelEn = "Okay Sweetie",
            primaryHex = 0xFFB87F66,
            secondaryHex = 0xFFFFEFE6,
            animStyle = StickerAnimStyle.FLOAT_BOUNCE,
            keywords = listOf("حاضر", "تمام", "ماشي", "اوك", "ok", "okay", "sure", "👍", "👌")
        ),
        RomanticSticker(
            id = "stk_bear_honey",
            packId = "bears",
            emoji = "🧸🍯",
            labelAr = "يا عسل دبدوبك",
            labelEn = "My Honey Bear",
            primaryHex = 0xFFC98B4B,
            secondaryHex = 0xFFFFF2DC,
            animStyle = StickerAnimStyle.PULSE,
            keywords = listOf("عسل", "honey", "دبدوب", "bear", "حلو", "🍯", "🧸")
        ),
        RomanticSticker(
            id = "stk_bear_sleepy",
            packId = "bears",
            emoji = "🐻😴",
            labelAr = "نام وارتاح يا عمري",
            labelEn = "Sleep Tight",
            primaryHex = 0xFF8C7584,
            secondaryHex = 0xFFF1E8F2,
            animStyle = StickerAnimStyle.FLOAT_BOUNCE,
            keywords = listOf("نام", "نوم", "نعسان", "sleep", "rest", "ارتاح", "😴")
        ),
        RomanticSticker(
            id = "stk_bear_shy",
            packId = "bears",
            emoji = "🧸🙈",
            labelAr = "بتكسف من كلامك",
            labelEn = "Shy Bear",
            primaryHex = 0xFFC97D7E,
            secondaryHex = 0xFFFFECEA,
            animStyle = StickerAnimStyle.WIGGLE,
            keywords = listOf("مكسوف", "بتكسف", "shy", "🙈", "خجلان")
        ),
        RomanticSticker(
            id = "stk_bear_coffee",
            packId = "bears",
            emoji = "🐻☕",
            labelAr = "أحلى كوباية قهوة",
            labelEn = "Warm Coffee",
            primaryHex = 0xFFA36E56,
            secondaryHex = 0xFFF7EAE2,
            animStyle = StickerAnimStyle.FLOAT_BOUNCE,
            keywords = listOf("قهوة", "شاي", "نسكافيه", "coffee", "tea", "☕")
        ),
        RomanticSticker(
            id = "stk_bear_love_heart",
            packId = "bears",
            emoji = "🧸💗",
            labelAr = "دبدوبك بيحبك",
            labelEn = "Bear Loves You",
            primaryHex = 0xFFD47683,
            secondaryHex = 0xFFFFE6EA,
            animStyle = StickerAnimStyle.PULSE,
            keywords = listOf("دبدوب", "بحبك", "love", "bear", "💗")
        ),
        RomanticSticker(
            id = "stk_bear_kiss",
            packId = "bears",
            emoji = "🐻😘",
            labelAr = "بوسة دبدوبية",
            labelEn = "Bear Kiss",
            primaryHex = 0xFFC9786E,
            secondaryHex = 0xFFFFE9E5,
            animStyle = StickerAnimStyle.PULSE,
            keywords = listOf("بوسة", "kiss", "مواه", "😘")
        ),
        RomanticSticker(
            id = "stk_bear_pout",
            packId = "bears",
            emoji = "🧸🥺",
            labelAr = "متتأخرش عليا",
            labelEn = "Don't Be Late",
            primaryHex = 0xFFB88777,
            secondaryHex = 0xFFF9ECE6,
            animStyle = StickerAnimStyle.WIGGLE,
            keywords = listOf("متتأخرش", "فينك", "وحشتني", "waiting", "late", "🥺")
        ),
        RomanticSticker(
            id = "stk_bear_gift",
            packId = "bears",
            emoji = "🐻🎁",
            labelAr = "جبتلك مفاجأة",
            labelEn = "Surprise for You",
            primaryHex = 0xFFC77F64,
            secondaryHex = 0xFFFFF0E4,
            animStyle = StickerAnimStyle.ORBIT_SPARKLE,
            keywords = listOf("مفاجأة", "هدية", "surprise", "gift", "🎁")
        ),
        RomanticSticker(
            id = "stk_bear_cheer",
            packId = "bears",
            emoji = "🧸🎉",
            labelAr = "شاطر يا قلبي",
            labelEn = "Proud of You",
            primaryHex = 0xFFCE9251,
            secondaryHex = 0xFFFFF4E0,
            animStyle = StickerAnimStyle.ORBIT_SPARKLE,
            keywords = listOf("شاطر", "برافو", "proud", "مبروك", "🎉")
        ),
        RomanticSticker(
            id = "stk_bear_blanket",
            packId = "bears",
            emoji = "🐻🧣",
            labelAr = "اتدفا كويس",
            labelEn = "Stay Cozy",
            primaryHex = 0xFF9C7B70,
            secondaryHex = 0xFFF5EBE7,
            animStyle = StickerAnimStyle.FLOAT_BOUNCE,
            keywords = listOf("برد", "سقعة", "اتدفا", "cozy", "warm", "شتاء", "🧣")
        ),
        RomanticSticker("stk_bear_morning", "bears", "🐻☀️", "صباح العسل", "Good Morning Bear", 0xFFD99552, 0xFFFFF3DF, StickerAnimStyle.ORBIT_SPARKLE, listOf("صباح", "عسل", "morning", "☀️")),
        RomanticSticker("stk_bear_night", "bears", "🧸🌙", "تصبح على خير", "Goodnight Bear", 0xFF7D6E96, 0xFFEFEBF8, StickerAnimStyle.FLOAT_BOUNCE, listOf("تصبح", "خير", "night", "🌙")),
        RomanticSticker("stk_bear_rose", "bears", "🐻🌹", "وردة من دبدوبك", "Bear Rose", 0xFFD16678, 0xFFFFE6EA, StickerAnimStyle.PULSE, listOf("وردة", "ورد", "rose", "🌹")),
        RomanticSticker("stk_bear_wave", "bears", "🧸👋", "وحشتني أوي", "Hey Sweetie!", 0xFFC28268, 0xFFFFEDE4, StickerAnimStyle.WIGGLE, listOf("اهلا", "هاي", "وحشتني", "hi", "wave", "👋")),
        RomanticSticker("stk_bear_heart_balloon", "bears", "🐻🎈", "حبك طيرني", "Love Balloon", 0xFFD97288, 0xFFFFE8EE, StickerAnimStyle.FLOAT_BOUNCE, listOf("حبك", "بالون", "balloon", "🎈")),
        RomanticSticker("stk_bear_donut", "bears", "🧸🍩", "يلا نحلّي", "Sweet Treat", 0xFFCC7F6C, 0xFFFFECE6, StickerAnimStyle.WIGGLE, listOf("دونات", "حلو", "donut", "treat", "🍩")),
        RomanticSticker("stk_bear_icecream", "bears", "🐻🍦", "أحلى آيس كريم", "Ice Cream Date", 0xFFDF8E9B, 0xFFFFEEF2, StickerAnimStyle.FLOAT_BOUNCE, listOf("آيس", "كريم", "icecream", "🍦")),
        RomanticSticker("stk_bear_music", "bears", "🧸🎧", "نسمع أغاني سوا", "Music Time", 0xFF8C79A6, 0xFFF0ECFA, StickerAnimStyle.WIGGLE, listOf("اغاني", "موسيقى", "music", "🎧")),
        RomanticSticker("stk_bear_laugh", "bears", "🐻😂", "دمك شربات", "Bear Laugh", 0xFFD89056, 0xFFFFF2E4, StickerAnimStyle.WIGGLE, listOf("هههه", "ضحك", "شربات", "lol", "😂")),
        RomanticSticker("stk_bear_cry", "bears", "🧸😢", "متزعلش مني", "Please Forgive Me", 0xFF8490B5, 0xFFEDF0FA, StickerAnimStyle.FLOAT_BOUNCE, listOf("متزعلش", "آسف", "sorry", "😢")),
        RomanticSticker("stk_bear_star", "bears", "🐻⭐", "إنت نجمي", "You're My Star", 0xFFDCA048, 0xFFFFF6DF, StickerAnimStyle.ORBIT_SPARKLE, listOf("نجم", "نجمي", "star", "⭐")),
        RomanticSticker("stk_bear_picnic", "bears", "🧸🧺", "يلا نخرج سوا", "Date Time!", 0xFF7B9E78, 0xFFEAF7E8, StickerAnimStyle.ORBIT_SPARKLE, listOf("نخرج", "فسحة", "date", "picnic", "🧺")),
        RomanticSticker("stk_bear_letter", "bears", "🐻💌", "رسالة لدبدوبي", "Bear Note", 0xFFD47486, 0xFFFFE9EE, StickerAnimStyle.PULSE, listOf("رسالة", "جواب", "letter", "💌")),
        RomanticSticker("stk_bear_camera", "bears", "🧸📸", "نتصور سوا", "Selfie Time!", 0xFF8B8494, 0xFFF2EFF5, StickerAnimStyle.WIGGLE, listOf("سيلفي", "صورة", "selfie", "photo", "📸")),
        RomanticSticker("stk_bear_burger", "bears", "🐻🍔", "أنا جعان قوي", "So Hungry!", 0xFFCC824E, 0xFFFFEFE2, StickerAnimStyle.FLOAT_BOUNCE, listOf("جعان", "برجر", "اكل", "hungry", "🍔")),
        RomanticSticker("stk_bear_miss", "bears", "🧸💭", "بفكر فيك دايماً", "Thinking of You", 0xFFA8839E, 0xFFF7EEF5, StickerAnimStyle.FLOAT_BOUNCE, listOf("بفكر", "فيك", "thinking", "miss", "💭")),
        RomanticSticker("stk_bear_couple", "bears", "🐻🫂", "متسبنيش أبداً", "Never Let Go", 0xFFC7796B, 0xFFFFE9E4, StickerAnimStyle.PULSE, listOf("متسبنيش", "حضن", "hold", "stay", "🫂")),
        // ======================== Bunnies pack (أرنوب الدلع) ========================
        RomanticSticker(
            id = "stk_morning_rose",
            packId = "bunnies",
            emoji = "🐰🌸",
            labelAr = "صباح الورد",
            labelEn = "Bunny Morning",
            primaryHex = 0xFFE28E9D,
            secondaryHex = 0xFFFFF0EB,
            animStyle = StickerAnimStyle.ORBIT_SPARKLE,
            keywords = listOf("صباح", "صباحو", "morning", "صاحي", "نورت", "ورد", "🌸", "🌹", "☀️")
        ),
        RomanticSticker(
            id = "stk_bunny_cheers",
            packId = "bunnies",
            emoji = "🐇🥂",
            labelAr = "كل سنة وإحنا سوا",
            labelEn = "Cheers to Us",
            primaryHex = 0xFFD49B54,
            secondaryHex = 0xFFFFF1DB,
            animStyle = StickerAnimStyle.ORBIT_SPARKLE,
            keywords = listOf("مبروك", "عيد", "سنة", "ميلاد", "anniversary", "birthday", "happy", "فرح", "خطوبة", "🎂", "🎉", "💍")
        ),
        RomanticSticker(
            id = "stk_bunny_laugh",
            packId = "bunnies",
            emoji = "🐰😂",
            labelAr = "عسل قوي",
            labelEn = "So Funny!",
            primaryHex = 0xFFE58697,
            secondaryHex = 0xFFFFEEF2,
            animStyle = StickerAnimStyle.WIGGLE,
            keywords = listOf("هههه", "ضحك", "مضحك", "haha", "lol", "عسل", "دمك", "😂", "🤣")
        ),
        RomanticSticker(
            id = "stk_bunny_pamper",
            packId = "bunnies",
            emoji = "🐰🎀",
            labelAr = "دلعني شوية",
            labelEn = "Spoil Me",
            primaryHex = 0xFFE37EA2,
            secondaryHex = 0xFFFFEAF2,
            animStyle = StickerAnimStyle.WIGGLE,
            keywords = listOf("دلع", "دلعني", "مدلع", "أرنوب", "bunny", "cute", "🎀")
        ),
        RomanticSticker(
            id = "stk_bunny_kiss",
            packId = "bunnies",
            emoji = "🐰💋",
            labelAr = "مواه يا قمر",
            labelEn = "Bunny Kiss",
            primaryHex = 0xFFDF6F91,
            secondaryHex = 0xFFFFE5EE,
            animStyle = StickerAnimStyle.PULSE,
            keywords = listOf("بوسة", "مواه", "قمر", "kiss", "💋")
        ),
        RomanticSticker(
            id = "stk_bunny_carrot",
            packId = "bunnies",
            emoji = "🐇🥕",
            labelAr = "كلت ولا لسه؟",
            labelEn = "Did You Eat?",
            primaryHex = 0xFFE08C55,
            secondaryHex = 0xFFFFF1E5,
            animStyle = StickerAnimStyle.FLOAT_BOUNCE,
            keywords = listOf("اكل", "أكل", "جعان", "eat", "food", "hungry", "🥕")
        ),
        RomanticSticker(
            id = "stk_bunny_wait",
            packId = "bunnies",
            emoji = "🐰⏰",
            labelAr = "مستنيك يا بيبي",
            labelEn = "Waiting for You",
            primaryHex = 0xFFCC7E99,
            secondaryHex = 0xFFFFEEF4,
            animStyle = StickerAnimStyle.WIGGLE,
            keywords = listOf("مستنيك", "فينك", "waiting", "baby", "⏰")
        ),
        RomanticSticker(
            id = "stk_bunny_dance",
            packId = "bunnies",
            emoji = "🐰💃",
            labelAr = "فرحان بيك قوي",
            labelEn = "So Happy!",
            primaryHex = 0xFFD972A3,
            secondaryHex = 0xFFFFE8F3,
            animStyle = StickerAnimStyle.ORBIT_SPARKLE,
            keywords = listOf("فرحان", "مبسوط", "رقص", "happy", "dance", "yay", "💃")
        ),
        RomanticSticker(
            id = "stk_bunny_hug",
            packId = "bunnies",
            emoji = "🐇💕",
            labelAr = "عايز حضنك",
            labelEn = "Need a Hug",
            primaryHex = 0xFFD97C8F,
            secondaryHex = 0xFFFFEAF0,
            animStyle = StickerAnimStyle.PULSE,
            keywords = listOf("حضن", "hug", "عايز", "وحشتني", "💕")
        ),
        RomanticSticker(
            id = "stk_bunny_sparkle",
            packId = "bunnies",
            emoji = "🐰✨",
            labelAr = "منور الدنيا",
            labelEn = "You Glow!",
            primaryHex = 0xFFDA936C,
            secondaryHex = 0xFFFFF3EB,
            animStyle = StickerAnimStyle.ORBIT_SPARKLE,
            keywords = listOf("منور", "شياكة", "قمر", "glow", "pretty", "✨")
        ),
        RomanticSticker(
            id = "stk_bunny_pout",
            packId = "bunnies",
            emoji = "🐰😤",
            labelAr = "مخصمك نص ساعة",
            labelEn = "Playful Pout",
            primaryHex = 0xFFC7727E,
            secondaryHex = 0xFFFFE8EC,
            animStyle = StickerAnimStyle.WIGGLE,
            keywords = listOf("مخصمك", "زعلان", "pout", "دلع", "😤")
        ),
        RomanticSticker(
            id = "stk_bunny_sleep",
            packId = "bunnies",
            emoji = "🐇💤",
            labelAr = "أحلام سعيدة يا روحي",
            labelEn = "Sweet Dreams",
            primaryHex = 0xFF8B7DA8,
            secondaryHex = 0xFFEFEAF8,
            animStyle = StickerAnimStyle.FLOAT_BOUNCE,
            keywords = listOf("تصبح", "أحلام", "نوم", "dreams", "night", "💤")
        ),
        RomanticSticker(
            id = "stk_bunny_flowers",
            packId = "bunnies",
            emoji = "🐰💐",
            labelAr = "ألف وردة لعيونك",
            labelEn = "Flowers for You",
            primaryHex = 0xFFE27C96,
            secondaryHex = 0xFFFFEDF2,
            animStyle = StickerAnimStyle.ORBIT_SPARKLE,
            keywords = listOf("ورد", "عيونك", "flowers", "💐")
        ),
        RomanticSticker("stk_bunny_heart", "bunnies", "🐰💖", "أرنوبك بيعشقك", "Bunny Loves You", 0xFFE3789B, 0xFFFFE8F0, StickerAnimStyle.PULSE, listOf("بحبك", "بعشقك", "أرنوب", "love", "💖")),
        RomanticSticker("stk_bunny_blush", "bunnies", "🐇😊", "يا حلاوتك", "Blushing Bunny", 0xFFE28C9F, 0xFFFFEDF1, StickerAnimStyle.WIGGLE, listOf("حلاوتك", "مكسوف", "blush", "😊")),
        RomanticSticker("stk_bunny_wink", "bunnies", "🐰😉", "إيه القمر ده", "Cute Wink", 0xFFD980A4, 0xFFFFEBF4, StickerAnimStyle.WIGGLE, listOf("قمر", "غمزة", "wink", "😉")),
        RomanticSticker("stk_bunny_coffee", "bunnies", "🐇☕", "فنجان قهوة معاك", "Bunny Coffee", 0xFFB88068, 0xFFFFF0E7, StickerAnimStyle.FLOAT_BOUNCE, listOf("قهوة", "شاي", "coffee", "☕")),
        RomanticSticker("stk_bunny_cake", "bunnies", "🐰🍰", "أحلى كيكة ليك", "Sweet Cake", 0xFFE07D92, 0xFFFFECF0, StickerAnimStyle.ORBIT_SPARKLE, listOf("كيك", "حلو", "cake", "sweet", "🍰")),
        RomanticSticker("stk_bunny_star", "bunnies", "🐇🌟", "مفيش زيك اتنين", "One of a Kind", 0xFFDDA24E, 0xFFFFF6E2, StickerAnimStyle.ORBIT_SPARKLE, listOf("مفيش", "زيك", "unique", "star", "🌟")),
        RomanticSticker("stk_bunny_sorry", "bunnies", "🐰🙏", "سامح أرنوبك", "Sorry Sweetie", 0xFFC28294, 0xFFFFEEF3, StickerAnimStyle.WIGGLE, listOf("سامحني", "آسف", "sorry", "🙏")),
        RomanticSticker("stk_bunny_rain", "bunnies", "🐇🌧️", "جو رومانسي قوي", "Cozy Rain", 0xFF7B93B8, 0xFFEBF2FC, StickerAnimStyle.FLOAT_BOUNCE, listOf("مطر", "شتاء", "rain", "cozy", "🌧️")),
        RomanticSticker("stk_bunny_crown", "bunnies", "🐰👑", "أميرتي / أميري", "Royal Cutie", 0xFFDCA052, 0xFFFFF5E2, StickerAnimStyle.ORBIT_SPARKLE, listOf("أميرة", "أمير", "princess", "crown", "👑")),
        RomanticSticker("stk_bunny_wave", "bunnies", "🐇👋", "إزيك يا حبيبي", "Hi My Love", 0xFFD9879C, 0xFFFFEDF2, StickerAnimStyle.WIGGLE, listOf("إزيك", "اخبارك", "hello", "👋")),
        RomanticSticker("stk_bunny_shy_peek", "bunnies", "🐰🙈", "استنيت رسالتك", "Waiting Text", 0xFFCF7E92, 0xFFFFEBF0, StickerAnimStyle.WIGGLE, listOf("رسالتك", "مكسوف", "shy", "🙈")),
        RomanticSticker("stk_bunny_gift", "bunnies", "🐇🎁", "مفاجأة حلوة", "Cute Gift", 0xFFE07D8F, 0xFFFFECF0, StickerAnimStyle.ORBIT_SPARKLE, listOf("مفاجأة", "هدية", "gift", "🎁")),
        RomanticSticker("stk_bunny_strawberry", "bunnies", "🐰🍓", "أحلى فراولة", "Berry Sweet", 0xFFE05E78, 0xFFFFE4EA, StickerAnimStyle.PULSE, listOf("فراولة", "berry", "sweet", "🍓")),
        RomanticSticker("stk_bunny_moon", "bunnies", "🐇🌙", "سهران بفكر فيك", "Late Night Think", 0xFF8375A8, 0xFFF0ECFA, StickerAnimStyle.FLOAT_BOUNCE, listOf("سهران", "ليل", "moon", "🌙")),
        RomanticSticker("stk_bunny_heart_eyes", "bunnies", "🐰😍", "دايب في كلامك", "Heart Eyes", 0xFFE56888, 0xFFFFE4EC, StickerAnimStyle.PULSE, listOf("دايب", "كلامك", "adore", "😍")),
        RomanticSticker("stk_bunny_balloon", "bunnies", "🐇🎈", "يلا نفرح", "Party Bunny", 0xFFDB7BA6, 0xFFFFEAF4, StickerAnimStyle.FLOAT_BOUNCE, listOf("فرح", "حفلة", "party", "🎈")),
        RomanticSticker("stk_bunny_infinity", "bunnies", "🐰♾️", "معاك على طول", "Always Yours", 0xFFC97092, 0xFFFFE8F1, StickerAnimStyle.PULSE, listOf("على طول", "دايماً", "always", "♾️")),
        // ======================== Cats pack (قطط كيوت) ========================
        RomanticSticker(
            id = "stk_sweet_night",
            packId = "cats",
            emoji = "🐱🌙",
            labelAr = "تصبح على حب",
            labelEn = "Cozy Night",
            primaryHex = 0xFF7B678A,
            secondaryHex = 0xFFEBE2F5,
            animStyle = StickerAnimStyle.FLOAT_BOUNCE,
            keywords = listOf("تصبح", "تصبحي", "night", "نوم", "sleep", "نعسان", "نعسانة", "مساء", "🌙", "😴")
        ),
        RomanticSticker(
            id = "stk_cat_coffee",
            packId = "cats",
            emoji = "😻☕",
            labelAr = "قهوة الصباح سوا",
            labelEn = "Coffee Together",
            primaryHex = 0xFFB87968,
            secondaryHex = 0xFFFFF0E8,
            animStyle = StickerAnimStyle.PULSE,
            keywords = listOf("قهوة", "نسكافيه", "coffee", "شاي", "فطار", "عشا", "غدا", "جعان", "أكل", "☕")
        ),
        RomanticSticker(
            id = "stk_cat_get_well",
            packId = "cats",
            emoji = "🐱🍵",
            labelAr = "ألف سلامة عليك",
            labelEn = "Get Well Soon",
            primaryHex = 0xFF6B9C88,
            secondaryHex = 0xFFE6F7EF,
            animStyle = StickerAnimStyle.PULSE,
            keywords = listOf("سلامتك", "سلامة", "مريض", "صداع", "بردان", "sick", "well", "🍵")
        ),
        RomanticSticker(
            id = "stk_cat_heart_eyes",
            packId = "cats",
            emoji = "😻💖",
            labelAr = "قطتك دايبة فيك",
            labelEn = "Smitten Cat",
            primaryHex = 0xFFE06485,
            secondaryHex = 0xFFFFE5EC,
            animStyle = StickerAnimStyle.PULSE,
            keywords = listOf("قطة", "دايبة", "بحبك", "cat", "meow", "😻")
        ),
        RomanticSticker(
            id = "stk_cat_kiss",
            packId = "cats",
            emoji = "😽💕",
            labelAr = "بوسة ناعمة",
            labelEn = "Kitty Kiss",
            primaryHex = 0xFFD96F90,
            secondaryHex = 0xFFFFE8F0,
            animStyle = StickerAnimStyle.WIGGLE,
            keywords = listOf("بوسة", "قطة", "kiss", "😽")
        ),
        RomanticSticker(
            id = "stk_cat_smile",
            packId = "cats",
            emoji = "😸✨",
            labelAr = "ضحكتك بتفرحني",
            labelEn = "Your Smile",
            primaryHex = 0xFFD69452,
            secondaryHex = 0xFFFFF3E2,
            animStyle = StickerAnimStyle.ORBIT_SPARKLE,
            keywords = listOf("ضحكتك", "فرحان", "smile", "happy", "😸")
        ),
        RomanticSticker(
            id = "stk_cat_crying_miss",
            packId = "cats",
            emoji = "😿💔",
            labelAr = "محتاجلك جنبي",
            labelEn = "Need You Close",
            primaryHex = 0xFF7B85B5,
            secondaryHex = 0xFFEBEEFA,
            animStyle = StickerAnimStyle.FLOAT_BOUNCE,
            keywords = listOf("وحشتني", "محتاجلك", "زعلان", "miss", "😿")
        ),
        RomanticSticker(
            id = "stk_cat_peek",
            packId = "cats",
            emoji = "🐱👀",
            labelAr = "بتعمل إيه دلوقتي؟",
            labelEn = "Whatcha Doing?",
            primaryHex = 0xFF9C7B63,
            secondaryHex = 0xFFF7EFE7,
            animStyle = StickerAnimStyle.WIGGLE,
            keywords = listOf("بتعمل", "فينك", "wyd", "peek", "👀")
        ),
        RomanticSticker(
            id = "stk_cat_laugh",
            packId = "cats",
            emoji = "😹🤣",
            labelAr = "موتني ضحك",
            labelEn = "Hilarious!",
            primaryHex = 0xFFD8885C,
            secondaryHex = 0xFFFFF0E6,
            animStyle = StickerAnimStyle.WIGGLE,
            keywords = listOf("هههه", "ضحك", "موتني", "lol", "funny", "😹")
        ),
        RomanticSticker(
            id = "stk_cat_gift",
            packId = "cats",
            emoji = "🐱🎀",
            labelAr = "كيوت قوي النهارده",
            labelEn = "Too Cute Today",
            primaryHex = 0xFFD97897,
            secondaryHex = 0xFFFFEAF2,
            animStyle = StickerAnimStyle.ORBIT_SPARKLE,
            keywords = listOf("كيوت", "حلو", "cute", "sweet", "🎀")
        ),
        RomanticSticker(
            id = "stk_cat_sun",
            packId = "cats",
            emoji = "😺☀️",
            labelAr = "صباح الفل يا نجم",
            labelEn = "Good Morning!",
            primaryHex = 0xFFE09E43,
            secondaryHex = 0xFFFFF5DF,
            animStyle = StickerAnimStyle.ORBIT_SPARKLE,
            keywords = listOf("صباح", "فل", "morning", "sun", "☀️")
        ),
        RomanticSticker(
            id = "stk_cat_food",
            packId = "cats",
            emoji = "🐱🍕",
            labelAr = "يلا نطلب أكل",
            labelEn = "Order Food?",
            primaryHex = 0xFFCC704B,
            secondaryHex = 0xFFFFECE3,
            animStyle = StickerAnimStyle.FLOAT_BOUNCE,
            keywords = listOf("أكل", "بيتزا", "جعان", "food", "pizza", "🍕")
        ),
        RomanticSticker("stk_cat_hug", "cats", "🐱🫂", "حضن قطتي", "Kitty Hug", 0xFFC97D88, 0xFFFFEAEF, StickerAnimStyle.PULSE, listOf("حضن", "قطتي", "hug", "🫂")),
        RomanticSticker("stk_cat_nap", "cats", "😺😴", "قيلولة سعيدة", "Cat Nap", 0xFF8A7A9E, 0xFFF1ECF8, StickerAnimStyle.FLOAT_BOUNCE, listOf("نوم", "قيلولة", "nap", "sleep", "😴")),
        RomanticSticker("stk_cat_rose", "cats", "😻🌹", "وردة لروحي", "Rose for Love", 0xFFD9647C, 0xFFFFE5EB, StickerAnimStyle.ORBIT_SPARKLE, listOf("وردة", "روحي", "rose", "🌹")),
        RomanticSticker("stk_cat_yarn", "cats", "🐱🧶", "تعالى نلعب سوا", "Play With Me", 0xFFD68666, 0xFFFFEEE6, StickerAnimStyle.WIGGLE, listOf("نلعب", "زهقان", "play", "🧶")),
        RomanticSticker("stk_cat_milk", "cats", "😺🥛", "شربت لبن؟", "Sweet Milk", 0xFF7FA3B8, 0xFFEBF5FA, StickerAnimStyle.FLOAT_BOUNCE, listOf("لبن", "شربت", "milk", "🥛")),
        RomanticSticker("stk_cat_angry_cute", "cats", "😾💢", "هزعل منك!", "Cute Mad!", 0xFFBD666E, 0xFFFFE6E8, StickerAnimStyle.WIGGLE, listOf("هزعل", "زعلان", "mad", "pout", "😾")),
        RomanticSticker("stk_cat_sparkle", "cats", "😻✨", "إنت أجمل حاجة", "So Precious", 0xFFDFA04E, 0xFFFFF6E3, StickerAnimStyle.ORBIT_SPARKLE, listOf("أجمل", "حاجة", "precious", "✨")),
        RomanticSticker("stk_cat_sushi", "cats", "🐱🍣", "نخرج ناكل سوا؟", "Dinner Date?", 0xFFCC7868, 0xFFFFEDE8, StickerAnimStyle.FLOAT_BOUNCE, listOf("ناكل", "عشا", "sushi", "dinner", "🍣")),
        RomanticSticker("stk_cat_wave", "cats", "😺👋", "باي يا حبيبي", "Sweet Bye", 0xFFCFA072, 0xFFFFF3E6, StickerAnimStyle.WIGGLE, listOf("باي", "سلام", "bye", "👋")),
        RomanticSticker("stk_cat_music", "cats", "🐱🎵", "أغنية بتفكرني بيك", "Our Song", 0xFF8C72A8, 0xFFF2ECFA, StickerAnimStyle.ORBIT_SPARKLE, listOf("أغنية", "بتفكرني", "song", "🎵")),
        RomanticSticker("stk_cat_rain", "cats", "😿☔", "وحشني صوتك", "Miss Your Voice", 0xFF7286B2, 0xFFEAF0FA, StickerAnimStyle.FLOAT_BOUNCE, listOf("صوتك", "وحشني", "voice", "miss", "☔")),
        RomanticSticker("stk_cat_paw_heart", "cats", "🐾💖", "بحبك يا نونتي", "Paws & Love", 0xFFE06B8C, 0xFFFFE8EF, StickerAnimStyle.PULSE, listOf("بحبك", "قطة", "paw", "love", "🐾")),
        RomanticSticker("stk_cat_confetti", "cats", "😸🎉", "ألف مبروك يا عمري", "Congrats!", 0xFFD99546, 0xFFFFF4DE, StickerAnimStyle.ORBIT_SPARKLE, listOf("مبروك", "عاش", "congrats", "🎉")),
        RomanticSticker("stk_cat_shy", "cats", "😽🙈", "خليتني أتكسف", "Shy Kitty", 0xFFD87892, 0xFFFFEBF0, StickerAnimStyle.WIGGLE, listOf("اتكسف", "مكسوف", "shy", "🙈")),
        RomanticSticker("stk_cat_phone", "cats", "🐱📱", "رن عليا وحشتني", "Call Me!", 0xFF6B99A8, 0xFFE8F5F8, StickerAnimStyle.WIGGLE, listOf("رن", "مكالمة", "call", "phone", "📱")),
        RomanticSticker("stk_cat_crown", "cats", "😺👑", "أحلى كوين / كينج", "Kitty Royalty", 0xFFD9A046, 0xFFFFF5DF, StickerAnimStyle.ORBIT_SPARKLE, listOf("كوين", "كينج", "ملكتي", "crown", "👑")),
        RomanticSticker("stk_cat_cold", "cats", "🐱🧣", "اتغطى كويس", "Bundle Up!", 0xFF8C7D94, 0xFFF2EFF5, StickerAnimStyle.FLOAT_BOUNCE, listOf("اتغطى", "برد", "cold", "warm", "🧣")),
        RomanticSticker("stk_cat_star_eyes", "cats", "😻⭐", "قلبي وقع مني", "Starstruck Cat", 0xFFE08B52, 0xFFFFF0E4, StickerAnimStyle.PULSE, listOf("وقع", "قلبي", "amazing", "⭐")),
        // ======================== Egyptian Vibes (إيموجي مصري) ========================
        RomanticSticker(
            id = "emo_beating_heart",
            packId = "egyptian",
            emoji = "❤️",
            labelAr = "نبض قلب",
            labelEn = "Beating Heart",
            primaryHex = 0xFFE56B82,
            secondaryHex = 0xFFFFE5EA,
            animStyle = StickerAnimStyle.PULSE,
            keywords = listOf("❤️", "❤", "♡", "قلب", "حب", "love"),
            isAnimatedEmojiOnly = true
        ),
        RomanticSticker(
            id = "emo_sparkling_love",
            packId = "egyptian",
            emoji = "🥰",
            labelAr = "يا روحي",
            labelEn = "Ya Rouhy",
            primaryHex = 0xFFE6917C,
            secondaryHex = 0xFFFFECE6,
            animStyle = StickerAnimStyle.FLOAT_BOUNCE,
            keywords = listOf("🥰", "😍", "فرحان", "سعيد", "مبسوط", "happy", "cute", "روحي", "عيوني"),
            isAnimatedEmojiOnly = true
        ),
        RomanticSticker(
            id = "emo_shy_blush",
            packId = "egyptian",
            emoji = "☺️",
            labelAr = "مكسوف",
            labelEn = "Blushing",
            primaryHex = 0xFFD88494,
            secondaryHex = 0xFFFFEAF0,
            animStyle = StickerAnimStyle.WIGGLE,
            keywords = listOf("☺️", "😊", "مكسوف", "مكسوفة", "shy", "blush", "حلو", "جميل", "جميلة"),
            isAnimatedEmojiOnly = true
        ),
        RomanticSticker(
            id = "emo_star_eyes",
            packId = "egyptian",
            emoji = "🤩",
            labelAr = "قمر منور",
            labelEn = "Starry Eyes",
            primaryHex = 0xFFD7A05A,
            secondaryHex = 0xFFFFF4E0,
            animStyle = StickerAnimStyle.ORBIT_SPARKLE,
            keywords = listOf("🤩", "✨", "تحفة", "قمر", "منور", "wow", "amazing", "شياكة"),
            isAnimatedEmojiOnly = true
        ),
        RomanticSticker(
            id = "emo_cry_miss",
            packId = "egyptian",
            emoji = "🥹",
            labelAr = "دموع الفرح",
            labelEn = "Touched",
            primaryHex = 0xFF7D92C4,
            secondaryHex = 0xFFEBF1FF,
            animStyle = StickerAnimStyle.FLOAT_BOUNCE,
            keywords = listOf("🥹", "😢", "😭", "دموع", "زعل", "cry"),
            isAnimatedEmojiOnly = true
        ),
        RomanticSticker(
            id = "emo_ya_amar",
            packId = "egyptian",
            emoji = "🌙",
            labelAr = "يا قمر",
            labelEn = "My Moon",
            primaryHex = 0xFFC79B4D,
            secondaryHex = 0xFFFFF5DF,
            animStyle = StickerAnimStyle.ORBIT_SPARKLE,
            keywords = listOf("قمر", "moon", "جمال", "مساء", "🌙"),
            isAnimatedEmojiOnly = true
        ),
        RomanticSticker(
            id = "emo_habibi",
            packId = "egyptian",
            emoji = "😘",
            labelAr = "يا حبيبي",
            labelEn = "Habibi",
            primaryHex = 0xFFE15D7D,
            secondaryHex = 0xFFFFE4EB,
            animStyle = StickerAnimStyle.PULSE,
            keywords = listOf("حبيبي", "حبيبتي", "habibi", "بوسة", "😘"),
            isAnimatedEmojiOnly = true
        ),
        RomanticSticker(
            id = "emo_teslam",
            packId = "egyptian",
            emoji = "🫶",
            labelAr = "تسلملي عيونك",
            labelEn = "Bless Your Eyes",
            primaryHex = 0xFFD96F94,
            secondaryHex = 0xFFFFEAF2,
            animStyle = StickerAnimStyle.PULSE,
            keywords = listOf("تسلم", "عيونك", "شكرا", "🫶"),
            isAnimatedEmojiOnly = true
        ),
        RomanticSticker(
            id = "emo_kheir",
            packId = "egyptian",
            emoji = "🤲",
            labelAr = "ربنا يخليك ليا",
            labelEn = "May God Keep You",
            primaryHex = 0xFF6B9E86,
            secondaryHex = 0xFFE8F7EF,
            animStyle = StickerAnimStyle.FLOAT_BOUNCE,
            keywords = listOf("ربنا", "يخليك", "دعاء", "امين", "🤲"),
            isAnimatedEmojiOnly = true
        ),
        RomanticSticker(
            id = "emo_egy_laugh",
            packId = "egyptian",
            emoji = "🤣",
            labelAr = "يا لهوي ضحك",
            labelEn = "Too Funny!",
            primaryHex = 0xFFD88D48,
            secondaryHex = 0xFFFFF2E2,
            animStyle = StickerAnimStyle.WIGGLE,
            keywords = listOf("هههه", "ضحك", "لهوي", "🤣", "😂"),
            isAnimatedEmojiOnly = true
        ),
        RomanticSticker(
            id = "emo_egy_tea",
            packId = "egyptian",
            emoji = "☕",
            labelAr = "كوباية شاي",
            labelEn = "Tea Time",
            primaryHex = 0xFFAA7352,
            secondaryHex = 0xFFF7ECE4,
            animStyle = StickerAnimStyle.FLOAT_BOUNCE,
            keywords = listOf("شاي", "قهوة", "مزاج", "☕"),
            isAnimatedEmojiOnly = true
        ),
        RomanticSticker(
            id = "emo_egy_fire",
            packId = "egyptian",
            emoji = "🔥",
            labelAr = "إيه الشياكة دي",
            labelEn = "On Fire!",
            primaryHex = 0xFFE0643E,
            secondaryHex = 0xFFFFEAE3,
            animStyle = StickerAnimStyle.PULSE,
            keywords = listOf("نار", "شياكة", "قمر", "fire", "🔥"),
            isAnimatedEmojiOnly = true
        ),
        RomanticSticker(
            id = "emo_egy_clap",
            packId = "egyptian",
            emoji = "👏",
            labelAr = "عاش يا بطل",
            labelEn = "Way to Go!",
            primaryHex = 0xFFCFA04E,
            secondaryHex = 0xFFFFF6E3,
            animStyle = StickerAnimStyle.WIGGLE,
            keywords = listOf("عاش", "بطل", "برافو", "bravo", "👏"),
            isAnimatedEmojiOnly = true
        ),
        RomanticSticker(
            id = "emo_egy_eyes",
            packId = "egyptian",
            emoji = "👀",
            labelAr = "صاحي ولا نايم",
            labelEn = "You Awake?",
            primaryHex = 0xFF7B85B2,
            secondaryHex = 0xFFECEFFA,
            animStyle = StickerAnimStyle.WIGGLE,
            keywords = listOf("صاحي", "نايم", "فينك", "👀"),
            isAnimatedEmojiOnly = true
        ),
        RomanticSticker(
            id = "emo_egy_salute",
            packId = "egyptian",
            emoji = "🫡",
            labelAr = "من عينيا",
            labelEn = "On It!",
            primaryHex = 0xFF6B947E,
            secondaryHex = 0xFFE8F6EE,
            animStyle = StickerAnimStyle.ORBIT_SPARKLE,
            keywords = listOf("عينيا", "حاضر", "تمام", "🫡"),
            isAnimatedEmojiOnly = true
        ),
        RomanticSticker(
            id = "emo_egy_kiss_mark",
            packId = "egyptian",
            emoji = "💋",
            labelAr = "ألف بوسة",
            labelEn = "Lots of Kisses",
            primaryHex = 0xFFDF5273,
            secondaryHex = 0xFFFFE3EA,
            animStyle = StickerAnimStyle.PULSE,
            keywords = listOf("بوسة", "مواه", "kiss", "💋"),
            isAnimatedEmojiOnly = true
        ),
        RomanticSticker(
            id = "emo_egy_sparkle",
            packId = "egyptian",
            emoji = "✨",
            labelAr = "زي العسل",
            labelEn = "So Sweet",
            primaryHex = 0xFFD9A64C,
            secondaryHex = 0xFFFFF8E2,
            animStyle = StickerAnimStyle.ORBIT_SPARKLE,
            keywords = listOf("عسل", "حلو", "جميل", "✨"),
            isAnimatedEmojiOnly = true
        ),
        RomanticSticker(
            id = "emo_egy_hug",
            packId = "egyptian",
            emoji = "🫂",
            labelAr = "هات حضن",
            labelEn = "Give Me a Hug",
            primaryHex = 0xFF8C7DB5,
            secondaryHex = 0xFFF1ECFA,
            animStyle = StickerAnimStyle.PULSE,
            keywords = listOf("حضن", "هات", "hug", "🫂"),
            isAnimatedEmojiOnly = true
        ),
        RomanticSticker("emo_egy_morning", "egyptian", "☀️", "صباح الفل", "Sabah El Fol", 0xFFE0A043, 0xFFFFF5DF, StickerAnimStyle.ORBIT_SPARKLE, listOf("صباح", "فل", "morning", "☀️"), true),
        RomanticSticker("emo_egy_night", "egyptian", "😴", "تصبح على خير", "Good Night", 0xFF7D74A8, 0xFFEFEBF8, StickerAnimStyle.FLOAT_BOUNCE, listOf("تصبح", "خير", "نوم", "😴"), true),
        RomanticSticker("emo_egy_wow", "egyptian", "😍", "يا لهوي ع الجمال", "Gorgeous!", 0xFFE05C7F, 0xFFFFE5EC, StickerAnimStyle.PULSE, listOf("جمال", "قمر", "wow", "😍"), true),
        RomanticSticker("emo_egy_plead", "egyptian", "🥺", "بالله عليك", "Pretty Please", 0xFF8B84B2, 0xFFF0EEFA, StickerAnimStyle.WIGGLE, listOf("بالله", "بليز", "please", "🥺"), true),
        RomanticSticker("emo_egy_cool", "egyptian", "😎", "تمام التمام", "All Good!", 0xFF5D8AA8, 0xFFE8F2FA, StickerAnimStyle.WIGGLE, listOf("تمام", "جامد", "cool", "😎"), true),
        RomanticSticker("emo_egy_clap_love", "egyptian", "🥳", "ألف مبروك", "Alf Mabrouk!", 0xFFD9884C, 0xFFFFF1E4, StickerAnimStyle.ORBIT_SPARKLE, listOf("مبروك", "عيد", "party", "🥳"), true),
        RomanticSticker("emo_egy_rose", "egyptian", "🌹", "وردة يا وردة", "Rose for You", 0xFFD9506C, 0xFFFFE3EA, StickerAnimStyle.FLOAT_BOUNCE, listOf("وردة", "ورد", "rose", "🌹"), true),
        RomanticSticker("emo_egy_heart_hands", "egyptian", "❤️‍🔥", "مجنون بيك", "Crazy About You", 0xFFE04B5A, 0xFFFFE1DF, StickerAnimStyle.PULSE, listOf("مجنون", "بعشقك", "crazy", "❤️‍🔥"), true),
        RomanticSticker("emo_egy_think", "egyptian", "🤔", "بتفكر في إيه", "Whatcha Thinking", 0xFFCFA04E, 0xFFFFF5E0, StickerAnimStyle.WIGGLE, listOf("بتفكر", "ايه", "think", "🤔"), true),
        RomanticSticker("emo_egy_shock", "egyptian", "😱", "مش معقول!", "No Way!", 0xFF8C72A8, 0xFFF1ECFA, StickerAnimStyle.WIGGLE, listOf("معقول", "مستحيل", "shock", "😱"), true),
        RomanticSticker("emo_egy_100", "egyptian", "💯", "مية مية", "100 Percent!", 0xFFD95A5A, 0xFFFFE6E6, StickerAnimStyle.PULSE, listOf("مية", "جامد", "100", "💯"), true),
        RomanticSticker("emo_egy_crown", "egyptian", "👑", "الباشا وصل", "The Boss", 0xFFD9A043, 0xFFFFF5DF, StickerAnimStyle.ORBIT_SPARKLE, listOf("باشا", "ملك", "boss", "👑"), true),
        RomanticSticker("emo_egy_gift", "egyptian", "🎁", "ليك عندي مفاجأة", "Got a Surprise", 0xFFDC6E8A, 0xFFFFE9EF, StickerAnimStyle.FLOAT_BOUNCE, listOf("مفاجأة", "هدية", "gift", "🎁"), true),
        RomanticSticker("emo_egy_call", "egyptian", "📞", "كلمني دلوقتي", "Call Me Now", 0xFF5D9C7E, 0xFFE6F7EE, StickerAnimStyle.WIGGLE, listOf("كلمني", "رن", "call", "📞"), true),
        RomanticSticker("emo_egy_food", "egyptian", "🍕", "يلا ناكل", "Let's Eat!", 0xFFCC7348, 0xFFFFEDE4, StickerAnimStyle.FLOAT_BOUNCE, listOf("ناكل", "جعان", "بيتزا", "🍕"), true),
        RomanticSticker("emo_egy_coffee", "egyptian", "🤎", "بحبك أد البحر", "Love You Tons", 0xFFB87062, 0xFFFFECE8, StickerAnimStyle.PULSE, listOf("البحر", "كتير", "tons", "🤎"), true),
        RomanticSticker("emo_egy_pray", "egyptian", "🙌", "الحمد لله", "Alhamdulillah", 0xFF6B9C88, 0xFFE6F7EF, StickerAnimStyle.FLOAT_BOUNCE, listOf("الحمد", "لله", "شكر", "🙌"), true),
        RomanticSticker("emo_egy_star", "egyptian", "🌟", "نور عيني", "Light of My Eyes", 0xFFD9A64C, 0xFFFFF7E0, StickerAnimStyle.ORBIT_SPARKLE, listOf("نور", "عيني", "light", "🌟"), true)
    )

    val allStickers: List<RomanticSticker>
        get() = loadedAssetStickers + legacyStickers

    fun findById(id: String?): RomanticSticker? = allStickers.find { it.id == id }

    fun stickersForEnabledPacks(enabledPacks: Set<String>): List<RomanticSticker> =
        allStickers.filter { enabledPacks.isEmpty() || it.packId in enabledPacks }

    fun suggestForInput(text: String, enabledPacks: Set<String> = emptySet()): List<RomanticSticker> {
        val clean = text.trim().lowercase()
        if (clean.isEmpty()) return emptyList()
        val pool = stickersForEnabledPacks(enabledPacks)
        return pool.filter { sticker ->
            sticker.keywords.any { kw ->
                val lowerKw = kw.lowercase()
                val isEmojiOrSymbol = lowerKw.any { !it.isLetterOrDigit() }
                if (isEmojiOrSymbol) {
                    clean.contains(lowerKw)
                } else {
                    clean.length >= 2 && clean.contains(lowerKw)
                }
            }
        }.take(6)
    }
}

@Composable
fun AnimatedRomanticStickerView(
    sticker: RomanticSticker,
    isArabic: Boolean,
    size: Dp = 96.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        RomanticStickerCatalog.ensureLoaded(context)
    }

    val assetPath = if (isArabic) {
        sticker.assetPathAr ?: sticker.assetPathEn
    } else {
        sticker.assetPathEn ?: sticker.assetPathAr
    }
    if (!assetPath.isNullOrBlank()) {
        val model = remember(assetPath) {
            ImageRequest.Builder(context)
                .data("file:///android_asset/$assetPath")
                .crossfade(false)
                .build()
        }
        AsyncImage(
            model = model,
            contentDescription = if (isArabic) sticker.labelAr else sticker.labelEn,
            contentScale = ContentScale.Fit,
            modifier = modifier.size(size)
        )
        return
    }

    val transition = rememberInfiniteTransition(label = "sticker_${sticker.id}")
    val pulse by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.09f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val floatOffset by transition.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "float"
    )
    val wiggle by transition.animateFloat(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(
            animation = tween(850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wiggle"
    )
    val sparklePhase by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sparkle"
    )

    val primary = Color(sticker.primaryHex)
    val secondary = Color(sticker.secondaryHex)

    if (sticker.isAnimatedEmojiOnly) {
        Box(
            modifier = modifier
                .size(size)
                .scale(if (sticker.animStyle == StickerAnimStyle.PULSE) pulse else 1f)
                .rotate(if (sticker.animStyle == StickerAnimStyle.WIGGLE) wiggle else 0f),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(listOf(secondary.copy(alpha = 0.7f), Color.Transparent)),
                    radius = this.size.minDimension * 0.48f
                )
                if (sticker.animStyle == StickerAnimStyle.ORBIT_SPARKLE) {
                    drawCircle(
                        color = primary.copy(alpha = sparklePhase * 0.5f),
                        radius = 4.dp.toPx(),
                        center = Offset(this.size.width * 0.2f, this.size.height * 0.22f)
                    )
                    drawCircle(
                        color = primary.copy(alpha = (1.1f - sparklePhase).coerceIn(0f, 1f) * 0.6f),
                        radius = 3.dp.toPx(),
                        center = Offset(this.size.width * 0.8f, this.size.height * 0.25f)
                    )
                }
            }
            Text(
                text = sticker.emoji,
                fontSize = (size.value * 0.52f).sp,
                modifier = Modifier.padding(bottom = (floatOffset.coerceAtLeast(0f) * 0.6f).dp)
            )
        }
    } else {
        Column(
            modifier = modifier
                .size(width = size + 16.dp, height = size + 12.dp)
                .scale(if (sticker.animStyle == StickerAnimStyle.PULSE) pulse else 1f)
                .rotate(if (sticker.animStyle == StickerAnimStyle.WIGGLE) wiggle * 0.65f else 0f)
                .background(
                    brush = Brush.linearGradient(listOf(secondary, Color.White.copy(alpha = 0.92f))),
                    shape = RoundedCornerShape(24.dp)
                )
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size * 0.58f)) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = this.size.width
                    val h = this.size.height
                    val heart = Path().apply {
                        moveTo(w * 0.5f, h * 0.85f)
                        cubicTo(w * 0.1f, h * 0.58f, w * 0.1f, h * 0.2f, w * 0.34f, h * 0.2f)
                        cubicTo(w * 0.44f, h * 0.2f, w * 0.5f, h * 0.28f, w * 0.5f, h * 0.32f)
                        cubicTo(w * 0.5f, h * 0.28f, w * 0.56f, h * 0.2f, w * 0.66f, h * 0.2f)
                        cubicTo(w * 0.9f, h * 0.2f, w * 0.9f, h * 0.58f, w * 0.5f, h * 0.85f)
                        close()
                    }
                    drawPath(
                        path = heart,
                        color = primary.copy(alpha = 0.22f)
                    )
                    drawPath(
                        path = heart,
                        color = primary.copy(alpha = sparklePhase * 0.55f),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
                Text(
                    text = sticker.emoji,
                    fontSize = (size.value * 0.30f).sp,
                    modifier = Modifier.padding(
                        top = if (sticker.animStyle == StickerAnimStyle.FLOAT_BOUNCE) (floatOffset + 5f).dp else 0.dp
                    )
                )
            }
            Text(
                text = if (isArabic) sticker.labelAr else sticker.labelEn,
                style = MaterialTheme.typography.labelLarge.copy(
                    color = primary,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
        }
    }
}
