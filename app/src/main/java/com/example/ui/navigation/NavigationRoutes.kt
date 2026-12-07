package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface AppRoute {
    @Serializable
    data object Home : AppRoute

    @Serializable
    data class NewProject(val quickImportType: String? = null) : AppRoute

    @Serializable
    data class MediaPicker(val initialTab: String = "VIDEO", val targetAsOverlay: Boolean = false) : AppRoute

    @Serializable
    data class Editor(val projectId: String) : AppRoute

    @Serializable
    data class TextEditor(val clipId: String? = null) : AppRoute

    @Serializable
    data object AudioEditor : AppRoute

    @Serializable
    data class Filters(val clipId: String) : AppRoute

    @Serializable
    data class Transitions(val clipId: String) : AppRoute

    @Serializable
    data object ExportSettings : AppRoute

    @Serializable
    data object ExportProgress : AppRoute

    @Serializable
    data object ProjectSettings : AppRoute

    @Serializable
    data object AppSettings : AppRoute
}
