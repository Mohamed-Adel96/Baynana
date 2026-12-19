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
        // Hearts pack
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
        // Bears pack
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
        // Bunnies pack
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
        // Cats pack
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
        // Egyptian Vibes animated emojis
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
        )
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
