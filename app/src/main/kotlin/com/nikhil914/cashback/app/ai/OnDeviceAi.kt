package com.nikhil914.cashback.app.ai

import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

enum class AiStatus { CHECKING, AVAILABLE, DOWNLOADABLE, DOWNLOADING, UNAVAILABLE }

/**
 * Gemini Nano through ML Kit's Prompt API. The model lives in Android's AICore, so the app ships no
 * weights and nothing leaves the phone. Calls run only while the app is open: AICore blocks background
 * use and keeps a per-app battery quota, and after a quota error the app waits an hour before asking again.
 */
@Singleton
class OnDeviceAi @Inject constructor() {
    private val _status = MutableStateFlow(AiStatus.CHECKING)
    val status: StateFlow<AiStatus> = _status

    private var model: GenerativeModel? = null
    private val lock = Mutex()
    @Volatile private var pausedUntil = 0L

    private fun client(): GenerativeModel = model ?: Generation.getClient().also { model = it }

    suspend fun refreshStatus(): AiStatus {
        val s = runCatching {
            when (client().checkStatus()) {
                FeatureStatus.AVAILABLE -> AiStatus.AVAILABLE
                FeatureStatus.DOWNLOADABLE -> AiStatus.DOWNLOADABLE
                FeatureStatus.DOWNLOADING -> AiStatus.DOWNLOADING
                else -> AiStatus.UNAVAILABLE
            }
        }.getOrDefault(AiStatus.UNAVAILABLE)
        _status.value = s
        return s
    }

    /** Asks AICore to fetch the model. AICore downloads it once for all apps, on its own schedule. */
    suspend fun download() {
        if (refreshStatus() != AiStatus.DOWNLOADABLE) return
        _status.value = AiStatus.DOWNLOADING
        runCatching {
            client().download().collect { d ->
                when (d) {
                    DownloadStatus.DownloadCompleted -> _status.value = AiStatus.AVAILABLE
                    is DownloadStatus.DownloadFailed -> _status.value = AiStatus.DOWNLOADABLE
                    else -> Unit
                }
            }
        }.onFailure { refreshStatus() }
    }

    val ready: Boolean get() = _status.value == AiStatus.AVAILABLE && System.currentTimeMillis() >= pausedUntil

    /** One short, low-temperature answer, or null when the model is missing, busy, over quota or slow. */
    suspend fun ask(prompt: String, maxTokens: Int = 256): String? {
        if (!ready) return null
        return lock.withLock {
            withTimeoutOrNull(TIMEOUT_MS) {
                runCatching {
                    val r = client().generateContent(
                        generateContentRequest(TextPart(prompt)) {
                            temperature = 0.1f
                            topK = 5
                            candidateCount = 1
                            maxOutputTokens = maxTokens
                        },
                    )
                    r.candidates.firstOrNull()?.text
                }.onFailure { e ->
                    // Quota and background errors: stop asking for an hour rather than retrying in a loop.
                    val msg = e.message.orEmpty().uppercase()
                    if ("QUOTA" in msg || "BACKGROUND" in msg || "BUSY" in msg) pausedUntil = System.currentTimeMillis() + PAUSE_MS
                }.getOrNull()
            }
        }
    }

    companion object {
        private const val TIMEOUT_MS = 20_000L
        private const val PAUSE_MS = 60 * 60_000L
    }
}
