package io.github.easybuster200.wardrobe

import android.app.Application
import io.github.easybuster200.wardrobe.data.Repository
import io.github.easybuster200.wardrobe.image.Segmenter
import io.github.easybuster200.wardrobe.update.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class WardrobeApp : Application() {
    val repository by lazy { Repository(this) }
    val segmenter by lazy { Segmenter(this) }
    val updater by lazy { Updater(this, repository, CoroutineScope(SupervisorJob() + Dispatchers.Main)) }

    override fun onCreate() {
        super.onCreate()
        updater.removeLeftovers()
    }
}
