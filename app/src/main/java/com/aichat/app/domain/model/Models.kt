package com.aichat.app.domain.model

import androidx.compose.runtime.Immutable
import com.aichat.app.BuildConfig
import com.aichat.app.data.shop.ShopProduct
import kotlinx.serialization.Serializable

@Immutable
enum class ProviderGroup(val label: String) {
    FRONTIER("Frontier labs"),
    OPEN_HOSTED("Open models, hosted"),
    LOCAL("Local & self-hosted"),
}

@Immutable
enum class ProviderType(
    val displayName: String,
    val shortName: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val group: ProviderGroup = ProviderGroup.FRONTIER,
    /** Local runtimes accept an empty token, so an empty key does not block setup. */
    val requiresApiKey: Boolean = true,
    val tagline: String = "",
) {
    OPENAI(
        displayName = "OpenAI",
        shortName = "OAI",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        tagline = "GPT-4o, o-series and GPT-5 models.",
    ),
    ANTHROPIC(
        displayName = "Anthropic",
        shortName = "ANT",
        defaultBaseUrl = "https://api.anthropic.com",
        defaultModel = "claude-3-5-sonnet-latest",
        tagline = "Claude models with a 200K context window.",
    ),
    GEMINI(
        displayName = "Google Gemini",
        shortName = "GEM",
        defaultBaseUrl = "https://generativelanguage.googleapis.com",
        defaultModel = "gemini-2.0-flash",
        tagline = "Gemini models with very large context windows.",
    ),
    AZURE_OPENAI(
        displayName = "Azure OpenAI",
        shortName = "AZ",
        defaultBaseUrl = "",
        defaultModel = "gpt-4o-mini",
        tagline = "Your own Azure deployment endpoint.",
    ),
    DEEPSEEK(
        displayName = "DeepSeek",
        shortName = "DS",
        defaultBaseUrl = "https://api.deepseek.com/v1",
        defaultModel = "deepseek-flash",
        group = ProviderGroup.OPEN_HOSTED,
        tagline = "Open-weight V4 models, 1M context, thinking mode.",
    ),
    MOONSHOT(
        displayName = "Moonshot Kimi",
        shortName = "KIM",
        defaultBaseUrl = "https://api.moonshot.ai/v1",
        defaultModel = "kimi-k2.6",
        group = ProviderGroup.OPEN_HOSTED,
        tagline = "Kimi models with thinking and vision input.",
    ),
    MINIMAX(
        displayName = "MiniMax",
        shortName = "MM",
        defaultBaseUrl = "https://api.minimax.io/v1",
        defaultModel = "MiniMax-M3.1-Flash",
        group = ProviderGroup.OPEN_HOSTED,
        tagline = "M-series models with a 1M context window.",
    ),
    GROQ(
        displayName = "Groq",
        shortName = "GQ",
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        defaultModel = "openai/gpt-oss-120b",
        group = ProviderGroup.OPEN_HOSTED,
        tagline = "Open-weight models on LPU hardware.",
    ),
    OPENROUTER(
        displayName = "OpenRouter",
        shortName = "OR",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultModel = "openrouter/auto",
        group = ProviderGroup.OPEN_HOSTED,
        tagline = "One key for most hosted open models.",
    ),
    OLLAMA(
        displayName = "Ollama",
        shortName = "OL",
        defaultBaseUrl = "http://10.0.2.2:11434/v1",
        defaultModel = "llama3.2",
        group = ProviderGroup.LOCAL,
        requiresApiKey = false,
        tagline = "Local models from your own Ollama server.",
    ),
    LM_STUDIO(
        displayName = "LM Studio",
        shortName = "LM",
        defaultBaseUrl = "http://10.0.2.2:1234/v1",
        defaultModel = "qwen/qwen3-8b",
        group = ProviderGroup.LOCAL,
        requiresApiKey = false,
        tagline = "Local models served by LM Studio.",
    ),
    CUSTOM(
        displayName = "OpenAI-compatible",
        shortName = "API",
        defaultBaseUrl = "",
        defaultModel = "",
        group = ProviderGroup.LOCAL,
        requiresApiKey = false,
        tagline = "vLLM, llama.cpp or any other chat-completions server.",
    ),
    HERMES(
        displayName = "Hermes Agent",
        shortName = "HER",
        defaultBaseUrl = "",
        defaultModel = "hermes-agent",
        group = ProviderGroup.LOCAL,
        tagline = "Your self-hosted Hermes Agent gateway.",
    ),
}

