package com.loveconnect.app

import android.app.Application
import android.os.Build
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import com.loveconnect.app.update.AppUpdateCheckWorker
import com.loveconnect.app.worker.DailyBackupAndPruneWorker
import dagger.hilt.android.HiltAndroidApp
import org.maplibre.android.MapLibre

@HiltAndroidApp
class LoveConnectApplication : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        runCatching { MapLibre.getInstance(this) }
        runCatching { AppUpdateCheckWorker.schedule(this) }
        runCatching { DailyBackupAndPruneWorker.schedule(this) }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(AnimatedImageDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .build()
    }
}
