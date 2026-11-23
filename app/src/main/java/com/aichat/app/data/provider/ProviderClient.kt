package com.aichat.app.data.provider

import com.aichat.app.domain.model.ChatMessage
import com.aichat.app.domain.model.ChatRequest
import com.aichat.app.domain.model.ProviderConfig
import com.aichat.app.domain.model.StreamEvent
import kotlinx.coroutines.flow.Flow

interface ProviderClient {
    val provider: com.aichat.app.domain.model.ProviderType

    fun stream(config: ProviderConfig, request: ChatRequest): Flow<StreamEvent>

    suspend fun validate(config: ProviderConfig): Result<Unit>

    /** Model IDs the account or local server actually exposes. Empty when discovery is unsupported. */
    suspend fun listModels(config: ProviderConfig): Result<List<String>> = Result.success(emptyList())
}

internal fun List<ChatMessage>.conversationOnly(): List<ChatMessage> =
    filter { it.role == com.aichat.app.domain.model.MessageRole.USER || it.role == com.aichat.app.domain.model.MessageRole.ASSISTANT }
        .filter { it.content.isNotBlank() }

internal fun String.normalizedBase(): String = trim().trimEnd('/')
