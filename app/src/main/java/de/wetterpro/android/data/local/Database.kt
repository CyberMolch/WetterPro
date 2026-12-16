package de.wetterpro.android.data.local

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import de.wetterpro.android.data.model.Place
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "places")
data class PlaceEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val admin: String, val country: String, val countryCode: String, val lat: Double, val lon: Double, val elevation: Double?, val favorite: Boolean, val isGps: Boolean, val sort: Int) {
    fun model() = Place(id, name, admin, country, countryCode, lat, lon, elevation, favorite, isGps)
}
fun Place.entity(sort: Int) = PlaceEntity(id, name, admin, country, countryCode, lat, lon, elevation, favorite, isGps, sort)

/** Zuletzt geladene Daten je Ort und Datenart (weather, air, pollen, snow, alerts). */
@Entity(tableName = "cache", primaryKeys = ["placeId", "kind"], foreignKeys = [ForeignKey(PlaceEntity::class, ["id"], ["placeId"], onDelete = ForeignKey.CASCADE)])
data class CacheEntity(val placeId: Long, val kind: String, val json: String, val fetchedAt: Long)

/** Bereits gemeldete Warnungen, damit nichts doppelt benachrichtigt wird. */
@Entity(tableName = "notified")
data class NotifiedEntity(@PrimaryKey val key: String, val until: Long)

@Dao
interface PlaceDao {
    @Query("SELECT * FROM places ORDER BY isGps DESC, favorite DESC, sort, id") fun all(): Flow<List<PlaceEntity>>
    @Query("SELECT * FROM places ORDER BY isGps DESC, favorite DESC, sort, id") suspend fun list(): List<PlaceEntity>
    @Query("SELECT * FROM places WHERE id=:id") suspend fun byId(id: Long): PlaceEntity?
    @Query("SELECT * FROM places WHERE isGps=1 LIMIT 1") suspend fun gps(): PlaceEntity?
    @Insert suspend fun insert(p: PlaceEntity): Long
    @Update suspend fun update(p: PlaceEntity)
    @Query("DELETE FROM places WHERE id=:id") suspend fun delete(id: Long)
    @Query("UPDATE places SET favorite=:f WHERE id=:id") suspend fun favorite(id: Long, f: Boolean)
}

@Dao
interface CacheDao {
    @Query("SELECT * FROM cache WHERE placeId=:id") fun flow(id: Long): Flow<List<CacheEntity>>
    @Query("SELECT * FROM cache WHERE placeId=:id AND kind=:kind") suspend fun get(id: Long, kind: String): CacheEntity?
    @Upsert suspend fun put(e: CacheEntity)
    @Query("SELECT COUNT(*) FROM notified WHERE `key`=:k") suspend fun wasNotified(k: String): Int
    @Upsert suspend fun markNotified(n: NotifiedEntity)
    @Query("DELETE FROM notified WHERE until < :now") suspend fun cleanNotified(now: Long)
}

@Database(entities = [PlaceEntity::class, CacheEntity::class, NotifiedEntity::class], version = AppDatabase.VERSION, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun places(): PlaceDao
    abstract fun cache(): CacheDao

    companion object {
        const val VERSION = 1
        const val NAME = "wetterpro.db"
        /**
         * Jede Schemaänderung: VERSION erhöhen und hier eine Migration ergänzen.
         * Bewusst KEIN fallbackToDestructiveMigration(): Nutzerdaten werden nie gelöscht.
         * MigrationTest prüft, dass für jede ältere Version ein lückenloser Pfad existiert.
         */
        val MIGRATIONS: Array<Migration> = arrayOf()
        fun create(c: Context) = Room.databaseBuilder(c, AppDatabase::class.java, NAME).addMigrations(*MIGRATIONS).build()
    }
}
