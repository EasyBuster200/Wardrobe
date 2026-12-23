package io.github.easybuster200.wardrobe.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** A category, or a sub-category when [parentId] names the category it belongs to. */
@Entity(
    tableName = "categories",
    foreignKeys = [ForeignKey(entity = Category::class, parentColumns = ["id"], childColumns = ["parentId"])],
    indices = [Index("parentId")],
)
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Order among the categories, or among the sub-categories of one category. */
    val position: Int,
    val parentId: Long? = null,
)

/** What a new wardrobe starts with. All of it can be changed in the app. */
val STARTING_CATEGORIES: List<Category> = buildList {
    listOf(
        "Tops" to listOf("T-shirts", "Long sleeves", "Shirts", "Polos", "Tank tops", "Jumpers", "Hoodies"),
        "Bottoms" to listOf("Jeans", "Trousers", "Shorts", "Skirts", "Leggings", "Joggers"),
        "Dresses" to listOf("Short dresses", "Long dresses", "Jumpsuits"),
        "Outerwear" to listOf("Jackets", "Coats", "Blazers", "Raincoats", "Gilets"),
        "Shoes" to listOf("Trainers", "Boots", "Sandals", "Formal shoes", "Heels"),
        "Accessories" to listOf("Bags", "Belts", "Hats", "Scarves", "Watches", "Sunglasses", "Jewellery"),
    ).forEachIndexed { position, (name, subs) ->
        val id = size + 1L
        add(Category(id, name, position))
        subs.forEachIndexed { i, sub -> add(Category(size + 1L, sub, i, id)) }
    }
}

/** All categories, with the ways the app looks things up in them. */
class Categories(val all: List<Category>) {
    private val byId = all.associateBy { it.id }
    val mains = all.filter { it.parentId == null }.sortedBy { it.position }
    private val subs = all.filter { it.parentId != null }.sortedBy { it.position }.groupBy { it.parentId }

    operator fun get(id: Long?): Category? = byId[id]

    fun subsOf(main: Long?): List<Category> = subs[main].orEmpty()

    /** The categories of [parentId], or the main ones when it is null. */
    fun under(parentId: Long?): List<Category> = if (parentId == null) mains else subsOf(parentId)

    /** The main category that [id] is, or belongs to. */
    fun mainOf(id: Long?): Category? = byId[id]?.let { if (it.parentId == null) it else byId[it.parentId] }

    /** [id] itself when it is a sub-category. Clothes from before version 1.4 may not have one. */
    fun subOf(id: Long?): Category? = byId[id]?.takeIf { it.parentId != null }

    /** What TalkBack says and search looks through, for example "Tops, Jumpers, brown, wool". */
    fun describe(item: Item): String = listOfNotNull(
        mainOf(item.categoryId)?.name, subOf(item.categoryId)?.name, item.color?.label?.lowercase(),
        item.notes.takeIf { it.isNotBlank() },
    ).joinToString(", ")

    /** Why [name] can't be used under [parentId], or null if it can. [except] is the one being renamed. */
    fun problemWith(name: String, parentId: Long?, except: Long? = null): String? = when {
        name.isBlank() -> "Enter a name."
        under(parentId).any { it.id != except && plain(it.name.trim()) == plain(name.trim()) } -> "There is already one called ${name.trim()}."
        else -> null
    }
}
