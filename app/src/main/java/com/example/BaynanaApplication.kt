package com.example

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import com.example.core.service.BaynanaAppContainer
import com.example.core.time.EpochDayUtils
import com.example.ui.stickers.RomanticStickerCatalog
import java.util.Locale

class BaynanaApplication : Application(), ImageLoaderFactory {
    val container: BaynanaAppContainer by lazy { BaynanaAppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        val sysDefault = Locale.getDefault()
        Locale.setDefault(
            Locale.Category.FORMAT,
            EpochDayUtils.latinDigitsLocale(sysDefault.language.equals("ar", ignoreCase = true))
        )
        RomanticStickerCatalog.ensureLoaded(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .crossfade(true)
            .build()
    }
}
