package io.github.easybuster200.wardrobe.data

enum class Category(val label: String) {
    Tops("Tops"), Bottoms("Bottoms"), Dresses("Dresses"),
    Outerwear("Outerwear"), Shoes("Shoes"), Accessories("Accessories")
}

enum class Season(val label: String) { Spring("Spring"), Summer("Summer"), Autumn("Autumn"), Winter("Winter") }

/** What an outfit is for. New ones go at the end, because outfits store their position. */
enum class Occasion(val label: String) {
    Everyday("Everyday"), Work("Work"), GoingOut("Going out"), Formal("Formal"), Sport("Sport"), Home("Home")
}

enum class GarmentColor(val label: String, val argb: Long) {
    White("White", 0xFFF7F7F5), Black("Black", 0xFF171717), Grey("Grey", 0xFF888888),
    Blue("Blue", 0xFF2A4C8F), Brown("Brown", 0xFF6F4E37), Beige("Beige", 0xFFD8C3A0),
    Red("Red", 0xFF9D3B35), Pink("Pink", 0xFFD98BA0), Orange("Orange", 0xFFC9702E),
    Yellow("Yellow", 0xFFD9B73A), Green("Green", 0xFF557A50), Purple("Purple", 0xFF6B4A85)
}

/** Seasons are stored as a bit per [Season]. */
fun Set<Season>.toMask(): Int = fold(0) { mask, s -> mask or (1 shl s.ordinal) }
fun seasonsOf(mask: Int): Set<Season> = Season.entries.filter { mask and (1 shl it.ordinal) != 0 }.toSet()

/** Occasions are stored as a bit per [Occasion]. */
fun Set<Occasion>.toOccasionMask(): Int = fold(0) { mask, o -> mask or (1 shl o.ordinal) }
fun occasionsOf(mask: Int): Set<Occasion> = Occasion.entries.filter { mask and (1 shl it.ordinal) != 0 }.toSet()
