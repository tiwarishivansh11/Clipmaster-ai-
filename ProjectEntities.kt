package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class VideoProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sourceVideoUri: String,
    val thumbnailPath: String? = null,
    val durationMs: Long = 0L,
    val aspectRatio: String = "PORTRAIT_9_16",
    val stateJson: String,
    val historySummary: String = "Project created",
    val isFinished: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "media_items")
data class MediaAssetEntity(
    @PrimaryKey val id: String,
    val title: String,
    val uriString: String,
    val filePath: String? = null,
    val category: String, // IMPORTED, EXPORTED, SAVED_CLIP, THUMBNAIL
    val mimeType: String = "video/mp4",
    val durationMs: Long = 0L,
    val width: Int = 1080,
    val height: Int = 1920,
    val fileSizeBytes: Long = 0L,
    val thumbnailPath: String? = null,
    val projectId: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "ai_clip_suggestions")
data class AiClipSuggestionEntity(
    @PrimaryKey val id: String,
    val sourceUri: String,
    val mode: String,
    val title: String,
    val category: String,
    val startMs: Long,
    val endMs: Long,
    val interestScore: Int,
    val reason: String,
    val transcriptSnippet: String,
    val isSelected: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)
