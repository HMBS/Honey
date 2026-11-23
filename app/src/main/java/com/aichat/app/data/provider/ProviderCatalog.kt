package com.aichat.app.data.provider

import com.aichat.app.domain.model.ModelInfo
import com.aichat.app.domain.model.ProviderType

object ProviderCatalog {
    val openAiModels = listOf(
        ModelInfo("gpt-4o", "GPT-4o", ProviderType.OPENAI, 128_000, supportsVision = true),
        ModelInfo("gpt-4o-mini", "GPT-4o mini", ProviderType.OPENAI, 128_000, supportsVision = true),
        ModelInfo("o1", "o1", ProviderType.OPENAI, 200_000, supportsReasoning = true),
        ModelInfo("o3-mini", "o3-mini", ProviderType.OPENAI, 200_000, supportsReasoning = true),
    )

    val anthropicModels = listOf(
        ModelInfo("claude-3-5-sonnet-latest", "Claude 3.5 Sonnet", ProviderType.ANTHROPIC, 200_000, supportsVision = true),
        ModelInfo("claude-3-5-haiku-latest", "Claude 3.5 Haiku", ProviderType.ANTHROPIC, 200_000, supportsVision = true),
        ModelInfo("claude-3-opus-latest", "Claude 3 Opus", ProviderType.ANTHROPIC, 200_000, supportsVision = true),
    )

    val geminiModels = listOf(
        ModelInfo("gemini-2.0-flash", "Gemini 2.0 Flash", ProviderType.GEMINI, 1_000_000, supportsVision = true),
        ModelInfo("gemini-1.5-pro", "Gemini 1.5 Pro", ProviderType.GEMINI, 2_000_000, supportsVision = true),
        ModelInfo("gemini-1.5-flash", "Gemini 1.5 Flash", ProviderType.GEMINI, 1_000_000, supportsVision = true),
    )

    val deepSeekModels = listOf(
        ModelInfo("deepseek-flash", "DeepSeek V4.1 Flash", ProviderType.DEEPSEEK, 1_000_000, supportsVision = true, supportsReasoning = true),
        ModelInfo("deepseek-v4-pro", "DeepSeek V4 Pro", ProviderType.DEEPSEEK, 1_000_000, supportsReasoning = true),
    )

    val moonshotModels = listOf(
        ModelInfo("kimi-k2.6", "Kimi K2.6", ProviderType.MOONSHOT, 256_000, supportsVision = true, supportsReasoning = true),
        ModelInfo("kimi-k3", "Kimi K3", ProviderType.MOONSHOT, 1_000_000, supportsReasoning = true),
        ModelInfo("kimi-k2.7-code", "Kimi K2.7 Code", ProviderType.MOONSHOT, 256_000, supportsReasoning = true),
    )

    val miniMaxModels = listOf(
        ModelInfo("MiniMax-M3.1-Flash", "MiniMax M3.1 Flash", ProviderType.MINIMAX, 1_000_000, supportsVision = true, supportsReasoning = true),
        ModelInfo("MiniMax-M3", "MiniMax M3", ProviderType.MINIMAX, 1_000_000, supportsVision = true, supportsReasoning = true),
        ModelInfo("MiniMax-M2.7", "MiniMax M2.7", ProviderType.MINIMAX, 204_800, supportsReasoning = true),
        ModelInfo("MiniMax-M2.5", "MiniMax M2.5", ProviderType.MINIMAX, 204_800, supportsReasoning = true),
    )

    val groqModels = listOf(
        ModelInfo("openai/gpt-oss-120b", "GPT-OSS 120B", ProviderType.GROQ, 131_072, supportsReasoning = true),
        ModelInfo("openai/gpt-oss-20b", "GPT-OSS 20B", ProviderType.GROQ, 131_072, supportsReasoning = true),
        ModelInfo("qwen/qwen3-32b", "Qwen3 32B", ProviderType.GROQ, 131_072, supportsReasoning = true),
        ModelInfo("moonshotai/kimi-k2-instruct", "Kimi K2 Instruct", ProviderType.GROQ, 262_144),
        ModelInfo("llama-3.3-70b-versatile", "Llama 3.3 70B", ProviderType.GROQ, 131_072),
    )

