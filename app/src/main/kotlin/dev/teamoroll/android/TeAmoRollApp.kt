package dev.teamoroll.android

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import dagger.hilt.android.HiltAndroidApp
import dev.teamoroll.android.core.diagnostics.Diagnostics

@HiltAndroidApp
class TeAmoRollApp : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        // Diagnostics is installed first so startup failures are recorded. File
        // work runs on a background thread and never blocks the main thread.
        Diagnostics.install(this)
        Diagnostics.installUncaughtExceptionHandler()
    }

    /**
     * Bounded image caches keep memory use low on devices with 3 GB RAM.
     * The disk cache stays inside the app cache folder and is cleared by
     * Settings -> Clear temporary files.
     */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(0.20)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("image_cache"))
                .maxSizeBytes(80L * 1024L * 1024L)
                .build()
        }
        .crossfade(true)
        .build()
}
