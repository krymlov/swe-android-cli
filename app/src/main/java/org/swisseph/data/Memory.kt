package org.swisseph.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/*
 * Stage 6: what the app remembers (ARCHITECTURE.md, 8). Places and moments may be dates and places of birth:
 * the whole database stays out of the backups (res/xml/backup_rules.xml, data_extraction_rules.xml).
 */

/** a finished run; the output itself is not kept, running the line again gives it */
@Entity(tableName = "run", indices = [Index("at")])
data class RunRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val line: String,
    val at: Long,
    val millis: Long,
    val exitCode: Int,
    val pinned: Boolean = false,
    /** the preset the line came from, as it was called then */
    val presetName: String? = null,
    /** its [CommandRow.id], if it was the user's own: two of them may have the same name */
    val presetId: Long? = null,
    /** its key, if it was a built-in one. Both null with a name: a run of before 23.12.2026 */
    val presetKey: String? = null,
)

/** the same coordinates are one row: a new use only moves it up */
@Entity(tableName = "place", indices = [Index(value = ["longitude", "latitude", "altitude"], unique = true)])
data class PlaceRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String? = null,
    val longitude: Double,
    val latitude: Double,
    val altitude: Double,
    val favorite: Boolean = false,
    val usedAt: Long,
)

/** [args] are the options of the moment as the builder writes them (`-b1.1.2000 -ut12:00`) */
@Entity(tableName = "moment", indices = [Index(value = ["args"], unique = true)])
data class MomentRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val args: String,
    val name: String? = null,
    /** the time zone the builder showed the time in; null = UT */
    val zone: String? = null,
    val favorite: Boolean = false,
    val usedAt: Long,
)

/** a preset of the user's own: a tile on the page of presets */
@Entity(tableName = "command")
data class CommandRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val line: String,
    val pinned: Boolean = false,
    val position: Int = 0,
    /** columns the tile takes: 1 or 2 */
    val size: Int = 1,
)

@Dao
interface MemoryDao {
    @Query("SELECT * FROM run ORDER BY pinned DESC, at DESC")
    fun runs(): Flow<List<RunRow>>

    @Insert
    suspend fun insert(run: RunRow): Long

    @Query("UPDATE run SET pinned = :pinned WHERE id = :id")
    suspend fun pinRun(id: Long, pinned: Boolean)

    @Query("DELETE FROM run WHERE id = :id")
    suspend fun deleteRun(id: Long)

    /** keeps the [limit] newest of the runs that are not pinned */
    @Query("DELETE FROM run WHERE pinned = 0 AND id NOT IN (SELECT id FROM run WHERE pinned = 0 ORDER BY at DESC LIMIT :limit)")
    suspend fun trimRuns(limit: Int)

    @Query("SELECT * FROM place ORDER BY favorite DESC, usedAt DESC")
    fun places(): Flow<List<PlaceRow>>

    @Query("SELECT * FROM place WHERE longitude = :longitude AND latitude = :latitude AND altitude = :altitude")
    suspend fun place(longitude: Double, latitude: Double, altitude: Double): PlaceRow?

    @Insert
    suspend fun insert(place: PlaceRow): Long

    @Update
    suspend fun update(place: PlaceRow)

    @Query("DELETE FROM place WHERE id = :id")
    suspend fun deletePlace(id: Long)

    @Query("SELECT * FROM moment ORDER BY favorite DESC, usedAt DESC")
    fun moments(): Flow<List<MomentRow>>

    @Query("SELECT * FROM moment WHERE args = :args")
    suspend fun moment(args: String): MomentRow?

    @Insert
    suspend fun insert(moment: MomentRow): Long

    @Update
    suspend fun update(moment: MomentRow)

    @Query("DELETE FROM moment WHERE id = :id")
    suspend fun deleteMoment(id: Long)

    @Query("SELECT * FROM command ORDER BY pinned DESC, position, id")
    fun commands(): Flow<List<CommandRow>>

    @Insert
    suspend fun insert(command: CommandRow): Long

    @Update
    suspend fun update(command: CommandRow)

    /** a new order in one write: the tiles do not jump through the steps between */
    @Update
    suspend fun update(commands: List<CommandRow>)

    @Query("DELETE FROM command WHERE id = :id")
    suspend fun deleteCommand(id: Long)

    /** a place used again moves up; a name given now replaces none, never the reverse */
    @Transaction
    suspend fun usePlace(longitude: Double, latitude: Double, altitude: Double, name: String?, at: Long) {
        val old = place(longitude, latitude, altitude)
        if (old == null) insert(PlaceRow(name = name, longitude = longitude, latitude = latitude, altitude = altitude, usedAt = at))
        else update(old.copy(name = name ?: old.name, usedAt = at))
    }

    @Transaction
    suspend fun useMoment(args: String, zone: String?, at: Long) {
        val old = moment(args)
        if (old == null) insert(MomentRow(args = args, zone = zone, usedAt = at))
        else update(old.copy(zone = zone, usedAt = at))
    }

    /** "Clear history": what is pinned or a favourite stays, the saved presets too */
    @Transaction
    suspend fun clearHistory() {
        clearRuns()
        clearPlaces()
        clearMoments()
    }

    @Query("DELETE FROM run WHERE pinned = 0")
    suspend fun clearRuns()

    @Query("DELETE FROM place WHERE favorite = 0")
    suspend fun clearPlaces()

    @Query("DELETE FROM moment WHERE favorite = 0")
    suspend fun clearMoments()
}

@Database(entities = [RunRow::class, PlaceRow::class, MomentRow::class, CommandRow::class], version = MemoryDb.VERSION)
abstract class MemoryDb : RoomDatabase() {
    abstract fun dao(): MemoryDao

    companion object {
        const val NAME = "memory.db"

        /** a change of a table is a new version with a [Migration]; its schema is written to app/schemas and goes to git */
        const val VERSION = 3

        /** 21.12.2026: a run keeps the name of its preset, and no longer the first lines of its output */
        private val NAMES_OF_PRESETS = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE `run_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `line` TEXT NOT NULL, `at` INTEGER NOT NULL, " +
                        "`millis` INTEGER NOT NULL, `exitCode` INTEGER NOT NULL, `pinned` INTEGER NOT NULL, `presetName` TEXT)",
                )
                db.execSQL(
                    "INSERT INTO `run_new` (`id`, `line`, `at`, `millis`, `exitCode`, `pinned`) " +
                        "SELECT `id`, `line`, `at`, `millis`, `exitCode`, `pinned` FROM `run`",
                )
                db.execSQL("DROP TABLE `run`")
                db.execSQL("ALTER TABLE `run_new` RENAME TO `run`")
                db.execSQL("CREATE INDEX `index_run_at` ON `run` (`at`)")
            }
        }

        /** 23.12.2026: a run knows its preset by the id or the key; what the old runs came from is told by their names, as before */
        private val IDS_OF_PRESETS = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `run` ADD COLUMN `presetId` INTEGER")
                db.execSQL("ALTER TABLE `run` ADD COLUMN `presetKey` TEXT")
            }
        }

        val MIGRATIONS = arrayOf(NAMES_OF_PRESETS, IDS_OF_PRESETS)

        fun open(context: Context, name: String = NAME): MemoryDb =
            Room.databaseBuilder(context, MemoryDb::class.java, name).addMigrations(*MIGRATIONS).build()
    }
}
