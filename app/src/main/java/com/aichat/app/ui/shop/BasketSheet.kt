package com.aichat.app.ui.shop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aichat.app.data.shop.formatMoney
import com.aichat.app.data.shop.isAgeRestricted
import com.aichat.app.ui.components.AppBottomSheet
import com.aichat.app.ui.theme.SuccessGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BasketSheet(
    state: ShopUiState,
    onDismiss: () -> Unit,
    onQuantity: (String, Int) -> Unit,
    onClearBasket: () -> Unit,
    onAgeConfirmed: (Boolean) -> Unit,
    onPay: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val busy = state.payment is PaymentUiState.Creating || state.payment is PaymentUiState.Ready
    val failed = state.payment as? PaymentUiState.Failed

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
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Your basket",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "${state.itemCount} ${if (state.itemCount == 1) "item" else "items"} · " +
                            state.merchant.name.ifBlank { "Merchant" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onClearBasket, enabled = !busy) { Text("Clear") }
            }

            Spacer(Modifier.height(8.dp))

            state.basketLines.forEachIndexed { index, line ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                line.product.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (line.product.isAgeRestricted) {
                                Spacer(Modifier.width(7.dp))
                                AgeBadge()
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "${formatMoney(line.product.price)} each",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        QuantityStepper(
                            quantity = line.quantity,
                            max = minOf(line.product.stock, 99),
                            onMinus = { onQuantity(line.product.id, line.quantity - 1) },
                            onPlus = { onQuantity(line.product.id, line.quantity + 1) },
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            formatMoney(line.lineTotal),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                if (index < state.basketLines.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHigh)
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Total",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    formatMoney(state.estimatedTotal),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "The backend re-prices this basket from the live shelf before payment.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (state.restrictedItemCount > 0) {
                Spacer(Modifier.height(14.dp))
                AgeConfirmation(
                    confirmed = state.ageConfirmed,
                    restrictedCount = state.restrictedItemCount,
                    onConfirmed = onAgeConfirmed,
                )
            }

            if (failed != null) {
                Spacer(Modifier.height(12.dp))
                PaymentFailure(message = failed.message)
            }

            if (state.restrictedItemCount > 0 && !state.ageConfirmed) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Confirm you're 18 or over to enable payment.",
                    style = MaterialTheme.typography.labelMedium,
                    color = AgeAmber,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(16.dp))

            Button(
                onClick = onPay,
                enabled = state.canPay,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(9.dp))
                    Text(if (state.payment is PaymentUiState.Creating) "Starting Stripe…" else "Confirming payment…")
                } else {
                    Text("Continue to payment")
                }
            }

        }
    }
}

@Composable
private fun AgeConfirmation(
    confirmed: Boolean,
    restrictedCount: Int,
    onConfirmed: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable { onConfirmed(!confirmed) }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = confirmed, onCheckedChange = onConfirmed)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "I'm 18 or over",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                "$restrictedCount restricted ${if (restrictedCount == 1) "line" else "lines"} in this basket. " +
                    "Self-declared for this test shop  -  the Stripe backend re-checks it.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PaymentFailure(message: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            "Payment could not start",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.error,
        )
        Text(
            message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun QuantityStepper(
    quantity: Int,
    max: Int,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(11.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onMinus, enabled = quantity > 0, modifier = Modifier.size(30.dp)) {
            Icon(
                Icons.Rounded.Remove,
                contentDescription = "Remove one",
                modifier = Modifier.size(15.dp),
            )
        }
        Text(
            "$quantity",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(22.dp),
        )
        IconButton(onClick = onPlus, enabled = quantity < max, modifier = Modifier.size(30.dp)) {
            Icon(
                Icons.Rounded.Add,
                contentDescription = "Add one",
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

/**
 * Receipt shown after PaymentSheet reports a completed test payment. The basket
 * is already cleared by the view model.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentReceiptSheet(paid: PaymentUiState.Paid, onDismiss: () -> Unit) {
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
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(SuccessGreen.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = SuccessGreen,
                    modifier = Modifier.size(30.dp),
                )
            }

            Spacer(Modifier.height(12.dp))

            Text(
                "Test payment complete",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                formatMoney(paid.amount, paid.currency),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                "${paid.currency.uppercase()} · PaymentIntent ${paid.paymentIntentId}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Text(
                "Checkout intent ${paid.checkoutIntent.id}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 2.dp),
            )

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHigh)
            Spacer(Modifier.height(14.dp))

            Text(
                "Stripe confirmed a test PaymentIntent. The basket is cleared. " +
                    "No real money moved and no order was placed with the shop. " +
                    "The full receipt is saved in Wallet → Recent activity.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(18.dp))

            Button(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Text("Done", color = MaterialTheme.colorScheme.onPrimary)
            }
        }
    }
}
