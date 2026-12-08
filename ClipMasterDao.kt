package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ClipMasterDao {
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    fun observeAllProjects(): Flow<List<VideoProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: String): VideoProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: VideoProjectEntity)

    @Query("UPDATE projects SET name = :newName, updatedAt = :updatedAt WHERE id = :id")
    suspend fun renameProject(id: String, newName: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProjectById(id: String)

    @Query("DELETE FROM projects WHERE id IN (:ids)")
    suspend fun deleteProjectsByIds(ids: List<String>)

    @Query("SELECT * FROM media_items ORDER BY createdAt DESC")
    fun observeAllMedia(): Flow<List<MediaAssetEntity>>

    @Query("SELECT * FROM media_items WHERE id = :id LIMIT 1")
    suspend fun getMediaById(id: String): MediaAssetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMedia(item: MediaAssetEntity)

    @Query("UPDATE media_items SET title = :newTitle WHERE id = :id")
    suspend fun renameMedia(id: String, newTitle: String)

    @Query("DELETE FROM media_items WHERE id = :id")
    suspend fun deleteMediaById(id: String)

    @Query("SELECT * FROM ai_clip_suggestions WHERE sourceUri = :sourceUri ORDER BY interestScore DESC")
    fun observeAiClipsForSource(sourceUri: String): Flow<List<AiClipSuggestionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAiClips(clips: List<AiClipSuggestionEntity>)

    @Query("DELETE FROM ai_clip_suggestions WHERE sourceUri = :sourceUri")
    suspend fun clearAiClipsForSource(sourceUri: String)

    @Query("DELETE FROM ai_clip_suggestions WHERE id = :id")
    suspend fun deleteAiClipById(id: String)

    @Query("UPDATE ai_clip_suggestions SET isSelected = :selected WHERE id = :id")
    suspend fun setAiClipSelected(id: String, selected: Boolean)
}
