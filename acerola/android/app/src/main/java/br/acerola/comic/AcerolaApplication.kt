package br.acerola.comic

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import br.acerola.comic.coil.PageFetcherFactory
import br.acerola.comic.common.activity.ErrorActivity
import br.acerola.comic.service.reader.ReaderProcessor
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.svg.SvgDecoder
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class AcerolaApplication :
    Application(),
    Configuration.Provider,
    SingletonImageLoader.Factory {
    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override fun onCreate() {
        // First, so even a failure loading the native library lands on the error screen.
        ErrorActivity.installCrashHandler(this)
        System.loadLibrary("acerola")
        super.onCreate()
    }

    @Inject
    lateinit var readerProcessor: ReaderProcessor

    override val workManagerConfiguration: Configuration
        get() =
            Configuration
                .Builder()
                .setWorkerFactory(workerFactory)
                .build()

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader
            .Builder(context)
            .components {
                add(SvgDecoder.Factory())
                add(PageFetcherFactory(readerProcessor))
            }.build()
}
