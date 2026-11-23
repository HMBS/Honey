package com.aichat.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.aichat.app.AppContainer
import com.aichat.app.core.network.toUserMessage
import com.aichat.app.domain.model.AppSettings
import com.aichat.app.domain.model.HermesConnection
import com.aichat.app.domain.model.ProviderConfig
import com.aichat.app.domain.model.ProviderType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface ValidationState {
    data object Idle : ValidationState
    data object Testing : ValidationState
    data object Success : ValidationState
    data class Failure(val message: String) : ValidationState
}

sealed interface ModelListState {
    data object Idle : ModelListState
    data object Loading : ModelListState
    data class Ready(val ids: List<String>) : ModelListState
    data class Failure(val message: String) : ModelListState
}

sealed interface ShopProbeState {
    data object Idle : ShopProbeState
    data object Checking : ShopProbeState
    data class Ready(val message: String) : ShopProbeState
    data class Failed(val message: String) : ShopProbeState
}

data class ShopProbes(
    val storefront: ShopProbeState = ShopProbeState.Idle,
    val mcp: ShopProbeState = ShopProbeState.Idle,
    val stripe: ShopProbeState = ShopProbeState.Idle,
)

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val configs: Map<ProviderType, ProviderConfig> = emptyMap(),
    val activeProvider: ProviderType = ProviderType.OPENAI,
    val validation: ValidationState = ValidationState.Idle,
    val deepgramValidation: ValidationState = ValidationState.Idle,
    val deepgramConfigured: Boolean = false,
    val modelList: ModelListState = ModelListState.Idle,
    val shopProbes: ShopProbes = ShopProbes(),
    val hermes: HermesConnection = HermesConnection(),
    val notice: String? = null,
    val oauthConfigured: Boolean = false,
)

class SettingsViewModel(private val container: AppContainer) : ViewModel() {
    private val auth = container.auth
    private val settingsRepo = container.settings

