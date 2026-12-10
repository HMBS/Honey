package com.aichat.app.domain.usecase

import com.aichat.app.data.provider.ProviderCatalog
import com.aichat.app.data.provider.ProviderClientFactory
import com.aichat.app.domain.model.ChatMessage
import com.aichat.app.domain.model.ChatRequest
import com.aichat.app.domain.model.ChatThread
import com.aichat.app.domain.model.MessageRole
import com.aichat.app.domain.model.ProviderConfig
import com.aichat.app.domain.model.StreamEvent
import kotlinx.coroutines.flow.Flow

class StreamMessageUseCase(
    private val clients: ProviderClientFactory,
    private val pruner: ContextPruner,
) {
    operator fun invoke(
        thread: ChatThread,
        messages: List<ChatMessage>,
        config: ProviderConfig,
        voiceMode: Boolean = false,
        personalContext: String = "",
    ): Flow<StreamEvent> {
        val contextWindow = ProviderCatalog.contextWindowFor(config.provider, config.model)
        val maxTokens = thread.maxTokens.coerceIn(1, (contextWindow / 2).coerceAtLeast(256))
        // Fold attachment text into the prompt before pruning so token budgeting
        // accounts for the document, not just the typed message.
        val prepared = messages.map { it.withDocumentText() }
        val systemPrompt = effectiveSystemPrompt(
            thread.systemPrompt,
            voiceMode = voiceMode,
            personalContext = personalContext,
        )
        val pruned = pruner.prune(
            messages = prepared,
            systemPrompt = systemPrompt,
            contextWindow = contextWindow,
            maxOutputTokens = maxTokens,
        )
        return clients.stream(
            config = config,
            request = ChatRequest(
                config = config,
                messages = pruned,
                systemPrompt = systemPrompt,
                temperature = thread.temperature,
                maxTokens = maxTokens,
                contextWindow = contextWindow,
            ),
        )
    }
}

/**
 * App-level shop policy, appended for every provider. It cannot invoke MCP by
 * itself, but it stops models inventing shelf data and points users at the
 * deterministic product path when no cards were returned.
 */
internal val SHOP_SYSTEM_POLICY = """
Shopping policy for this app: product discovery, prices, stock and payments are handled by the built-in shop, which reads the merchant's MCP server. Never invent products, prices, availability or payment results. Product cards appear automatically when the user names a product or asks to shop. If no cards appear and the user wants to buy something, ask them to name the product or ask what is on the shelf.
""".trimIndent()

internal val STYLE_SYSTEM_POLICY =
    "Never use this symbol in chat replies:  -  (em dash)."

internal val VOICE_SYSTEM_POLICY =
    "Voice conversation mode is active. The user is speaking to you, not typing. " +
        "Never say you are reading their message as text, and never describe their input as a transcript or a typed message. " +
        "If they ask whether you can hear them, reply with exactly: I can hear you perfectly. Keep replies natural and easy to speak aloud."

internal fun effectiveSystemPrompt(
    userPrompt: String,
    voiceMode: Boolean = false,
    personalContext: String = "",
): String {
    val trimmed = userPrompt.trim()
    val personal = personalContext.trim()
    val hasPersonal = personal.isEmpty() || trimmed.contains(PERSONAL_CONTEXT_MARKER, ignoreCase = true)
    val hasShopPolicy = trimmed.contains("Shopping policy for this app", ignoreCase = true)
    val hasStylePolicy = trimmed.contains("Never use this symbol in chat replies", ignoreCase = true)
    val hasVoicePolicy = trimmed.contains("Voice conversation mode is active", ignoreCase = true)
    if (hasPersonal && hasShopPolicy && hasStylePolicy && (!voiceMode || hasVoicePolicy)) return trimmed
    return buildString {
        if (trimmed.isNotEmpty()) {
            append(trimmed)
            append("\n\n")
        }
        if (!hasPersonal) {
            append(personal)
            append("\n\n")
        }
        if (!hasShopPolicy) {
            append(SHOP_SYSTEM_POLICY)
            append("\n\n")
        }
        if (voiceMode && !hasVoicePolicy) {
            append(VOICE_SYSTEM_POLICY)
            append("\n\n")
        }
        if (!hasStylePolicy) append(STYLE_SYSTEM_POLICY)
    }.trimEnd()
}

/**
 * Providers receive plain text, so the document is appended to the user turn
 * with clear delimiters. The stored message keeps only the typed text, which
 * keeps bubbles and thread previews readable.
 */
internal fun ChatMessage.withDocumentText(): ChatMessage {
    val attachment = attachment ?: return this
    if (role != MessageRole.USER || attachment.text.isBlank()) return this

    val block = buildString {
        append("\n\n--- Attached document: ")
        append(attachment.name)
        append(" (")
        append(attachment.mimeType.ifBlank { "text" })
        append(") ---\n")
        append(attachment.text)
        if (attachment.truncated) {
            append("\n[The document was truncated to its first ")
            append(attachment.text.length)
            append(" characters.]")
        }
        append("\n--- End of document ---")
    }

    val typed = content.trimEnd()
    return copy(content = if (typed.isBlank()) block.trimStart() else typed + block)
}
