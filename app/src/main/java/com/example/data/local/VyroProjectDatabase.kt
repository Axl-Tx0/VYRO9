package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.model.VyroProject
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "vyro_projects")
data class LocalProjectEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val projectJson: String,
    val updatedAtMs: Long,
    val syncedToCloud: Boolean = false
)

@Dao
interface LocalProjectDao {
    @Query("SELECT * FROM vyro_projects WHERE userId = :userId ORDER BY updatedAtMs DESC")
    fun observeProjects(userId: String): Flow<List<LocalProjectEntity>>

    @Query("SELECT * FROM vyro_projects WHERE id = :projectId LIMIT 1")
    suspend fun getProjectById(projectId: String): LocalProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(entity: LocalProjectEntity)

    @Query("DELETE FROM vyro_projects WHERE id = :projectId")
    suspend fun deleteProjectById(projectId: String)
}

@Database(entities = [LocalProjectEntity::class], version = 1, exportSchema = false)
abstract class VyroProjectDatabase : RoomDatabase() {
    abstract fun projectDao(): LocalProjectDao

    companion object {
        @Volatile
        private var INSTANCE: VyroProjectDatabase? = null

        fun getInstance(context: Context): VyroProjectDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VyroProjectDatabase::class.java,
                    "vyro9_studio.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

object VyroProjectSerializer {
    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val projectAdapter by lazy {
        moshi.adapter(VyroProject::class.java).indent("  ")
    }

    fun toJson(project: VyroProject): String = projectAdapter.toJson(project)

    fun fromJson(json: String): VyroProject? = try {
        projectAdapter.fromJson(json)
    } catch (_: Exception) {
        null
    }
}
