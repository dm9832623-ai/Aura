package com.example.actions

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import com.example.ai.AssistantAction
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private const val TAG = "AndroidIntentExecutor"

data class ActionExecutionResult(
    val success: Boolean,
    val statusMessage: String,
    val telemetryDetails: String? = null,
)

data class DeviceTelemetry(
    val batteryPercent: Int,
    val isCharging: Boolean,
    val networkLabel: String,
    val mediaVolumePercent: Int,
    val deviceModel: String,
    val androidVersion: String,
)

/**
 * Executes standard Android Intents and supported device APIs for parsed Gemini action triggers.
 * Strictly uses zero-permission or least-privilege Play-compliant system Intents
 * (ACTION_DIAL, ACTION_SENDTO, AlarmClock, CalendarContract, Photo Picker, Settings).
 */
class AndroidIntentExecutor(private val context: Context) {

    private var flashlightState: Boolean = false

    fun isFlashlightEnabled(): Boolean = flashlightState

    fun execute(action: AssistantAction): ActionExecutionResult {
        return when (action) {
            AssistantAction.None -> ActionExecutionResult(true, "No device action requested.")
            is AssistantAction.SetTimer -> executeSetTimer(action)
            is AssistantAction.SetAlarm -> executeSetAlarm(action)
            is AssistantAction.ScheduleCalendarEvent -> executeScheduleEvent(action)
            is AssistantAction.OpenApp -> executeOpenApp(action)
            is AssistantAction.ToggleFlashlight -> executeToggleFlashlight(action.enabled)
            is AssistantAction.DialPhone -> executeDialPhone(action)
            is AssistantAction.SendSms -> executeSendSms(action)
            is AssistantAction.SendEmail -> executeSendEmail(action)
            is AssistantAction.WebSearch -> executeWebSearch(action.query)
            is AssistantAction.OpenMaps -> executeOpenMaps(action.query)
            is AssistantAction.OpenSettings -> executeOpenSettings(action.section)
            AssistantAction.CheckDeviceStatus -> executeDeviceStatus()
        }
    }

