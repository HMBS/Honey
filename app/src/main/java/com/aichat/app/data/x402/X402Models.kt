package com.aichat.app.data.x402

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class X402Resource(
    val url: String,
    val description: String = "",
    val mimeType: String = "application/json",
)

@Serializable
data class X402Requirement(
    val scheme: String,
    val network: String,
    val amount: String,
    val asset: String,
    val payTo: String,
    val maxTimeoutSeconds: Int = 600,
    val extra: JsonObject = JsonObject(emptyMap()),
)

@Serializable
data class X402ChallengePayload(
    val x402Version: Int,
    val error: String = "",
    val resource: X402Resource,
    val accepts: List<X402Requirement>,
)

data class X402Challenge(
    val payload: X402ChallengePayload,
    val resourceJson: JsonObject,
    val acceptedJson: List<JsonObject>,
) {
    fun requirementsFor(network: String, asset: String): List<Pair<X402Requirement, JsonObject>> =
        payload.accepts.mapIndexedNotNull { index, requirement ->
            if (requirement.scheme == "exact" &&
                requirement.network.equals(network, ignoreCase = true) &&
                requirement.asset.equals(asset, ignoreCase = true)
            ) {
                requirement to acceptedJson[index]
            } else {
                null
            }
        }
}

@Serializable
data class X402Settlement(
    val success: Boolean = false,
    val errorReason: String? = null,
    val errorMessage: String? = null,
    val transaction: String = "",
    val network: String = "",
    val payer: String = "",
    val amount: String? = null,
)

sealed interface X402Result {
    data class ChallengeReady(
        val challenge: X402Challenge,
        val requirement: X402Requirement,
        val acceptedJson: JsonObject,
    ) : X402Result

    data class Paid(
        val body: String,
        val settlement: X402Settlement,
        val authorization: X402Authorization,
        val signer: String,
        val requirement: X402Requirement,
        val acceptedJson: JsonObject,
        val resource: X402Resource,
    ) : X402Result

    data class NotPaid(val code: Int, val body: String) : X402Result

    data class Failed(
        val message: String,
        val reason: String? = null,
        val signatureMismatch: Boolean = false,
    ) : X402Result
}

class X402Exception(message: String) : Exception(message)
