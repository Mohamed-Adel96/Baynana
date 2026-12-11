package com.example

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import com.example.core.service.BaynanaAppContainer
import com.example.ui.stickers.RomanticStickerCatalog

class BaynanaApplication : Application(), ImageLoaderFactory {
    val container: BaynanaAppContainer by lazy { BaynanaAppContainer(this) }

    override fun onCreate() {
        super.onCreate()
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
