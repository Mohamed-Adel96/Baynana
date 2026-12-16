package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.AppThemeVariant
import com.example.ui.theme.LocalAppThemeVariant
import java.util.Locale

@DrawableRes
fun resolveZodiacDrawableRes(zodiacId: String, variant: AppThemeVariant): Int {
    val id = zodiacId.trim().lowercase(Locale.US)
    return when (variant) {
        AppThemeVariant.LIGHT, AppThemeVariant.ROMANTIC_DAY -> when (id) {
            "aries" -> R.drawable.zodiac_aries_light
            "taurus" -> R.drawable.zodiac_taurus_light
            "gemini" -> R.drawable.zodiac_gemini_light
            "cancer" -> R.drawable.zodiac_cancer_light
            "leo" -> R.drawable.zodiac_leo_light
            "virgo" -> R.drawable.zodiac_virgo_light
            "libra" -> R.drawable.zodiac_libra_light
            "scorpio" -> R.drawable.zodiac_scorpio_light
            "sagittarius" -> R.drawable.zodiac_sagittarius_light
            "capricorn" -> R.drawable.zodiac_capricorn_light
            "aquarius" -> R.drawable.zodiac_aquarius_light
            else -> R.drawable.zodiac_pisces_light
        }
        AppThemeVariant.DARK -> when (id) {
            "aries" -> R.drawable.zodiac_aries_dark
            "taurus" -> R.drawable.zodiac_taurus_dark
            "gemini" -> R.drawable.zodiac_gemini_dark
            "cancer" -> R.drawable.zodiac_cancer_dark
            "leo" -> R.drawable.zodiac_leo_dark
            "virgo" -> R.drawable.zodiac_virgo_dark
            "libra" -> R.drawable.zodiac_libra_dark
            "scorpio" -> R.drawable.zodiac_scorpio_dark
            "sagittarius" -> R.drawable.zodiac_sagittarius_dark
            "capricorn" -> R.drawable.zodiac_capricorn_dark
            "aquarius" -> R.drawable.zodiac_aquarius_dark
            else -> R.drawable.zodiac_pisces_dark
        }
        AppThemeVariant.BURGUNDY -> when (id) {
            "aries" -> R.drawable.zodiac_aries_burgundy
            "taurus" -> R.drawable.zodiac_taurus_burgundy
            "gemini" -> R.drawable.zodiac_gemini_burgundy
            "cancer" -> R.drawable.zodiac_cancer_burgundy
            "leo" -> R.drawable.zodiac_leo_burgundy
            "virgo" -> R.drawable.zodiac_virgo_burgundy
            "libra" -> R.drawable.zodiac_libra_burgundy
            "scorpio" -> R.drawable.zodiac_scorpio_burgundy
            "sagittarius" -> R.drawable.zodiac_sagittarius_burgundy
            "capricorn" -> R.drawable.zodiac_capricorn_burgundy
            "aquarius" -> R.drawable.zodiac_aquarius_burgundy
            else -> R.drawable.zodiac_pisces_burgundy
        }
    }
}

@Composable
fun ZodiacThemeIcon(
    zodiacId: String,
    contentDescription: String?,
    size: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    val variant = LocalAppThemeVariant.current
    val resId = resolveZodiacDrawableRes(zodiacId, variant)
    Image(
        painter = painterResource(id = resId),
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.24f))
    )
}
