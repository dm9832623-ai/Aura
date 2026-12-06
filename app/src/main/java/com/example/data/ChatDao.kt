package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AssistantDao {
    @Query("SELECT * FROM assistant_sessions ORDER BY updatedAt DESC")
    fun observeSessions(): Flow<List<AssistantSessionEntity>>

    @Query("SELECT * FROM assistant_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC, id ASC")
    fun observeMessagesForSession(sessionId: Long): Flow<List<AssistantMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: AssistantSessionEntity): Long

    @Query(
        "UPDATE assistant_sessions SET title = :title, preview = :preview, updatedAt = :updatedAt, actionCount = actionCount + :actionIncrement WHERE id = :sessionId"
    )
    suspend fun updateSessionMetadata(
        sessionId: Long,
        title: String,
        preview: String,
        updatedAt: Long,
        actionIncrement: Int,
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: AssistantMessageEntity): Long

    @Query("UPDATE assistant_messages SET actionStatus = :status, actionSucceeded = :succeeded WHERE id = :messageId")
    suspend fun updateMessageActionResult(messageId: Long, status: String, succeeded: Boolean)

    @Query("DELETE FROM assistant_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: Long)
}
