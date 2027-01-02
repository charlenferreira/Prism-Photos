package com.charlenferreira.prism

import android.app.Application
import android.graphics.Bitmap
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.allowHardware
import coil3.request.bitmapConfig
import coil3.request.crossfade
import com.charlenferreira.prism.data.repository.PhotoRepository
import com.charlenferreira.prism.data.repository.SettingsRepository
import com.charlenferreira.prism.data.repository.UpdateRepository

class PrismApplication : Application(), SingletonImageLoader.Factory {

    val photoRepository: PhotoRepository by lazy {
        PhotoRepository(applicationContext)
    }

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(applicationContext)
    }

    val updateRepository: UpdateRepository by lazy {
        UpdateRepository()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25)
                    .strongReferencesEnabled(true)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("prism_thumb_cache"))
                    .maxSizeBytes(128L * 1024L * 1024L)
                    .build()
            }
            .bitmapConfig(Bitmap.Config.RGB_565)
            .allowHardware(true)
            .crossfade(false)
            .build()
    }
}

