package com.example.simmr.core.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class InstamartAddress(val id: String, val label: String, val displayAddress: String)

data class InstamartVariant(
    val spinId: String,
    val productName: String,
    val brand: String?,
    val description: String,
    val priceLabel: String?,
    val imageUrl: String?,
    val ratingLabel: String?,
    val badgeLabel: String?,
    val maxQuantity: Int,
)

data class InstamartCartItem(
    val spinId: String,
    val itemName: String,
    val quantity: Int,
    val available: Boolean,
    val mrpLabel: String?,
    val unitPriceLabel: String?,
    val totalPriceLabel: String?,
    val imageUrl: String?,
    val maxQuantity: Int,
    val maxQuantityMessage: String?,
)

data class InstamartBillLine(val label: String, val value: String)

data class InstamartCart(
    val selectedAddressId: String,
    val addressLabel: String,
    val displayAddress: String,
    val cartTotalAmount: String,
    val items: List<InstamartCartItem>,
    val billLines: List<InstamartBillLine>,
    val toPayLabel: String,
    val toPayValue: String,
    val membershipLabel: String?,
    val cartId: String,
)

data class InstamartPaymentMethod(
    val id: String,
    val groupName: String,
    val displayName: String,
    val iconUrl: String?,
    val kind: String,
    val enabled: Boolean,
)

data class InstamartPaymentOptions(
    val methods: List<InstamartPaymentMethod>,
    val paymentAmount: String,
)

interface InstamartRepository {
    suspend fun addresses(): List<InstamartAddress>
    suspend fun search(addressId: String, query: String): List<InstamartVariant>
    suspend fun cart(): InstamartCart
    suspend fun paymentOptions(): InstamartPaymentOptions
    suspend fun setCartQuantity(addressId: String, spinId: String, quantity: Int): InstamartCart
    suspend fun logout()
}

