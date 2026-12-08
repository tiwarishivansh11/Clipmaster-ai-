package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.StatFs
import com.example.data.local.AiClipSuggestionEntity
import com.example.data.local.ClipMasterDao
import com.example.data.local.MediaAssetEntity
import com.example.data.local.VideoProjectEntity
import com.example.domain.model.AiAutoClipMoment
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.MediaCategory
import com.example.domain.model.ProjectEditState
import com.example.domain.model.StorageInfo
import com.example.domain.model.SubtitleFontOption
import com.example.domain.model.TimelineClip
import com.example.domain.model.TransitionType
import com.example.domain.model.VideoFilterPreset
import com.example.domain.model.VideoTemplate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class ClipMasterRepository(
    private val context: Context,
    private val dao: ClipMasterDao
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val projectsFlow: Flow<List<VideoProjectEntity>> = dao.observeAllProjects()
    val mediaFlow: Flow<List<MediaAssetEntity>> = dao.observeAllMedia()

    fun observeAiClips(sourceUri: String): Flow<List<AiAutoClipMoment>> =
        dao.observeAiClipsForSource(sourceUri).map { list ->
            list.map { entity ->
                AiAutoClipMoment(
                    id = entity.id,
                    title = entity.title,
                    category = entity.category,
                    startMs = entity.startMs,
                    endMs = entity.endMs,
                    interestScore = entity.interestScore,
                    reason = entity.reason,
                    transcriptSnippet = entity.transcriptSnippet,
                    isSelected = entity.isSelected
                )
            }
        }

    fun encodeState(state: ProjectEditState): String = json.encodeToString(state)

    fun decodeState(stateJson: String): ProjectEditState =
        runCatching { json.decodeFromString<ProjectEditState>(stateJson) }
            .getOrDefault(ProjectEditState())

    suspend fun getProject(id: String): VideoProjectEntity? = dao.getProjectById(id)

    suspend fun createProject(
        name: String,
        sourceUri: String,
        durationMs: Long,
        width: Int,
        height: Int,
        thumbnailPath: String?,
        aspectRatio: AspectRatioOption = if (width >= height) AspectRatioOption.LANDSCAPE_16_9 else AspectRatioOption.PORTRAIT_9_16,
        initialState: ProjectEditState? = null
    ): VideoProjectEntity = withContext(Dispatchers.IO) {
        val projectId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val state = initialState ?: ProjectEditState(
            clips = listOf(
                TimelineClip(
                    id = UUID.randomUUID().toString(),
                    sourceUri = sourceUri,
                    title = name,
                    sourceDurationMs = durationMs.coerceAtLeast(1000L),
                    trimStartMs = 0L,
                    trimEndMs = durationMs.coerceAtLeast(1000L)
                )
            ),
            aspectRatio = aspectRatio
        )
        val entity = VideoProjectEntity(
            id = projectId,
            name = name.ifBlank { "Untitled Edit" },
            sourceVideoUri = sourceUri,
            thumbnailPath = thumbnailPath,
            durationMs = state.clips.sumOf { it.effectiveDurationMs },
            aspectRatio = state.aspectRatio.name,
            stateJson = encodeState(state),
            historySummary = "Created project",
            isFinished = false,
            createdAt = now,
            updatedAt = now
        )
        dao.upsertProject(entity)
        entity
    }

    suspend fun saveProjectState(
        projectId: String,
        state: ProjectEditState,
        historySummary: String,
        isFinished: Boolean? = null,
        thumbnailPath: String? = null
    ) = withContext(Dispatchers.IO) {
        val existing = dao.getProjectById(projectId) ?: return@withContext
        val updated = existing.copy(
            durationMs = state.clips.sumOf { it.effectiveDurationMs },
            aspectRatio = state.aspectRatio.name,
            stateJson = encodeState(state),
            historySummary = historySummary,
            isFinished = isFinished ?: existing.isFinished,
            thumbnailPath = thumbnailPath ?: existing.thumbnailPath,
            updatedAt = System.currentTimeMillis()
        )
        dao.upsertProject(updated)
    }

    suspend fun renameProject(id: String, newName: String) {
        if (newName.isNotBlank()) {
            dao.renameProject(id, newName.trim(), System.currentTimeMillis())
        }
    }

    suspend fun duplicateProject(id: String): VideoProjectEntity? = withContext(Dispatchers.IO) {
        val original = dao.getProjectById(id) ?: return@withContext null
        val now = System.currentTimeMillis()
        val copy = original.copy(
            id = UUID.randomUUID().toString(),
            name = "${original.name} (Copy)",
            historySummary = "Duplicated from ${original.name}",
            createdAt = now,
            updatedAt = now
        )
        dao.upsertProject(copy)
        copy
    }

    /**
     * Deletes only project metadata from Room; never deletes the original source video URI.
     */
    suspend fun deleteProjects(ids: List<String>) {
        if (ids.isNotEmpty()) {
            dao.deleteProjectsByIds(ids)
        }
    }

    suspend fun registerMediaAsset(
        title: String,
        uriString: String,
        filePath: String? = null,
        category: MediaCategory,
        mimeType: String,
        durationMs: Long,
        width: Int,
        height: Int,
        fileSizeBytes: Long,
        thumbnailPath: String? = null,
        projectId: String? = null
    ): MediaAssetEntity = withContext(Dispatchers.IO) {
        val asset = MediaAssetEntity(
            id = UUID.randomUUID().toString(),
            title = title,
            uriString = uriString,
            filePath = filePath,
            category = category.name,
            mimeType = mimeType,
            durationMs = durationMs,
            width = width,
            height = height,
            fileSizeBytes = fileSizeBytes,
            thumbnailPath = thumbnailPath,
            projectId = projectId,
            createdAt = System.currentTimeMillis()
        )
        dao.upsertMedia(asset)
        asset
    }

    suspend fun renameMedia(id: String, newTitle: String) {
        if (newTitle.isNotBlank()) {
            dao.renameMedia(id, newTitle.trim())
        }
    }

    suspend fun deleteMediaAsset(asset: MediaAssetEntity) = withContext(Dispatchers.IO) {
        dao.deleteMediaById(asset.id)
        if (!asset.filePath.isNullOrBlank() &&
            (asset.category == MediaCategory.EXPORTED.name ||
                asset.category == MediaCategory.SAVED_CLIP.name ||
                asset.category == MediaCategory.THUMBNAIL.name)
        ) {
            runCatching { File(asset.filePath).delete() }
        }
    }

    suspend fun saveAiClips(sourceUri: String, mode: String, clips: List<AiAutoClipMoment>) {
        dao.clearAiClipsForSource(sourceUri)
        val entities = clips.map { c ->
            AiClipSuggestionEntity(
                id = c.id,
                sourceUri = sourceUri,
                mode = mode,
                title = c.title,
                category = c.category,
                startMs = c.startMs,
                endMs = c.endMs,
                interestScore = c.interestScore,
                reason = c.reason,
                transcriptSnippet = c.transcriptSnippet,
                isSelected = c.isSelected
            )
        }
        dao.upsertAiClips(entities)
    }

    suspend fun toggleAiClipSelection(id: String, selected: Boolean) {
        dao.setAiClipSelected(id, selected)
    }

    suspend fun deleteAiClip(id: String) {
        dao.deleteAiClipById(id)
    }

    fun persistUriReadPermission(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    suspend fun calculateStorageInfo(): StorageInfo = withContext(Dispatchers.IO) {
        fun dirSizeMb(dir: File): Float {
            if (!dir.exists()) return 0f
            val bytes = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            return bytes / (1024f * 1024f)
        }

        val exportsDir = File(context.filesDir, "exports")
        val thumbsDir = File(context.filesDir, "thumbnails")
        val musicDir = File(context.filesDir, "music")
        val cacheDir = context.cacheDir

        val stat = StatFs(context.filesDir.absolutePath)
        val freeGb = stat.availableBytes / (1024f * 1024f * 1024f)

        StorageInfo(
            projectFilesMb = dirSizeMb(musicDir) + 0.5f,
            exportedVideosMb = dirSizeMb(exportsDir),
            thumbnailsMb = dirSizeMb(thumbsDir),
            tempCacheMb = dirSizeMb(cacheDir),
            freeDeviceGb = freeGb
        )
    }

    suspend fun clearTemporaryCache(): Float = withContext(Dispatchers.IO) {
        val beforeBytes = context.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        context.cacheDir.listFiles()?.forEach { child ->
            runCatching { child.deleteRecursively() }
        }
        beforeBytes / (1024f * 1024f)
    }

    fun getTemplates(): List<VideoTemplate> = listOf(
        VideoTemplate(
            id = "tpl_viral_reel",
            name = "Neon Pulse Reel",
            category = "Reels",
            description = "9:16 vertical framing, vivid pop grade, whip transitions & energetic beat.",
            aspectRatio = AspectRatioOption.PORTRAIT_9_16,
            filter = VideoFilterPreset.VIVID,
            transition = TransitionType.SLIDE_LEFT,
            speed = 1.05f,
            musicTrackId = "upbeat_viral",
            subtitleFontId = SubtitleFontOption.BEBAS_NEUE.id,
            previewDrawableName = "img_template_viral"
        ),
        VideoTemplate(
            id = "tpl_cinematic_horizon",
            name = "Golden Horizon",
            category = "Cinematic",
            description = "16:9 widescreen film look, warm cinematic grade & smooth crossfades.",
            aspectRatio = AspectRatioOption.LANDSCAPE_16_9,
            filter = VideoFilterPreset.CINEMATIC,
            transition = TransitionType.FADE,
            speed = 0.95f,
            musicTrackId = "cinematic_ambient",
            subtitleFontId = SubtitleFontOption.PLAYFAIR.id,
            previewDrawableName = "img_template_cinematic"
        ),
        VideoTemplate(
            id = "tpl_trending_hook",
            name = "Fast Hook Shorts",
            category = "Trending",
            description = "High-retention YouTube Shorts rhythm with punchy zoom & bold captions.",
            aspectRatio = AspectRatioOption.PORTRAIT_9_16,
            filter = VideoFilterPreset.VIVID,
            transition = TransitionType.ZOOM_IN,
            speed = 1.1f,
            musicTrackId = "tech_pulse",
            subtitleFontId = SubtitleFontOption.SPACE_GROTESK.id,
            previewDrawableName = "img_template_viral"
        ),
        VideoTemplate(
            id = "tpl_motivational_rise",
            name = "Rise & Focus",
            category = "Motivational",
            description = "Dramatic contrast, inspiring ambient score & crisp centered captions.",
            aspectRatio = AspectRatioOption.PORTRAIT_9_16,
            filter = VideoFilterPreset.WARM,
            transition = TransitionType.FADE,
            speed = 1.0f,
            musicTrackId = "motivational_rise",
            subtitleFontId = SubtitleFontOption.BEBAS_NEUE.id,
            previewDrawableName = "img_template_cinematic"
        ),
        VideoTemplate(
            id = "tpl_edu_explainer",
            name = "Clean Explainer",
            category = "Educational",
            description = "Crisp neutral tones, clear readable typography & subtle Lo-Fi background.",
            aspectRatio = AspectRatioOption.LANDSCAPE_16_9,
            filter = VideoFilterPreset.COOL,
            transition = TransitionType.FADE,
            speed = 1.0f,
            musicTrackId = "lofi_chill",
            subtitleFontId = SubtitleFontOption.PLUS_JAKARTA.id,
            previewDrawableName = "img_hero_studio"
        ),
        VideoTemplate(
            id = "tpl_shorts_minimal",
            name = "Monochrome Story",
            category = "Shorts",
            description = "Artistic black & white look with soft film pacing for storytelling.",
            aspectRatio = AspectRatioOption.PORTRAIT_9_16,
            filter = VideoFilterPreset.BW,
            transition = TransitionType.FADE,
            speed = 0.9f,
            musicTrackId = "cinematic_ambient",
            subtitleFontId = SubtitleFontOption.PLAYFAIR.id,
            previewDrawableName = "img_template_cinematic"
        ),
        VideoTemplate(
            id = "tpl_social_square",
            name = "Creator Square 1:1",
            category = "Social Media",
            description = "Balanced 1:1 feed format with warm glow and modern caption framing.",
            aspectRatio = AspectRatioOption.SQUARE_1_1,
            filter = VideoFilterPreset.FADE,
            transition = TransitionType.ZOOM_IN,
            speed = 1.0f,
            musicTrackId = "lofi_chill",
            subtitleFontId = SubtitleFontOption.SPACE_GROTESK.id,
            previewDrawableName = "img_template_viral"
        )
    )
}
