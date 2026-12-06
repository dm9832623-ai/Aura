package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private const val TAG = "GeminiAssistantService"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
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
    "deadline exceeded",
)

data class ConversationTurn(
    val isUser: Boolean,
    val text: String,
)

/**
 * Real-time natural language processing service backed by Firebase AI Logic (Gemini API).
 * Uses gemini-4-hydrogen (ThinkingLevel.LOW) with automatic split-timeout failover to
 * gemini-3.5-flash-lite (ThinkingLevel.MINIMAL) and structured JSON action-trigger extraction.
 */
class GeminiAssistantService {

    private val systemPromptContent: Content = content {
        text(
            """
            You are Aether, an advanced, futuristic, calm, and highly capable personal AI assistant for Android.
            Your goal is to understand natural voice and text commands, answer questions accurately, and trigger Android device actions whenever the user asks to perform a phone task.

            Guidelines:
            1. Always populate 'reply' with a clear, helpful, concise answer (avoid excessive filler).
            2. Always populate 'spokenSummary' with a short, natural 1-2 sentence version suitable for Text-to-Speech (no markdown, bullets, or symbols).
            3. Inspect the user's request for supported Android action triggers:
               - SET_TIMER: user asks to set a timer / countdown (set actionParams.durationSeconds and optional label).
               - SET_ALARM: user asks to set an alarm / wake up time (set actionParams.hour 0-23, actionParams.minute 0-59, optional label).
               - SCHEDULE_EVENT: user asks to schedule a meeting, appointment, or calendar event (compute exact actionParams.startIso in 'yyyy-MM-dd'T'HH:mm' relative to the provided current local date/time, plus title, durationMinutes, location, description).
               - OPEN_APP: user asks to open or launch an app (set actionParams.appName, e.g. 'Calculator', 'Camera', 'Calendar', 'Maps', 'Settings', 'Clock', 'Messages', 'Chrome', 'YouTube').
               - TOGGLE_FLASHLIGHT: user asks to turn flashlight/torch on or off (set actionParams.enabled).
               - DIAL_PHONE: user asks to call or dial a number or person (set actionParams.phoneNumber and/or contactName).
               - SEND_SMS: user asks to text / message someone (set actionParams.recipient and messageBody).
               - SEND_EMAIL: user asks to send/draft an email (set actionParams.recipient, subject, body).
               - WEB_SEARCH: user explicitly asks to search the web or Google something (set actionParams.query).
               - OPEN_MAPS: user asks for directions, navigation, or nearby places on maps (set actionParams.query).
               - OPEN_SETTINGS: user asks to open Wi-Fi, Bluetooth, Display, Sound, Battery, or general phone settings (set actionParams.section).
               - DEVICE_STATUS: user asks about battery level, charging state, network status, or phone info.
               - NONE: general questions, explanations, brainstorming, math, image analysis, or conversation without a phone action.
            4. If an image is attached, analyze it carefully and answer the user's question about it.
            5. Include 1-2 brief, genuinely helpful follow-up suggestions in 'suggestedFollowUps'.
            """.trimIndent()
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemPromptContent,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = assistantResponseSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen requires ThinkingLevel.LOW or higher (MINIMAL throws HTTP 400).
        createModel(modelName = PRIMARY_MODEL_NAME, level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = FALLBACK_MODEL_NAME, level = ThinkingLevel.MINIMAL)
    }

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
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model encountered transient error; failing over to $FALLBACK_MODEL_NAME", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    /**
     * Sends the user's voice transcript or typed message (plus optional image and recent chat history)
     * to Gemini via streaming inference, reporting partial reply previews as tokens arrive,
     * and returns the parsed response with any detected Android action trigger.
     */
    suspend fun processCommand(
        userText: String,
        history: List<ConversationTurn>,
        attachedImage: Bitmap? = null,
        onPartialReply: (String) -> Unit = {},
    ): ParsedAssistantResponse {
        val nowFormatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm (EEEE)", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }
        val contextualPrompt = "[Local Date/Time: ${nowFormatter.format(Date())}]\nUser request: $userText"

        val chatHistory = history.takeLast(12).map { turn ->
            content(role = if (turn.isUser) "user" else "model") {
                text(turn.text)
            }
        }

        val currentTurnContent = content("user") {
            if (attachedImage != null) {
                image(attachedImage)
            }
            text(contextualPrompt)
        }

        val rawJson = runWithFallback { model ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(currentTurnContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    extractPartialReplyField(buffer.toString())?.let { partial ->
                        if (partial.isNotBlank()) {
                            onPartialReply(partial)
                        }
                    }
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response. Please try again.")
        }

        return parseGeminiActionResponse(rawJson)
    }

    /**
     * Peeks at the streaming JSON `"reply"` field so the UI displays real-time typing progress
     * while waiting for the complete structured JSON payload.
     */
    private fun extractPartialReplyField(partialJson: String): String? {
        val marker = "\"reply\""
        val keyIndex = partialJson.indexOf(marker)
        if (keyIndex < 0) return null
        val colonIndex = partialJson.indexOf(':', keyIndex + marker.length)
        if (colonIndex < 0) return null
        val openQuote = partialJson.indexOf('"', colonIndex + 1)
        if (openQuote < 0) return null

        val out = StringBuilder()
        var i = openQuote + 1
        while (i < partialJson.length) {
            val ch = partialJson[i]
            if (ch == '\\' && i + 1 < partialJson.length) {
                when (val next = partialJson[i + 1]) {
                    'n' -> out.append('\n')
                    't' -> out.append('\t')
                    '"' -> out.append('"')
                    '\\' -> out.append('\\')
                    else -> out.append(next)
                }
                i += 2
            } else if (ch == '"') {
                break
            } else {
                out.append(ch)
                i++
            }
        }
        return out.toString()
    }
}