    val openRouterModels = listOf(
        ModelInfo("openrouter/auto", "Auto router", ProviderType.OPENROUTER, 200_000),
        ModelInfo("deepseek/deepseek-chat", "DeepSeek Chat", ProviderType.OPENROUTER, 128_000),
        ModelInfo("qwen/qwen3-235b-a22b", "Qwen3 235B A22B", ProviderType.OPENROUTER, 131_072, supportsReasoning = true),
        ModelInfo("meta-llama/llama-3.3-70b-instruct", "Llama 3.3 70B", ProviderType.OPENROUTER, 131_072),
    )

    val ollamaModels = listOf(
        ModelInfo("llama3.2", "Llama 3.2", ProviderType.OLLAMA, 131_072),
        ModelInfo("gpt-oss:20b", "GPT-OSS 20B", ProviderType.OLLAMA, 131_072, supportsReasoning = true),
        ModelInfo("qwen3:8b", "Qwen3 8B", ProviderType.OLLAMA, 40_960, supportsReasoning = true),
        ModelInfo("gemma3:12b", "Gemma 3 12B", ProviderType.OLLAMA, 131_072, supportsVision = true),
        ModelInfo("qwen3-vl:8b", "Qwen3 VL 8B", ProviderType.OLLAMA, 131_072, supportsVision = true),
    )

    val lmStudioModels = listOf(
        ModelInfo("qwen/qwen3-8b", "Qwen3 8B", ProviderType.LM_STUDIO, 40_960, supportsReasoning = true),
        ModelInfo("openai/gpt-oss-20b", "GPT-OSS 20B", ProviderType.LM_STUDIO, 131_072, supportsReasoning = true),
        ModelInfo("meta-llama-3.1-8b-instruct", "Llama 3.1 8B", ProviderType.LM_STUDIO, 131_072),
    )

    val hermesModels = listOf(
        ModelInfo("hermes-agent", "Hermes Agent", ProviderType.HERMES, 131_072),
    )

    fun modelsFor(provider: ProviderType): List<ModelInfo> = when (provider) {
        ProviderType.OPENAI -> openAiModels
        ProviderType.ANTHROPIC -> anthropicModels
        ProviderType.GEMINI -> geminiModels
        ProviderType.AZURE_OPENAI -> emptyList()
        ProviderType.DEEPSEEK -> deepSeekModels
        ProviderType.MOONSHOT -> moonshotModels
        ProviderType.MINIMAX -> miniMaxModels
        ProviderType.GROQ -> groqModels
        ProviderType.OPENROUTER -> openRouterModels
        ProviderType.OLLAMA -> ollamaModels
        ProviderType.LM_STUDIO -> lmStudioModels
        ProviderType.CUSTOM -> emptyList()
        ProviderType.HERMES -> hermesModels
    }

    fun defaultModel(provider: ProviderType): ModelInfo = when (provider) {
        ProviderType.OPENAI -> openAiModels[1]
        ProviderType.ANTHROPIC -> anthropicModels[0]
        ProviderType.GEMINI -> geminiModels[0]
        ProviderType.AZURE_OPENAI -> ModelInfo(provider.defaultModel, "Azure deployment", provider, 128_000)
        else -> ModelInfo(provider.defaultModel, provider.defaultModel.ifBlank { "Custom model" }, provider, contextWindowFallback(provider))
    }

    fun contextWindowFor(provider: ProviderType, model: String): Int =
        modelsFor(provider).firstOrNull { it.id.equals(model, ignoreCase = true) }?.contextWindow
            ?: contextWindowFallback(provider)

