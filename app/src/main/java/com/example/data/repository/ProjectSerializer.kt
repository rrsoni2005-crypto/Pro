package com.example.data.repository

import com.example.domain.model.Project
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object ProjectSerializer {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val prettyJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun serialize(project: Project): String = json.encodeToString(project)

    fun serializePretty(project: Project): String = prettyJson.encodeToString(project)

    fun deserialize(raw: String): Result<Project> = runCatching {
        json.decodeFromString<Project>(raw)
    }
}
