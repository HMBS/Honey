package com.aichat.app.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aichat.app.domain.model.X402Charge
import com.aichat.app.domain.model.X402_CHARGE_FAILED
import com.aichat.app.domain.model.X402_CHARGE_PAID
import com.aichat.app.domain.model.formatUsd
import com.aichat.app.ui.theme.BrandYellow
import com.aichat.app.ui.theme.ErrorRed
import com.aichat.app.ui.theme.OnBrandYellow
import com.aichat.app.ui.theme.SuccessGreen
import com.aichat.app.ui.wallet.truncateAddress

@Composable
fun X402MessageCard(
    charge: X402Charge,
    onApprove: () -> Unit,
    onRaiseCap: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (charge.status) {
        X402_CHARGE_PAID -> X402Receipt(charge, modifier)
        X402_CHARGE_FAILED -> X402Failure(charge, onRetry, modifier)
        else -> X402Consent(charge, onApprove, onRaiseCap, modifier)
    }
}

@Composable
private fun X402Receipt(charge: X402Charge, modifier: Modifier) {
    val receipt = charge.receipt
    val uriHandler = LocalUriHandler.current
    val tx = receipt?.txHash.orEmpty()
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(SuccessGreen),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                buildString {
                    append(formatUsd(charge.amountAtomic))
                    append(" paid · ")
                    append(receipt?.merchant ?: charge.merchant)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                if (receipt?.auto ?: charge.autoApprove) "auto" else "approved",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        if (tx.isNotBlank()) {
            Text(
                "View transaction",
                style = MaterialTheme.typography.labelSmall,
                color = BrandYellow,
                modifier = Modifier
                    .padding(start = 6.dp, top = 4.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable {
                        val base = if (charge.network == "eip155:8453") {
                            "https://basescan.org/tx/"
                        } else {
                            "https://sepolia.basescan.org/tx/"
                        }
                        uriHandler.openUri(base + tx.removePrefix("0x").let { "0x$it" })
                    }
                    .padding(horizontal = 6.dp, vertical = 3.dp),
            )
        }
    }
}

@Composable
private fun X402Consent(
    charge: X402Charge,
    onApprove: () -> Unit,
    onRaiseCap: () -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.AccountBalanceWallet,
                contentDescription = null,
                tint = BrandYellow,
                modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                "PAYMENT REQUIRED · X402",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            formatUsd(charge.amountAtomic),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            charge.resourceDescription.ifBlank { "Premium API request" },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            "to ${truncateAddress(charge.payee)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = FontFamily.Monospace,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (charge.overCap) {
                "Above your per-task cap. USDC on Base, settles now, no card involved."
            } else {
                "Automatic approval is off for this amount. USDC on Base, settles now."
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 9.dp, vertical = 8.dp),
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onApprove,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BrandYellow,
                    contentColor = OnBrandYellow,
                ),
                modifier = Modifier.weight(1f),
            ) {
                Text("Approve once", style = MaterialTheme.typography.labelMedium)
            }
            OutlinedButton(
                onClick = onRaiseCap,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text("Raise cap", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun X402Failure(charge: X402Charge, onRetry: () -> Unit, modifier: Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = ErrorRed,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(7.dp))
            Text(
                "PAYMENT FAILED · X402",
                style = MaterialTheme.typography.labelSmall,
                color = ErrorRed,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            charge.error ?: "The payment could not be settled.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onRetry,
            shape = RoundedCornerShape(10.dp),
        ) {
            Text("Retry payment", style = MaterialTheme.typography.labelMedium)
        }
    }
}
