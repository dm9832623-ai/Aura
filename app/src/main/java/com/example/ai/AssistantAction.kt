package com.example.ai

import com.google.firebase.ai.type.Schema
import org.json.JSONArray
import org.json.JSONObject

/**
 * Strongly typed Android device action triggers parsed from Gemini's structured response.
 */
sealed class AssistantAction(val typeKey: String, val displayTitle: String) {
    data object None : AssistantAction("NONE", "No Action")

    data class SetTimer(
        val durationSeconds: Int,
        val label: String,
    ) : AssistantAction("SET_TIMER", "Set Timer")

    data class SetAlarm(
        val hour: Int,
        val minute: Int,
        val label: String,
    ) : AssistantAction("SET_ALARM", "Set Alarm")

    data class ScheduleCalendarEvent(
        val title: String,
        val startIso: String,
        val durationMinutes: Int,
        val location: String,
        val description: String,
    ) : AssistantAction("SCHEDULE_EVENT", "Schedule Event")

    data class OpenApp(
        val appName: String,
    ) : AssistantAction("OPEN_APP", "Open App")

    data class ToggleFlashlight(
        val enabled: Boolean,
    ) : AssistantAction("TOGGLE_FLASHLIGHT", if (enabled) "Flashlight On" else "Flashlight Off")

    data class DialPhone(
        val phoneNumber: String,
        val contactName: String,
    ) : AssistantAction("DIAL_PHONE", "Open Dialer")

    data class SendSms(
        val recipient: String,
        val messageBody: String,
    ) : AssistantAction("SEND_SMS", "Compose Message")

    data class SendEmail(
        val recipient: String,
        val subject: String,
        val body: String,
    ) : AssistantAction("SEND_EMAIL", "Compose Email")

    data class WebSearch(
        val query: String,
    ) : AssistantAction("WEB_SEARCH", "Web Search")

    data class OpenMaps(
        val query: String,
    ) : AssistantAction("OPEN_MAPS", "Open Maps")

    data class OpenSettings(
        val section: String,
    ) : AssistantAction("OPEN_SETTINGS", "System Settings")

    data object CheckDeviceStatus : AssistantAction("DEVICE_STATUS", "Device Telemetry")