    private val _state = MutableStateFlow(
        SettingsUiState(
            settings = settingsRepo.settings.value,
            configs = auth.configs.value,
            activeProvider = auth.activeProvider.value,
            oauthConfigured = container.oauth.isConfigured,
            deepgramConfigured = container.deepgramCredentials.isConfigured(),
            hermes = container.hermes.load(),
        ),
    )
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            auth.configs.collect { configs -> _state.update { it.copy(configs = configs) } }
        }
        viewModelScope.launch {
            auth.activeProvider.collect { provider -> _state.update { it.copy(activeProvider = provider) } }
        }
        viewModelScope.launch {
            settingsRepo.settings.collect { settings -> _state.update { it.copy(settings = settings) } }
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        settingsRepo.update(transform)
    }

    fun saveHermes(connection: HermesConnection) {
        val stored = container.hermes.save(connection)
        val gatewayReady = connection.transport == "gateway" &&
            connection.address.isNotBlank()
        val tokenReady = connection.signIn == "token" && connection.token.isNotBlank()
        val passwordReady = connection.signIn == "password" &&
            connection.username.isNotBlank() &&
            connection.password.isNotBlank()
        val canActivate = gatewayReady && (tokenReady || passwordReady)
        if (canActivate) {
            val config = ProviderConfig(
                provider = ProviderType.HERMES,
                // Token sign-in stores the API_SERVER_KEY; password sign-in
                // stores the dashboard password. HermesClient reads a
                // non-blank organization as the dashboard username.
                apiKey = if (tokenReady) connection.token else connection.password,
                organization = if (passwordReady) connection.username else "",
                baseUrl = hermesBaseUrl(connection.address),
                model = ProviderType.HERMES.defaultModel,
            )
            auth.save(config, makeActive = true)
            // Verify now instead of letting the first chat message fail: the
            // dashboard may be reachable while its API server is disabled or
            // bound to loopback.
            _state.update {
                it.copy(hermes = stored, notice = "Checking the Hermes connection…")
            }
            viewModelScope.launch {
                val result = auth.validate(config)
                _state.update {
                    it.copy(
                        notice = result.fold(
                            onSuccess = {
                                "Hermes connected. Honey will use your instance."
                            },
                            onFailure = { error ->
                                "Hermes saved, but the connection check failed: ${
                                    error.message ?: "unknown error"
                                }"
                            },
                        ),
                    )
                }
            }
            return
        }
        _state.update {
            it.copy(
                hermes = stored,
                notice = when {
                    connection.signIn == "browser" ->
                        "Hermes setup saved. Browser sign-in is not available yet  -  use Password or Token."
                    gatewayReady ->
                        "Hermes setup saved. Enter your dashboard password or API_SERVER_KEY to let Honey use it."
                    else ->
                        "Hermes setup saved. Use a Gateway address to let Honey use it."
                },
            )
        }
    }

    private fun hermesBaseUrl(address: String): String {
        val trimmed = address.trim().trimEnd('/')
        return if (trimmed.endsWith("/v1", ignoreCase = true)) trimmed else "$trimmed/v1"
    }

    fun saveShopEndpoints(
        storefrontUrl: String,
        mcpServerUrl: String,
        stripeBackendUrl: String,
    ) {
        settingsRepo.update {
            it.copy(
                shopStorefrontUrl = storefrontUrl,
                shopMcpServerUrl = mcpServerUrl,
                shopStripeBackendUrl = stripeBackendUrl,
            )
        }
        _state.update { it.copy(notice = "Shop connections saved. The shelf will reload.") }
    }

    fun testShopConnections(
        storefrontUrl: String,
        mcpServerUrl: String,
        stripeBackendUrl: String,
    ) {
        _state.update {
            it.copy(
                shopProbes = ShopProbes(
                    storefront = ShopProbeState.Checking,
                    mcp = ShopProbeState.Checking,
                    stripe = ShopProbeState.Checking,
                ),
            )
        }
        viewModelScope.launch {
            container.shopConnections.checkStorefront(storefrontUrl).fold(
                onSuccess = { message ->
                    _state.update {
                        it.copy(shopProbes = it.shopProbes.copy(storefront = ShopProbeState.Ready(message)))
                    }
                },
                onFailure = { error ->
                    _state.update {
                        it.copy(
                            shopProbes = it.shopProbes.copy(
                                storefront = ShopProbeState.Failed(
                                    error.message?.ifBlank { null } ?: "Could not reach the storefront.",
                                ),
                            ),
                        )
                    }
                },
            )
        }
        viewModelScope.launch {
            container.shopConnections.checkMcp(mcpServerUrl).fold(
                onSuccess = { message ->
                    _state.update {
                        it.copy(shopProbes = it.shopProbes.copy(mcp = ShopProbeState.Ready(message)))
                    }
                },
                onFailure = { error ->
                    _state.update {
                        it.copy(
                            shopProbes = it.shopProbes.copy(
                                mcp = ShopProbeState.Failed(
                                    error.message?.ifBlank { null } ?: "Could not reach the MCP server.",
                                ),
                            ),
                        )
                    }
                },
            )
        }
        viewModelScope.launch {
            container.shopConnections.checkStripe(stripeBackendUrl).fold(
                onSuccess = { message ->
                    _state.update {
                        it.copy(shopProbes = it.shopProbes.copy(stripe = ShopProbeState.Ready(message)))
                    }
                },
                onFailure = { error ->
                    _state.update {
                        it.copy(
                            shopProbes = it.shopProbes.copy(
                                stripe = ShopProbeState.Failed(
                                    error.message?.ifBlank { null } ?: "Could not reach the Stripe backend.",
                                ),
                            ),
                        )
                    }
                },
            )
        }
    }

    fun resetShopProbes() {
        _state.update { it.copy(shopProbes = ShopProbes()) }
    }

    fun setActiveProvider(provider: ProviderType) = auth.setActiveProvider(provider)

    fun resetValidation() = _state.update { it.copy(validation = ValidationState.Idle) }

    fun saveDeepgramKey(apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isBlank()) return
        container.deepgramCredentials.save(trimmed)
        _state.update {
            it.copy(
                deepgramConfigured = true,
                deepgramValidation = ValidationState.Idle,
                notice = "Deepgram API key saved.",
            )
        }
    }

    fun clearDeepgramKey() {
        container.deepgramCredentials.clear()
        _state.update {
            it.copy(
                deepgramConfigured = false,
                deepgramValidation = ValidationState.Idle,
                notice = "Deepgram API key removed.",
            )
        }
    }

    fun testDeepgramKey(draft: String? = null) {
        if (_state.value.deepgramValidation is ValidationState.Testing) return
        val apiKey = draft?.trim().orEmpty().ifBlank { container.deepgramCredentials.apiKey() }
        if (apiKey.isBlank()) {
            _state.update {
                it.copy(deepgramValidation = ValidationState.Failure("Add a Deepgram API key first."))
            }
            return
        }
        _state.update { it.copy(deepgramValidation = ValidationState.Testing) }
        viewModelScope.launch {
            container.deepgram.validate(apiKey).fold(
                onSuccess = {
                    _state.update { it.copy(deepgramValidation = ValidationState.Success) }
                },
                onFailure = { t ->
                    _state.update {
                        it.copy(deepgramValidation = ValidationState.Failure(t.toUserMessage()))
                    }
                },
            )
        }
    }

    fun resetModelList() = _state.update { it.copy(modelList = ModelListState.Idle) }

    fun validate(config: ProviderConfig) {
        if (_state.value.validation is ValidationState.Testing) return
        _state.update { it.copy(validation = ValidationState.Testing) }
        viewModelScope.launch {
            val result = auth.validate(config)
            result.fold(
                onSuccess = {
                    _state.update {
                        it.copy(validation = ValidationState.Success)
                    }
                },
                onFailure = { t ->
                    _state.update { it.copy(validation = ValidationState.Failure(t.toUserMessage())) }
                },
            )
        }
    }

    fun loadModels(config: ProviderConfig) {
        if (_state.value.modelList is ModelListState.Loading) return
        _state.update { it.copy(modelList = ModelListState.Loading) }
        viewModelScope.launch {
            auth.listModels(config).fold(
                onSuccess = { ids ->
                    _state.update {
                        it.copy(
                            modelList = if (ids.isEmpty()) {
                                ModelListState.Failure("This endpoint did not return any models.")
                            } else {
                                ModelListState.Ready(ids)
                            },
                        )
                    }
                },
                onFailure = { t ->
                    _state.update { it.copy(modelList = ModelListState.Failure(t.toUserMessage())) }
                },
            )
        }
    }

    fun save(config: ProviderConfig, makeActive: Boolean) {
        auth.save(config, makeActive)
        _state.update {
            it.copy(
                notice = "${config.provider.displayName} credentials saved.",
                validation = ValidationState.Idle,
            )
        }
    }

    fun clearCredentials(provider: ProviderType) {
        auth.clearCredentials(provider)
        _state.update { it.copy(notice = "${provider.displayName} credentials removed.") }
    }

    fun clearAllCredentials() {
        auth.clearAllCredentials()
        container.deepgramCredentials.clear()
        _state.update {
            it.copy(
                deepgramConfigured = false,
                deepgramValidation = ValidationState.Idle,
                notice = "All API keys and tokens removed.",
            )
        }
    }

    fun deleteAllConversations() {
        viewModelScope.launch {
            container.chat.deleteAll()
            _state.update { it.copy(notice = "All conversations deleted.") }
        }
    }

    fun launchSso(context: android.content.Context): Boolean =
        container.oauth.launch(context, container.settings.activeProvider.value)

    fun consumeNotice() = _state.update { it.copy(notice = null) }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = SettingsViewModel(container) as T
    }
}
