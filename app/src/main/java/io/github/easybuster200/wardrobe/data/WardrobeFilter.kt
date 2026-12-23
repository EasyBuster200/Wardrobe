package io.github.easybuster200.wardrobe.data

import java.text.Normalizer

/** What the wardrobe grid shows. An empty choice means "any". */
data class WardrobeFilter(
    val category: Category? = null,
    val colors: Set<GarmentColor> = emptySet(),
    val seasons: Set<Season> = emptySet(),
    val query: String = "",
) {
    /** How many of the choices in the filter sheet are in use. */
    val sheetCount get() = colors.size + seasons.size

    private val words = plain(query).split(Regex("\\s+")).filter { it.isNotEmpty() }

    /** True when something other than the category narrows the grid. */
    val isNarrowed get() = sheetCount > 0 || words.isNotEmpty()

    fun matches(item: Item): Boolean {
        if (category != null && item.category != category) return false
        if (colors.isNotEmpty() && item.color !in colors) return false
        if (seasons.isNotEmpty() && item.seasons and seasons.toMask() == 0) return false
        if (words.isEmpty()) return true
        val text = plain(item.description)
        return words.all { it in text }
    }

    private companion object {
        val ACCENTS = Regex("\\p{Mn}+")

        /** Lower case without accents, so "algodao" finds "Algodão". */
        fun plain(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD).replace(ACCENTS, "").lowercase()
    }
}
