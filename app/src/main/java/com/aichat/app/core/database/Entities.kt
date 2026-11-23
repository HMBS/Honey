package com.aichat.app.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.aichat.app.data.shop.ShopProduct
import com.aichat.app.domain.model.ChatAttachment

@Entity(tableName = "threads")
data class ThreadEntity(
    @PrimaryKey val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val systemPrompt: String,
    val temperature: Double,
    val maxTokens: Int,
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ThreadEntity::class,
            parentColumns = ["id"],
            childColumns = ["threadId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("threadId"), Index("createdAt")],
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val threadId: String,
    val role: String,
    val content: String,
    val reasoning: String,
    val createdAt: Long,
    val provider: String?,
    val model: String?,
    val isError: Boolean,
    val attachment: ChatAttachment? = null,
    @ColumnInfo(defaultValue = "'[]'")
    val shopProducts: List<ShopProduct> = emptyList(),
    @ColumnInfo(defaultValue = "'[]'")
    val shopAddProductIds: List<String> = emptyList(),
    @ColumnInfo(defaultValue = "0")
    val shopOpenBasket: Boolean = false,
    val x402Charge: com.aichat.app.domain.model.X402Charge? = null,
)
