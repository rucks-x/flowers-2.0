package com.rucksgames.flowers.storage

import android.content.Context
import androidx.room.Room
import com.rucksgames.flowers.core.model.AspectRatio
import com.rucksgames.flowers.core.model.Ids
import com.rucksgames.flowers.core.model.Project
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class ProjectSummary(
    val id: String,
    val name: String,
    val updatedAt: Long,
    val durationUs: Long,
    val clipCount: Int,
    val coverUri: String?,
    val aspect: String,
    val coverTimeUs: Long = 0L,
)

class ProjectRepository private constructor(context: Context) {

    private val db = Room.databaseBuilder(context.applicationContext, EditorDatabase::class.java, "editor.db")
        .addMigrations(MIGRATION_1_2)
        .fallbackToDestructiveMigration()
        .build()
    private val dao = db.projects()

    fun observeSummaries(): Flow<List<ProjectSummary>> = dao.observeAll().map { list ->
        list.map { ProjectSummary(it.id, it.name, it.updatedAt, it.durationUs, it.clipCount, it.coverUri, it.aspect, it.coverTimeUs) }
    }

    suspend fun load(id: String): Project? = withContext(Dispatchers.IO) {
        dao.get(id)?.let { runCatching { ProjectJson.decode(it.json) }.getOrNull() }
    }

    suspend fun save(project: Project) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val p = project.copy(updatedAt = now, createdAt = if (project.createdAt == 0L) now else project.createdAt)
        dao.upsert(
            ProjectEntity(
                id = p.id,
                name = p.name,
                json = ProjectJson.encode(p),
                createdAt = p.createdAt,
                updatedAt = now,
                durationUs = p.durationUs,
                clipCount = p.clips.size,
                coverUri = coverOf(p)?.first,
                aspect = p.aspect.label,
                coverTimeUs = coverOf(p)?.second ?: 0L,
            ),
        )
    }

    suspend fun create(name: String, aspect: AspectRatio): Project {
        val p = Project(id = Ids.new(), name = name, aspect = aspect)
        save(p)
        return p
    }

    /** Mídia e tempo de origem do quadro de capa escolhido. */
    private fun coverOf(p: Project): Pair<String, Long>? {
        val pos = com.rucksgames.flowers.core.timeline.TimelineMath.positionAt(p.clips, p.coverTimeUs) ?: return null
        return Pair(pos.clip.uri, pos.clip.sourceTimeAt(pos.localUs))
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) { dao.delete(id) }

    suspend fun rename(id: String, name: String) {
        val p = load(id) ?: return
        save(p.copy(name = name))
    }

    suspend fun duplicate(id: String): Project? {
        val p = load(id) ?: return null
        val copy = p.copy(id = Ids.new(), name = p.name + " (cópia)", createdAt = 0L)
        save(copy)
        return copy
    }

    companion object {
        private val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE projects ADD COLUMN coverTimeUs INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile private var instance: ProjectRepository? = null
        fun get(context: Context): ProjectRepository =
            instance ?: synchronized(this) { instance ?: ProjectRepository(context).also { instance = it } }
    }
}