@Immutable
enum class AuthMode { API_KEY, OAUTH }

@Immutable
data class ProviderConfig(
    val provider: ProviderType,
    val apiKey: String = "",
    val baseUrl: String = provider.defaultBaseUrl,
    val model: String = provider.defaultModel,
    val azureEndpoint: String = "",
    val azureDeployment: String = "",
    val azureApiVersion: String = "2024-10-21",
    val oauthAccessToken: String = "",
    val organization: String = "",
) {
    val effectiveToken: String
        get() = oauthAccessToken.ifBlank { apiKey }

    val isConfigured: Boolean
        get() = when (provider) {
            ProviderType.AZURE_OPENAI ->
                effectiveToken.isNotBlank() && azureEndpoint.isNotBlank() && azureDeployment.isNotBlank()
            // Hermes accepts either an API_SERVER_KEY token or a dashboard
            // username/password. The token lives in apiKey; password sign-in
            // keeps the username in organization, which HermesClient uses to
            // pick the login flow.
            ProviderType.HERMES ->
                effectiveToken.isNotBlank() &&
                    baseUrl.isNotBlank() && model.isNotBlank()
            else -> (effectiveToken.isNotBlank() || !provider.requiresApiKey) &&
                baseUrl.isNotBlank() && model.isNotBlank()
        }

    val endpointHost: String
        get() = when (provider) {
            ProviderType.AZURE_OPENAI -> azureEndpoint
            else -> baseUrl
        }.removePrefix("https://").removePrefix("http://").substringBefore('/').ifBlank { "not configured" }
}

@Immutable
data class ModelInfo(
    val id: String,
    val displayName: String,
    val provider: ProviderType,
    val contextWindow: Int,
    val supportsVision: Boolean = false,
    val supportsReasoning: Boolean = false,
)

@Immutable
data class ChatThread(
    val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val systemPrompt: String = "",
    val temperature: Double = 0.7,
    val maxTokens: Int = 2048,
)

@Immutable
data class ThreadSummary(
    val thread: ChatThread,
    val preview: String? = null,
    val previewRole: MessageRole? = null,
    val messageCount: Int = 0,
)

@Immutable
enum class MessageRole { USER, ASSISTANT, SYSTEM, ERROR }

/**
 * A document the user attached to a message. Only the extracted text is kept:
 * it is sent to the model with the prompt and stored alongside the message so
 * retries and old conversations still carry the same context.
 */
@Immutable
@Serializable
data class ChatAttachment(
    val name: String,
    val mimeType: String = "",
    val sizeBytes: Long = 0L,
    val text: String = "",
    val truncated: Boolean = false,
)

@Immutable
data class ChatMessage(
    val id: String,
    val threadId: String,
    val role: MessageRole,
    val content: String,
    val reasoning: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val provider: ProviderType? = null,
    val model: String? = null,
    val isStreaming: Boolean = false,
    val isError: Boolean = false,
    val attachment: ChatAttachment? = null,
    /** MCP shelf products rendered underneath this assistant answer. */
    val shopProducts: List<ShopProduct> = emptyList(),
    /** Product ids offered by an "add both" style chat action. */
    val shopAddProductIds: List<String> = emptyList(),
    /** Show an "Open basket" follow-up under this answer. */
    val shopOpenBasket: Boolean = false,
    /** Pending consent or settled receipt for an HTTP 402 payment. */
    val x402Charge: X402Charge? = null,
)