    fun summarySubtitle(): String = when (this) {
        None -> ""
        is SetTimer -> {
            val mins = durationSeconds / 60
            val secs = durationSeconds % 60
            val formatted = when {
                mins > 0 && secs > 0 -> "${mins}m ${secs}s"
                mins > 0 -> "${mins} min"
                else -> "${secs} sec"
            }
            if (label.isNotBlank()) "$formatted • $label" else formatted
        }
        is SetAlarm -> {
            val formattedTime = String.format("%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
            if (label.isNotBlank()) "$formattedTime • $label" else formattedTime
        }
        is ScheduleCalendarEvent -> {
            val parts = listOfNotNull(
                title.takeIf { it.isNotBlank() },
                startIso.takeIf { it.isNotBlank() }?.replace('T', ' '),
                location.takeIf { it.isNotBlank() },
            )
            parts.joinToString(" • ")
        }
        is OpenApp -> "Launch $appName"
        is ToggleFlashlight -> if (enabled) "Turn camera torch ON" else "Turn camera torch OFF"
        is DialPhone -> listOfNotNull(
            contactName.takeIf { it.isNotBlank() },
            phoneNumber.takeIf { it.isNotBlank() },
        ).joinToString(" • ").ifBlank { "Open phone dialer" }
        is SendSms -> {
            val target = recipient.ifBlank { "Recipient" }
            val preview = messageBody.take(40)
            if (preview.isNotBlank()) "To $target: \"$preview\"" else "To $target"
        }
        is SendEmail -> {
            val target = recipient.ifBlank { "Recipient" }
            if (subject.isNotBlank()) "To $target • $subject" else "To $target"
        }
        is WebSearch -> "\"$query\""
        is OpenMaps -> "Navigate / locate: $query"
        is OpenSettings -> "Open ${section.replaceFirstChar { it.uppercase() }} settings"
        CheckDeviceStatus -> "Inspect battery, network & hardware"
    }

    fun toJsonString(): String? {
        if (this is None) return null
        val root = JSONObject().put("actionType", typeKey)
        val params = JSONObject()
        when (this) {
            None -> Unit
            is SetTimer -> {
                params.put("durationSeconds", durationSeconds)
                params.put("label", label)
            }
            is SetAlarm -> {
                params.put("hour", hour)
                params.put("minute", minute)
                params.put("label", label)
            }
            is ScheduleCalendarEvent -> {
                params.put("title", title)
                params.put("startIso", startIso)
                params.put("durationMinutes", durationMinutes)
                params.put("location", location)
                params.put("description", description)
            }
            is OpenApp -> params.put("appName", appName)
            is ToggleFlashlight -> params.put("enabled", enabled)
            is DialPhone -> {
                params.put("phoneNumber", phoneNumber)
                params.put("contactName", contactName)
            }
            is SendSms -> {
                params.put("recipient", recipient)
                params.put("messageBody", messageBody)
            }
            is SendEmail -> {
                params.put("recipient", recipient)
                params.put("subject", subject)
                params.put("body", body)
            }
            is WebSearch -> params.put("query", query)
            is OpenMaps -> params.put("query", query)
            is OpenSettings -> params.put("section", section)
            CheckDeviceStatus -> Unit
        }
        root.put("actionParams", params)
        return root.toString()
    }

    companion object {
        fun fromJsonString(json: String?): AssistantAction {
            if (json.isNullOrBlank()) return None
            return try {
                val obj = JSONObject(json)
                val type = obj.optString("actionType", "NONE")
                val params = obj.optJSONObject("actionParams")
                parseActionFromFields(type, params)
            } catch (_: Exception) {
                None
            }
        }
    }
}

data class ParsedAssistantResponse(
    val reply: String,
    val spokenSummary: String,
    val action: AssistantAction,
    val suggestedFollowUps: List<String>,
)

/**
 * Structured Gemini response schema enforcing reliable natural language replies alongside
 * machine-parseable Android action triggers.
 */
val assistantResponseSchema: Schema = Schema.obj(
    properties = mapOf(
        "reply" to Schema.string(
            description = "Helpful, concise, natural conversational answer for the user."
        ),
        "spokenSummary" to Schema.string(
            description = "Short 1-2 sentence spoken summary suitable for Text-to-Speech output without markdown symbols."
        ),
        "actionType" to Schema.enumeration(
            values = listOf(
                "NONE",
                "SET_TIMER",
                "SET_ALARM",
                "SCHEDULE_EVENT",
                "OPEN_APP",
                "TOGGLE_FLASHLIGHT",
                "DIAL_PHONE",
                "SEND_SMS",
                "SEND_EMAIL",
                "WEB_SEARCH",
                "OPEN_MAPS",
                "OPEN_SETTINGS",
                "DEVICE_STATUS",
            ),
            description = "Specific Android intent action trigger to execute, or NONE for pure Q&A."
        ),
        "actionParams" to Schema.obj(
            properties = mapOf(
                "durationSeconds" to Schema.integer(description = "Total timer length in seconds for SET_TIMER."),
                "hour" to Schema.integer(description = "24-hour value (0-23) for SET_ALARM."),
                "minute" to Schema.integer(description = "Minute value (0-59) for SET_ALARM."),
                "label" to Schema.string(description = "Short label for timer or alarm."),
                "title" to Schema.string(description = "Event title for SCHEDULE_EVENT."),
                "startIso" to Schema.string(description = "Event start local date-time in ISO format yyyy-MM-dd'T'HH:mm."),
                "durationMinutes" to Schema.integer(description = "Event duration in minutes, default 60."),
                "location" to Schema.string(description = "Event location for SCHEDULE_EVENT."),
                "description" to Schema.string(description = "Event notes or description."),
                "appName" to Schema.string(description = "Name of the Android app to open for OPEN_APP."),
                "enabled" to Schema.boolean(description = "True to turn flashlight ON, false for OFF."),
                "phoneNumber" to Schema.string(description = "Digits or phone number for DIAL_PHONE."),
                "contactName" to Schema.string(description = "Contact name if provided for DIAL_PHONE."),
                "recipient" to Schema.string(description = "Phone number or email address for SEND_SMS or SEND_EMAIL."),
                "messageBody" to Schema.string(description = "SMS message body for SEND_SMS."),
                "subject" to Schema.string(description = "Email subject for SEND_EMAIL."),
                "body" to Schema.string(description = "Email body for SEND_EMAIL."),
                "query" to Schema.string(description = "Search or maps query for WEB_SEARCH or OPEN_MAPS."),
                "section" to Schema.string(description = "Settings section for OPEN_SETTINGS: wifi, bluetooth, display, sound, battery, or general."),
            ),
            optionalProperties = listOf(
                "durationSeconds",
                "hour",
                "minute",
                "label",
                "title",
                "startIso",
                "durationMinutes",
                "location",
                "description",
                "appName",
                "enabled",
                "phoneNumber",
                "contactName",
                "recipient",
                "messageBody",
                "subject",
                "body",
                "query",
                "section",
            ),
            description = "Action-specific parameters for the selected actionType."
        ),
        "suggestedFollowUps" to Schema.array(
            items = Schema.string(),
            description = "Up to 2 short suggested follow-up commands or questions (3-6 words each)."
        ),
    ),
    optionalProperties = listOf("actionParams", "suggestedFollowUps"),
)

/**
 * Parses Gemini's raw structured API response into a conversational reply and a strongly typed
 * Android action trigger ready for execution by AndroidIntentExecutor.
 */
fun parseGeminiActionResponse(rawResponse: String): ParsedAssistantResponse {
    val trimmed = rawResponse.trim()
    if (trimmed.isEmpty()) {
        return ParsedAssistantResponse(
            reply = "I didn't receive a response. Please try again.",
            spokenSummary = "I didn't receive a response. Please try again.",
            action = AssistantAction.None,
            suggestedFollowUps = emptyList(),
        )
    }

    return try {
        val json = JSONObject(trimmed)
        val reply = json.optString("reply", "").trim().ifEmpty { trimmed }
        val spokenSummary = json.optString("spokenSummary", "").trim().ifEmpty { reply }
        val actionType = json.optString("actionType", "NONE").uppercase()
        val actionParams = json.optJSONObject("actionParams")
        val action = parseActionFromFields(actionType, actionParams)

        val followUpsArray: JSONArray? = json.optJSONArray("suggestedFollowUps")
        val followUps = buildList {
            if (followUpsArray != null) {
                for (i in 0 until followUpsArray.length()) {
                    val item = followUpsArray.optString(i).trim()
                    if (item.isNotEmpty()) add(item)
                }
            }
        }.take(2)

        ParsedAssistantResponse(
            reply = reply,
            spokenSummary = spokenSummary,
            action = action,
            suggestedFollowUps = followUps,
        )
    } catch (_: Exception) {
        // Graceful fallback if plain text is ever supplied.
        ParsedAssistantResponse(
            reply = trimmed,
            spokenSummary = trimmed,
            action = AssistantAction.None,
            suggestedFollowUps = emptyList(),
        )
    }
}

internal fun parseActionFromFields(actionType: String, params: JSONObject?): AssistantAction {
    return when (actionType.uppercase()) {
        "SET_TIMER" -> {
            val seconds = params?.optInt("durationSeconds", 0) ?: 0
            val safeSeconds = if (seconds > 0) seconds else 60
            AssistantAction.SetTimer(
                durationSeconds = safeSeconds,
                label = params?.optString("label", "").orEmpty().trim(),
            )
        }
        "SET_ALARM" -> {
            val hour = (params?.optInt("hour", 7) ?: 7).coerceIn(0, 23)
            val minute = (params?.optInt("minute", 0) ?: 0).coerceIn(0, 59)
            AssistantAction.SetAlarm(
                hour = hour,
                minute = minute,
                label = params?.optString("label", "").orEmpty().trim(),
            )
        }
        "SCHEDULE_EVENT" -> {
            val title = params?.optString("title", "New Event").orEmpty().trim().ifEmpty { "New Event" }
            val startIso = params?.optString("startIso", "").orEmpty().trim()
            val duration = (params?.optInt("durationMinutes", 60) ?: 60).coerceIn(15, 720)
            AssistantAction.ScheduleCalendarEvent(
                title = title,
                startIso = startIso,
                durationMinutes = duration,
                location = params?.optString("location", "").orEmpty().trim(),
                description = params?.optString("description", "").orEmpty().trim(),
            )
        }
        "OPEN_APP" -> {
            val appName = params?.optString("appName", "").orEmpty().trim()
            if (appName.isNotEmpty()) AssistantAction.OpenApp(appName) else AssistantAction.None
        }
        "TOGGLE_FLASHLIGHT" -> {
            val enabled = params?.optBoolean("enabled", true) ?: true
            AssistantAction.ToggleFlashlight(enabled)
        }
        "DIAL_PHONE" -> {
            AssistantAction.DialPhone(
                phoneNumber = params?.optString("phoneNumber", "").orEmpty().trim(),
                contactName = params?.optString("contactName", "").orEmpty().trim(),
            )
        }
        "SEND_SMS" -> {
            AssistantAction.SendSms(
                recipient = params?.optString("recipient", "").orEmpty().trim(),
                messageBody = params?.optString("messageBody", "").orEmpty().trim(),
            )
        }
        "SEND_EMAIL" -> {
            AssistantAction.SendEmail(
                recipient = params?.optString("recipient", "").orEmpty().trim(),
                subject = params?.optString("subject", "").orEmpty().trim(),
                body = params?.optString("body", "").orEmpty().trim(),
            )
        }
        "WEB_SEARCH" -> {
            val query = params?.optString("query", "").orEmpty().trim()
            if (query.isNotEmpty()) AssistantAction.WebSearch(query) else AssistantAction.None
        }
        "OPEN_MAPS" -> {
            val query = params?.optString("query", "").orEmpty().trim()
            if (query.isNotEmpty()) AssistantAction.OpenMaps(query) else AssistantAction.None
        }
        "OPEN_SETTINGS" -> {
            val section = params?.optString("section", "general").orEmpty().trim().ifEmpty { "general" }
            AssistantAction.OpenSettings(section)
        }
        "DEVICE_STATUS" -> AssistantAction.CheckDeviceStatus
        else -> AssistantAction.None
    }
}
