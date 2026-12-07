package com.example.data.repository

import com.example.data.local.ProjectDao
import com.example.data.local.ProjectEntity
import com.example.domain.engine.TimelineEngine
import com.example.domain.model.Project
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

data class ProjectSummary(
    val id: String,
    val name: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val canvasWidth: Int,
    val canvasHeight: Int,
    val frameRate: Int,
    val durationMs: Long,
    val thumbnailPath: String?,
    val hasAutosaveRecovery: Boolean
)

class ProjectRepository(private val projectDao: ProjectDao) {

    val recentProjects: Flow<List<ProjectSummary>> = projectDao.observeAllProjects().map { entities ->
        entities.map { entity ->
            ProjectSummary(
                id = entity.id,
                name = entity.name,
                createdAtMs = entity.createdAtMs,
                updatedAtMs = entity.updatedAtMs,
                canvasWidth = entity.canvasWidth,
                canvasHeight = entity.canvasHeight,
                frameRate = entity.frameRate,
                durationMs = entity.durationMs,
                thumbnailPath = entity.thumbnailPath,
                hasAutosaveRecovery = entity.autosaveJson != null
            )
        }
    }

    val pendingAutosaveRecovery: Flow<ProjectSummary?> = projectDao.observeLatestAutosaveRecovery().map { entity ->
        entity?.let {
            ProjectSummary(
                id = it.id,
                name = it.name,
                createdAtMs = it.createdAtMs,
                updatedAtMs = it.autosaveTimestampMs ?: it.updatedAtMs,
                canvasWidth = it.canvasWidth,
                canvasHeight = it.canvasHeight,
                frameRate = it.frameRate,
                durationMs = it.durationMs,
                thumbnailPath = it.thumbnailPath,
                hasAutosaveRecovery = true
            )
        }
    }

    suspend fun saveProject(project: Project, clearAutosave: Boolean = true) {
        val now = System.currentTimeMillis()
        val updated = project.copy(updatedAtMs = now)
        val json = ProjectSerializer.serialize(updated)
        val durationMs = TimelineEngine.totalDurationMs(updated)
        val existing = projectDao.getProjectById(updated.id)
        val entity = ProjectEntity(
            id = updated.id,
            name = updated.name,
            createdAtMs = updated.createdAtMs,
            updatedAtMs = now,
            canvasWidth = updated.canvasWidth,
            canvasHeight = updated.canvasHeight,
            frameRate = updated.frameRate,
            durationMs = durationMs,
            thumbnailPath = updated.thumbnailPath,
            projectJson = json,
            autosaveJson = if (clearAutosave) null else existing?.autosaveJson,
            autosaveTimestampMs = if (clearAutosave) null else existing?.autosaveTimestampMs
        )
        projectDao.upsertProject(entity)
    }

    suspend fun autosaveDraft(project: Project) {
        val existing = projectDao.getProjectById(project.id)
        val now = System.currentTimeMillis()
        val json = ProjectSerializer.serialize(project.copy(updatedAtMs = now))
        if (existing == null) {
            saveProject(project, clearAutosave = false)
            projectDao.saveAutosaveDraft(project.id, json, now)
        } else {
            projectDao.saveAutosaveDraft(project.id, json, now)
        }
    }

    suspend fun loadProject(projectId: String, preferAutosave: Boolean = false): Project? {
        val entity = projectDao.getProjectById(projectId) ?: return null
        val targetJson = if (preferAutosave && entity.autosaveJson != null) {
            entity.autosaveJson
        } else {
            entity.projectJson
        }
        return ProjectSerializer.deserialize(targetJson).getOrNull()
    }

    suspend fun recoverAutosave(projectId: String): Project? {
        val recovered = loadProject(projectId, preferAutosave = true) ?: return null
        saveProject(recovered, clearAutosave = true)
        return recovered
    }

    suspend fun discardAutosave(projectId: String) {
        projectDao.clearAutosaveDraft(projectId)
    }

    suspend fun renameProject(projectId: String, newName: String): Boolean {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return false
        val project = loadProject(projectId) ?: return false
        val now = System.currentTimeMillis()
        val updated = project.copy(name = trimmed, updatedAtMs = now)
        projectDao.renameProject(projectId, trimmed, now, ProjectSerializer.serialize(updated))
        return true
    }

    suspend fun duplicateProject(projectId: String): Project? {
        val original = loadProject(projectId) ?: return null
        val now = System.currentTimeMillis()
        val duplicate = original.copy(
            id = UUID.randomUUID().toString(),
            name = "${original.name} (Copy)",
            createdAtMs = now,
            updatedAtMs = now
        )
        saveProject(duplicate, clearAutosave = true)
        return duplicate
    }

    suspend fun deleteProject(projectId: String) {
        projectDao.deleteProjectById(projectId)
    }

    suspend fun exportBackupJson(projectId: String): String? {
        val project = loadProject(projectId) ?: return null
        return ProjectSerializer.serializePretty(project)
    }

    suspend fun importBackupJson(rawJson: String): Result<Project> {
        return ProjectSerializer.deserialize(rawJson).map { imported ->
            val now = System.currentTimeMillis()
            val fresh = imported.copy(
                id = UUID.randomUUID().toString(),
                name = "${imported.name} (Imported)",
                createdAtMs = now,
                updatedAtMs = now
            )
            saveProject(fresh, clearAutosave = true)
            fresh
        }
    }
}
