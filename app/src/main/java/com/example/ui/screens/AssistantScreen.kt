package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.ai.AssistantAction
import com.example.ui.AssistantMessageUi
import com.example.ui.InferenceUiState
import com.example.ui.components.ActionTriggerCard
import com.example.ui.components.NeuralOrb
import com.example.ui.components.OrbVisualMode
import com.example.voice.VoiceCaptureState

private val STARTER_COMMANDS = listOf(
    "Set a 5-minute timer for pasta",
    "Schedule team sync tomorrow at 10 AM",
    "Open Calculator",
    "Check my battery & device status",
    "Turn on the flashlight",
    "Explain quantum entanglement simply",
)

@Composable
fun AssistantScreen(
    messages: List<AssistantMessageUi>,
    voiceState: VoiceCaptureState,
    inferenceState: InferenceUiState,
    isSpeaking: Boolean,
    speakingMessageId: Long?,
    autoSpeakEnabled: Boolean,
    attachedImageUri: Uri?,
    suggestedFollowUps: List<String>,
    onToggleVoice: () -> Unit,
    onCancelVoice: () -> Unit,
    onDismissVoiceError: () -> Unit,
    onDismissInferenceError: () -> Unit,
    onToggleAutoSpeak: () -> Unit,
    onNewSession: () -> Unit,
    onAttachImage: (Uri?) -> Unit,
    onSubmitCommand: (String) -> Unit,
    onExecuteAction: (Long, AssistantAction) -> Unit,
    onSpeakMessage: (AssistantMessageUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()

    var inputText by rememberSaveable { mutableStateOf("") }
    var micPermissionDenied by rememberSaveable { mutableStateOf(false) }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            micPermissionDenied = false
            onToggleVoice()
        } else {
            micPermissionDenied = true
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            onAttachImage(uri)
        }
    }

    val requestVoiceCapture: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            micPermissionDenied = false
            onToggleVoice()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val orbMode = when {
        voiceState is VoiceCaptureState.Listening -> OrbVisualMode.LISTENING
        inferenceState is InferenceUiState.Loading || inferenceState is InferenceUiState.Streaming -> OrbVisualMode.PROCESSING
        isSpeaking -> OrbVisualMode.SPEAKING
        else -> OrbVisualMode.IDLE
    }

    val audioLevel = (voiceState as? VoiceCaptureState.Listening)?.audioLevel ?: 0f

    LaunchedEffect(messages.size, inferenceState) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Subtle atmospheric neural horizon backdrop
        Image(
            painter = painterResource(id = R.drawable.img_aether_backdrop_1796536055856),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(if (messages.isEmpty()) 0.55f else 0.22f),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.background.copy(alpha = 0.45f),
                            MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                            MaterialTheme.colorScheme.background,
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.Center)
                .imePadding(),
        ) {
            // Top Status Header
            AssistantHeader(
                orbMode = orbMode,
                autoSpeakEnabled = autoSpeakEnabled,
                hasMessages = messages.isNotEmpty(),
                onToggleAutoSpeak = onToggleAutoSpeak,
                onNewSession = onNewSession,
            )

            // Live Speech-to-Text Transcript Pill while listening
            AnimatedVisibility(
                visible = voiceState is VoiceCaptureState.Listening,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                val listening = voiceState as? VoiceCaptureState.Listening
                LiveVoiceTranscriptBanner(
                    partialTranscript = listening?.partialTranscript.orEmpty(),
                    onCancel = onCancelVoice,
                )
            }

            // Voice error / mic permission banners
            AnimatedVisibility(visible = micPermissionDenied) {
                StatusAlertBanner(
                    message = stringResource(R.string.mic_permission_needed),
                    actionLabel = stringResource(R.string.grant_permission),
                    onAction = { audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    onDismiss = { micPermissionDenied = false },
                )
            }

            AnimatedVisibility(visible = voiceState is VoiceCaptureState.Error) {
                val err = (voiceState as? VoiceCaptureState.Error)?.message.orEmpty()
                StatusAlertBanner(
                    message = err,
                    actionLabel = null,
                    onAction = {},
                    onDismiss = onDismissVoiceError,
                )
            }

            // Main Stage: Empty Hero Voice Orb OR Live Conversation Stream
            if (messages.isEmpty() && inferenceState !is InferenceUiState.Loading && inferenceState !is InferenceUiState.Streaming) {
                EmptyAssistantStage(
                    orbMode = orbMode,
                    audioLevel = audioLevel,
                    onOrbClick = requestVoiceCapture,
                    onPromptSelected = onSubmitCommand,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("conversation_list"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(items = messages, key = { it.id }) { msg ->
                        MessageBubbleItem(
                            message = msg,
                            isCurrentlySpeaking = isSpeaking && speakingMessageId == msg.id,
                            onSpeakClick = { onSpeakMessage(msg) },
                            onCopyClick = { clipboard.setText(AnnotatedString(msg.text)) },
                            onExecuteAction = { onExecuteAction(msg.id, msg.action) },
                        )
                    }

                    if (inferenceState is InferenceUiState.Loading || inferenceState is InferenceUiState.Streaming) {
                        item(key = "streaming_bubble") {
                            StreamingAssistantBubble(
                                partialText = (inferenceState as? InferenceUiState.Streaming)?.partialText.orEmpty()
                            )
                        }
                    }

                    if (inferenceState is InferenceUiState.Error) {
                        item(key = "error_card") {
                            GeminiErrorCard(
                                message = inferenceState.message,
                                onRetry = {
                                    onDismissInferenceError()
                                    onSubmitCommand(inferenceState.failedPrompt)
                                },
                                onDismiss = onDismissInferenceError,
                            )
                        }
                    }
                }
            }

            // Dynamic follow-up chips from Gemini
            AnimatedVisibility(
                visible = suggestedFollowUps.isNotEmpty() &&
                    inferenceState is InferenceUiState.Idle &&
                    messages.isNotEmpty(),
            ) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(suggestedFollowUps) { suggestion ->
                        AssistChip(
                            onClick = { onSubmitCommand(suggestion) },
                            label = {
                                Text(
                                    text = suggestion,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                labelColor = MaterialTheme.colorScheme.onSurface,
                                leadingIconContentColor = MaterialTheme.colorScheme.primary,
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        )
                    }
                }
            }

            // Attached image preview strip
            AnimatedVisibility(visible = attachedImageUri != null) {
                AttachedImageBar(
                    imageUri = attachedImageUri,
                    onRemove = { onAttachImage(null) },
                )
            }

            // Command Input & Reactive Voice Orb Dock
            CommandInputDock(
                inputText = inputText,
                onInputChange = { inputText = it },
                orbMode = orbMode,
                audioLevel = audioLevel,
                isBusy = inferenceState is InferenceUiState.Loading || inferenceState is InferenceUiState.Streaming,
                hasAttachedImage = attachedImageUri != null,
                onPickPhoto = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onVoiceClick = requestVoiceCapture,
                onSendClick = {
                    val toSend = inputText
                    inputText = ""
                    onSubmitCommand(toSend)
                },
            )
        }
    }
}