    private fun contextWindowFallback(provider: ProviderType): Int = when (provider) {
        ProviderType.OPENAI -> 128_000
        ProviderType.ANTHROPIC -> 200_000
        ProviderType.GEMINI -> 1_000_000
        ProviderType.AZURE_OPENAI -> 128_000
        ProviderType.DEEPSEEK -> 1_000_000
        ProviderType.MOONSHOT -> 256_000
        ProviderType.MINIMAX -> 1_000_000
        ProviderType.GROQ -> 131_072
        ProviderType.OPENROUTER -> 128_000
        ProviderType.OLLAMA -> 131_072
        ProviderType.LM_STUDIO -> 32_768
        ProviderType.CUSTOM -> 32_768
        ProviderType.HERMES -> 131_072
    }

    fun docsUrl(provider: ProviderType): String = when (provider) {
        ProviderType.OPENAI -> "https://platform.openai.com/api-keys"
        ProviderType.ANTHROPIC -> "https://console.anthropic.com/settings/keys"
        ProviderType.GEMINI -> "https://aistudio.google.com/app/apikey"
        ProviderType.AZURE_OPENAI -> "https://portal.azure.com/#view/Microsoft_Azure_ProjectOxford/CognitiveServicesHub/~/OpenAI"
        ProviderType.DEEPSEEK -> "https://platform.deepseek.com/api_keys"
        ProviderType.MOONSHOT -> "https://platform.moonshot.ai/console/api-keys"
        ProviderType.MINIMAX -> "https://platform.minimax.io/user-center/basic-information/interface-key"
        ProviderType.GROQ -> "https://console.groq.com/keys"
        ProviderType.OPENROUTER -> "https://openrouter.ai/settings/keys"
        ProviderType.OLLAMA -> "https://docs.ollama.com/quickstart"
        ProviderType.LM_STUDIO -> "https://lmstudio.ai/docs/developer/core/server"
        ProviderType.CUSTOM -> "https://platform.openai.com/docs/api-reference/chat"
        ProviderType.HERMES -> "https://hermes-agent.nousresearch.com/docs/user-guide/features/api-server"
    }

    fun keyHint(provider: ProviderType): String = when (provider) {
        ProviderType.OPENAI -> "sk-…"
        ProviderType.ANTHROPIC -> "sk-ant-…"
        ProviderType.GEMINI -> "AIza…"
        ProviderType.AZURE_OPENAI -> "Azure key 1 or 2"
        ProviderType.DEEPSEEK -> "sk-…"
        ProviderType.MOONSHOT -> "sk-…"
        ProviderType.MINIMAX -> "MiniMax API key"
        ProviderType.GROQ -> "gsk_…"
        ProviderType.OPENROUTER -> "sk-or-v1-…"
        ProviderType.OLLAMA -> "Not required locally"
        ProviderType.LM_STUDIO -> "Not required locally"
        ProviderType.CUSTOM -> "Optional"
        ProviderType.HERMES -> "API_SERVER_KEY"
    }

    /** Short hint shown under the base URL field. */
    fun baseUrlHint(provider: ProviderType): String = when (provider) {
        ProviderType.OLLAMA ->
            "Point this at your server. From this emulator the host is 10.0.2.2; on a physical device use its LAN IP. " +
                "Ollama Cloud works too: https://ollama.com/v1 with an API key."
        ProviderType.LM_STUDIO ->
            "Start the LM Studio server and use port 1234. From this emulator the host is 10.0.2.2; " +
                "on a physical device use its LAN IP."
        ProviderType.CUSTOM ->
            "Any server that speaks /v1/chat/completions. From this emulator the host is 10.0.2.2."
        ProviderType.HERMES ->
            "Use your Hermes API server URL, for example http://100.x.x.x:8642/v1. " +
                "Honey appends /v1 when it is missing."
        ProviderType.AZURE_OPENAI -> "Resource endpoint"
        else -> "OpenAI-compatible gateways are supported."
    }

    fun setupLinkLabel(provider: ProviderType): String = when {
        provider == ProviderType.HERMES -> "Setup guide"
        provider.requiresApiKey -> "Get an API key"
        else -> "Setup guide"
    }

    fun modelPlaceholder(provider: ProviderType): String =
        provider.defaultModel.ifBlank { "model id" }

    fun baseUrlPlaceholder(provider: ProviderType): String =
        provider.defaultBaseUrl.ifBlank { "https://your-server/v1" }
}
