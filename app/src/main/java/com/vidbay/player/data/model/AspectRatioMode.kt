package com.vidbay.player.data.model

enum class AspectRatioMode(val key: String, val label: String) {
    FIT("fit", "Fit"),
    FILL_CROP("fill_crop", "Fill / Crop"),
    STRETCH("stretch", "Stretch");

    fun next(): AspectRatioMode = when (this) {
        FIT -> FILL_CROP
        FILL_CROP -> STRETCH
        STRETCH -> FIT
    }

    companion object {
        fun fromKey(key: String?): AspectRatioMode =
            entries.firstOrNull { it.key == key } ?: FIT
    }
}