@Composable
private fun AssistantHeader(
    orbMode: OrbVisualMode,
    autoSpeakEnabled: Boolean,
    hasMessages: Boolean,
    onToggleAutoSpeak: () -> Unit,
    onNewSession: () -> Unit,
) {
    val statusText = when (orbMode) {
        OrbVisualMode.IDLE -> stringResource(R.string.status_ready)
        OrbVisualMode.LISTENING -> stringResource(R.string.status_listening)
        OrbVisualMode.PROCESSING -> stringResource(R.string.status_processing)
        OrbVisualMode.SPEAKING -> stringResource(R.string.status_speaking)
    }

    val statusDotColor = when (orbMode) {
        OrbVisualMode.IDLE -> MaterialTheme.colorScheme.primary
        OrbVisualMode.LISTENING -> MaterialTheme.colorScheme.primary
        OrbVisualMode.PROCESSING -> MaterialTheme.colorScheme.tertiary
        OrbVisualMode.SPEAKING -> MaterialTheme.colorScheme.secondary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(statusDotColor),
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusDotColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(
                onClick = onToggleAutoSpeak,
                modifier = Modifier.testTag("toggle_tts_button"),
            ) {
                Icon(
                    imageVector = if (autoSpeakEnabled) {
                        Icons.AutoMirrored.Rounded.VolumeUp
                    } else {
                        Icons.AutoMirrored.Rounded.VolumeOff
                    },
                    contentDescription = stringResource(R.string.cd_toggle_tts),
                    tint = if (autoSpeakEnabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }

            if (hasMessages) {
                IconButton(
                    onClick = onNewSession,
                    modifier = Modifier.testTag("new_session_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.cd_new_session),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyAssistantStage(
    orbMode: OrbVisualMode,
    audioLevel: Float,
    onOrbClick: () -> Unit,
    onPromptSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        item {
            NeuralOrb(
                mode = orbMode,
                audioLevel = audioLevel,
                size = 176.dp,
                onClick = onOrbClick,
                testTagName = "hero_voice_orb_button",
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.empty_greeting_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.empty_greeting_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            Spacer(modifier = Modifier.height(24.dp))
        }

        items(STARTER_COMMANDS.chunked(2)) { pair ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                pair.forEach { command ->
                    Surface(
                        onClick = { onPromptSelected(command) },
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("starter_command_chip"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = command,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveVoiceTranscriptBanner(
    partialTranscript: String,
    onCancel: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("live_voice_banner"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = partialTranscript.ifBlank { "Listening… speak your command clearly" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onCancel,
                modifier = Modifier.testTag("cancel_voice_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Cancel listening",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
private fun MessageBubbleItem(
    message: AssistantMessageUi,
    isCurrentlySpeaking: Boolean,
    onSpeakClick: () -> Unit,
    onCopyClick: () -> Unit,
    onExecuteAction: () -> Unit,
) {
    val alignment = if (message.isUser) Alignment.End else Alignment.Start
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment,
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = if (message.isUser) 20.dp else 6.dp,
                bottomEnd = if (message.isUser) 6.dp else 20.dp,
            ),
            color = if (message.isUser) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
            border = BorderStroke(
                width = 1.dp,
                color = if (message.isUser) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
            ),
            modifier = Modifier.widthIn(max = 560.dp),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                if (message.isUser && message.viaVoice) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(bottom = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "VOICE TRANSCRIPT",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                if (!message.imageUri.isNullOrBlank()) {
                    AsyncImage(
                        model = message.imageUri,
                        contentDescription = "Attached user image",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(MaterialTheme.shapes.small),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (message.isUser) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )

                if (!message.isUser && message.action !is AssistantAction.None) {
                    Spacer(modifier = Modifier.height(12.dp))
                    ActionTriggerCard(
                        action = message.action,
                        actionStatus = message.actionStatus,
                        actionSucceeded = message.actionSucceeded,
                        onExecuteClick = onExecuteAction,
                    )
                }

                if (!message.isUser) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        IconButton(
                            onClick = onSpeakClick,
                            modifier = Modifier.testTag("speak_message_${message.id}"),
                        ) {
                            Icon(
                                imageVector = if (isCurrentlySpeaking) {
                                    Icons.Rounded.StopCircle
                                } else {
                                    Icons.AutoMirrored.Rounded.VolumeUp
                                },
                                contentDescription = if (isCurrentlySpeaking) {
                                    stringResource(R.string.cd_stop_speaking)
                                } else {
                                    stringResource(R.string.cd_speak_reply)
                                },
                                tint = if (isCurrentlySpeaking) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        IconButton(
                            onClick = onCopyClick,
                            modifier = Modifier.testTag("copy_message_${message.id}"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = stringResource(R.string.cd_copy_reply),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamingAssistantBubble(partialText: String) {
    Surface(
        shape = RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth(0.9f)
            .testTag("streaming_assistant_bubble"),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "AETHER • GEMINI PROCESSING",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (partialText.isNotBlank()) {
                Text(
                    text = partialText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(CircleShape),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            )
        }
    }
}

@Composable
private fun GeminiErrorCard(
    message: String,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gemini_error_card"),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Dismiss", color = MaterialTheme.colorScheme.onErrorContainer)
                }
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier.testTag("retry_gemini_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Retry")
                }
            }
        }
    }
}

@Composable
private fun StatusAlertBanner(
    message: String,
    actionLabel: String?,
    onAction: () -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.tertiaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.weight(1f),
            )
            if (actionLabel != null) {
                TextButton(onClick = onAction) {
                    Text(actionLabel)
                }
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss",
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
        }
    }
}

@Composable
private fun AttachedImageBar(
    imageUri: Uri?,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            AsyncImage(
                model = imageUri,
                contentDescription = "Selected photo preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(56.dp)
                    .clip(MaterialTheme.shapes.small),
            )
            Surface(
                onClick = onRemove,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(22.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cd_remove_photo),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(3.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = "Image attached for Gemini visual analysis",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun CommandInputDock(
    inputText: String,
    onInputChange: (String) -> Unit,
    orbMode: OrbVisualMode,
    audioLevel: Float,
    isBusy: Boolean,
    hasAttachedImage: Boolean,
    onPickPhoto: () -> Unit,
    onVoiceClick: () -> Unit,
    onSendClick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconButton(
                onClick = onPickPhoto,
                modifier = Modifier.testTag("attach_photo_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Image,
                    contentDescription = stringResource(R.string.cd_attach_photo),
                    tint = if (hasAttachedImage) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = onInputChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.input_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                textStyle = MaterialTheme.typography.bodyLarge,
                maxLines = 3,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = Color.Transparent,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (!isBusy && (inputText.isNotBlank() || hasAttachedImage)) {
                            onSendClick()
                        }
                    }
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("command_text_input"),
            )

            if (inputText.isNotBlank() || hasAttachedImage) {
                FilledIconButton(
                    onClick = onSendClick,
                    enabled = !isBusy,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("send_command_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(R.string.cd_send_message),
                    )
                }
            } else {
                NeuralOrb(
                    mode = orbMode,
                    audioLevel = audioLevel,
                    size = 54.dp,
                    onClick = onVoiceClick,
                    testTagName = "dock_voice_orb_button",
                )
            }
        }
    }
}
