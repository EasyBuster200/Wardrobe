package io.github.easybuster200.wardrobe.data

import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "items",
    foreignKeys = [ForeignKey(entity = Category::class, parentColumns = ["id"], childColumns = ["categoryId"])],
    indices = [Index("categoryId")],
)
data class Item(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** File name of the picture shown: a cutout PNG, or the original JPEG. */
    val image: String,
    val isCutout: Boolean,
    /** File name of the untouched photo. */
    val photo: String,
    /** A sub-category. Clothes from before version 1.4 may point at a main category instead. */
    val categoryId: Long,
    val color: GarmentColor? = null,
    val seasons: Int = 0,
    val notes: String = "",
    val createdAt: Long,
    /** Where the cutout sits in the photo. Null for photos, and for cutouts made before version 1.1. */
    val cropLeft: Int? = null,
    val cropTop: Int? = null,
)

@Entity(tableName = "outfits")
data class Outfit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
    @ColumnInfo(defaultValue = "0") val occasions: Int = 0,
    @ColumnInfo(defaultValue = "0") val seasons: Int = 0,
) {
    /** The occasions and seasons in words, for example "Work, Autumn". */
    val labels: String
        get() = (occasionsOf(occasions).map { it.label } + seasonsOf(seasons).map { it.label }).joinToString()
}

/** One garment on an outfit's canvas. Positions are fractions of the canvas, so they suit any screen. */
@Entity(
    tableName = "pieces",
    foreignKeys = [
        ForeignKey(entity = Outfit::class, parentColumns = ["id"], childColumns = ["outfitId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Item::class, parentColumns = ["id"], childColumns = ["itemId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("outfitId"), Index("itemId")],
)
data class Piece(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val outfitId: Long,
    val itemId: Long,
    val x: Float,
    val y: Float,
    val width: Float,
    val rotation: Float,
    val z: Int,
)

@Dao
interface WardrobeDao {
    @Query("SELECT * FROM items ORDER BY createdAt DESC") fun items(): Flow<List<Item>>
    @Query("SELECT * FROM outfits ORDER BY createdAt DESC") fun outfits(): Flow<List<Outfit>>
    @Query("SELECT * FROM pieces ORDER BY z") fun pieces(): Flow<List<Piece>>

    @Query("SELECT * FROM items") suspend fun allItems(): List<Item>
    @Query("SELECT * FROM outfits") suspend fun allOutfits(): List<Outfit>
    @Query("SELECT * FROM pieces ORDER BY z") suspend fun allPieces(): List<Piece>

    @Query("SELECT * FROM items WHERE id = :id") suspend fun item(id: Long): Item?
    @Query("SELECT * FROM outfits WHERE id = :id") suspend fun outfit(id: Long): Outfit?
    @Query("SELECT * FROM pieces WHERE outfitId = :outfitId ORDER BY z") suspend fun piecesOf(outfitId: Long): List<Piece>
    @Query(
        "SELECT DISTINCT outfits.* FROM outfits JOIN pieces ON pieces.outfitId = outfits.id " +
            "WHERE pieces.itemId = :itemId ORDER BY outfits.name"
    )
    suspend fun outfitsUsing(itemId: Long): List<Outfit>

    @Insert suspend fun insertItem(item: Item): Long
    @Insert suspend fun insertItems(items: List<Item>)
    @Update suspend fun updateItem(item: Item)
    @Query("DELETE FROM items WHERE id = :id") suspend fun deleteItem(id: Long)

    @Insert suspend fun insertOutfit(outfit: Outfit): Long
    @Insert suspend fun insertOutfits(outfits: List<Outfit>)
    @Update suspend fun updateOutfit(outfit: Outfit)
    @Query("DELETE FROM outfits WHERE id = :id") suspend fun deleteOutfit(id: Long)

    @Insert suspend fun insertPieces(pieces: List<Piece>)
    @Query("SELECT * FROM pieces WHERE itemId = :itemId") suspend fun piecesUsing(itemId: Long): List<Piece>
    @Update suspend fun updatePieces(pieces: List<Piece>)
    @Query("DELETE FROM pieces WHERE outfitId = :outfitId") suspend fun deletePieces(outfitId: Long)

    @Query("SELECT * FROM categories") fun categories(): Flow<List<Category>>
    @Query("SELECT * FROM categories") suspend fun allCategories(): List<Category>
    @Insert suspend fun insertCategory(category: Category): Long
    @Insert suspend fun insertCategories(categories: List<Category>)
    @Update suspend fun updateCategories(categories: List<Category>)
    @Query("DELETE FROM categories WHERE id = :id") suspend fun deleteCategory(id: Long)
    @Query("SELECT COUNT(*) FROM items WHERE categoryId IN (:ids)") suspend fun countIn(ids: List<Long>): Int
    @Query("UPDATE items SET categoryId = :to WHERE categoryId IN (:from)") suspend fun moveItems(from: List<Long>, to: Long)

    @Query("DELETE FROM pieces") suspend fun clearPieces()
    @Query("DELETE FROM outfits") suspend fun clearOutfits()
    @Query("DELETE FROM items") suspend fun clearItems()
    @Query("DELETE FROM categories") suspend fun clearCategories()
}

// Future schema changes must add a migration: app updates keep this database.
@Database(
    entities = [Item::class, Outfit::class, Piece::class, Category::class], version = 4, exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class WardrobeDatabase : RoomDatabase() {
    abstract fun dao(): WardrobeDao
}

private fun addStartingCategories(db: SupportSQLiteDatabase) = STARTING_CATEGORIES.forEach {
    db.execSQL("INSERT INTO categories (id, name, position, parentId) VALUES (?, ?, ?, ?)", arrayOf<Any?>(it.id, it.name, it.position, it.parentId))
}

/** Fills the categories of a brand new wardrobe. */
val START_WITH_CATEGORIES = object : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) = addStartingCategories(db)
}

/** Version 1.4: categories move from a fixed list of names into a table of their own. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE categories (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, position INTEGER NOT NULL, " +
                "parentId INTEGER, FOREIGN KEY(parentId) REFERENCES categories(id) ON UPDATE NO ACTION ON DELETE NO ACTION)"
        )
        db.execSQL("CREATE INDEX index_categories_parentId ON categories (parentId)")
        addStartingCategories(db)
        // The old names are those of the main categories. SQLite can't change a column, so the table is rebuilt.
        db.execSQL(
            "CREATE TABLE items_new (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, image TEXT NOT NULL, isCutout INTEGER NOT NULL, " +
                "photo TEXT NOT NULL, categoryId INTEGER NOT NULL, color TEXT, seasons INTEGER NOT NULL, notes TEXT NOT NULL, " +
                "createdAt INTEGER NOT NULL, cropLeft INTEGER, cropTop INTEGER, " +
                "FOREIGN KEY(categoryId) REFERENCES categories(id) ON UPDATE NO ACTION ON DELETE NO ACTION)"
        )
        db.execSQL(
            "INSERT INTO items_new SELECT id, image, isCutout, photo, " +
                "(SELECT c.id FROM categories c WHERE c.name = items.category AND c.parentId IS NULL), " +
                "color, seasons, notes, createdAt, cropLeft, cropTop FROM items"
        )
        db.execSQL("DROP TABLE items")
        db.execSQL("ALTER TABLE items_new RENAME TO items")
        db.execSQL("CREATE INDEX index_items_categoryId ON items (categoryId)")
    }
}
