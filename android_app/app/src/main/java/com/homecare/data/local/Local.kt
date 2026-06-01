package com.homecare.data.local

import android.content.Context
import androidx.room.*

@Entity(tableName = "session")
data class SessionEntity(@PrimaryKey val id: Int = 1, val token: String, val role: String, val userId: Int)

@Entity(tableName = "homes")
data class HomeCacheEntity(
    @PrimaryKey val id: Int,
    val ownerId: Int,
    val name: String,
    val city: String,
    val address: String,
    val description: String,
    val pricePerMonth: Double,
    val contactName: String,
    val contactPhone: String,
    val availabilityStatus: String,
    val roomsAvailable: Int,
    val totalRooms: Int,
    val careType: String,
    val rating: Double,
    val approved: Boolean
)

@Dao
interface SessionDao {
    @Query("SELECT * FROM session WHERE id = 1") suspend fun get(): SessionEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun save(session: SessionEntity)
    @Query("DELETE FROM session") suspend fun clear()
}

@Dao
interface HomeCacheDao {
    @Query("SELECT * FROM homes") suspend fun all(): List<HomeCacheEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveAll(items: List<HomeCacheEntity>)
    @Query("DELETE FROM homes") suspend fun clear()
}

@Database(entities = [SessionEntity::class, HomeCacheEntity::class], version = 2)
abstract class AppDb : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
    abstract fun homeDao(): HomeCacheDao

    companion object {
        @Volatile private var INSTANCE: AppDb? = null
        fun get(context: Context): AppDb = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(context, AppDb::class.java, "homecare.db")
                .fallbackToDestructiveMigration()
                .build()
                .also { INSTANCE = it }
        }
    }
}
