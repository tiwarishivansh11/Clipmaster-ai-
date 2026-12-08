package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ClipMasterDatabase
import com.example.data.repository.ClipMasterRepository
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.ExportConfiguration
import com.example.domain.model.ExportResolution
import com.example.domain.model.TimelineClip
import com.example.media.VideoProcessingEngine
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: ClipMasterDatabase
    private lateinit var repo: ClipMasterRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ClipMasterDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = ClipMasterRepository(context, db.dao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `app_name string matches ClipMaster`() {
        val appName = context.getString(R.string.app_name)
        assertEquals("ClipMaster", appName)
    }

    @Test
    fun `project creation save duplicate and deletion preserve source metadata`() = runTest {
        val created = repo.createProject(
            name = "Launch Vlog",
            sourceUri = "content://media/external/video/101",
            durationMs = 45_000L,
            width = 1080,
            height = 1920,
            thumbnailPath = null
        )
        val loaded = repo.getProject(created.id)
        assertNotNull(loaded)
        assertEquals("Launch Vlog", loaded?.name)

        val copy = repo.duplicateProject(created.id)
        assertNotNull(copy)
        assertEquals("Launch Vlog (Copy)", copy?.name)

        repo.deleteProjects(listOf(created.id))
        assertNull(repo.getProject(created.id))
        assertNotNull(repo.getProject(copy!!.id))
    }

    @Test
    fun `timeline clip duration accounts for trim and speed`() {
        val clip = TimelineClip(
            id = "c1",
            sourceUri = "content://video/1",
            title = "Clip",
            sourceDurationMs = 60_000L,
            trimStartMs = 10_000L,
            trimEndMs = 40_000L,
            speed = 2.0f
        )
        assertEquals(15_000L, clip.effectiveDurationMs)
    }

    @Test
    fun `1080p export computes exact dimensions for portrait landscape and square`() {
        val engine = VideoProcessingEngine(context)
        assertEquals(
            1080 to 1920,
            engine.computeOutputDimensions(
                ExportConfiguration(
                    resolution = ExportResolution.RES_1080P,
                    aspectRatio = AspectRatioOption.PORTRAIT_9_16
                )
            )
        )
        assertEquals(
            1920 to 1080,
            engine.computeOutputDimensions(
                ExportConfiguration(
                    resolution = ExportResolution.RES_1080P,
                    aspectRatio = AspectRatioOption.LANDSCAPE_16_9
                )
            )
        )
        assertEquals(
            1080 to 1080,
            engine.computeOutputDimensions(
                ExportConfiguration(
                    resolution = ExportResolution.RES_1080P,
                    aspectRatio = AspectRatioOption.SQUARE_1_1
                )
            )
        )
    }
}
