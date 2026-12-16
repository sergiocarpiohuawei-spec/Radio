package com.carpio.radio

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import com.carpio.radio.data.Repository

class RadioApp : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        Repository.init(this)
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components { add(SvgDecoder.Factory()) }
            .crossfade(true)
            .respectCacheHeaders(false)
            .build()
}
