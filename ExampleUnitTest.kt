package com.example

import com.example.domain.model.AspectRatioOption
import com.example.domain.model.ExportConfiguration
import com.example.domain.model.ExportResolution
import com.example.domain.model.ProjectEditState
import com.example.domain.model.SubtitleCue
import com.example.domain.model.TimelineClip
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun timelineClip_calculatesTrimAndSpeedDuration() {
        val clip = TimelineClip(
            id = "clip-1",
            sourceUri = "content://media/video/1",
            title = "Intro",
            sourceDurationMs = 60_000L,
            trimStartMs = 10_000L,
            trimEndMs = 40_000L,
            speed = 2.0f
        )
        assertEquals(15_000L, clip.effectiveDurationMs)
    }

    @Test
    fun projectEditState_serializesAndRestoresSubtitlesAndClips() {
        val state = ProjectEditState(
            clips = listOf(
                TimelineClip(
                    id = "c1",
                    sourceUri = "content://media/1",
                    title = "Scene 1",
                    sourceDurationMs = 30_000L,
                    trimStartMs = 2_000L,
                    trimEndMs = 22_000L
                )
            ),
            subtitles = listOf(
                SubtitleCue(id = "s1", startMs = 1000L, endMs = 3500L, text = "नमस्ते दोस्तों", languageCode = "hi")
            ),
            aspectRatio = AspectRatioOption.PORTRAIT_9_16
        )
        val encoded = Json.encodeToString(state)
        val decoded = Json.decodeFromString<ProjectEditState>(encoded)
        assertEquals(1, decoded.clips.size)
        assertEquals("नमस्ते दोस्तों", decoded.subtitles.first().text)
        assertEquals(AspectRatioOption.PORTRAIT_9_16, decoded.aspectRatio)
    }

    @Test
    fun exportConfiguration_1080pDimensionsAreEven() {
        val res = ExportResolution.RES_1080P
        val portrait = (res.shortEdge / 2 * 2) to (res.longEdge / 2 * 2)
        val landscape = (res.longEdge / 2 * 2) to (res.shortEdge / 2 * 2)
        assertEquals(1080 to 1920, portrait)
        assertEquals(1920 to 1080, landscape)
        assertTrue(ExportConfiguration().resolution == ExportResolution.RES_1080P)
    }
}
