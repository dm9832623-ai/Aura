package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.actions.DeviceTelemetry

private data class CapabilitySpec(
    val id: String,
    val title: String,
    val intentType: String,
    val description: String,
    val sampleCommand: String,
    val icon: ImageVector,
)

private val CAPABILITIES = listOf(
    CapabilitySpec(
        id = "schedule_event",
        title = "Schedule Calendar Events",
        intentType = "CalendarContract.ACTION_INSERT",
        description = "Parses natural dates, times, and locations into prefilled Android calendar invites.",
        sampleCommand = "Schedule design review tomorrow at 2:30 PM for 45 minutes",
        icon = Icons.Rounded.Event,
    ),
    CapabilitySpec(
        id = "set_timer",
        title = "Countdown Timers",
        intentType = "AlarmClock.ACTION_SET_TIMER",
        description = "Converts spoken durations and labels directly into active Clock timers.",
        sampleCommand = "Set a 10-minute focus timer",
        icon = Icons.Rounded.Timer,
    ),
    CapabilitySpec(
        id = "set_alarm",
        title = "Smart Alarms",
        intentType = "AlarmClock.ACTION_SET_ALARM",
        description = "Sets wake-up or reminder alarms with custom labels via natural speech.",
        sampleCommand = "Set an alarm for 7:15 AM labeled Morning Run",
        icon = Icons.Rounded.Alarm,
    ),
    CapabilitySpec(
        id = "open_app",
        title = "Launch Installed Apps",
        intentType = "PackageManager • ACTION_MAIN",
        description = "Finds and launches installed Android applications or system categories by name.",
        sampleCommand = "Open Settings",
        icon = Icons.Rounded.Apps,
    ),
    CapabilitySpec(
        id = "flashlight",
        title = "Camera Torch Control",
        intentType = "CameraManager.setTorchMode",
        description = "Controls the rear LED flashlight directly through Android Camera2 APIs.",
        sampleCommand = "Turn on the flashlight",
        icon = Icons.Rounded.FlashlightOn,
    ),
    CapabilitySpec(
        id = "maps",
        title = "Maps & Navigation",
        intentType = "Intent.ACTION_VIEW (geo:)",
        description = "Finds nearby places or launches map directions from voice requests.",
        sampleCommand = "Show coffee shops near me on Maps",
        icon = Icons.Rounded.Map,
    ),
    CapabilitySpec(
        id = "dialer",
        title = "Phone Dialer",
        intentType = "Intent.ACTION_DIAL",
        description = "Prepares phone numbers in the system dialer safely without invasive permissions.",
        sampleCommand = "Dial 555-0199",
        icon = Icons.Rounded.Call,
    ),
    CapabilitySpec(
        id = "sms",
        title = "Draft SMS Messages",
        intentType = "Intent.ACTION_SENDTO (smsto:)",
        description = "Composes pre-written text messages ready to review and send.",
        sampleCommand = "Text 555-0142 that I am running 5 minutes late",
        icon = Icons.Rounded.Sms,
    ),
    CapabilitySpec(
        id = "email",
        title = "Draft Emails",
        intentType = "Intent.ACTION_SENDTO (mailto:)",
        description = "Generates subject lines and bodies directly inside your email client.",
        sampleCommand = "Draft an email to alex@example.com about Friday's launch",
        icon = Icons.Rounded.Email,
    ),
    CapabilitySpec(
        id = "web_search",
        title = "Web Search & Settings",
        intentType = "ACTION_VIEW / Settings.ACTION_*",
        description = "Triggers live web searches or jumps straight to Wi-Fi, Bluetooth, or Display settings.",
        sampleCommand = "Open Wi-Fi settings",
        icon = Icons.Rounded.TravelExplore,
    ),
)

@Composable
fun CapabilitiesScreen(
    telemetry: DeviceTelemetry,
    isFlashlightOn: Boolean,
    autoExecuteIntents: Boolean,
    onRefreshTelemetry: () -> Unit,
    onToggleFlashlight: () -> Unit,
    onToggleAutoExecute: () -> Unit,
    onTryCommand: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp)
            .testTag("capabilities_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.capabilities_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.capabilities_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(14.dp))

            // Live Device Telemetry HUD Card
            DeviceTelemetryCard(
                telemetry = telemetry,
                isFlashlightOn = isFlashlightOn,
                autoExecuteIntents = autoExecuteIntents,
                onRefresh = onRefreshTelemetry,
                onToggleFlashlight = onToggleFlashlight,
                onToggleAutoExecute = onToggleAutoExecute,
            )
        }

        items(items = CAPABILITIES, key = { it.id }) { spec ->
            CapabilityCard(
                spec = spec,
                onTryClick = { onTryCommand(spec.sampleCommand) },
            )
        }
    }
}

@Composable
private fun DeviceTelemetryCard(
    telemetry: DeviceTelemetry,
    isFlashlightOn: Boolean,
    autoExecuteIntents: Boolean,
    onRefresh: () -> Unit,
    onToggleFlashlight: () -> Unit,
    onToggleAutoExecute: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("device_telemetry_card"),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.telemetry_header),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("refresh_telemetry_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh device telemetry",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TelemetryMetricTile(
                    icon = if (telemetry.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                    label = "BATTERY",
                    value = "${telemetry.batteryPercent}%",
                    sublabel = if (telemetry.isCharging) "Charging" else "Active",
                    modifier = Modifier.weight(1f),
                )
                TelemetryMetricTile(
                    icon = Icons.Rounded.Wifi,
                    label = "NETWORK",
                    value = telemetry.networkLabel.substringBefore(" "),
                    sublabel = telemetry.androidVersion,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Quick Flashlight Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.FlashlightOn,
                        contentDescription = null,
                        tint = if (isFlashlightOn) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.flashlight_label),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = telemetry.deviceModel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Switch(
                    checked = isFlashlightOn,
                    onCheckedChange = { onToggleFlashlight() },
                    modifier = Modifier.testTag("flashlight_switch"),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Auto-Execute Intents Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Auto-Execute Intents",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Run parsed Android actions immediately upon reply",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Switch(
                    checked = autoExecuteIntents,
                    onCheckedChange = { onToggleAutoExecute() },
                    modifier = Modifier.testTag("auto_execute_switch"),
                )
            }
        }
    }
}

@Composable
private fun TelemetryMetricTile(
    icon: ImageVector,
    label: String,
    value: String,
    sublabel: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = sublabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CapabilityCard(
    spec: CapabilitySpec,
    onTryClick: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("capability_card_${spec.id}"),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(44.dp),
            ) {
                Icon(
                    imageVector = spec.icon,
                    contentDescription = spec.title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(10.dp),
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = spec.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = spec.intentType,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = spec.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            FilledTonalButton(
                onClick = onTryClick,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier.testTag("try_capability_${spec.id}"),
            ) {
                Text(text = stringResource(R.string.try_command))
            }
        }
    }
}
