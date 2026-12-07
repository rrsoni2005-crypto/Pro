package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {

    @Query("SELECT * FROM projects ORDER BY updatedAtMs DESC")
    fun observeAllProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE autosaveJson IS NOT NULL ORDER BY autosaveTimestampMs DESC LIMIT 1")
    fun observeLatestAutosaveRecovery(): Flow<ProjectEntity?>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(entity: ProjectEntity)

    @Query("UPDATE projects SET autosaveJson = :autosaveJson, autosaveTimestampMs = :timestampMs WHERE id = :id")
    suspend fun saveAutosaveDraft(id: String, autosaveJson: String, timestampMs: Long)

    @Query("UPDATE projects SET autosaveJson = NULL, autosaveTimestampMs = NULL WHERE id = :id")
    suspend fun clearAutosaveDraft(id: String)

    @Query("UPDATE projects SET name = :newName, updatedAtMs = :updatedAtMs, projectJson = :updatedJson WHERE id = :id")
    suspend fun renameProject(id: String, newName: String, updatedAtMs: Long, updatedJson: String)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProjectById(id: String)
}
