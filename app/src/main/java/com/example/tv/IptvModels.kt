package com.example.tv

data class TvStreamLink(
    val url: String,
    val quality: String = "SD", // "HD", "FHD", "SD"
    val referrer: String? = null,
    val userAgent: String? = null,
    val isGeoBlocked: Boolean = false,
    val isNot24x7: Boolean = false,
) {
    val isHd: Boolean get() = quality.equals("HD", true) || quality.equals("FHD", true) || quality.equals("4K", true)
}

data class TvChannel(
    val id: String,
    val name: String,
    val logoUrl: String?,
    val category: String,
    val country: String,
    val language: String,
    val streams: List<TvStreamLink>,
    val isGeoBlocked: Boolean = false,
    val isNot24x7: Boolean = false,
) {
    val hasHd: Boolean get() = streams.any { it.isHd }
    val hasBackupLinks: Boolean get() = streams.size > 1
    val primaryStream: TvStreamLink? get() = streams.firstOrNull()
    val metaLine: String
        get() = listOfNotNull(
            category.takeIf { it.isNotBlank() },
            language.takeIf { it.isNotBlank() },
            country.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
}

enum class TvTab {
    LIVE,
    FAVORITES,
    SETTINGS,
}

enum class TvSortOrder(val label: String) {
    DEFAULT("Default"),
    A_TO_Z("A to Z"),
    Z_TO_A("Z to A"),
}

data class TvFilterState(
    val selectedCategory: String = "All",
    val selectedCountry: String = "All",
    val sortOrder: TvSortOrder = TvSortOrder.DEFAULT,
    val favoritesOnly: Boolean = false,
    val hdOnly: Boolean = false,
    val multiStreamOnly: Boolean = false,
) {
    val activeSheetFilterCount: Int
        get() = (if (selectedCategory != "All") 1 else 0) +
            (if (selectedCountry != "All") 1 else 0) +
            (if (sortOrder != TvSortOrder.DEFAULT) 1 else 0) +
            (if (favoritesOnly) 1 else 0) +
            (if (hdOnly) 1 else 0) +
            (if (multiStreamOnly) 1 else 0)
}

sealed interface TvUiState {
    data object Loading : TvUiState
    data class Error(val message: String) : TvUiState
    data class Success(val channels: List<TvChannel>) : TvUiState
}
