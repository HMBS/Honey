package com.aichat.app.data.repository

import android.content.Context
import androidx.biometric.BiometricManager
import com.aichat.app.core.security.EncryptedPrefs
import com.aichat.app.domain.model.BankConnection
import com.aichat.app.domain.model.WalletCard
import com.aichat.app.domain.model.WalletPayment
import com.aichat.app.domain.model.WalletPaymentIntent
import com.aichat.app.domain.model.WalletState
import com.aichat.app.domain.model.X402Payment
import com.aichat.app.domain.model.x402EurMinor
import java.time.YearMonth
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Device-local wallet state for the POC. It deliberately stores only display
 * metadata for cards: brand, last four, expiry and cardholder. A production
 * wallet would tokenise the card with a PCI-compliant provider instead.
 *
 * The state lives in the Keystore-backed [EncryptedPrefs] vault (the same file
 * as provider credentials) rather than a plain SharedPreferences file, because
 * it contains cardholder names, receipt URLs and payment history.
 */
class WalletRepository(
    context: Context,
    private val prefs: EncryptedPrefs,
) {
    private val appContext = context.applicationContext

    init {
        migrateLegacyPlaintext()
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _state = MutableStateFlow(read())
    val state: StateFlow<WalletState> = _state.asStateFlow()

    fun addCard(brand: String, last4: String, expiry: String, cardholder: String) {
        val current = _state.value
        val makeDefault = current.cards.isEmpty()
        val card = WalletCard(
            id = UUID.randomUUID().toString(),
            brand = brand,
            last4 = last4,
            expiry = expiry,
            cardholder = cardholder,
            isDefault = makeDefault,
        )
        persist(current.copy(cards = current.cards + card))
    }

    fun removeCard(cardId: String) {
        val current = _state.value
        val remaining = current.cards.filterNot { it.id == cardId }
        val normalized = if (remaining.none { it.isDefault } && remaining.isNotEmpty()) {
            remaining.mapIndexed { index, card ->
                if (index == 0) card.copy(isDefault = true) else card
            }
        } else {
            remaining
        }
        persist(current.copy(cards = normalized))
    }

    fun makeDefaultCard(cardId: String) {
        val current = _state.value
        if (current.cards.none { it.id == cardId }) return
        persist(
            current.copy(
                cards = current.cards.map { card ->
                    card.copy(isDefault = card.id == cardId)
                },
            ),
        )
    }

    fun connectBank(bankName: String) {
        val digits = 1000 + ((bankName.hashCode() and 0x7fff) % 9000)
        val current = _state.value
        persist(
            current.copy(
                bank = BankConnection(
                    bankName = bankName,
                    accountMask = "•••• $digits",
                    connectedAt = System.currentTimeMillis(),
                ),
            ),
        )
    }

    fun disconnectBank() {
        persist(_state.value.copy(bank = null))
    }

    fun updateLimits(monthlyLimitMinor: Long, perPurchaseLimitMinor: Long) {
        val monthly = monthlyLimitMinor.coerceIn(5_000L, 20_000L)
        val perPurchase = perPurchaseLimitMinor.coerceIn(100L, minOf(1_000L, monthly))
        persist(
            _state.value.copy(
                settings = _state.value.settings.copy(
                    monthlyLimitMinor = monthly,
                    perPurchaseLimitMinor = perPurchase,
                ),
            ),
        )
    }

    fun setRequireBiometrics(enabled: Boolean) {
        persist(
            _state.value.copy(
                settings = _state.value.settings.copy(
                    requireBiometrics = enabled,
                    biometricsConfigured = true,
                ),
            ),
        )
    }

    fun setFrozen(frozen: Boolean) {
        persist(_state.value.copy(settings = _state.value.settings.copy(frozen = frozen)))
    }

    fun setX402Enabled(enabled: Boolean) {
        persist(_state.value.copy(x402 = _state.value.x402.copy(enabled = enabled)))
    }

    fun setX402AutoApprove(enabled: Boolean) {
        persist(_state.value.copy(x402 = _state.value.x402.copy(autoApproveUnderAtomic = if (enabled) 100_000L else 0L)))
    }

    fun setX402PerTask(atomic: Long) {
        val current = _state.value
        val normalized = atomic.coerceIn(10_000L, current.x402.monthlyAtomic)
        persist(current.copy(x402 = current.x402.copy(perTaskAtomic = normalized)))
    }

    /** Persist the recovered signer, never the connected-account hint. */
    fun setX402Signer(address: String) {
        val normalized = address.trim()
        if (normalized.isBlank()) return
        persist(_state.value.copy(x402 = _state.value.x402.copy(signer = normalized)))
    }

    fun setX402Payee(address: String) {
        val normalized = address.trim()
        if (normalized.isBlank()) return
        persist(_state.value.copy(x402 = _state.value.x402.copy(payee = normalized)))
    }

    /** One settled x402 claim. It also contributes to the EUR wallet summary. */
    fun recordX402(payment: X402Payment) {
        val current = _state.value
        val month = YearMonth.now().toString()
        val allowanceSpent = if (current.x402.monthKey == month) current.x402.spentThisMonthAtomic else 0L
        val walletSpent = if (current.spendMonthKey == month) current.spentThisMonthMinor else 0L
        val payments = buildList {
            add(payment)
            current.x402Payments.forEach { existing ->
                if (existing.id != payment.id && existing.txHash != payment.txHash) add(existing)
            }
        }.take(MAX_X402_HISTORY)
        persist(
            current.copy(
                spentThisMonthMinor = walletSpent + x402EurMinor(payment.amountAtomic),
                spendMonthKey = month,
                x402 = current.x402.copy(
                    payee = payment.payee,
                    signer = payment.signer.ifBlank { current.x402.signer },
                    spentThisMonthAtomic = allowanceSpent + payment.amountAtomic,
                    monthKey = month,
                ),
                x402Payments = payments,
            ),
        )
    }

    fun revokeX402() {
        val current = _state.value
        persist(
            current.copy(
                x402 = current.x402.copy(
                    enabled = false,
                    signer = "",
                    payee = "",
                    spentThisMonthAtomic = 0L,
                    monthKey = YearMonth.now().toString(),
                ),
            ),
        )
    }

    fun recordSpend(amountMinor: Long) {
        if (amountMinor <= 0) return
        val current = _state.value
        val month = YearMonth.now().toString()
        val spent = if (current.spendMonthKey == month) current.spentThisMonthMinor else 0L
        persist(
            current.copy(
                spentThisMonthMinor = spent + amountMinor,
                spendMonthKey = month,
            ),
        )
    }

    /**
     * Store a completed payment receipt. The checkout id also acts as the
     * record id, so a retried callback can never add the same receipt twice.
     */
    fun recordPayment(payment: WalletPayment) {
        val current = _state.value
        val payments = buildList {
            add(payment)
            current.payments.forEach { existing ->
                val sameCheckout = existing.id == payment.id
                val sameIntent = payment.paymentIntent.id.isNotBlank() &&
                    existing.paymentIntent.id == payment.paymentIntent.id
                if (!sameCheckout && !sameIntent) add(existing)
            }
        }.take(MAX_PAYMENT_HISTORY)
        persist(current.copy(payments = payments))
    }

    /**
     * Replace the local PaymentIntent snapshot with the authoritative Stripe
     * copy fetched after PaymentSheet completes (status, card, receipt URL).
     */
    fun updatePaymentIntent(checkoutIntentId: String, paymentIntent: WalletPaymentIntent) {
        val current = _state.value
        if (current.payments.none { it.id == checkoutIntentId }) return
        persist(
            current.copy(
                payments = current.payments.map { payment ->
                    if (payment.id == checkoutIntentId) {
                        payment.copy(paymentIntent = paymentIntent)
                    } else {
                        payment
                    }
                },
            ),
        )
    }

    fun clearAll() {
        prefs.remove(KEY_STATE)
        _state.value = WalletState()
    }

    private fun persist(next: WalletState) {
        _state.value = next
        prefs.setString(KEY_STATE, json.encodeToString(next))
    }

    /**
     * Older builds kept the wallet JSON in a plain SharedPreferences file. Move
     * it into the encrypted vault once and erase the plaintext copy.
     */
    private fun migrateLegacyPlaintext() {
        val legacy = appContext.getSharedPreferences(LEGACY_FILE, Context.MODE_PRIVATE)
        val raw = legacy.getString(KEY_STATE, null) ?: return
        if (prefs.getString(KEY_STATE).isBlank()) {
            prefs.setString(KEY_STATE, raw)
        }
        legacy.edit().clear().apply()
    }

    private fun read(): WalletState {
        val raw = prefs.getString(KEY_STATE).takeIf { it.isNotBlank() }
        val state = raw?.let {
            runCatching { json.decodeFromString<WalletState>(it) }.getOrElse { WalletState() }
        } ?: WalletState()
        val monthlyLimit = state.settings.monthlyLimitMinor.coerceIn(5_000L, 20_000L)
        val migratedSettings = state.settings.copy(
            monthlyLimitMinor = monthlyLimit,
            perPurchaseLimitMinor = if (
                state.settings.monthlyLimitMinor == 25_000L &&
                state.settings.perPurchaseLimitMinor == 15_000L
            ) {
                1_000L
            } else {
                state.settings.perPurchaseLimitMinor.coerceIn(
                    100L,
                    minOf(1_000L, monthlyLimit),
                )
            },
        )
        val biometrics = if (!state.settings.biometricsConfigured) {
            runCatching {
                val result = BiometricManager.from(appContext).canAuthenticate(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.BIOMETRIC_WEAK,
                )
                migratedSettings.copy(requireBiometrics = result == BiometricManager.BIOMETRIC_SUCCESS)
            }.getOrDefault(migratedSettings)
        } else {
            migratedSettings
        }
        val month = YearMonth.now().toString()
        val normalizedSpend = if (state.spendMonthKey == month || state.spendMonthKey.isBlank()) {
            state.copy(settings = biometrics, spendMonthKey = month)
        } else {
            state.copy(settings = biometrics, spentThisMonthMinor = 0L, spendMonthKey = month)
        }
        return if (state.x402.monthKey == month || state.x402.monthKey.isBlank()) {
            normalizedSpend.copy(x402 = state.x402.copy(monthKey = month))
        } else {
            normalizedSpend.copy(
                x402 = state.x402.copy(spentThisMonthAtomic = 0L, monthKey = month),
            )
        }
    }

    private companion object {
        const val KEY_STATE = "wallet_state"
        const val LEGACY_FILE = "wallet_prefs"
        const val MAX_PAYMENT_HISTORY = 25
        const val MAX_X402_HISTORY = 25
    }
}
