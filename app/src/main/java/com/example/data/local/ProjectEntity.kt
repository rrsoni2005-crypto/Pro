package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val canvasWidth: Int,
    val canvasHeight: Int,
    val frameRate: Int,
    val durationMs: Long,
    val thumbnailPath: String?,
    val projectJson: String,
    val autosaveJson: String? = null,
    val autosaveTimestampMs: Long? = null
)
