package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.AssistantAction

@Composable
fun ActionTriggerCard(
    action: AssistantAction,
    actionStatus: String?,
    actionSucceeded: Boolean?,
    onExecuteClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (action is AssistantAction.None) return

    val statusColor = when (actionSucceeded) {
        true -> MaterialTheme.colorScheme.secondary
        false -> MaterialTheme.colorScheme.tertiary
        null -> MaterialTheme.colorScheme.primary
    }

    val statusLabel = when (actionSucceeded) {
        true -> stringResource(R.string.action_executed)
        false -> stringResource(R.string.action_failed)
        null -> stringResource(R.string.action_pending)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("action_trigger_card_${action.typeKey.lowercase()}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = statusColor.copy(alpha = 0.16f),
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = actionIcon(action),
                            contentDescription = action.displayTitle,
                            tint = statusColor,
                            modifier = Modifier.padding(8.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.action_card_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                        )
                        Text(
                            text = action.displayTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = statusColor.copy(alpha = 0.16f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (actionSucceeded == true) Icons.Rounded.CheckCircle else Icons.Rounded.Info,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                        )
                    }
                }
            }

            val subtitle = action.summarySubtitle()
            if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            if (!actionStatus.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = actionStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            FilledTonalButton(
                onClick = onExecuteClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("execute_action_button_${action.typeKey.lowercase()}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (actionSucceeded == true) {
                        stringResource(R.string.action_run_again)
                    } else {
                        stringResource(R.string.action_run_now)
                    },
                )
            }
        }
    }
}

private fun actionIcon(action: AssistantAction): ImageVector = when (action) {
    AssistantAction.None -> Icons.Rounded.Info
    is AssistantAction.SetTimer -> Icons.Rounded.Timer
    is AssistantAction.SetAlarm -> Icons.Rounded.Alarm
    is AssistantAction.ScheduleCalendarEvent -> Icons.Rounded.Event
    is AssistantAction.OpenApp -> Icons.Rounded.Apps
    is AssistantAction.ToggleFlashlight -> if (action.enabled) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff
    is AssistantAction.DialPhone -> Icons.Rounded.Call
    is AssistantAction.SendSms -> Icons.Rounded.Sms
    is AssistantAction.SendEmail -> Icons.Rounded.Email
    is AssistantAction.WebSearch -> Icons.Rounded.TravelExplore
    is AssistantAction.OpenMaps -> Icons.Rounded.Map
    is AssistantAction.OpenSettings -> Icons.Rounded.Settings
    AssistantAction.CheckDeviceStatus -> Icons.Rounded.Memory
}