    private fun executeSetTimer(action: AssistantAction.SetTimer): ActionExecutionResult {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, action.durationSeconds.coerceAtLeast(1))
            if (action.label.isNotBlank()) {
                putExtra(AlarmClock.EXTRA_MESSAGE, action.label)
            }
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentSafely(
            intent = intent,
            successMessage = "Timer sent to Clock app (${action.summarySubtitle()}).",
            fallbackMessage = "No compatible Clock app found to start timer (${action.summarySubtitle()}).",
        )
    }

    private fun executeSetAlarm(action: AssistantAction.SetAlarm): ActionExecutionResult {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, action.hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, action.minute.coerceIn(0, 59))
            if (action.label.isNotBlank()) {
                putExtra(AlarmClock.EXTRA_MESSAGE, action.label)
            }
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentSafely(
            intent = intent,
            successMessage = "Alarm configured in Clock app (${action.summarySubtitle()}).",
            fallbackMessage = "No compatible Clock app found to set alarm.",
        )
    }

    private fun executeScheduleEvent(action: AssistantAction.ScheduleCalendarEvent): ActionExecutionResult {
        val startMillis = parseIsoDateTimeMillis(action.startIso)
            ?: (System.currentTimeMillis() + 60L * 60L * 1000L)
        val endMillis = startMillis + action.durationMinutes.coerceAtLeast(15) * 60L * 1000L

        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, action.title)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
            if (action.location.isNotBlank()) {
                putExtra(CalendarContract.Events.EVENT_LOCATION, action.location)
            }
            if (action.description.isNotBlank()) {
                putExtra(CalendarContract.Events.DESCRIPTION, action.description)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentSafely(
            intent = intent,
            successMessage = "Opened Calendar to save \"${action.title}\".",
            fallbackMessage = "No Calendar app available to schedule \"${action.title}\".",
        )
    }

    private fun executeOpenApp(action: AssistantAction.OpenApp): ActionExecutionResult {
        val normalized = action.appName.trim().lowercase(Locale.US)

        // 1. Check installed launcher activities matching the requested app name.
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val pm = context.packageManager
        val resolvedApps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
        }

        val bestMatch = resolvedApps.firstOrNull { info ->
            val label = info.loadLabel(pm).toString().lowercase(Locale.US)
            label == normalized || label.contains(normalized) || normalized.contains(label)
        }

        if (bestMatch != null) {
            val launch = pm.getLaunchIntentForPackage(bestMatch.activityInfo.packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (launch != null) {
                return launchIntentSafely(
                    intent = launch,
                    successMessage = "Launched ${bestMatch.loadLabel(pm)}.",
                    fallbackMessage = "Could not launch ${action.appName}.",
                )
            }
        }

        // 2. Smart standard Android system intent fallbacks for common app categories.
        val categoryFallbackIntent: Intent? = when {
            "setting" in normalized -> Intent(Settings.ACTION_SETTINGS)
            "camera" in normalized -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            "clock" in normalized || "timer" in normalized || "alarm" in normalized -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
            "calendar" in normalized -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR)
            "calc" in normalized -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALCULATOR)
            "map" in normalized -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MAPS)
            "browser" in normalized || "chrome" in normalized -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER)
            "mail" in normalized || "gmail" in normalized -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_EMAIL)
            "message" in normalized || "sms" in normalized -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING)
            "contact" in normalized -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CONTACTS)
            "phone" in normalized || "dial" in normalized -> Intent(Intent.ACTION_DIAL)
            "music" in normalized || "spotify" in normalized -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC)
            "gallery" in normalized || "photo" in normalized -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY)
            else -> null
        }

        if (categoryFallbackIntent != null) {
            categoryFallbackIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return launchIntentSafely(
                intent = categoryFallbackIntent,
                successMessage = "Opened ${action.appName}.",
                fallbackMessage = "${action.appName} is not installed on this device.",
            )
        }

        return ActionExecutionResult(
            success = false,
            statusMessage = "Could not find \"${action.appName}\" installed on this device.",
        )
    }

    fun executeToggleFlashlight(enabled: Boolean): ActionExecutionResult {
        return try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val torchCameraId = cameraManager.cameraIdList.firstOrNull { id ->
                val characteristics = cameraManager.getCameraCharacteristics(id)
                val hasFlash = characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val isBack = characteristics.get(CameraCharacteristics.LENS_FACING) ==
                    CameraCharacteristics.LENS_FACING_BACK
                hasFlash && isBack
            } ?: cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }

            if (torchCameraId == null) {
                return ActionExecutionResult(
                    success = false,
                    statusMessage = "No camera flash hardware detected on this device.",
                )
            }

            cameraManager.setTorchMode(torchCameraId, enabled)
            flashlightState = enabled
            ActionExecutionResult(
                success = true,
                statusMessage = if (enabled) "Flashlight switched ON." else "Flashlight switched OFF.",
            )
        } catch (e: Exception) {
            Log.w(TAG, "Unable to toggle flashlight", e)
            ActionExecutionResult(
                success = false,
                statusMessage = "Flashlight unavailable: ${e.localizedMessage ?: "hardware not supported"}",
            )
        }
    }

    private fun executeDialPhone(action: AssistantAction.DialPhone): ActionExecutionResult {
        val sanitizedNumber = action.phoneNumber.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
        val uri = if (sanitizedNumber.isNotBlank()) Uri.parse("tel:$sanitizedNumber") else Uri.parse("tel:")
        val intent = Intent(Intent.ACTION_DIAL, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentSafely(
            intent = intent,
            successMessage = if (sanitizedNumber.isNotBlank()) {
                "Opened dialer for $sanitizedNumber."
            } else {
                "Opened phone dialer."
            },
            fallbackMessage = "No dialer app available on this device.",
        )
    }

    private fun executeSendSms(action: AssistantAction.SendSms): ActionExecutionResult {
        val uri = Uri.parse("smsto:${Uri.encode(action.recipient)}")
        val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
            if (action.messageBody.isNotBlank()) {
                putExtra("sms_body", action.messageBody)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentSafely(
            intent = intent,
            successMessage = "Opened Messages draft${if (action.recipient.isNotBlank()) " to ${action.recipient}" else ""}.",
            fallbackMessage = "No SMS messaging app available on this device.",
        )
    }

    private fun executeSendEmail(action: AssistantAction.SendEmail): ActionExecutionResult {
        val uri = Uri.parse("mailto:${Uri.encode(action.recipient)}")
        val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
            if (action.subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, action.subject)
            if (action.body.isNotBlank()) putExtra(Intent.EXTRA_TEXT, action.body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentSafely(
            intent = intent,
            successMessage = "Opened email composer.",
            fallbackMessage = "No email app available on this device.",
        )
    }

    private fun executeWebSearch(query: String): ActionExecutionResult {
        val url = "https://www.google.com/search?q=${Uri.encode(query)}"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentSafely(
            intent = intent,
            successMessage = "Opened web search for \"$query\".",
            fallbackMessage = "No browser app found to open web search.",
        )
    }

    private fun executeOpenMaps(query: String): ActionExecutionResult {
        val geoIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(query)}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (geoIntent.resolveActivity(context.packageManager) != null) {
            return launchIntentSafely(
                intent = geoIntent,
                successMessage = "Opened Maps for \"$query\".",
                fallbackMessage = "Unable to launch Maps.",
            )
        }
        val webMapsIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://maps.google.com/?q=${Uri.encode(query)}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentSafely(
            intent = webMapsIntent,
            successMessage = "Opened Maps in browser for \"$query\".",
            fallbackMessage = "No Maps or browser app found.",
        )
    }

    private fun executeOpenSettings(section: String): ActionExecutionResult {
        val actionString = when (section.lowercase(Locale.US)) {
            "wifi", "wi-fi", "network" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth", "bt" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display", "brightness", "screen" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound", "volume", "audio" -> Settings.ACTION_SOUND_SETTINGS
            "battery", "power" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(actionString).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentSafely(
            intent = intent,
            successMessage = "Opened ${section.replaceFirstChar { it.uppercase() }} settings.",
            fallbackMessage = "Could not open system settings.",
        )
    }

    private fun executeDeviceStatus(): ActionExecutionResult {
        val telemetry = readDeviceTelemetry()
        val chargingText = if (telemetry.isCharging) "Charging" else "On Battery"
        val summary = "Battery ${telemetry.batteryPercent}% ($chargingText) • ${telemetry.networkLabel} • Media Vol ${telemetry.mediaVolumePercent}%"
        return ActionExecutionResult(
            success = true,
            statusMessage = "Live telemetry captured.",
            telemetryDetails = summary,
        )
    }

    fun readDeviceTelemetry(): DeviceTelemetry {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = cm?.getNetworkCapabilities(activeNetwork)
        val networkLabel = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi Connected"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular Data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Online"
        }

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val currentVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
        val maxVol = (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
        val volPct = (currentVol * 100) / maxVol

        val modelName = listOf(Build.MANUFACTURER, Build.MODEL)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .replaceFirstChar { it.uppercase() }

        return DeviceTelemetry(
            batteryPercent = batteryPct,
            isCharging = isCharging,
            networkLabel = networkLabel,
            mediaVolumePercent = volPct,
            deviceModel = modelName.ifBlank { "Android Device" },
            androidVersion = "Android ${Build.VERSION.RELEASE}",
        )
    }

    private fun launchIntentSafely(
        intent: Intent,
        successMessage: String,
        fallbackMessage: String,
    ): ActionExecutionResult {
        return try {
            context.startActivity(intent)
            ActionExecutionResult(success = true, statusMessage = successMessage)
        } catch (e: Exception) {
            Log.w(TAG, "Intent launch failed for ${intent.action}", e)
            ActionExecutionResult(success = false, statusMessage = fallbackMessage)
        }
    }

    private fun parseIsoDateTimeMillis(isoString: String): Long? {
        if (isoString.isBlank()) return null
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm",
            "yyyy-MM-dd HH:mm",
            "yyyy-MM-dd",
        )
        for (pattern in patterns) {
            try {
                val parser = SimpleDateFormat(pattern, Locale.US)
                parser.isLenient = false
                val parsed = parser.parse(isoString)
                if (parsed != null) {
                    if (pattern == "yyyy-MM-dd") {
                        val cal = Calendar.getInstance().apply {
                            time = parsed
                            set(Calendar.HOUR_OF_DAY, 9)
                            set(Calendar.MINUTE, 0)
                        }
                        return cal.timeInMillis
                    }
                    return parsed.time
                }
            } catch (_: Exception) {
                // Try next pattern
            }
        }
        return null
    }
}