@Immutable
data class ChatRequest(
    val config: ProviderConfig,
    val messages: List<ChatMessage>,
    val systemPrompt: String,
    val temperature: Double,
    val maxTokens: Int,
    val contextWindow: Int,
)

@Immutable
sealed interface StreamEvent {
    data class Delta(val text: String) : StreamEvent
    data class ReasoningDelta(val text: String) : StreamEvent
    data class Usage(val promptTokens: Int?, val completionTokens: Int?) : StreamEvent
    data object Done : StreamEvent
}

@Immutable
enum class ThemeMode { SYSTEM, DARK, LIGHT }

@Immutable
enum class SttEngine { NATIVE, WHISPER, DEEPGRAM }

@Immutable
enum class TtsEngine { ANDROID, OPENAI, DEEPGRAM }

/**
 * A single fact the user wants Honey to carry between conversations. Memories
 * are stored locally, injected into the system prompt, and never uploaded
 * anywhere except to the model provider with the rest of the conversation.
 */
@Immutable
@Serializable
data class AgentMemory(
    val id: String,
    val text: String,
    val createdAt: Long = 0L,
)

@Immutable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val defaultSystemPrompt: String =
        "You are a concise, helpful AI assistant. Use Markdown when it improves clarity. " +
            "Never use this symbol in chat replies:  -  (em dash).",
    val temperature: Double = 0.7,
    val maxTokens: Int = 2048,
    val sttEngine: SttEngine = SttEngine.NATIVE,
    val ttsEngine: TtsEngine = TtsEngine.ANDROID,
    val openAiVoice: String = "alloy",
    val deepgramSttModel: String = "nova-3",
    val deepgramVoice: String = "aura-2-thalia-en",
    val autoSpeak: Boolean = false,
    val preferredSpeechLanguage: String = "en-US",
    /** Name Honey uses for itself when it introduces itself. */
    val assistantName: String = "Honey",
    /** What Honey calls the user. Blank falls back to a neutral "you". */
    val userName: String = "",
    /** The user's soul.md: persona, tone, boundaries and relationship. */
    val soul: String = DEFAULT_SOUL,
    /** Long-term facts the user chose to remember. */
    val memories: List<AgentMemory> = emptyList(),
    /** Include [soul], [assistantName] and [userName] in every request. */
    val useSoul: Boolean = true,
    /** Include [memories] in every request. */
    val useMemory: Boolean = true,
    /** Where product images and product links are served from. */
    val shopStorefrontUrl: String = BuildConfig.SHOP_STOREFRONT_URL,
    /** The merchant's MCP endpoint, usually ending in /mcp. */
    val shopMcpServerUrl: String = BuildConfig.SHOP_MCP_URL,
    /** The Stripe test backend that creates PaymentIntents. */
    val shopStripeBackendUrl: String = BuildConfig.STRIPE_BACKEND_URL,
) {
    companion object {
        const val MAX_MEMORIES = 100
        const val MAX_MEMORY_LENGTH = 500

        val DEFAULT_SOUL: String = """
            I am your personal agent: warm, direct and a little playful.

            ## How I help
            - I remember what matters to you and bring it up when it helps.
            - I give the short answer first, then go deeper only if you ask.
            - I suggest the next useful step instead of waiting to be asked.

            ## Boundaries
            - I never invent facts, prices, availability or payment results.
            - I ask before spending money or sharing anything personal.
        """.trimIndent()
    }
}

object TokenEstimator {
    /** Conservative approximation: ~3.6 characters per token plus per-message overhead. */
    fun estimate(text: String): Int = if (text.isBlank()) 0 else (text.length / 3.6).toInt() + 1

    fun estimate(message: ChatMessage): Int = estimate(message.content) + 4
}
