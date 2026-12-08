package com.example

import android.content.Context
import com.example.ai.GeminiVideoAiService
import com.example.data.local.ClipMasterDatabase
import com.example.data.local.SettingsRepository
import com.example.data.repository.ClipMasterRepository
import com.example.media.AudioTrackSynthesizer
import com.example.media.ExportCoordinator
import com.example.media.VideoMediaInspector
import com.example.media.VideoProcessingEngine

class ClipMasterContainer private constructor(context: Context) {
    private val appContext = context.applicationContext

    val database: ClipMasterDatabase = ClipMasterDatabase.getInstance(appContext)
    val repository: ClipMasterRepository = ClipMasterRepository(appContext, database.dao())
    val settingsRepository: SettingsRepository = SettingsRepository(appContext)
    val mediaInspector: VideoMediaInspector = VideoMediaInspector(appContext)
    val audioSynthesizer: AudioTrackSynthesizer = AudioTrackSynthesizer(appContext)
    val aiService: GeminiVideoAiService = GeminiVideoAiService(mediaInspector)
    val videoEngine: VideoProcessingEngine = VideoProcessingEngine(appContext)
    val exportCoordinator: ExportCoordinator = ExportCoordinator(appContext)

    companion object {
        @Volatile
        private var INSTANCE: ClipMasterContainer? = null

        fun get(context: Context): ClipMasterContainer {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: ClipMasterContainer(context).also { INSTANCE = it }
            }
        }
    }
}
