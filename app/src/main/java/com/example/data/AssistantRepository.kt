package com.example.data

import com.example.ai.AssistantAction
import kotlinx.coroutines.flow.Flow

class AssistantRepository(private val dao: AssistantDao) {
    val sessions: Flow<List<AssistantSessionEntity>> = dao.observeSessions()

    fun observeMessages(sessionId: Long): Flow<List<AssistantMessageEntity>> =
        dao.observeMessagesForSession(sessionId)

    suspend fun createSession(firstPrompt: String): Long {
        val cleanTitle = firstPrompt.trim().take(48).ifBlank { "New Voice Session" }
        return dao.insertSession(
            AssistantSessionEntity(
                title = cleanTitle,
                preview = firstPrompt.trim().take(90),
            )
        )
    }

    suspend fun addUserMessage(
        sessionId: Long,
        text: String,
        viaVoice: Boolean,
        imageUri: String?,
    ): Long {
        return dao.insertMessage(
            AssistantMessageEntity(
                sessionId = sessionId,
                isUser = true,
                text = text,
                viaVoice = viaVoice,
                imageUri = imageUri,
            )
        )
    }

    suspend fun addAssistantMessage(
        sessionId: Long,
        sessionTitle: String,
        reply: String,
        spokenSummary: String,
        action: AssistantAction,
        actionStatus: String?,
        actionSucceeded: Boolean?,
    ): Long {
        val id = dao.insertMessage(
            AssistantMessageEntity(
                sessionId = sessionId,
                isUser = false,
                text = reply,
                spokenSummary = spokenSummary,
                actionJson = action.toJsonString(),
                actionStatus = actionStatus,
                actionSucceeded = actionSucceeded,
            )
        )
        dao.updateSessionMetadata(
            sessionId = sessionId,
            title = sessionTitle,
            preview = reply.take(100),
            updatedAt = System.currentTimeMillis(),
            actionIncrement = if (action !is AssistantAction.None) 1 else 0,
        )
        return id
    }

    suspend fun updateActionResult(messageId: Long, status: String, succeeded: Boolean) {
        dao.updateMessageActionResult(messageId, status, succeeded)
    }

    suspend fun deleteSession(sessionId: Long) {
        dao.deleteSession(sessionId)
    }
}
