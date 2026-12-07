package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ProCutDatabase
import com.example.data.repository.ProjectRepository
import com.example.domain.engine.TimelineEngine
import com.example.domain.model.CanvasAspectRatio
import com.example.media.DeviceCapabilitiesDetector
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProCutRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `room repository persists duplicates renames and recovers autosave`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, ProCutDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = ProjectRepository(db.projectDao())

        val project = TimelineEngine.createNewProject("Studio Cut", CanvasAspectRatio.RATIO_16_9)
        repo.saveProject(project)

        val list = repo.recentProjects.first()
        assertEquals(1, list.size)
        assertEquals("Studio Cut", list.first().name)

        // Autosave recovery check
        val modified = project.copy(name = "Studio Cut Unsaved")
        repo.autosaveDraft(modified)
        val pending = repo.pendingAutosaveRecovery.first()
        assertNotNull(pending)

        val recovered = repo.recoverAutosave(project.id)
        assertEquals("Studio Cut Unsaved", recovered?.name)

        // Rename & Duplicate
        assertTrue(repo.renameProject(project.id, "Final Cut"))
        val dup = repo.duplicateProject(project.id)
        assertNotNull(dup)
        assertEquals("Final Cut (Copy)", dup!!.name)
        assertEquals(2, repo.recentProjects.first().size)

        db.close()
    }

    @Test
    fun `device capabilities detector returns valid codec bounds`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val caps = DeviceCapabilitiesDetector(context).detect()
        assertTrue(caps.maxWidth >= 1920)
        assertTrue(caps.maxHeight >= 1080)
        assertTrue(caps.availableStorageBytes >= 0L)
    }

    @Test
    fun `home screen renders branding and navigates to new project creation`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithText("PRO-CUT STUDIO").assertIsDisplayed()
        composeRule.onNodeWithTag("new_project_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("project_name_input").assertIsDisplayed()
        composeRule.onNodeWithTag("create_project_confirm_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("editor_export_button")
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeRule.onNodeWithTag("editor_export_button").assertIsDisplayed()
        composeRule.onNodeWithTag("play_pause_button").assertIsDisplayed()
    }
}
