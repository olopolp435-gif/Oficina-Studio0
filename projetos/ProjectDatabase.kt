package com.example.projects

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
import com.example.scene.SceneState
import kotlinx.coroutines.flow.Flow
import java.util.UUID

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val updatedAtMs: Long,
    val objectCount: Int,
    val triangleCount: Int,
    val isAutosave: Boolean = false,
    val sceneJson: String
)

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects WHERE isAutosave = 0 ORDER BY updatedAtMs DESC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE isAutosave = 1 LIMIT 1")
    suspend fun getAutosave(): ProjectEntity?

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(project: ProjectEntity)

    @Query("UPDATE projects SET name = :name, updatedAtMs = :updatedAt WHERE id = :id")
    suspend fun rename(id: String, name: String, updatedAt: Long)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Database(entities = [ProjectEntity::class], version = 1, exportSchema = false)
abstract class ForgeDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao

    companion object {
        @Volatile private var instance: ForgeDatabase? = null

        fun getInstance(context: Context): ForgeDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ForgeDatabase::class.java,
                    "forge3d_projects.db"
                ).fallbackToDestructiveMigration(dropAllTables = true).build().also { instance = it }
            }
    }
}

class ProjectRepository(private val dao: ProjectDao) {
    val projects: Flow<List<ProjectEntity>> = dao.observeProjects()

    suspend fun saveProject(scene: SceneState): ProjectEntity {
        val json = F3DSerializer.encode(scene)
        val entity = ProjectEntity(
            id = scene.projectId,
            name = scene.projectName,
            updatedAtMs = System.currentTimeMillis(),
            objectCount = scene.objects.size,
            triangleCount = scene.totalPolygons(),
            isAutosave = false,
            sceneJson = json
        )
        dao.upsert(entity)
        return entity
    }

    suspend fun saveAsNew(scene: SceneState, newName: String): SceneState {
        val cloned = scene.copy(projectId = UUID.randomUUID().toString(), projectName = newName)
        saveProject(cloned)
        return cloned
    }

    suspend fun duplicate(projectId: String): ProjectEntity? {
        val src = dao.getById(projectId) ?: return null
        val decoded = F3DSerializer.decode(src.sceneJson)
        val copy = decoded.copy(
            projectId = UUID.randomUUID().toString(),
            projectName = "${src.name} (Cópia)"
        )
        return saveProject(copy)
    }

    suspend fun saveAutosave(scene: SceneState) {
        val json = F3DSerializer.encode(scene)
        dao.upsert(
            ProjectEntity(
                id = "autosave_slot",
                name = scene.projectName,
                updatedAtMs = System.currentTimeMillis(),
                objectCount = scene.objects.size,
                triangleCount = scene.totalPolygons(),
                isAutosave = true,
                sceneJson = json
            )
        )
    }

    suspend fun loadAutosave(): SceneState? {
        val entity = dao.getAutosave() ?: return null
        return runCatching { F3DSerializer.decode(entity.sceneJson) }.getOrNull()
    }

    suspend fun openProject(id: String): SceneState? {
        val entity = dao.getById(id) ?: return null
        return runCatching { F3DSerializer.decode(entity.sceneJson) }.getOrNull()
    }

    suspend fun renameProject(id: String, newName: String) {
        dao.rename(id, newName, System.currentTimeMillis())
    }

    suspend fun deleteProject(id: String) = dao.deleteById(id)
}
