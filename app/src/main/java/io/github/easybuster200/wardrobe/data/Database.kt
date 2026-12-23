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
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "items")
data class Item(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** File name of the picture shown: a cutout PNG, or the original JPEG. */
    val image: String,
    val isCutout: Boolean,
    /** File name of the untouched photo. */
    val photo: String,
    val category: Category,
    val color: GarmentColor? = null,
    val seasons: Int = 0,
    val notes: String = "",
    val createdAt: Long,
    /** Where the cutout sits in the photo. Null for photos, and for cutouts made before version 1.1. */
    val cropLeft: Int? = null,
    val cropTop: Int? = null,
) {
    /** What TalkBack says, for example "Tops, brown, wool jumper". */
    val description: String
        get() = listOfNotNull(category.label, color?.label?.lowercase(), notes.takeIf { it.isNotBlank() })
            .joinToString(", ")
}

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

    @Query("DELETE FROM pieces") suspend fun clearPieces()
    @Query("DELETE FROM outfits") suspend fun clearOutfits()
    @Query("DELETE FROM items") suspend fun clearItems()
}

// Future schema changes must add a migration: app updates keep this database.
@Database(
    entities = [Item::class, Outfit::class, Piece::class], version = 3, exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class WardrobeDatabase : RoomDatabase() {
    abstract fun dao(): WardrobeDao
}
