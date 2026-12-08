package com.example.ai

import android.net.Uri
import android.util.Log
import com.example.domain.model.AiAutoClipMoment
import com.example.domain.model.AiClipMode
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.SubtitleCue
import com.example.domain.model.VideoFilterPreset
import com.example.media.VideoMediaInspector
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID

private const val TAG = "GeminiVideoAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class AiStudioPlan(
    val generatedTitle: String,
    val recommendedAspect: AspectRatioOption,
    val recommendedFilter: VideoFilterPreset,
    val recommendedMusicId: String,
    val framingNote: String,
    val audioEnhancementNote: String,
    val transitionNote: String
)

data class AiAssistantActionResponse(
    val replyText: String,
    val actionType: String,
    val parameterText: String,
    val targetDurationSec: Int
)

class GeminiVideoAiService(
    private val mediaInspector: VideoMediaInspector
) {
    private val autoClipSchema = Schema.obj(
        properties = mapOf(
            "clips" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string("Short compelling clip title"),
                        "category" to Schema.enumeration(
                            listOf(
                                "Funny",
                                "Conversation",
                                "Information",
                                "Surprising",
                                "Emotional",
                                "Motivational",
                                "Educational",
                                "Storytelling",
                                "Exciting",
                                "Action"
                            ),
                            "Semantic category of the moment"
                        ),
                        "startMs" to Schema.integer("Start timestamp in milliseconds"),
                        "endMs" to Schema.integer("End timestamp in milliseconds"),
                        "interestScore" to Schema.integer("AI interest score 1 to 100"),
                        "reason" to Schema.string("Why AI selected this moment and how context is preserved"),
                        "transcriptSnippet" to Schema.string("Key spoken line or scene summary")
                    )
                ),
                description = "List of engaging non-overlapping video moments"
            )
        )
    )

    private val subtitleSchema = Schema.obj(
        properties = mapOf(
            "cues" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "startMs" to Schema.integer("Cue start time in ms"),
                        "endMs" to Schema.integer("Cue end time in ms"),
                        "text" to Schema.string("Spoken or translated caption line")
                    )
                ),
                description = "Chronological subtitle cues"
            )
        )
    )

    private val studioPlanSchema = Schema.obj(
        properties = mapOf(
            "generatedTitle" to Schema.string("Catchy title for the edited short"),
            "recommendedAspect" to Schema.enumeration(
                listOf("PORTRAIT_9_16", "LANDSCAPE_16_9", "SQUARE_1_1")
            ),
            "recommendedFilter" to Schema.enumeration(
                listOf("VIVID", "CINEMATIC", "WARM", "COOL", "FADE", "NONE")
            ),
            "recommendedMusicId" to Schema.enumeration(
                listOf("lofi_chill", "upbeat_viral", "cinematic_ambient", "motivational_rise", "tech_pulse")
            ),
            "framingNote" to Schema.string("Smart crop & framing suggestion"),
            "audioEnhancementNote" to Schema.string("Audio enhancement recommendation"),
            "transitionNote" to Schema.string("Smart transition pacing recommendation")
        )
    )

    private val assistantSchema = Schema.obj(
        properties = mapOf(
            "replyText" to Schema.string("Clear concise response to the creator"),
            "actionType" to Schema.enumeration(
                listOf(
                    "FIND_BEST_MOMENTS",
                    "FIND_FUNNY_SCENES",
                    "MAKE_CLIPS_DURATION",
                    "REMOVE_BORING_PARTS",
                    "ADD_HINDI_SUBTITLES",
                    "ADD_ENGLISH_SUBTITLES",
                    "MAKE_INSTAGRAM_REEL",
                    "ADD_BACKGROUND_MUSIC",
                    "CREATE_MOTIVATIONAL_SHORT",
                    "SUGGEST_BEST_THUMBNAIL",
                    "IMPROVE_VIDEO_QUALITY",
                    "GENERAL_ADVICE"
                )
            ),
            "parameterText" to Schema.string("Optional detail like music id, style, or frame note"),
            "targetDurationSec" to Schema.integer("Clip duration in seconds if applicable, e.g. 30")
        )
    )

    private fun buildJsonModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        maxTokens: Int = 4096
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = maxTokens
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private suspend fun buildVideoMultimodalContent(
        videoUri: Uri,
        durationMs: Long,
        instructionText: String
    ): Content {
        val frames = mediaInspector.sampleFramesForAi(videoUri, durationMs, count = 8)
        val audioBytes = mediaInspector.extractCompactAudioBytes(videoUri, maxBytes = 10 * 1024 * 1024)

        return try {
            content {
                text(instructionText)
                if (audioBytes != null && audioBytes.isNotEmpty()) {
                    inlineData(audioBytes, "audio/mp4")
                }
                frames.forEach { sample ->
                    text("Video frame at timestamp ${sample.timestampMs} ms:")
                    image(sample.bitmap)
                }
            }
        } finally {
            frames.forEach { runCatching { it.bitmap.recycle() } }
        }
    }

    private suspend fun streamJsonResponse(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        promptContent: Content
    ): String = runWithFallback(primary, fallback) { model ->
        val sb = StringBuilder()
        model.generateContentStream(promptContent).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                sb.append(delta)
            }
        }
        sb.toString()
    }

    suspend fun generateAutoClips(
        videoUri: Uri,
        durationMs: Long,
        targetClipDurationSec: Int,
        mode: AiClipMode,
        customFocusPrompt: String = ""
    ): List<AiAutoClipMoment> {
        val primary = buildJsonModel("gemini-4-hydrogen", ThinkingLevel.LOW, autoClipSchema, maxTokens = 8192)
        val fallback = buildJsonModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, autoClipSchema, maxTokens = 8192)

        val safeDuration = durationMs.coerceAtLeast(3000L)
        val targetMs = (targetClipDurationSec.coerceIn(5, 180) * 1000L).coerceAtMost(safeDuration)
        val prompt = buildString {
            appendLine("You are ClipMaster's semantic video highlight editor.")
            appendLine("Analyze the supplied audio track and timestamped video frames from a video of total duration $safeDuration ms.")
            appendLine("Mode: ${mode.label} (${mode.description}).")
            if (customFocusPrompt.isNotBlank()) {
                appendLine("Additional creator instruction: $customFocusPrompt")
            }
            appendLine("Target clip duration: approximately $targetMs ms per clip (stay within 0 to $safeDuration ms).")
            appendLine("Detect genuinely compelling moments: funny moments, important conversations, interesting facts, surprising events, emotional reactions, motivational speeches, educational explanations, memorable storytelling, exciting scenes, or key actions.")
            appendLine("Strictly avoid silence, blank screens, repetitive filler, incomplete sentences, or random timestamps.")
            appendLine("Preserve full conversational/narrative context at start and end of each clip.")
            appendLine("Return 3 to 6 distinct, high-value clips ordered by interestScore descending.")
        }

        val multimodalPrompt = buildVideoMultimodalContent(videoUri, safeDuration, prompt)
        val jsonStr = streamJsonResponse(primary, fallback, multimodalPrompt)
        if (jsonStr.isBlank()) throw IllegalStateException("AI returned an empty clip analysis response.")

        val root = JSONObject(jsonStr)
        val arr = root.getJSONArray("clips")
        val results = mutableListOf<AiAutoClipMoment>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val rawStart = obj.optLong("startMs", 0L).coerceIn(0L, safeDuration - 1000L)
            val rawEnd = obj.optLong("endMs", rawStart + targetMs).coerceIn(rawStart + 1000L, safeDuration)
            results.add(
                AiAutoClipMoment(
                    id = UUID.randomUUID().toString(),
                    title = obj.optString("title", "Highlight ${i + 1}"),
                    category = obj.optString("category", "Exciting"),
                    startMs = rawStart,
                    endMs = rawEnd,
                    interestScore = obj.optInt("interestScore", 85).coerceIn(1, 100),
                    reason = obj.optString("reason", "Strong visual and audio engagement."),
                    transcriptSnippet = obj.optString("transcriptSnippet", ""),
                    isSelected = true
                )
            )
        }
        return results
    }

    suspend fun generateSubtitles(
        videoUri: Uri,
        durationMs: Long,
        languageCode: String
    ): List<SubtitleCue> {
        val primary = buildJsonModel("gemini-4-hydrogen", ThinkingLevel.LOW, subtitleSchema, maxTokens = 8192)
        val fallback = buildJsonModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, subtitleSchema, maxTokens = 8192)

        val langName = if (languageCode == "hi") "Hindi (Devanagari script)" else "English"
        val safeDuration = durationMs.coerceAtLeast(2000L)
        val prompt = buildString {
            appendLine("Transcribe and generate accurate, synchronized video subtitles in $langName.")
            appendLine("Video total duration: $safeDuration ms.")
            appendLine("Use the audio track and visual context. If the spoken language differs from $langName, translate naturally while keeping timing synced to speech segments.")
            appendLine("Return concise, readable subtitle cues (max ~10 words per cue) strictly within [0, $safeDuration].")
        }

        val multimodalPrompt = buildVideoMultimodalContent(videoUri, safeDuration, prompt)
        val jsonStr = streamJsonResponse(primary, fallback, multimodalPrompt)
        if (jsonStr.isBlank()) throw IllegalStateException("AI returned empty subtitle cues.")

        val root = JSONObject(jsonStr)
        val arr = root.getJSONArray("cues")
        val cues = mutableListOf<SubtitleCue>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val s = obj.optLong("startMs", 0L).coerceIn(0L, safeDuration - 300L)
            val e = obj.optLong("endMs", s + 2500L).coerceIn(s + 300L, safeDuration)
            val txt = obj.optString("text", "").trim()
            if (txt.isNotEmpty()) {
                cues.add(
                    SubtitleCue(
                        id = UUID.randomUUID().toString(),
                        startMs = s,
                        endMs = e,
                        text = txt,
                        languageCode = languageCode
                    )
                )
            }
        }
        return cues
    }

    suspend fun generateAiStudioPlan(
        videoUri: Uri,
        durationMs: Long,
        subtitleLanguage: String
    ): AiStudioPlan {
        val primary = buildJsonModel("gemini-4-hydrogen", ThinkingLevel.LOW, studioPlanSchema, maxTokens = 4096)
        val fallback = buildJsonModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, studioPlanSchema, maxTokens = 4096)

        val prompt = buildString {
            appendLine("Act as ClipMaster AI Studio automated director.")
            appendLine("Inspect this video's audio and frames (duration ${durationMs}ms) and design a polished short-form edit plan.")
            appendLine("Target subtitle language preference: $subtitleLanguage.")
            appendLine("Recommend an engaging title, framing aspect ratio, visual color filter, matching music preset, smart crop tip, audio enhancement tip, and transition pacing.")
        }
        val multimodalPrompt = buildVideoMultimodalContent(videoUri, durationMs, prompt)
        val jsonStr = streamJsonResponse(primary, fallback, multimodalPrompt)
        if (jsonStr.isBlank()) throw IllegalStateException("AI Studio returned an empty edit plan.")

        val obj = JSONObject(jsonStr)
        return AiStudioPlan(
            generatedTitle = obj.optString("generatedTitle", "AI Studio Highlight"),
            recommendedAspect = runCatching {
                AspectRatioOption.valueOf(obj.optString("recommendedAspect", "PORTRAIT_9_16"))
            }.getOrDefault(AspectRatioOption.PORTRAIT_9_16),
            recommendedFilter = runCatching {
                VideoFilterPreset.valueOf(obj.optString("recommendedFilter", "CINEMATIC"))
            }.getOrDefault(VideoFilterPreset.CINEMATIC),
            recommendedMusicId = obj.optString("recommendedMusicId", "upbeat_viral"),
            framingNote = obj.optString("framingNote", "Centered subject framing for vertical feed."),
            audioEnhancementNote = obj.optString("audioEnhancementNote", "Voice clarity boost & soft music ducking."),
            transitionNote = obj.optString("transitionNote", "Smooth crossfade transitions between cuts.")
        )
    }

    suspend fun executeAssistantCommand(
        command: String,
        activeProjectName: String?,
        activeDurationMs: Long,
        conversationContext: String
    ): AiAssistantActionResponse {
        val primary = buildJsonModel("gemini-4-hydrogen", ThinkingLevel.LOW, assistantSchema, maxTokens = 4096)
        val fallback = buildJsonModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, assistantSchema, maxTokens = 4096)

        val prompt = content {
            text(
                """
                You are ClipMaster's in-app AI Video Editing Assistant.
                Active project: ${activeProjectName ?: "None loaded"} (duration: ${activeDurationMs}ms).
                Recent conversation: $conversationContext
                User command: "$command"

                Map the user's request to the best matching ClipMaster editing actionType and respond helpfully.
                If they ask for 30-second clips or a specific duration, set targetDurationSec accordingly (default 30).
                If they ask for music, set parameterText to one of: lofi_chill, upbeat_viral, cinematic_ambient, motivational_rise, tech_pulse.
                """.trimIndent()
            )
        }
        val jsonStr = streamJsonResponse(primary, fallback, prompt)
        if (jsonStr.isBlank()) throw IllegalStateException("Assistant returned an empty response.")

        val obj = JSONObject(jsonStr)
        return AiAssistantActionResponse(
            replyText = obj.optString("replyText", "Done!"),
            actionType = obj.optString("actionType", "GENERAL_ADVICE"),
            parameterText = obj.optString("parameterText", ""),
            targetDurationSec = obj.optInt("targetDurationSec", 30).coerceIn(5, 180)
        )
    }
}
