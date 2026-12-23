package io.github.easybuster200.wardrobe

import android.app.Application
import io.github.easybuster200.wardrobe.data.Repository
import io.github.easybuster200.wardrobe.image.Segmenter

class WardrobeApp : Application() {
    val repository by lazy { Repository(this) }
    val segmenter by lazy { Segmenter(this) }
}
