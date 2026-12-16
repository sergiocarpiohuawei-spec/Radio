package com.carpio.radio

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import com.carpio.radio.data.Repository
import com.carpio.radio.widget.RadioWidget
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class RadioApp : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        Repository.init(this)
        // El widget muestra las 4 primeras favoritas: se redibuja cuando cambian.
        MainScope().launch {
            combine(Repository.favorites, Repository.recents) { _, _ -> }.collect { RadioWidget.refresh(this@RadioApp) }
        }
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components { add(SvgDecoder.Factory()) }
            .crossfade(true)
            .respectCacheHeaders(false)
            .build()
}
