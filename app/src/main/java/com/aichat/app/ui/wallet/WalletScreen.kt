package com.aichat.app.ui.wallet

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aichat.app.data.shop.formatMoney
import com.aichat.app.domain.model.BankConnection
import com.aichat.app.domain.model.WALLET_AUTH_BIOMETRIC_STRONG
import com.aichat.app.domain.model.WALLET_AUTH_NONE
import com.aichat.app.domain.model.WalletCard
import com.aichat.app.domain.model.WalletCheckoutIntent
import com.aichat.app.domain.model.WalletLineItem
import com.aichat.app.domain.model.WalletPayment
import com.aichat.app.domain.model.WalletPaymentIntent
import com.aichat.app.domain.model.WalletState
import com.aichat.app.domain.model.X402Payment
import com.aichat.app.ui.components.AppBottomSheet
import com.aichat.app.ui.components.AppTextField
import com.aichat.app.ui.components.IconTile
import com.aichat.app.ui.theme.SuccessGreen
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private enum class WalletSheet { ADD_CARD, CONNECT_BANK, LIMITS, X402 }

private val openBankChoices = listOf(
    "AIB",
    "Bank of Ireland",
    "Revolut",
    "N26",
    "Monzo",
    "Other",
)

@Composable
fun WalletScreen(
    state: WalletState,
    onAddCard: (String, String, String, String) -> Unit,
    onRemoveCard: (String) -> Unit,
    onMakeDefaultCard: (String) -> Unit,
    onConnectBank: (String) -> Unit,
    onDisconnectBank: () -> Unit,
    onUpdateLimits: (Long, Long) -> Unit,
    onFreezeWallet: (Boolean) -> Unit,
    onSetX402Enabled: (Boolean) -> Unit,
    onSetX402AutoApprove: (Boolean) -> Unit,
    onRevokeX402: suspend () -> Unit,
    modifier: Modifier = Modifier,
) {
    var sheet by remember { mutableStateOf<WalletSheet?>(null) }
    var selectedPaymentId by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(4.dp))
        Text(
            "Wallet",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            "Payment methods, open banking and spending guardrails.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.height(18.dp))

        WalletSummary(state = state)
        Spacer(Modifier.height(24.dp))

        WalletSectionLabel("Payment methods (coming soon)")
        WalletPanel {
            if (state.cards.isNotEmpty()) {
                state.cards.forEach { card ->
                    WalletCardRow(
                        card = card,
                        onMakeDefault = { onMakeDefaultCard(card.id) },
                        onRemove = { onRemoveCard(card.id) },
                        enabled = false,
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            WalletActionRow(
                icon = Icons.Rounded.Add,
                title = "Add a card",
                subtitle = "Add a credit or debit card",
                onClick = { sheet = WalletSheet.ADD_CARD },
                enabled = false,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val bank = state.bank
            if (bank == null) {
                WalletActionRow(
                    icon = Icons.Rounded.AccountBalance,
                    title = "Connect a bank account",
                    subtitle = "Pay using your bank account",
                    onClick = { sheet = WalletSheet.CONNECT_BANK },
                    enabled = false,
                )
            } else {
                BankConnectionRow(
                    bank = bank,
                    onDisconnect = onDisconnectBank,
                    enabled = false,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            WalletActionRow(
                icon = Icons.Rounded.Payments,
                title = "X402",
                subtitle = if (state.x402.enabled && state.x402.signer.isNotBlank()) {
                    "USDC on Base · ${com.aichat.app.domain.model.formatUsd(state.x402.perTaskAtomic)} per task"
                } else {
                    "Let Honey pay for API calls and micro transactions"
                },
                onClick = { sheet = WalletSheet.X402 },
                enabled = false,
            )
        }
        Spacer(Modifier.height(24.dp))

        WalletSectionLabel("Spending limits (coming soon)")
        WalletPanel {
            WalletActionRow(
                icon = Icons.Rounded.Speed,
                title = "Monthly limit",
                subtitle = formatMoney(state.settings.monthlyLimitMinor),
                onClick = { sheet = WalletSheet.LIMITS },
                enabled = false,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            WalletActionRow(
                icon = Icons.Rounded.Payments,
                title = "Per-purchase limit",
                subtitle = formatMoney(state.settings.perPurchaseLimitMinor),
                onClick = { sheet = WalletSheet.LIMITS },
                enabled = false,
            )
        }
        Spacer(Modifier.height(24.dp))

        WalletSectionLabel("Security (coming soon)")
        WalletPanel {
            EmptyWalletRow(
                icon = Icons.Rounded.Fingerprint,
                title = "Biometric payments",
                subtitle = if (state.settings.requireBiometrics) {
                    "Enabled · manage in Settings → Security"
                } else {
                    "Off · manage in Settings → Security"
                },
                enabled = false,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            WalletToggleRow(
                icon = Icons.Rounded.Lock,
                title = "Freeze wallet",
                subtitle = "Block new wallet payments.",
                checked = state.settings.frozen,
                onCheckedChange = onFreezeWallet,
                destructive = true,
                enabled = false,
            )
        }
        Spacer(Modifier.height(24.dp))

        WalletSectionLabel("Recent activity")
        WalletPanel {
            val activity = buildList<Any> {
                addAll(state.x402Payments)
                addAll(state.payments)
            }.sortedByDescending {
                when (it) {
                    is X402Payment -> it.settledAt
                    is WalletPayment -> it.recordedAt
                    else -> 0L
                }
            }
            if (activity.isEmpty()) {
                EmptyWalletRow(
                    icon = Icons.Rounded.History,
                    title = "No wallet activity yet",
                    subtitle = "Completed payments appear here.",
                )
            } else {
                activity.forEachIndexed { index, item ->
                    when (item) {
                        is X402Payment -> X402ActivityRow(item)
                        is WalletPayment -> PaymentActivityRow(
                            payment = item,
                            onClick = { selectedPaymentId = item.id },
                        )
                    }
                    if (index < activity.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }

        Spacer(Modifier.height(28.dp))
    }

    state.payments.firstOrNull { it.id == selectedPaymentId }?.let { payment ->
        PaymentDetailsSheet(
            payment = payment,
            onDismiss = { selectedPaymentId = null },
        )
    }

    when (sheet) {
        WalletSheet.ADD_CARD -> AddCardSheet(
            onAdd = { brand, last4, expiry, cardholder ->
                onAddCard(brand, last4, expiry, cardholder)
            },
            onDismiss = { sheet = null },
        )

        WalletSheet.CONNECT_BANK -> ConnectBankSheet(
            onConnect = onConnectBank,
            onDismiss = { sheet = null },
        )

        WalletSheet.LIMITS -> LimitsSheet(
            state = state,
            onSave = { monthly, perPurchase ->
                onUpdateLimits(monthly, perPurchase)
            },
            onDismiss = { sheet = null },
        )

        WalletSheet.X402 -> X402Sheet(
            allowance = state.x402,
            payments = state.x402Payments,
            onDismiss = { sheet = null },
            onEnable = { onSetX402Enabled(true) },
            onAutoApproveChanged = onSetX402AutoApprove,
            onRevoke = {
                scope.launch {
                    onRevokeX402()
                    sheet = null
                }
            },
        )

        null -> Unit
    }
}

@Composable
private fun WalletSummary(state: WalletState) {
    val limit = state.settings.monthlyLimitMinor
    val used = state.spentThisMonthMinor
    val progress = if (limit > 0) (used.toFloat() / limit).coerceIn(0f, 1f) else 0f
    val frozen = state.settings.frozen

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(
                icon = Icons.Rounded.AccountBalanceWallet,
                size = 40.dp,
                iconSize = 19.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Spent this month",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    formatMoney(used),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (frozen) {
                Text(
                    "Frozen",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f))
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .height(6.dp)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${formatMoney(used)} used",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            Text(
                "${formatMoney(limit)} limit",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WalletSectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(start = 4.dp, bottom = 10.dp),
    )
}

@Composable
private fun WalletPanel(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 14.dp),
        content = content,
    )
}

@Composable
private fun WalletCardRow(
    card: WalletCard,
    onMakeDefault: () -> Unit,
    onRemove: () -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon = Icons.Rounded.CreditCard, size = 34.dp, iconSize = 16.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "${card.brand} •••• ${card.last4}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                "${card.cardholder} · expires ${card.expiry}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (card.isDefault) {
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = "Default card",
                tint = SuccessGreen,
                modifier = Modifier.size(19.dp),
            )
        } else {
            IconButton(onClick = onMakeDefault, enabled = enabled) {
                Icon(
                    Icons.Rounded.StarOutline,
                    contentDescription = "Make ${card.brand} ending ${card.last4} the default card",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
        IconButton(onClick = onRemove, enabled = enabled) {
            Icon(
                Icons.Rounded.DeleteOutline,
                contentDescription = "Remove ${card.brand} ending ${card.last4}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
private fun BankConnectionRow(
    bank: BankConnection,
    onDisconnect: () -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon = Icons.Rounded.AccountBalance, size = 34.dp, iconSize = 16.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                bank.bankName,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                "Open Banking · ${bank.accountMask}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.Rounded.CheckCircle,
            contentDescription = "Connected",
            tint = SuccessGreen,
            modifier = Modifier.size(18.dp),
        )
        TextButton(onClick = onDisconnect, enabled = enabled) {
            Text("Disconnect")
        }
    }
}

@Composable
private fun WalletActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon = icon, size = 34.dp, iconSize = 16.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun EmptyWalletRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon = icon, size = 34.dp, iconSize = 16.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WalletToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    destructive: Boolean = false,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon = icon, size = 34.dp, iconSize = 16.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = if (destructive && checked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun PaymentActivityRow(
    payment: WalletPayment,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon = Icons.AutoMirrored.Rounded.ReceiptLong, size = 34.dp, iconSize = 16.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                payment.checkoutIntent.merchantName,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    formatLedgerTime(payment.paymentIntent.createdAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    " · ",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    paymentStatusLabel(payment.status),
                    style = MaterialTheme.typography.bodySmall,
                    color = paymentStatusColor(payment.status),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                formatMoney(payment.amountMinor, payment.currency),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PaymentDetailsSheet(
    payment: WalletPayment,
    onDismiss: () -> Unit,
) {
    val checkout = payment.checkoutIntent
    val intent = payment.paymentIntent
    val uriHandler = LocalUriHandler.current
    val statusColor = paymentStatusColor(payment.status)

    WalletSheetScaffold(
        title = "Transaction details",
        subtitle = checkout.merchantName,
        onDismiss = onDismiss,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(SuccessGreen.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = SuccessGreen,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    formatMoney(payment.amountMinor, payment.currency),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "${paymentStatusLabel(payment.status)} · ${formatLedgerTime(intent.createdAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = statusColor,
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        if (checkout.lineItems.isNotEmpty()) {
            PaymentDetailSection("Items") {
                checkout.lineItems.forEachIndexed { index, line ->
                    PaymentLineItemRow(line, checkout.currency)
                    if (index < checkout.lineItems.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        PaymentDetailSection("Checkout intent") {
            PaymentDetailRow("Intent ID", checkout.id, mono = true)
            PaymentDetailRow("Created", formatLedgerTime(checkout.createdAt))
            PaymentDetailRow("Merchant", checkout.merchantName)
            PaymentDetailRow("Amount", formatMoney(checkout.amountMinor, checkout.currency))
            PaymentDetailRow("Age verified", if (checkout.ageVerified) "Yes · 18+ asserted" else "No")
            PaymentDetailRow("Authorization", authorizationLabel(checkout.authMethod))
            PaymentDetailRow(
                "Consent",
                if (checkout.consentVerified) "Verified" else "Not signed",
                valueColor = if (checkout.consentVerified) {
                    SuccessGreen
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }

        if (checkout.consentJti != null ||
            checkout.checkoutHash != null ||
            checkout.consentHash != null ||
            checkout.consentKeyFingerprint != null
        ) {
            Spacer(Modifier.height(14.dp))
            PaymentDetailSection("Consent receipt") {
                checkout.consentJti?.let {
                    PaymentDetailRow("One-time nonce", it, mono = true)
                }
                checkout.checkoutHash?.let {
                    PaymentDetailRow("Checkout hash", it, mono = true)
                }
                checkout.consentHash?.let {
                    PaymentDetailRow("Signed bytes hash", it, mono = true)
                }
                checkout.consentKeyFingerprint?.let {
                    PaymentDetailRow("Device key", it, mono = true)
                }
                PaymentDetailRow(
                    "Signature",
                    if (checkout.consentVerified) "ES256 verified" else "Not verified",
                    valueColor = if (checkout.consentVerified) {
                        SuccessGreen
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        PaymentDetailSection("Payment intent") {
            PaymentDetailRow("Intent ID", intent.id, mono = true)
            PaymentDetailRow("Status", paymentStatusLabel(intent.status), valueColor = statusColor)
            PaymentDetailRow("Amount", formatMoney(intent.amountMinor, intent.currency))
            PaymentDetailRow(
                "Amount received",
                if (intent.amountReceivedMinor > 0) {
                    formatMoney(intent.amountReceivedMinor, intent.currency)
                } else {
                    "Not reported"
                },
            )
            PaymentDetailRow("Created", formatLedgerTime(intent.createdAt))
            PaymentDetailRow("Payment method", cardLabel(intent))
            if (intent.paymentMethodTypes.isNotEmpty()) {
                PaymentDetailRow(
                    "Method types",
                    intent.paymentMethodTypes.joinToString(", ") { it.uppercase(Locale.ROOT) },
                )
            }
            if (intent.description.isNotBlank()) {
                PaymentDetailRow("Description", intent.description)
            }
            PaymentDetailRow("Mode", if (intent.liveMode) "Live" else "Stripe test")
        }

        intent.receiptUrl?.let { receiptUrl ->
            Spacer(Modifier.height(4.dp))
            TextButton(
                onClick = { runCatching { uriHandler.openUri(receiptUrl) } },
                modifier = Modifier.padding(start = 4.dp),
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Open Stripe receipt")
            }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            "Stored on this device. Stripe test mode: no real money moved and no order " +
                "was placed with the shop.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun PaymentDetailSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        content = content,
    )
}

@Composable
private fun PaymentDetailRow(
    label: String,
    value: String,
    mono: Boolean = false,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(104.dp),
        )
        Spacer(Modifier.width(10.dp))
        SelectionContainer(modifier = Modifier.weight(1f)) {
            Text(
                value,
                style = if (mono) {
                    MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace)
                } else {
                    MaterialTheme.typography.bodySmall
                },
                color = valueColor,
            )
        }
    }
}

@Composable
private fun PaymentLineItemRow(line: WalletLineItem, currency: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "${line.name} × ${line.quantity}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                "${formatMoney(line.unitPriceMinor, currency)} each",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            formatMoney(line.lineTotalMinor, currency),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private val ledgerTimeFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm", Locale.getDefault())

private fun formatLedgerTime(epochSeconds: Long): String {
    if (epochSeconds <= 0) return "Just now"
    return ledgerTimeFormatter.format(
        Instant.ofEpochSecond(epochSeconds).atZone(ZoneId.systemDefault()),
    )
}

private fun paymentStatusLabel(status: String): String =
    when (status.lowercase(Locale.ROOT)) {
        "succeeded" -> "Succeeded"
        "processing" -> "Processing"
        "requires_capture" -> "Authorized"
        "requires_payment_method", "requires_confirmation", "requires_action" -> "Incomplete"
        "canceled", "cancelled" -> "Cancelled"
        else -> status.replace('_', ' ')
            .lowercase(Locale.ROOT)
            .replaceFirstChar { it.uppercase() }
    }

@Composable
private fun paymentStatusColor(status: String): Color =
    when (status.lowercase(Locale.ROOT)) {
        "succeeded" -> SuccessGreen
        "processing", "requires_capture" -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.error
    }

private fun authorizationLabel(method: String): String =
    when (method) {
        WALLET_AUTH_BIOMETRIC_STRONG -> "Biometric · strong"
        WALLET_AUTH_NONE -> "None · biometrics off"
        else -> method.replace('_', ' ')
            .lowercase(Locale.ROOT)
            .replaceFirstChar { it.uppercase() }
    }

private fun cardLabel(intent: WalletPaymentIntent): String {
    val brand = intent.cardBrand
        ?.takeIf { it.isNotBlank() }
        ?.lowercase(Locale.ROOT)
        ?.replaceFirstChar { it.uppercase() }
    val last4 = intent.cardLast4?.takeIf { it.isNotBlank() }
    if (brand != null && last4 != null) return "$brand •••• $last4"
    if (last4 != null) return "Card •••• $last4"
    if (intent.paymentMethodTypes.isNotEmpty()) {
        return intent.paymentMethodTypes.joinToString(", ") { type ->
            type.replace('_', ' ')
                .lowercase(Locale.ROOT)
                .replaceFirstChar { it.uppercase() }
        }
    }
    return "Not reported"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddCardSheet(
    onAdd: (String, String, String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var cardholder by remember { mutableStateOf("") }
    var cardNumber by remember { mutableStateOf("") }
    var expiry by remember { mutableStateOf("") }
    var cvc by remember { mutableStateOf("") }

    val digits = cardNumber.filter(Char::isDigit)
    val brand = cardBrand(digits)
    val canAdd = cardholder.isNotBlank() &&
        digits.length in 13..19 &&
        expiryValid(expiry) &&
        cvc.length in 3..4

    WalletSheetScaffold(
        title = "Add a card",
        subtitle = "Test mode · the full number and CVC never leave this sheet",
        onDismiss = onDismiss,
    ) {
        AppTextField(
            value = cardholder,
            onValueChange = { cardholder = it.uppercase().take(40) },
            label = "Name on card",
            placeholder = "ALEX MURPHY",
            keyboardOptions = KeyboardOptions(
                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Characters,
                imeAction = ImeAction.Next,
            ),
        )
        Spacer(Modifier.height(14.dp))
        AppTextField(
            value = cardNumber,
            onValueChange = { cardNumber = formatCardNumber(it) },
            label = "Card number",
            placeholder = "4242 4242 4242 4242",
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Next,
            ),
            trailingIcon = {
                Text(
                    brand,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 14.dp),
                )
            },
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppTextField(
                value = expiry,
                onValueChange = { expiry = formatExpiry(it) },
                label = "Expiry",
                placeholder = "MM/YY",
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next,
                ),
            )
            AppTextField(
                value = cvc,
                onValueChange = { cvc = it.filter(Char::isDigit).take(4) },
                label = "CVC",
                placeholder = "123",
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.NumberPassword,
                    imeAction = ImeAction.Done,
                ),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Use any test number, e.g. 4242 4242 4242 4242. Only the brand, last four and expiry are saved.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = {
                onAdd(brand, digits.takeLast(4), expiry, cardholder.trim().uppercase())
                onDismiss()
            },
            enabled = canAdd,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Text("Add card")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConnectBankSheet(
    onConnect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedBank by remember { mutableStateOf(openBankChoices.first()) }

    WalletSheetScaffold(
        title = "Connect a bank",
        subtitle = "Open Banking sandbox · review a simulated consent flow",
        onDismiss = onDismiss,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.AccountBalance,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(7.dp))
            Text(
                "OPEN BANKING SANDBOX",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 1.sp,
            )
        }
        Spacer(Modifier.height(14.dp))
        openBankChoices.forEach { bank ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { selectedBank = bank }
                    .padding(horizontal = 4.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.AccountBalance,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    bank,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                RadioButton(
                    selected = selectedBank == bank,
                    onClick = { selectedBank = bank },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "In a production build you would be redirected to the bank's OAuth consent screen. " +
                "This POC simulates the connection and stores only a masked account reference.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = {
                onConnect(selectedBank)
                onDismiss()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Text("Connect account")
        }
    }
}

@Composable
private fun LimitSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
) {
    val dotColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            val radius = 1.5.dp.toPx()
            val gap = 8.dp.toPx()
            var x = radius
            while (x <= size.width - radius) {
                drawCircle(
                    color = dotColor,
                    radius = radius,
                    center = Offset(x, size.height / 2f),
                )
                x += gap
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                inactiveTrackColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LimitsSheet(
    state: WalletState,
    onSave: (Long, Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var monthly by remember(state.settings.monthlyLimitMinor) {
        mutableStateOf(state.settings.monthlyLimitMinor)
    }
    var perPurchase by remember(state.settings.perPurchaseLimitMinor) {
        mutableStateOf(state.settings.perPurchaseLimitMinor.coerceIn(100L, 1_000L))
    }

    WalletSheetScaffold(
        title = "Spending limits",
        subtitle = "Guardrails for the demo wallet",
        onDismiss = onDismiss,
    ) {
        Text(
            "Monthly limit",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            formatMoney(monthly),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        LimitSlider(
            value = monthly.toFloat(),
            onValueChange = {
                monthly = ((it / 1_000f).roundToInt() * 1_000L)
                    .coerceIn(5_000L, 20_000L)
                if (perPurchase > monthly) perPurchase = monthly
            },
            valueRange = 5_000f..20_000f,
        )
        Text(
            "Per-purchase limit",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            formatMoney(perPurchase),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        LimitSlider(
            value = perPurchase.toFloat(),
            onValueChange = {
                perPurchase = ((it / 100f).roundToInt() * 100L)
                    .coerceIn(100L, minOf(1_000L, monthly))
            },
            valueRange = 100f..1_000f,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Limits apply to this demo wallet only. The merchant checkout still validates the basket.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = {
                onSave(monthly, perPurchase)
                onDismiss()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Text("Save limits")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WalletSheetScaffold(
    title: String,
    subtitle: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    AppBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 3.dp),
            )
            Spacer(Modifier.height(20.dp))
            content()
        }
    }
}

private fun cardBrand(digits: String): String {
    val prefix = digits.take(2).toIntOrNull()
    return when {
        digits.startsWith("4") -> "Visa"
        digits.startsWith("34") || digits.startsWith("37") -> "Amex"
        prefix != null && prefix in 51..55 -> "Mastercard"
        prefix != null && prefix in 22..27 -> "Mastercard"
        digits.startsWith("6") -> "Discover"
        else -> "Card"
    }
}

private fun formatCardNumber(raw: String): String =
    raw.filter(Char::isDigit)
        .take(19)
        .chunked(4)
        .joinToString(" ")

private fun formatExpiry(raw: String): String {
    val digits = raw.filter(Char::isDigit).take(4)
    return when {
        digits.length <= 2 -> digits
        else -> "${digits.take(2)}/${digits.drop(2)}"
    }
}

private fun expiryValid(raw: String): Boolean {
    if (!Regex("""^(0[1-9]|1[0-2])/\d{2}$""").matches(raw)) return false
    val month = raw.substring(0, 2).toInt()
    val year = 2000 + raw.substring(3, 5).toInt()
    return !YearMonth.of(year, month).isBefore(YearMonth.now())
}
