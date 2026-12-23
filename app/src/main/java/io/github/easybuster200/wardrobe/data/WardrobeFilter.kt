package io.github.easybuster200.wardrobe.data

import java.text.Normalizer

private val ACCENTS = Regex("\\p{Mn}+")

/** Lower case without accents, so "algodao" finds "Algodão". */
internal fun plain(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD).replace(ACCENTS, "").lowercase()

private fun wordsOf(query: String) = plain(query).split(Regex("\\s+")).filter { it.isNotEmpty() }

/** What the wardrobe grid shows. An empty choice means "any". */
data class WardrobeFilter(
    /** A category or a sub-category. */
    val categoryId: Long? = null,
    val colors: Set<GarmentColor> = emptySet(),
    val seasons: Set<Season> = emptySet(),
    val query: String = "",
) {
    /** How many of the choices in the filter sheet are in use. */
    val sheetCount get() = colors.size + seasons.size

    private val words = wordsOf(query)

    /** True when something other than the category narrows the grid. */
    val isNarrowed get() = sheetCount > 0 || words.isNotEmpty()

    fun matches(item: Item, categories: Categories): Boolean {
        if (categoryId != null && item.categoryId != categoryId && categories.mainOf(item.categoryId)?.id != categoryId) return false
        if (colors.isNotEmpty() && item.color !in colors) return false
        if (seasons.isNotEmpty() && item.seasons and seasons.toMask() == 0) return false
        if (words.isEmpty()) return true
        val text = plain(categories.describe(item))
        return words.all { it in text }
    }
}

/** What the outfit grid shows. An empty choice means "any". */
data class OutfitFilter(
    val occasions: Set<Occasion> = emptySet(),
    val seasons: Set<Season> = emptySet(),
    val query: String = "",
) {
    val sheetCount get() = occasions.size + seasons.size

    private val words = wordsOf(query)

    /** Words are looked for in the name, the labels and the clothes in the outfit. */
    fun matches(outfit: Outfit, clothes: List<Item>, categories: Categories): Boolean {
        if (occasions.isNotEmpty() && outfit.occasions and occasions.toOccasionMask() == 0) return false
        if (seasons.isNotEmpty() && outfit.seasons and seasons.toMask() == 0) return false
        if (words.isEmpty()) return true
        val text = plain((listOf(outfit.name, outfit.labels) + clothes.map(categories::describe)).joinToString(" "))
        return words.all { it in text }
    }
}
