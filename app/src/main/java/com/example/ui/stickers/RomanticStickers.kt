package com.example.ui.stickers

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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    val isAnimatedEmojiOnly: Boolean = false
)

object RomanticStickerCatalog {
    val stickerPacks: List<StickerPackInfo> = listOf(
        StickerPackInfo("hearts", "قلوب رومانسية", "Sweet Hearts", "💖"),
        StickerPackInfo("bears", "دبدوب العسل", "Mochi Bears", "🧸"),
        StickerPackInfo("bunnies", "أرنوب الدلع", "Milky Bunnies", "🐰"),
        StickerPackInfo("cats", "قطط كيوت", "Cozy Cats", "🐱"),
        StickerPackInfo("egyptian", "إيموجي مصري", "Egyptian Vibes", "🥰")
    )

    val allStickers: List<RomanticSticker> = listOf(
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
            keywords = listOf("بحبك", "love", "heart", "قلب", "حبيبي", "حبيبتي")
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
            keywords = listOf("وحشتني", "وحشتيني", "miss", "مفتقدك", "فينك")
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
            keywords = listOf("بوسة", "kiss", "muah", "مواه", "أمواه")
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
            keywords = listOf("حضن", "hug", "دفا", "cuddle", "تعبان")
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
            keywords = listOf("اسف", "آسف", "حقك", "sorry", "زعلان", "زعلانة")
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
            keywords = listOf("صباح", "morning", "قهوة", "coffee", "شاي", "صاحي")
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
            keywords = listOf("مبروك", "عيد", "سنة", "anniversary", "happy", "فرح")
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
            keywords = listOf("تصبح", "night", "نوم", "sleep", "قمر", "مساء")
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
            keywords = listOf("قهوة", "coffee", "شاي", "فطار")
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
            keywords = listOf("❤️", "قلب", "love"),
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
            keywords = listOf("فرحان", "سعيد", "happy", "cute", "قمر", "روحي"),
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
            keywords = listOf("مكسوف", "shy", "blush", "حلو", "جميل"),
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
            keywords = listOf("تحفة", "قمر", "wow", "amazing", "شياكة"),
            isAnimatedEmojiOnly = true
        )
    )

    fun findById(id: String?): RomanticSticker? = allStickers.find { it.id == id }

    fun stickersForEnabledPacks(enabledPacks: Set<String>): List<RomanticSticker> =
        allStickers.filter { enabledPacks.isEmpty() || it.packId in enabledPacks }

    fun suggestForInput(text: String): List<RomanticSticker> {
        val clean = text.trim().lowercase()
        if (clean.length < 2) return emptyList()
        return allStickers.filter { sticker ->
            sticker.keywords.any { kw -> clean.contains(kw.lowercase()) }
        }.take(5)
    }
}

@Composable
fun AnimatedRomanticStickerView(
    sticker: RomanticSticker,
    isArabic: Boolean,
    size: Dp = 96.dp,
    modifier: Modifier = Modifier
) {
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
