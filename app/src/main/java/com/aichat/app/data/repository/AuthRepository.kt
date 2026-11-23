package com.aichat.app.data.repository

import com.aichat.app.core.security.EncryptedPrefs
import com.aichat.app.data.provider.ProviderClientFactory
import com.aichat.app.domain.model.ProviderConfig
import com.aichat.app.domain.model.ProviderType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AuthRepository(
    private val securePrefs: EncryptedPrefs,
    private val settings: SettingsRepository,
    private val clients: ProviderClientFactory,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _configs = MutableStateFlow(loadAll())
    val configs: StateFlow<Map<ProviderType, ProviderConfig>> = _configs.asStateFlow()

    val activeProvider: StateFlow<ProviderType> = settings.activeProvider

    val activeConfig: StateFlow<ProviderConfig> = combine(settings.activeProvider, _configs) { provider, configs ->
        configs[provider] ?: ProviderConfig(provider)
    }.stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, loadAll().getValue(settings.activeProvider.value))

    fun config(provider: ProviderType): ProviderConfig =
        _configs.value[provider] ?: load(provider)

    fun isConfigured(provider: ProviderType): Boolean = config(provider).isConfigured

    fun save(config: ProviderConfig, makeActive: Boolean = true) {
        settings.saveProviderConfig(config)
        securePrefs.setApiKey(config.provider.name, config.apiKey)
        securePrefs.setOAuthToken(config.provider.name, config.oauthAccessToken)
        _configs.value = _configs.value + (config.provider to config)
        if (makeActive) settings.setActiveProvider(config.provider)
    }

    fun setActiveProvider(provider: ProviderType) = settings.setActiveProvider(provider)

    fun setOAuthToken(provider: ProviderType, token: String) {
        securePrefs.setOAuthToken(provider.name, token)
        val updated = config(provider).copy(oauthAccessToken = token)
        _configs.value = _configs.value + (provider to updated)
    }

    fun clearCredentials(provider: ProviderType) {
        securePrefs.removeCredentials(provider.name)
        val updated = config(provider).copy(apiKey = "", oauthAccessToken = "")
        _configs.value = _configs.value + (provider to updated)
    }

    fun clearAllCredentials() {
        ProviderType.entries.forEach { securePrefs.removeCredentials(it.name) }
        _configs.value = loadAll()
    }

    suspend fun validate(config: ProviderConfig): Result<Unit> = clients.validate(config)

    suspend fun listModels(config: ProviderConfig): Result<List<String>> = clients.listModels(config)

    fun refresh() {
        _configs.value = loadAll()
    }

    private fun loadAll(): Map<ProviderType, ProviderConfig> =
        ProviderType.entries.associateWith { load(it) }

    private fun load(provider: ProviderType): ProviderConfig =
        settings.readProviderConfig(provider).copy(
            apiKey = securePrefs.apiKey(provider.name),
            oauthAccessToken = securePrefs.oauthToken(provider.name),
        )
}
