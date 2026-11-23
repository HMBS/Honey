package com.aichat.app.core.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Thread row joined with a preview of its most recent message. */
data class ThreadSummaryRow(
    val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val systemPrompt: String,
    val temperature: Double,
    val maxTokens: Int,
    val lastMessage: String?,
    val lastRole: String?,
    val messageCount: Int,
)

@Dao
interface ThreadDao {
    @Query("SELECT * FROM threads ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ThreadEntity>>

    @Query(
        """
        SELECT t.*,
          (SELECT m.content FROM messages m WHERE m.threadId = t.id ORDER BY m.createdAt DESC LIMIT 1) AS lastMessage,
          (SELECT m.role FROM messages m WHERE m.threadId = t.id ORDER BY m.createdAt DESC LIMIT 1) AS lastRole,
          (SELECT COUNT(*) FROM messages m WHERE m.threadId = t.id) AS messageCount
        FROM threads t ORDER BY t.updatedAt DESC
        """,
    )
    fun observeSummaries(): Flow<List<ThreadSummaryRow>>

    @Query("SELECT * FROM threads WHERE id = :id")
    fun observeById(id: String): Flow<ThreadEntity?>

    @Query("SELECT * FROM threads ORDER BY updatedAt DESC LIMIT 1")
    suspend fun latest(): ThreadEntity?

    @Upsert
    suspend fun upsert(thread: ThreadEntity)

    @Query("UPDATE threads SET title = :title, updatedAt = :updatedAt WHERE id = :id")
    suspend fun rename(id: String, title: String, updatedAt: Long)

    @Query("UPDATE threads SET updatedAt = :updatedAt WHERE id = :id")
    suspend fun touch(id: String, updatedAt: Long)

    @Query("DELETE FROM threads WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM threads")
    suspend fun deleteAll()
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE threadId = :threadId ORDER BY createdAt ASC")
    fun observeForThread(threadId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE threadId = :threadId ORDER BY createdAt ASC")
    suspend fun getForThread(threadId: String): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE id = :id")
    suspend fun getById(id: String): MessageEntity?

    @Upsert
    suspend fun upsert(message: MessageEntity)

    @Query("UPDATE messages SET content = :content, reasoning = :reasoning WHERE id = :id")
    suspend fun updateContent(id: String, content: String, reasoning: String)

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM messages WHERE threadId = :threadId")
    suspend fun deleteForThread(threadId: String)

    @Query("SELECT COUNT(*) FROM messages WHERE threadId = :threadId")
    suspend fun countForThread(threadId: String): Int

    @Query("DELETE FROM messages")
    suspend fun deleteAll()
}