class LocalInstamartRepository(
    private val baseUrl: String = DEFAULT_BASE_URL,
) : InstamartRepository {
    override suspend fun addresses(): List<InstamartAddress> = withContext(Dispatchers.IO) {
        val values = request("GET", "/api/addresses").getJSONArray("addresses")
        buildList {
            for (index in 0 until values.length()) {
                val value = values.getJSONObject(index)
                add(
                    InstamartAddress(
                        id = value.getString("id"),
                        label = value.optString("label").ifBlank { "Saved address" },
                        displayAddress = value.optString("displayAddress").ifBlank { value.optString("label") },
                    ),
                )
            }
        }
    }

    override suspend fun search(addressId: String, query: String): List<InstamartVariant> =
        withContext(Dispatchers.IO) {
            val values = request(
                "POST",
                "/api/search",
                JSONObject().put("addressId", addressId).put("query", query),
            ).getJSONArray("variants")
            buildList {
                for (index in 0 until values.length()) {
                    val value = values.getJSONObject(index)
                    add(
                        InstamartVariant(
                            spinId = value.getString("spinId"),
                            productName = value.getString("productName"),
                            brand = value.optString("brand").takeIf(String::isNotBlank),
                            description = value.optString("description").ifBlank { "Available on Instamart" },
                            priceLabel = value.optString("priceLabel").takeIf(String::isNotBlank),
                            imageUrl = value.optString("imageUrl").takeIf(String::isNotBlank),
                            ratingLabel = value.optString("ratingLabel").takeIf(String::isNotBlank),
                            badgeLabel = value.optString("badgeLabel").takeIf(String::isNotBlank),
                            maxQuantity = value.optInt("maxQuantity", 20).coerceAtLeast(1),
                        ),
                    )
                }
            }
        }

    override suspend fun cart(): InstamartCart = withContext(Dispatchers.IO) {
        parseCart(request("GET", "/api/cart"))
    }

    override suspend fun paymentOptions(): InstamartPaymentOptions = withContext(Dispatchers.IO) {
        val json = request("GET", "/api/payment-options")
        val values = json.getJSONArray("methods")
        InstamartPaymentOptions(
            methods = buildList {
                for (index in 0 until values.length()) {
                    val value = values.getJSONObject(index)
                    add(
                        InstamartPaymentMethod(
                            id = value.getString("id"),
                            groupName = value.optString("groupName").ifBlank { "Payment" },
                            displayName = value.optString("displayName").ifBlank { "Payment method" },
                            iconUrl = value.optString("iconUrl").takeIf(String::isNotBlank),
                            kind = value.optString("kind").ifBlank { "intent" },
                            enabled = value.optBoolean("enabled", true),
                        ),
                    )
                }
            },
            paymentAmount = json.optString("paymentAmount"),
        )
    }

    override suspend fun setCartQuantity(addressId: String, spinId: String, quantity: Int): InstamartCart =
        withContext(Dispatchers.IO) {
            parseCart(request(
                "POST",
                "/api/cart/items",
                JSONObject().put("addressId", addressId).put("spinId", spinId)
                    .put("targetQuantity", quantity.coerceAtLeast(0)),
            ).getJSONObject("cart"))
        }

    override suspend fun logout() {
        withContext(Dispatchers.IO) { request("POST", "/api/logout", JSONObject()) }
    }

    private fun parseCart(json: JSONObject): InstamartCart {
        val itemValues = json.getJSONArray("items")
        val billValues = json.getJSONArray("billLines")
        return InstamartCart(
            selectedAddressId = json.optString("selectedAddressId"),
            addressLabel = json.optString("addressLabel").ifBlank { "Delivery address" },
            displayAddress = json.optString("displayAddress"),
            cartTotalAmount = json.optString("cartTotalAmount"),
            items = buildList {
                for (index in 0 until itemValues.length()) {
                    val value = itemValues.getJSONObject(index)
                    add(
                        InstamartCartItem(
                            spinId = value.getString("spinId"),
                            itemName = value.optString("itemName").ifBlank { "Instamart item" },
                            quantity = value.optInt("quantity"),
                            available = value.optBoolean("available", true),
                            mrpLabel = value.optString("mrpLabel").takeIf(String::isNotBlank),
                            unitPriceLabel = value.optString("unitPriceLabel").takeIf(String::isNotBlank),
                            totalPriceLabel = value.optString("totalPriceLabel").takeIf(String::isNotBlank),
                            imageUrl = value.optString("imageUrl").takeIf(String::isNotBlank),
                            maxQuantity = value.optInt("maxQuantity", 20).coerceAtLeast(1),
                            maxQuantityMessage = value.optString("maxQuantityMessage").takeIf(String::isNotBlank),
                        ),
                    )
                }
            },
            billLines = buildList {
                for (index in 0 until billValues.length()) {
                    val value = billValues.getJSONObject(index)
                    add(InstamartBillLine(value.optString("label"), value.optString("value")))
                }
            },
            toPayLabel = json.optString("toPayLabel").ifBlank { "To Pay" },
            toPayValue = json.optString("toPayValue"),
            membershipLabel = json.optString("membershipLabel").takeIf(String::isNotBlank),
            cartId = json.optString("cartId"),
        )
    }

    private fun request(method: String, path: String, body: JSONObject? = null): JSONObject {
        val connection = (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 90_000
            setRequestProperty("Accept", "application/json")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
        }
        try {
            body?.let { payload -> connection.outputStream.bufferedWriter().use { it.write(payload.toString()) } }
            val status = connection.responseCode
            val response = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(response) }.getOrElse { JSONObject() }
            if (status !in 200..299) {
                throw InstamartException(json.optString("error").ifBlank { "Instamart request failed ($status)." })
            }
            return json
        } catch (error: InstamartException) {
            throw error
        } catch (error: Exception) {
            throw InstamartException(
                "Couldn't reach the local Instamart bridge. Start it with npm start in tools/instamart-bridge.",
                error,
            )
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        // The Android emulator maps 10.0.2.2 to the development machine.
        const val DEFAULT_BASE_URL = "http://10.0.2.2:8787"
    }
}

class InstamartException(message: String, cause: Throwable? = null) : Exception(message, cause)
