package com.vidbay.player.data.model

enum class SortOption(val key: String, val label: String) {
    DATE_DESC("date_desc", "Terbaru"),
    NAME_ASC("name_asc", "Nama (A-Z)"),
    SIZE_DESC("size_desc", "Ukuran Terbesar"),
    DURATION_DESC("duration_desc", "Durasi Terlama");

    companion object {
        fun fromKey(key: String?): SortOption =
            entries.firstOrNull { it.key == key } ?: DATE_DESC
    }
}
