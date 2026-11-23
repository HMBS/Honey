package com.aichat.app.ui.shop

import androidx.compose.runtime.Immutable
import com.aichat.app.data.repository.SettingsRepository
import com.aichat.app.data.shop.BasketItem
import com.aichat.app.data.shop.ShopCatalog
import com.aichat.app.data.shop.ShopClient
import com.aichat.app.data.shop.ShopMerchant
import com.aichat.app.data.shop.ShopProduct
import com.aichat.app.data.shop.PaymentConsentArtifact
import com.aichat.app.data.shop.PaymentIntentResponse
import com.aichat.app.data.shop.SHOP_BUDGET_MINOR
import com.aichat.app.data.shop.StripePaymentClient
import com.aichat.app.data.shop.formatMoney
import com.aichat.app.data.shop.isAgeRestricted
import com.aichat.app.data.shop.toWalletCheckoutIntent
import com.aichat.app.data.shop.toWalletPaymentIntent
import com.aichat.app.domain.model.AppSettings
import com.aichat.app.domain.model.WALLET_AUTH_BIOMETRIC_STRONG
import com.aichat.app.domain.model.WALLET_AUTH_NONE
import com.aichat.app.domain.model.WalletCheckoutIntent
import com.aichat.app.domain.model.WalletLineItem
import com.aichat.app.domain.model.WalletPayment
import com.aichat.app.domain.model.WalletPaymentIntent
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BasketLine(val product: ShopProduct, val quantity: Int) {
    val lineTotal: Long get() = product.price * quantity
}

/**
 * The Stripe PaymentSheet lifecycle. `Ready` holds a test PaymentIntent created
 * by the backend; [presented] stops the sheet being re-opened after a
 * recomposition or tab switch.
 */
sealed interface PaymentUiState {
    data object Idle : PaymentUiState
    data object Creating : PaymentUiState

    data class Ready(
        val clientSecret: String,
        val publishableKey: String,
        val checkoutIntent: WalletCheckoutIntent,
        val paymentIntent: WalletPaymentIntent,
        val presented: Boolean = false,
    ) : PaymentUiState

    data class Paid(
        val checkoutIntent: WalletCheckoutIntent,
        val paymentIntent: WalletPaymentIntent,
        /** Kept so the receipt refresh can prove it owns the PaymentIntent. */
        val clientSecret: String,
    ) : PaymentUiState {
        val paymentIntentId: String get() = paymentIntent.id
        val amount: Long get() = paymentIntent.amountMinor
        val currency: String get() = paymentIntent.currency
    }

    data class Failed(val message: String) : PaymentUiState
}

/**
 * The shop engine used by the Honey chat. It owns the MCP shelf, the
 * basket and the Stripe test payment state, but it does not own chat messages:
 * product answers are inserted into the normal chat thread by the chat view
 * model so a single conversation can contain both AI replies and shelf cards.
 */
@Immutable
data class ShopUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
    val merchant: ShopMerchant = ShopMerchant(),
    val products: List<ShopProduct> = emptyList(),
    val basket: Map<String, Int> = emptyMap(),
    val ageConfirmed: Boolean = false,
    val payment: PaymentUiState = PaymentUiState.Idle,
    val notice: String? = null,
) {
    val basketLines: List<BasketLine>
        get() = products.mapNotNull { product ->
            basket[product.id]?.takeIf { it > 0 }?.let { BasketLine(product, it) }
        }

    val itemCount: Int get() = basketLines.sumOf { it.quantity }

    val estimatedTotal: Long get() = basketLines.sumOf { it.lineTotal }

    val restrictedItemCount: Int get() = basketLines.count { it.product.isAgeRestricted }

    /** The in-stock lines that answer the "Anything under €20?" prompt. */
    val underTwentyProducts: List<ShopProduct>
        get() = products.filter { it.price < SHOP_BUDGET_MINOR && it.inStock }

    val canPay: Boolean
        get() = basketLines.isNotEmpty() &&
            payment !is PaymentUiState.Creating &&
            payment !is PaymentUiState.Ready &&
            (restrictedItemCount == 0 || ageConfirmed)

    fun quantityOf(productId: String): Int = basket[productId] ?: 0
}

