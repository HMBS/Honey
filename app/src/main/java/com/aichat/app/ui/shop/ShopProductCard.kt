package com.aichat.app.ui.shop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import com.aichat.app.data.shop.ShopProduct
import com.aichat.app.data.shop.isAgeRestricted
import com.aichat.app.data.shop.moneyLabel

internal val AgeAmber = Color(0xFFE8833A)

/**
 * A rich product card inside an assistant answer: shelf image, category,
 * description, price, stock state and a one-tap add. The border and ×N badge
 * show how many are already in the basket.
 */
@Composable
internal fun ShopProductCard(
    product: ShopProduct,
    quantity: Int,
    imageLoader: ImageLoader,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val inBasket = quantity > 0
    val available = product.inStock && product.stock > 0
    val shape = RoundedCornerShape(18.dp)

    Column(
        modifier = modifier
            .width(224.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(
                width = 1.dp,
                color = if (inBasket) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = shape,
            ),
    ) {
        Box {
            ShopImage(
                url = product.image,
                contentDescription = product.name,
                imageLoader = imageLoader,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(118.dp),
            )
            if (product.isAgeRestricted) {
                AgeBadge(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                )
            }
            if (inBasket) {
                Text(
                    "×$quantity",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }

        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                product.category.replaceFirstChar { it.uppercase() }.ifBlank { "Shelf" },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                product.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (product.description.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    product.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        product.moneyLabel(),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (inBasket) {
                        Text(
                            "×$quantity in basket",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else if (!available) {
                        Text(
                            "Sold out",
                            style = MaterialTheme.typography.labelSmall,
                            color = AgeAmber,
                        )
                    }
                }
                Button(
                    onClick = onAdd,
                    enabled = available,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    Text("Add", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
internal fun AgeBadge(label: String = "18+", modifier: Modifier = Modifier) {
    Text(
        label,
        style = MaterialTheme.typography.labelSmall,
        color = AgeAmber,
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
            .border(1.dp, AgeAmber.copy(alpha = 0.55f), RoundedCornerShape(7.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}
