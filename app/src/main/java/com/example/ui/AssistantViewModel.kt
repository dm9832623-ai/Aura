package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.actions.AndroidIntentExecutor
import com.example.actions.DeviceTelemetry
import com.example.ai.AssistantAction
import com.example.ai.ConversationTurn
import com.example.ai.GeminiAssistantService
import com.example.data.AssistantDatabase
import com.example.data.AssistantMessageEntity
import com.example.data.AssistantRepository
import com.example.data.AssistantSessionEntity
import com.example.voice.VoiceCaptureState
import com.example.voice.VoiceInputController
import com.example.voice.VoiceOutputController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "AssistantViewModel"

sealed interface InferenceUiState {
    data object Idle : InferenceUiState
    data object Loading : InferenceUiState
    data class Streaming(val partialText: String) : InferenceUiState
    data class Error(val message: String, val failedPrompt: String) : InferenceUiState
}

data class AssistantMessageUi(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val spokenSummary: String,
    val viaVoice: Boolean,
    val action: AssistantAction,
    val actionStatus: String?,
    val actionSucceeded: Boolean?,
    val imageUri: String?,
    val timestamp: Long,
)

@OptIn(ExperimentalCoroutinesApi::class)
class AssistantViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = AssistantRepository(
        AssistantDatabase.getInstance(application).assistantDao()
    )
    private val geminiService = GeminiAssistantService()
    private val intentExecutor = AndroidIntentExecutor(application)
    private val voiceOutput = VoiceOutputController(application)
    private val voiceInput = VoiceInputController(application) { recognizedText ->
        submitCommand(prompt = recognizedText, viaVoice = true)
    }

    private val _activeSessionId = MutableStateFlow<Long?>(null)
    val activeSessionId: StateFlow<Long?> = _activeSessionId.asStateFlow()

    val sessions: StateFlow<List<AssistantSessionEntity>> = repository.sessions
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val messages: StateFlow<List<AssistantMessageUi>> = _activeSessionId
        .flatMapLatest { sessionId ->
            if (sessionId == null) {
                flowOf(emptyList())
            } else {
                repository.observeMessages(sessionId).map { entities ->
                    entities.map { it.toUiModel() }
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val voiceCaptureState: StateFlow<VoiceCaptureState> = voiceInput.state
    val isSpeaking: StateFlow<Boolean> = voiceOutput.isSpeaking
    val speakingMessageId: StateFlow<Long?> = voiceOutput.activeMessageId

    private val _inferenceState = MutableStateFlow<InferenceUiState>(InferenceUiState.Idle)
    val inferenceState: StateFlow<InferenceUiState> = _inferenceState.asStateFlow()

    private val _autoSpeakEnabled = MutableStateFlow(true)
    val autoSpeakEnabled: StateFlow<Boolean> = _autoSpeakEnabled.asStateFlow()

    private val _autoExecuteIntents = MutableStateFlow(true)
    val autoExecuteIntents: StateFlow<Boolean> = _autoExecuteIntents.asStateFlow()

    private val _attachedImageUri = MutableStateFlow<Uri?>(null)
    val attachedImageUri: StateFlow<Uri?> = _attachedImageUri.asStateFlow()

    private val _suggestedFollowUps = MutableStateFlow<List<String>>(emptyList())
    val suggestedFollowUps: StateFlow<List<String>> = _suggestedFollowUps.asStateFlow()

    private val _deviceTelemetry = MutableStateFlow(intentExecutor.readDeviceTelemetry())
    val deviceTelemetry: StateFlow<DeviceTelemetry> = _deviceTelemetry.asStateFlow()

    private val _isFlashlightOn = MutableStateFlow(false)
    val isFlashlightOn: StateFlow<Boolean> = _isFlashlightOn.asStateFlow()

    private val _actionFeedbackMessage = MutableStateFlow<String?>(null)
    val actionFeedbackMessage: StateFlow<String?> = _actionFeedbackMessage.asStateFlow()

    private var activeSessionTitle: String = "New Voice Session"

    fun toggleVoiceCapture() {
        when (voiceCaptureState.value) {
            is VoiceCaptureState.Listening -> voiceInput.stopListening()
            else -> {
                voiceOutput.stop()
                _inferenceState.value = InferenceUiState.Idle
                voiceInput.startListening()
            }
        }
    }

    fun cancelVoiceCapture() {
        voiceInput.cancelListening()
    }

    fun dismissVoiceError() {
        voiceInput.clearError()
    }

    fun dismissInferenceError() {
        if (_inferenceState.value is InferenceUiState.Error) {
            _inferenceState.value = InferenceUiState.Idle
        }
    }

    fun toggleAutoSpeak() {
        val next = !_autoSpeakEnabled.value
        _autoSpeakEnabled.value = next
        if (!next) {
            voiceOutput.stop()
        }
    }

    fun toggleAutoExecuteIntents() {
        _autoExecuteIntents.value = !_autoExecuteIntents.value
    }

    fun attachImage(uri: Uri?) {
        _attachedImageUri.value = uri
    }

    fun speakMessage(message: AssistantMessageUi) {
        if (isSpeaking.value && speakingMessageId.value == message.id) {
            voiceOutput.stop()
        } else {
            val speechText = message.spokenSummary.ifBlank { message.text }
            voiceOutput.speak(speechText, messageId = message.id)
        }
    }

    fun stopSpeaking() {
        voiceOutput.stop()
    }

    fun startNewSession() {
        voiceInput.cancelListening()
        voiceOutput.stop()
        _activeSessionId.value = null
        activeSessionTitle = "New Voice Session"
        _suggestedFollowUps.value = emptyList()
        _inferenceState.value = InferenceUiState.Idle
        _attachedImageUri.value = null
    }

    fun openSession(session: AssistantSessionEntity) {
        voiceInput.cancelListening()
        voiceOutput.stop()
        _activeSessionId.value = session.id
        activeSessionTitle = session.title
        _suggestedFollowUps.value = emptyList()
        _inferenceState.value = InferenceUiState.Idle
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            if (_activeSessionId.value == sessionId) {
                startNewSession()
            }
            repository.deleteSession(sessionId)
        }
    }

    fun refreshTelemetry() {
        _deviceTelemetry.value = intentExecutor.readDeviceTelemetry()
        _isFlashlightOn.value = intentExecutor.isFlashlightEnabled()
    }

    fun toggleFlashlightDirect() {
        val target = !_isFlashlightOn.value
        val result = intentExecutor.executeToggleFlashlight(target)
        _isFlashlightOn.value = intentExecutor.isFlashlightEnabled()
        _actionFeedbackMessage.value = result.statusMessage
    }

    fun clearActionFeedback() {
        _actionFeedbackMessage.value = null
    }

    fun executeActionManually(messageId: Long, action: AssistantAction) {
        if (action is AssistantAction.None) return
        val result = intentExecutor.execute(action)
        _isFlashlightOn.value = intentExecutor.isFlashlightEnabled()
        if (action is AssistantAction.CheckDeviceStatus) {
            refreshTelemetry()
        }
        val statusText = result.telemetryDetails ?: result.statusMessage
        viewModelScope.launch {
            repository.updateActionResult(
                messageId = messageId,
                status = statusText,
                succeeded = result.success,
            )
        }
        _actionFeedbackMessage.value = statusText
    }

    fun submitCommand(prompt: String, viaVoice: Boolean = false) {
        val cleaned = prompt.trim()
        val imageUri = _attachedImageUri.value
        if (cleaned.isEmpty() && imageUri == null) return
        if (_inferenceState.value is InferenceUiState.Loading ||
            _inferenceState.value is InferenceUiState.Streaming
        ) {
            return
        }

        val effectivePrompt = cleaned.ifEmpty { "Analyze this image and describe what you see." }
        _attachedImageUri.value = null
        voiceOutput.stop()

        viewModelScope.launch {
            _inferenceState.value = InferenceUiState.Loading
            try {
                // Ensure a persistent Room session exists.
                val sessionId = _activeSessionId.value ?: repository.createSession(effectivePrompt).also {
                    _activeSessionId.value = it
                    activeSessionTitle = effectivePrompt.take(48)
                }

                // Capture conversation context prior to appending this new user turn.
                val priorHistory = messages.value.map { msg ->
                    ConversationTurn(isUser = msg.isUser, text = msg.text)
                }

                repository.addUserMessage(
                    sessionId = sessionId,
                    text = effectivePrompt,
                    viaVoice = viaVoice,
                    imageUri = imageUri?.toString(),
                )

                val bitmap = imageUri?.let { decodeScaledBitmap(it) }

                val parsed = geminiService.processCommand(
                    userText = effectivePrompt,
                    history = priorHistory,
                    attachedImage = bitmap,
                    onPartialReply = { partial ->
                        _inferenceState.value = InferenceUiState.Streaming(partial)
                    },
                )

                var finalReply = parsed.reply
                var actionStatus: String? = null
                var actionSucceeded: Boolean? = null

                if (parsed.action !is AssistantAction.None) {
                    if (_autoExecuteIntents.value) {
                        val execResult = intentExecutor.execute(parsed.action)
                        _isFlashlightOn.value = intentExecutor.isFlashlightEnabled()
                        actionStatus = execResult.telemetryDetails ?: execResult.statusMessage
                        actionSucceeded = execResult.success

                        if (parsed.action is AssistantAction.CheckDeviceStatus && execResult.telemetryDetails != null) {
                            refreshTelemetry()
                            finalReply = "${parsed.reply}\n\n${execResult.telemetryDetails}"
                        }
                    } else {
                        actionStatus = "Ready to execute — tap below"
                        actionSucceeded = null
                    }
                }

                val savedMsgId = repository.addAssistantMessage(
                    sessionId = sessionId,
                    sessionTitle = activeSessionTitle,
                    reply = finalReply,
                    spokenSummary = parsed.spokenSummary,
                    action = parsed.action,
                    actionStatus = actionStatus,
                    actionSucceeded = actionSucceeded,
                )

                _suggestedFollowUps.value = parsed.suggestedFollowUps
                _inferenceState.value = InferenceUiState.Idle

                if (_autoSpeakEnabled.value) {
                    val toSpeak = if (parsed.action is AssistantAction.CheckDeviceStatus && actionStatus != null) {
                        actionStatus
                    } else {
                        parsed.spokenSummary.ifBlank { finalReply }
                    }
                    voiceOutput.speak(toSpeak, messageId = savedMsgId)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini processing timed out after fallback attempt", e)
                _inferenceState.value = InferenceUiState.Error(
                    message = "Request timed out while contacting Gemini. Please try again.",
                    failedPrompt = effectivePrompt,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini processing failed", e)
                _inferenceState.value = InferenceUiState.Error(
                    message = e.localizedMessage ?: "Failed to process command with Gemini.",
                    failedPrompt = effectivePrompt,
                )
            }
        }
    }

    private suspend fun decodeScaledBitmap(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val resolver = getApplication<Application>().contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
            var sampleSize = 1
            while (maxDim / sampleSize > 1024) {
                sampleSize *= 2
            }
            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to decode attached image", e)
            null
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceInput.release()
        voiceOutput.release()
    }

    private fun AssistantMessageEntity.toUiModel(): AssistantMessageUi = AssistantMessageUi(
        id = id,
        isUser = isUser,
        text = text,
        spokenSummary = spokenSummary,
        viaVoice = viaVoice,
        action = AssistantAction.fromJsonString(actionJson),
        actionStatus = actionStatus,
        actionSucceeded = actionSucceeded,
        imageUri = imageUri,
        timestamp = timestamp,
    )
}
