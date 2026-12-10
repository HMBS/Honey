package com.aichat.app.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.aichat.app.core.security.EncryptedPrefs
import com.aichat.app.domain.model.AgentMemory
import com.aichat.app.domain.model.AppSettings
import com.aichat.app.domain.model.ProviderConfig
import com.aichat.app.domain.model.ProviderType
import com.aichat.app.domain.model.SttEngine
import com.aichat.app.domain.model.ThemeMode
import com.aichat.app.domain.model.TtsEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json

/**
 * Non-secret preferences. API keys and OAuth tokens live in [com.aichat.app.core.security.EncryptedPrefs].
 *
 * Soul, names and memories are personal rather than secret, but they are just
 * as revealing as chat content, so they live in the Keystore-backed vault too.
 */
class SettingsRepository(
    context: Context,
    private val securePrefs: EncryptedPrefs,
) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("aichat_prefs", Context.MODE_PRIVATE)

    private val json = Json { ignoreUnknownKeys = true }

    init {
        migrateLegacyAgentPrefs()
    }

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _activeProvider = MutableStateFlow(readActiveProvider())
    val activeProvider: StateFlow<ProviderType> = _activeProvider.asStateFlow()

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit {
            putString(KEY_THEME, next.themeMode.name)
            putString(KEY_SYSTEM_PROMPT, next.defaultSystemPrompt)
            putFloat(KEY_TEMPERATURE, next.temperature.toFloat())
            putInt(KEY_MAX_TOKENS, next.maxTokens)
            putString(KEY_STT, next.sttEngine.name)
            putString(KEY_TTS, next.ttsEngine.name)
            putString(KEY_VOICE, next.openAiVoice)
            putString(KEY_DEEPGRAM_STT_MODEL, next.deepgramSttModel)
            putString(KEY_DEEPGRAM_VOICE, next.deepgramVoice)
            putBoolean(KEY_AUTO_SPEAK, next.autoSpeak)
            putString(KEY_LANGUAGE, next.preferredSpeechLanguage)
            putString(KEY_SHOP_STOREFRONT, next.shopStorefrontUrl)
            putString(KEY_SHOP_MCP, next.shopMcpServerUrl)
            putString(KEY_SHOP_STRIPE, next.shopStripeBackendUrl)
        }
        securePrefs.setString(KEY_ASSISTANT_NAME, next.assistantName)
        securePrefs.setString(KEY_USER_NAME, next.userName)
        securePrefs.setString(KEY_SOUL, next.soul)
        securePrefs.setString(KEY_MEMORIES, json.encodeToString(next.memories))
        securePrefs.setString(KEY_USE_SOUL, next.useSoul.toString())
        securePrefs.setString(KEY_USE_MEMORY, next.useMemory.toString())
    }

    fun setActiveProvider(provider: ProviderType) {
        _activeProvider.value = provider
        prefs.edit { putString(KEY_ACTIVE_PROVIDER, provider.name) }
    }

    fun readProviderConfig(provider: ProviderType): ProviderConfig = ProviderConfig(
        provider = provider,
        baseUrl = prefs.getString(baseKey(provider), null) ?: provider.defaultBaseUrl,
        model = prefs.getString(modelKey(provider), null) ?: provider.defaultModel,
        azureEndpoint = prefs.getString(KEY_AZURE_ENDPOINT, null).orEmpty(),
        azureDeployment = prefs.getString(KEY_AZURE_DEPLOYMENT, null).orEmpty(),
        azureApiVersion = prefs.getString(KEY_AZURE_API_VERSION, null) ?: "2024-10-21",
        organization = prefs.getString(organizationKey(provider), null).orEmpty(),
    )

    fun saveProviderConfig(config: ProviderConfig) {
        prefs.edit {
            putString(baseKey(config.provider), config.baseUrl)
            putString(modelKey(config.provider), config.model)
            putString(KEY_AZURE_ENDPOINT, config.azureEndpoint)
            putString(KEY_AZURE_DEPLOYMENT, config.azureDeployment)
            putString(KEY_AZURE_API_VERSION, config.azureApiVersion)
            putString(organizationKey(config.provider), config.organization)
        }
    }

    fun clearProviderConfig(provider: ProviderType) {
        prefs.edit {
            remove(baseKey(provider))
            remove(modelKey(provider))
        }
    }

    fun clearAll() {
        prefs.edit { clear() }
        AGENT_KEYS.forEach(securePrefs::remove)
        _settings.value = readSettings()
        _activeProvider.value = readActiveProvider()
    }

    private fun readSettings(): AppSettings = AppSettings(
        themeMode = enumOr(prefs.getString(KEY_THEME, null), ThemeMode.DARK),
        defaultSystemPrompt = prefs.getString(KEY_SYSTEM_PROMPT, null)
            ?: AppSettings().defaultSystemPrompt,
        temperature = prefs.getFloat(KEY_TEMPERATURE, 0.7f).toDouble(),
        maxTokens = prefs.getInt(KEY_MAX_TOKENS, 2048),
        sttEngine = enumOr(prefs.getString(KEY_STT, null), SttEngine.NATIVE),
        ttsEngine = enumOr(prefs.getString(KEY_TTS, null), TtsEngine.ANDROID),
        openAiVoice = prefs.getString(KEY_VOICE, null) ?: "alloy",
        deepgramSttModel = prefs.getString(KEY_DEEPGRAM_STT_MODEL, null) ?: "nova-3",
        deepgramVoice = prefs.getString(KEY_DEEPGRAM_VOICE, null) ?: "aura-2-thalia-en",
        autoSpeak = prefs.getBoolean(KEY_AUTO_SPEAK, false),
        preferredSpeechLanguage = prefs.getString(KEY_LANGUAGE, null) ?: "en-US",
        shopStorefrontUrl = prefs.getString(KEY_SHOP_STOREFRONT, null)
            ?: AppSettings().shopStorefrontUrl,
        shopMcpServerUrl = prefs.getString(KEY_SHOP_MCP, null)
            ?: AppSettings().shopMcpServerUrl,
        shopStripeBackendUrl = prefs.getString(KEY_SHOP_STRIPE, null)
            ?: AppSettings().shopStripeBackendUrl,
        assistantName = securePrefs.getString(KEY_ASSISTANT_NAME)
            .takeIf { it.isNotBlank() }
            ?: AppSettings().assistantName,
        userName = securePrefs.getString(KEY_USER_NAME),
        soul = if (securePrefs.contains(KEY_SOUL)) {
            securePrefs.getString(KEY_SOUL)
        } else {
            AppSettings.DEFAULT_SOUL
        },
        memories = readMemories(),
        useSoul = securePrefs.getString(KEY_USE_SOUL).toBooleanStrictOrNull() ?: true,
        useMemory = securePrefs.getString(KEY_USE_MEMORY).toBooleanStrictOrNull() ?: true,
    )

    private fun readMemories(): List<AgentMemory> {
        val raw = securePrefs.getString(KEY_MEMORIES).ifBlank { return emptyList() }
        return runCatching { json.decodeFromString<List<AgentMemory>>(raw) }
            .getOrDefault(emptyList())
            .mapNotNull { memory ->
                memory.text.trim().takeIf { it.isNotEmpty() }?.let { memory.copy(text = it) }
            }
            .take(AppSettings.MAX_MEMORIES)
    }

    private fun readActiveProvider(): ProviderType =
        enumOr(prefs.getString(KEY_ACTIVE_PROVIDER, null), ProviderType.OPENAI)

    private inline fun <reified T : Enum<T>> enumOr(value: String?, fallback: T): T =
        value?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: fallback

    /**
     * Soul and memory originally lived in the plain preference file. Move any
     * values written by an older build into the encrypted vault, then erase the
     * plaintext copies so personal context is never left unencrypted.
     */
    private fun migrateLegacyAgentPrefs() {
        AGENT_KEYS.forEach { key ->
            val legacy = prefs.all[key]?.toString() ?: return@forEach
            if (!securePrefs.contains(key)) securePrefs.setString(key, legacy)
            prefs.edit { remove(key) }
        }
    }

    private fun baseKey(provider: ProviderType) = "base_${provider.name}"
    private fun modelKey(provider: ProviderType) = "model_${provider.name}"

    /**
     * Organization/username is per provider: OpenAI keeps its organization ID,
     * Hermes keeps the dashboard username for password sign-in. Sharing one key
     * let an OpenAI org leak into Hermes and mark it unconfigured.
     */
    private fun organizationKey(provider: ProviderType) =
        if (provider == ProviderType.OPENAI) KEY_OPENAI_ORG else "org_${provider.name}"

    private companion object {
        const val KEY_THEME = "theme"
        const val KEY_SYSTEM_PROMPT = "system_prompt"
        const val KEY_TEMPERATURE = "temperature"
        const val KEY_MAX_TOKENS = "max_tokens"
        const val KEY_STT = "stt_engine"
        const val KEY_TTS = "tts_engine"
        const val KEY_VOICE = "openai_voice"
        const val KEY_DEEPGRAM_STT_MODEL = "deepgram_stt_model"
        const val KEY_DEEPGRAM_VOICE = "deepgram_voice"
        const val KEY_AUTO_SPEAK = "auto_speak"
        const val KEY_LANGUAGE = "speech_language"
        const val KEY_ACTIVE_PROVIDER = "active_provider"
        const val KEY_SHOP_STOREFRONT = "shop_storefront_url"
        const val KEY_SHOP_MCP = "shop_mcp_url"
        const val KEY_SHOP_STRIPE = "shop_stripe_url"
        const val KEY_AZURE_ENDPOINT = "azure_endpoint"
        const val KEY_AZURE_DEPLOYMENT = "azure_deployment"
        const val KEY_AZURE_API_VERSION = "azure_api_version"
        const val KEY_OPENAI_ORG = "openai_org"
        const val KEY_ASSISTANT_NAME = "agent_assistant_name"
        const val KEY_USER_NAME = "agent_user_name"
        const val KEY_SOUL = "agent_soul"
        const val KEY_MEMORIES = "agent_memories"
        const val KEY_USE_SOUL = "agent_use_soul"
        const val KEY_USE_MEMORY = "agent_use_memory"

        private val AGENT_KEYS = listOf(
            KEY_ASSISTANT_NAME,
            KEY_USER_NAME,
            KEY_SOUL,
            KEY_MEMORIES,
            KEY_USE_SOUL,
            KEY_USE_MEMORY,
        )
    }
}
