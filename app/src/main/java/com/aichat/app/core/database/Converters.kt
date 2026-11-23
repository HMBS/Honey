package com.aichat.app.core.database

import androidx.room.TypeConverter
import com.aichat.app.data.shop.ShopProduct
import com.aichat.app.domain.model.ChatAttachment
import com.aichat.app.domain.model.MessageRole
import com.aichat.app.domain.model.ProviderType
import com.aichat.app.domain.model.X402Charge
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class Converters {
    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun roleToString(role: MessageRole): String = role.name

    @TypeConverter
    fun stringToRole(value: String): MessageRole =
        runCatching { MessageRole.valueOf(value) }.getOrDefault(MessageRole.ASSISTANT)

    @TypeConverter
    fun providerToString(provider: ProviderType?): String? = provider?.name

    @TypeConverter
    fun stringToProvider(value: String?): ProviderType? =
        value?.let { runCatching { ProviderType.valueOf(it) }.getOrNull() }

    @TypeConverter
    fun attachmentToString(value: ChatAttachment?): String? =
        value?.let { json.encodeToString(it) }

    @TypeConverter
    fun stringToAttachment(value: String?): ChatAttachment? =
        value?.let { runCatching { json.decodeFromString<ChatAttachment>(it) }.getOrNull() }

    @TypeConverter
    fun shopProductsToString(value: List<ShopProduct>): String = json.encodeToString(value)

    @TypeConverter
    fun stringToShopProducts(value: String?): List<ShopProduct> =
        value?.let {
            runCatching { json.decodeFromString<List<ShopProduct>>(it) }.getOrDefault(emptyList())
        } ?: emptyList()

    @TypeConverter
    fun x402ChargeToString(value: X402Charge?): String? =
        value?.let { json.encodeToString(it) }

    @TypeConverter
    fun stringToX402Charge(value: String?): X402Charge? =
        value?.let { runCatching { json.decodeFromString<X402Charge>(it) }.getOrNull() }

    @TypeConverter
    fun stringListToString(value: List<String>): String = json.encodeToString(value)

    @TypeConverter
    fun stringToStringList(value: String?): List<String> =
        value?.let {
            runCatching { json.decodeFromString<List<String>>(it) }.getOrDefault(emptyList())
        } ?: emptyList()
}
