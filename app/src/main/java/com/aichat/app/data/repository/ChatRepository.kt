package com.aichat.app.data.repository

import com.aichat.app.core.database.AppDatabase
import com.aichat.app.core.database.MessageEntity
import com.aichat.app.core.database.ThreadEntity
import com.aichat.app.core.database.ThreadSummaryRow
import com.aichat.app.domain.model.ChatMessage
import com.aichat.app.domain.model.ChatThread
import com.aichat.app.domain.model.MessageRole
import com.aichat.app.domain.model.ProviderType
import com.aichat.app.domain.model.ThreadSummary
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ChatRepository(private val db: AppDatabase) {
    private val threads = db.threadDao()
    private val messages = db.messageDao()

    fun observeThreads(): Flow<List<ChatThread>> =
        threads.observeAll().map { list -> list.map(ThreadEntity::toDomain) }

    fun observeThreadSummaries(): Flow<List<ThreadSummary>> =
        threads.observeSummaries().map { rows -> rows.map(ThreadSummaryRow::toDomain) }

    fun observeMessages(threadId: String): Flow<List<ChatMessage>> =
        messages.observeForThread(threadId).map { list -> list.map(MessageEntity::toDomain) }

    fun observeThread(threadId: String): Flow<ChatThread?> =
        threads.observeById(threadId).map { it?.toDomain() }

    suspend fun latestThread(): ChatThread? = threads.latest()?.toDomain()

    suspend fun createThread(
        title: String = "New conversation",
        systemPrompt: String,
        temperature: Double,
        maxTokens: Int,
    ): ChatThread {
        val now = System.currentTimeMillis()
        val thread = ChatThread(
            id = UUID.randomUUID().toString(),
            title = title,
            createdAt = now,
            updatedAt = now,
            systemPrompt = systemPrompt,
            temperature = temperature,
            maxTokens = maxTokens,
        )
        threads.upsert(thread.toEntity())
        return thread
    }

    suspend fun updateThread(thread: ChatThread) {
        threads.upsert(thread.copy(updatedAt = System.currentTimeMillis()).toEntity())
    }

    suspend fun touchThread(threadId: String) {
        threads.touch(threadId, System.currentTimeMillis())
    }

    suspend fun renameThread(threadId: String, title: String) {
        threads.rename(threadId, title.take(80), System.currentTimeMillis())
    }

    suspend fun autoTitle(threadId: String, firstMessage: String) {
        val title = firstMessage.lineSequence().firstOrNull()?.trim().orEmpty()
            .ifBlank { "New conversation" }
            .let { if (it.length > 52) it.take(49).trimEnd() + "…" else it }
        threads.rename(threadId, title, System.currentTimeMillis())
    }

    suspend fun deleteThread(threadId: String) {
        threads.delete(threadId)
    }

    suspend fun deleteAll() {
        threads.deleteAll()
    }

    suspend fun getMessages(threadId: String): List<ChatMessage> =
        messages.getForThread(threadId).map(MessageEntity::toDomain)

    suspend fun insertMessage(message: ChatMessage) {
        messages.upsert(message.toEntity())
        threads.touch(message.threadId, System.currentTimeMillis())
    }

    suspend fun updateMessageContent(messageId: String, content: String, reasoning: String) {
        messages.updateContent(messageId, content, reasoning)
    }

    suspend fun deleteMessage(messageId: String) = messages.delete(messageId)

    suspend fun updateX402Charge(messageId: String, charge: com.aichat.app.domain.model.X402Charge) {
        messages.getById(messageId)?.let { entity ->
            messages.upsert(entity.copy(x402Charge = charge))
        }
    }

    /** Hide a one-tap shop action after it has been used. */
    suspend fun clearShopAddAction(messageId: String) {
        messages.getById(messageId)?.let { entity ->
            if (entity.shopAddProductIds.isNotEmpty()) {
                messages.upsert(entity.copy(shopAddProductIds = emptyList()))
            }
        }
    }

    suspend fun messageCount(threadId: String): Int = messages.countForThread(threadId)
}

fun ChatThread.toEntity(): ThreadEntity = ThreadEntity(
    id = id,
    title = title,
    createdAt = createdAt,
    updatedAt = updatedAt,
    systemPrompt = systemPrompt,
    temperature = temperature,
    maxTokens = maxTokens,
)

fun ThreadEntity.toDomain(): ChatThread = ChatThread(
    id = id,
    title = title,
    createdAt = createdAt,
    updatedAt = updatedAt,
    systemPrompt = systemPrompt,
    temperature = temperature,
    maxTokens = maxTokens,
)

fun ThreadSummaryRow.toDomain(): ThreadSummary = ThreadSummary(
    thread = ChatThread(
        id = id,
        title = title,
        createdAt = createdAt,
        updatedAt = updatedAt,
        systemPrompt = systemPrompt,
        temperature = temperature,
        maxTokens = maxTokens,
    ),
    preview = lastMessage,
    previewRole = lastRole?.let { runCatching { MessageRole.valueOf(it) }.getOrNull() },
    messageCount = messageCount,
)

fun ChatMessage.toEntity(): MessageEntity = MessageEntity(
    id = id,
    threadId = threadId,
    role = role.name,
    content = content,
    reasoning = reasoning,
    createdAt = createdAt,
    provider = provider?.name,
    model = model,
    isError = isError,
    attachment = attachment,
    shopProducts = shopProducts,
    shopAddProductIds = shopAddProductIds,
    shopOpenBasket = shopOpenBasket,
    x402Charge = x402Charge,
)

fun MessageEntity.toDomain(): ChatMessage = ChatMessage(
    id = id,
    threadId = threadId,
    role = runCatching { MessageRole.valueOf(role) }.getOrDefault(MessageRole.ASSISTANT),
    content = content,
    reasoning = reasoning,
    createdAt = createdAt,
    provider = provider?.let { runCatching { ProviderType.valueOf(it) }.getOrNull() },
    model = model,
    isError = isError,
    attachment = attachment,
    shopProducts = shopProducts,
    shopAddProductIds = shopAddProductIds,
    shopOpenBasket = shopOpenBasket,
    x402Charge = x402Charge,
)

fun ChatMessage.withContent(content: String = this.content, reasoning: String = this.reasoning): ChatMessage =
    copy(content = content, reasoning = reasoning)
