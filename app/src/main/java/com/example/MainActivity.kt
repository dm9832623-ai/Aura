package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.ui.AssistantViewModel
import com.example.ui.screens.AssistantScreen
import com.example.ui.screens.CapabilitiesScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.theme.AetherTheme

private enum class AetherTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    ASSISTANT(
        labelRes = R.string.nav_assistant,
        selectedIcon = Icons.Rounded.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome,
        testTag = "nav_tab_assistant",
    ),
    ACTIONS(
        labelRes = R.string.nav_actions,
        selectedIcon = Icons.Rounded.Bolt,
        unselectedIcon = Icons.Outlined.Bolt,
        testTag = "nav_tab_actions",
    ),
    HISTORY(
        labelRes = R.string.nav_history,
        selectedIcon = Icons.Rounded.History,
        unselectedIcon = Icons.Outlined.History,
        testTag = "nav_tab_history",
    ),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or ViewModels.
        configureAppCheck(this, intent)

        // STEP 2: Full edge-to-edge dark obsidian chrome.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        setContent {
            AetherTheme(darkTheme = true) {
                AetherAppRoot()
            }
        }
    }
}

@Composable
private fun AetherAppRoot(
    viewModel: AssistantViewModel = viewModel(),
) {
    var selectedTab by rememberSaveable { mutableStateOf(AetherTab.ASSISTANT) }
    val snackbarHostState = remember { SnackbarHostState() }

    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val activeSessionId by viewModel.activeSessionId.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceCaptureState.collectAsStateWithLifecycle()
    val inferenceState by viewModel.inferenceState.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val speakingMessageId by viewModel.speakingMessageId.collectAsStateWithLifecycle()
    val autoSpeakEnabled by viewModel.autoSpeakEnabled.collectAsStateWithLifecycle()
    val autoExecuteIntents by viewModel.autoExecuteIntents.collectAsStateWithLifecycle()
    val attachedImageUri by viewModel.attachedImageUri.collectAsStateWithLifecycle()
    val suggestedFollowUps by viewModel.suggestedFollowUps.collectAsStateWithLifecycle()
    val deviceTelemetry by viewModel.deviceTelemetry.collectAsStateWithLifecycle()
    val isFlashlightOn by viewModel.isFlashlightOn.collectAsStateWithLifecycle()
    val actionFeedback by viewModel.actionFeedbackMessage.collectAsStateWithLifecycle()

    LaunchedEffect(actionFeedback) {
        if (!actionFeedback.isNullOrBlank()) {
            snackbarHostState.showSnackbar(actionFeedback!!)
            viewModel.clearActionFeedback()
        }
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == AetherTab.ACTIONS) {
            viewModel.refreshTelemetry()
        }
    }

    // Back press on secondary tabs returns cleanly to the primary Assistant stage.
    BackHandler(enabled = selectedTab != AetherTab.ASSISTANT) {
        selectedTab = AetherTab.ASSISTANT
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                    ) {
                        AetherTab.entries.forEach { tab ->
                            val isSelected = tab == selectedTab
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        AetherTab.entries.forEach { tab ->
                            val isSelected = tab == selectedTab
                            NavigationRailItem(
                                selected = isSelected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    when (selectedTab) {
                        AetherTab.ASSISTANT -> AssistantScreen(
                            messages = messages,
                            voiceState = voiceState,
                            inferenceState = inferenceState,
                            isSpeaking = isSpeaking,
                            speakingMessageId = speakingMessageId,
                            autoSpeakEnabled = autoSpeakEnabled,
                            attachedImageUri = attachedImageUri,
                            suggestedFollowUps = suggestedFollowUps,
                            onToggleVoice = viewModel::toggleVoiceCapture,
                            onCancelVoice = viewModel::cancelVoiceCapture,
                            onDismissVoiceError = viewModel::dismissVoiceError,
                            onDismissInferenceError = viewModel::dismissInferenceError,
                            onToggleAutoSpeak = viewModel::toggleAutoSpeak,
                            onNewSession = viewModel::startNewSession,
                            onAttachImage = viewModel::attachImage,
                            onSubmitCommand = { prompt -> viewModel.submitCommand(prompt, viaVoice = false) },
                            onExecuteAction = viewModel::executeActionManually,
                            onSpeakMessage = viewModel::speakMessage,
                        )

                        AetherTab.ACTIONS -> CapabilitiesScreen(
                            telemetry = deviceTelemetry,
                            isFlashlightOn = isFlashlightOn,
                            autoExecuteIntents = autoExecuteIntents,
                            onRefreshTelemetry = viewModel::refreshTelemetry,
                            onToggleFlashlight = viewModel::toggleFlashlightDirect,
                            onToggleAutoExecute = viewModel::toggleAutoExecuteIntents,
                            onTryCommand = { command ->
                                selectedTab = AetherTab.ASSISTANT
                                viewModel.submitCommand(command, viaVoice = false)
                            },
                        )

                        AetherTab.HISTORY -> HistoryScreen(
                            sessions = sessions,
                            activeSessionId = activeSessionId,
                            onOpenSession = { session ->
                                viewModel.openSession(session)
                                selectedTab = AetherTab.ASSISTANT
                            },
                            onDeleteSession = viewModel::deleteSession,
                        )
                    }
                }
            }
        }
    }
}