class ShopSession(
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
) {

    private var client = buildClient(settings.settings.value)
    private var payments = buildPayments(settings.settings.value)

    private var activeStorefront = settings.settings.value.shopStorefrontUrl
    private var activeMcp = settings.settings.value.shopMcpServerUrl
    private var activeStripe = settings.settings.value.shopStripeBackendUrl

    private val _state = MutableStateFlow(ShopUiState())
    val state: StateFlow<ShopUiState> = _state.asStateFlow()

    private var fetchInFlight = false
    private var catalogRequest = 0

    init {
        refresh()
        scope.launch {
            settings.settings.collect(::onEndpointsChanged)
        }
    }

    private fun buildClient(value: AppSettings) = ShopClient(
        endpoint = value.shopMcpServerUrl,
        storefrontUrl = value.shopStorefrontUrl,
    )

    private fun buildPayments(value: AppSettings) =
        StripePaymentClient(baseUrl = value.shopStripeBackendUrl)

    private fun onEndpointsChanged(next: AppSettings) {
        if (next.shopStripeBackendUrl != activeStripe) {
            activeStripe = next.shopStripeBackendUrl
            payments = buildPayments(next)
            _state.update { current ->
                if (current.payment is PaymentUiState.Paid) {
                    current
                } else {
                    current.copy(payment = PaymentUiState.Idle)
                }
            }
        }

        val mcpChanged = next.shopMcpServerUrl != activeMcp
        val storefrontChanged = next.shopStorefrontUrl != activeStorefront
        if (!mcpChanged && !storefrontChanged) return

        activeMcp = next.shopMcpServerUrl
        activeStorefront = next.shopStorefrontUrl
        client = buildClient(next)
        restartCatalog(resetShop = mcpChanged)
    }

    /** Invalidate any in-flight request, then read the new endpoint. */
    private fun restartCatalog(resetShop: Boolean) {
        catalogRequest++
        fetchInFlight = false
        if (resetShop) {
            _state.value = ShopUiState()
        }
        refresh()
    }

    fun refresh() {
        // A blank MCP endpoint means the shop is intentionally not configured.
        // Keep the chat surface clean instead of showing "Shelf unavailable".
        if (activeMcp.isBlank()) {
            catalogRequest++
            fetchInFlight = false
            _state.update {
                it.copy(
                    loading = false,
                    refreshing = false,
                    error = null,
                    merchant = ShopMerchant(),
                    products = emptyList(),
                    basket = emptyMap(),
                )
            }
            return
        }
        if (fetchInFlight) return
        fetchInFlight = true
        val requestId = ++catalogRequest
        _state.update {
            it.copy(
                loading = it.products.isEmpty(),
                refreshing = it.products.isNotEmpty(),
                error = null,
            )
        }
        scope.launch {
            val result = client.catalog()
            if (requestId != catalogRequest) return@launch
            result
                .onSuccess(::applyCatalog)
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            loading = false,
                            refreshing = false,
                            error = error.message ?: "Could not reach the shop.",
                        )
                    }
                }
            fetchInFlight = false
        }
    }

    /**
     * Load the shelf once when the user asks for something before the startup
     * refresh has finished. The caller can then keep the same local-assistant
     * path it uses for an already-warm catalog.
     */
    suspend fun ensureCatalog(): Result<List<ShopProduct>> {
        val current = _state.value.products
        if (current.isNotEmpty()) return Result.success(current)
        val result = client.catalog()
        result.onSuccess(::applyCatalog)
        return result.map { it.products }
    }

    /** Ask the merchant's MCP server for free-text product matches. */
    suspend fun searchProducts(query: String): Result<List<ShopProduct>> {
        val result = client.searchProducts(query)
        result.onSuccess { matches ->
            if (matches.isNotEmpty()) {
                _state.update { current ->
                    current.copy(products = (current.products + matches).distinctBy { it.id })
                }
            }
        }
        return result
    }

    private fun applyCatalog(catalog: ShopCatalog) {
        _state.update { current ->
            val ids = catalog.products.mapTo(HashSet()) { it.id }
            val basket = current.basket.filterKeys { it in ids }
            current.copy(
                loading = false,
                refreshing = false,
                error = null,
                merchant = catalog.merchant ?: current.merchant,
                products = catalog.products,
                basket = basket,
                ageConfirmed = current.ageConfirmed && basket.isNotEmpty(),
                payment = if (current.payment is PaymentUiState.Paid) {
                    current.payment
                } else {
                    PaymentUiState.Idle
                },
            )
        }
    }

    fun addToBasket(productId: String, quantity: Int = 1) {
        if (quantity <= 0) return
        val current = _state.value
        val product = current.products.firstOrNull { it.id == productId } ?: return
        if (!product.inStock || product.stock <= 0) {
            _state.update { it.copy(notice = "${product.name} is sold out.") }
            return
        }
        val inBasket = current.quantityOf(productId)
        val ceiling = minOf(product.stock, MAX_LINE_QUANTITY)
        val next = (inBasket + quantity).coerceAtMost(ceiling)
        if (next <= inBasket) {
            _state.update { it.copy(notice = "Only ${product.stock} × ${product.name} left on the shelf.") }
            return
        }
        updateBasket(productId, next)
    }

    /**
     * Add a set of products from a chat action. Each line gets one unit, the
     * same behaviour as the old "Add both" button.
     */
    fun addProducts(productIds: List<String>): List<ShopProduct> {
        if (productIds.isEmpty()) return emptyList()
        val current = _state.value
        val updated = ShopAssistant.withAdded(current.basket, current.products, productIds)
        val added = current.products.filter { (updated[it.id] ?: 0) > (current.basket[it.id] ?: 0) }
        if (added.isEmpty()) {
            _state.update {
                it.copy(notice = "Those lines are sold out or already at the maximum.")
            }
            return emptyList()
        }
        _state.update {
            it.copy(
                basket = updated,
                ageConfirmed = if (updated.isEmpty()) false else it.ageConfirmed,
                payment = if (it.payment is PaymentUiState.Paid) it.payment else PaymentUiState.Idle,
                notice = buildString {
                    append("Added ${added.joinToString(", ") { product -> product.name }} to your basket.")
                    append(" Total ${formatMoney(ShopAssistant.total(updated, current.products))}.")
                    if (added.any { product -> product.isAgeRestricted }) {
                        append(" Confirm you're 18 or over in the basket before paying.")
                    }
                },
            )
        }
        return added
    }

    fun setQuantity(productId: String, quantity: Int) {
        val current = _state.value
        val product = current.products.firstOrNull { it.id == productId } ?: return
        if (quantity <= 0) {
            removeFromBasket(productId)
            return
        }
        updateBasket(productId, quantity.coerceAtMost(minOf(product.stock, MAX_LINE_QUANTITY)))
    }

    fun removeFromBasket(productId: String) {
        _state.update { current ->
            val basket = current.basket - productId
            current.copy(
                basket = basket,
                ageConfirmed = if (basket.isEmpty()) false else current.ageConfirmed,
                payment = if (current.payment is PaymentUiState.Paid) current.payment else PaymentUiState.Idle,
            )
        }
    }

    fun clearBasket() {
        _state.update {
            it.copy(
                basket = emptyMap(),
                ageConfirmed = false,
                payment = PaymentUiState.Idle,
            )
        }
    }

    fun setAgeConfirmed(confirmed: Boolean) {
        _state.update {
            val payment = if (it.payment is PaymentUiState.Failed) PaymentUiState.Idle else it.payment
            it.copy(ageConfirmed = confirmed, payment = payment)
        }
    }

    /** Ask the backend for a test PaymentIntent; the UI opens PaymentSheet on Ready. */
    fun pay(consent: PaymentConsentArtifact? = null) {
        val snapshot = _state.value
        if (snapshot.basketLines.isEmpty()) return
        if (snapshot.payment is PaymentUiState.Creating || snapshot.payment is PaymentUiState.Ready) return
        if (snapshot.restrictedItemCount > 0 && !snapshot.ageConfirmed) {
            _state.update {
                it.copy(payment = PaymentUiState.Failed("Confirm you're 18 or over before paying."))
            }
            return
        }

        val items = snapshot.basketLines.map { BasketItem(it.product.id, it.quantity) }
        val ageVerified = snapshot.ageConfirmed
        val expectedBasket = snapshot.basket
        val localCheckout = buildLocalCheckoutIntent(snapshot, consent)

        _state.update { it.copy(payment = PaymentUiState.Creating) }
        scope.launch {
            payments.createPaymentIntent(items, ageVerified, consent)
                .onSuccess { session ->
                    val checkoutIntent = session.checkoutIntent
                        ?.toWalletCheckoutIntent(localCheckout)
                        ?: localCheckout
                    val fallbackIntent = session.toFallbackPaymentIntent(checkoutIntent)
                    val paymentIntent = session.paymentIntent
                        ?.toWalletPaymentIntent(fallbackIntent)
                        ?: fallbackIntent
                    _state.update { current ->
                        if (current.basket != expectedBasket) {
                            // The basket changed while Stripe was thinking; discard the intent.
                            current.copy(payment = PaymentUiState.Idle)
                        } else {
                            current.copy(
                                payment = PaymentUiState.Ready(
                                    clientSecret = session.clientSecret,
                                    publishableKey = session.publishableKey,
                                    checkoutIntent = checkoutIntent,
                                    paymentIntent = paymentIntent,
                                ),
                            )
                        }
                    }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            payment = PaymentUiState.Failed(
                                error.message?.ifBlank { null } ?: "Could not start Stripe.",
                            ),
                        )
                    }
                }
        }
    }

    /** Called immediately before PaymentSheet is presented. */
    fun markPaymentPresented() {
        _state.update { current ->
            val payment = current.payment
            if (payment is PaymentUiState.Ready) {
                current.copy(payment = payment.copy(presented = true))
            } else {
                current
            }
        }
    }

    /**
     * PaymentSheet reported success. In test mode Stripe has confirmed the
     * PaymentIntent; no order is created anywhere. Clear the basket and keep a
     * receipt on screen.
     */
    fun onPaymentCompleted(): PaymentUiState.Paid? {
        val ready = _state.value.payment as? PaymentUiState.Ready ?: return null
        // PaymentSheet only reports Completed after Stripe has confirmed the
        // intent. Keep the authoritative backend snapshot and mark the local
        // receipt as settled; a follow-up fetch replaces it with Stripe's copy.
        val settledIntent = ready.paymentIntent.copy(
            status = "succeeded",
            amountReceivedMinor = ready.paymentIntent.amountMinor,
        )
        val paid = PaymentUiState.Paid(
            checkoutIntent = ready.checkoutIntent,
            paymentIntent = settledIntent,
            clientSecret = ready.clientSecret,
        )
        _state.update {
            it.copy(
                basket = emptyMap(),
                ageConfirmed = false,
                payment = paid,
            )
        }
        return paid
    }

    /**
     * Replace the local PaymentIntent snapshot with Stripe's authoritative
     * copy (final status, card brand/last4, receipt URL) after payment.
     */
    suspend fun refreshPaymentIntentDetails(paid: PaymentUiState.Paid): WalletPaymentIntent? {
        val details = payments
            .getPaymentIntent(paid.paymentIntent.id, paid.clientSecret)
            .getOrNull() ?: return null
        val updated = details.toWalletPaymentIntent(paid.paymentIntent)
        _state.update { current ->
            val latest = current.payment
            if (latest is PaymentUiState.Paid && latest.checkoutIntent.id == paid.checkoutIntent.id) {
                current.copy(payment = latest.copy(paymentIntent = updated))
            } else {
                current
            }
        }
        return updated
    }

    fun onPaymentCanceled() {
        _state.update {
            if (it.payment is PaymentUiState.Ready) it.copy(payment = PaymentUiState.Idle) else it
        }
    }

    fun onPaymentFailed(message: String) {
        _state.update {
            it.copy(payment = PaymentUiState.Failed(message.ifBlank { "The test payment failed." }))
        }
    }

    fun dismissPayment() {
        _state.update {
            if (it.payment is PaymentUiState.Paid || it.payment is PaymentUiState.Failed) {
                it.copy(payment = PaymentUiState.Idle)
            } else {
                it
            }
        }
    }

    fun consumeNotice() {
        _state.update { it.copy(notice = null) }
    }

    private fun updateBasket(productId: String, quantity: Int) {
        _state.update {
            it.copy(
                basket = it.basket + (productId to quantity),
                payment = if (it.payment is PaymentUiState.Paid) it.payment else PaymentUiState.Idle,
            )
        }
    }

    /**
     * The app-side checkout snapshot used until the backend returns its own
     * re-priced copy. It carries the exact basket the user saw and the consent
     * identity when biometrics signed it.
     */
    private fun buildLocalCheckoutIntent(
        state: ShopUiState,
        consent: PaymentConsentArtifact?,
    ): WalletCheckoutIntent {
        val lines = state.basketLines.map { line ->
            WalletLineItem(
                productId = line.product.id,
                name = line.product.name,
                quantity = line.quantity,
                unitPriceMinor = line.product.price,
                lineTotalMinor = line.lineTotal,
            )
        }
        return WalletCheckoutIntent(
            id = "ci_local_" + UUID.randomUUID().toString().replace("-", "").take(16),
            createdAt = System.currentTimeMillis() / 1000,
            merchantName = state.merchant.name.ifBlank { "Merchant" },
            amountMinor = lines.sumOf { it.lineTotalMinor },
            currency = state.merchant.currency.ifBlank { "EUR" }.lowercase(),
            lineItems = lines,
            ageVerified = state.ageConfirmed,
            authMethod = if (consent != null) WALLET_AUTH_BIOMETRIC_STRONG else WALLET_AUTH_NONE,
            consentVerified = false,
            consentJti = consent?.payload?.jti,
            checkoutHash = consent?.payload?.checkoutHash,
        )
    }

    private fun PaymentIntentResponse.toFallbackPaymentIntent(
        checkout: WalletCheckoutIntent,
    ) = WalletPaymentIntent(
        id = paymentIntentId,
        status = status.ifBlank { "requires_payment_method" },
        amountMinor = amount.takeIf { it > 0 } ?: checkout.amountMinor,
        amountReceivedMinor = 0L,
        currency = currency.ifBlank { checkout.currency }.lowercase(),
        createdAt = System.currentTimeMillis() / 1000,
        description = "Test order",
        liveMode = false,
    )

    private companion object {
        const val MAX_LINE_QUANTITY = 99
    }
}

/** The wallet-history form of a completed payment. */
fun PaymentUiState.Paid.toWalletPayment(): WalletPayment = WalletPayment(
    id = checkoutIntent.id,
    recordedAt = System.currentTimeMillis(),
    checkoutIntent = checkoutIntent,
    paymentIntent = paymentIntent,
)
