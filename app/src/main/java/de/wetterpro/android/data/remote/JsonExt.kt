package de.wetterpro.android.data.remote

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

fun JsonElement?.obj(k: String): JsonObject? = (this as? JsonObject)?.get(k) as? JsonObject
fun JsonElement?.arr(k: String): JsonArray? = (this as? JsonObject)?.get(k) as? JsonArray
fun JsonElement?.str(k: String): String? = ((this as? JsonObject)?.get(k) as? JsonPrimitive)?.contentOrNull
fun JsonElement?.num(k: String): Double? = ((this as? JsonObject)?.get(k) as? JsonPrimitive)?.doubleOrNull
fun JsonArray?.numAt(i: Int): Double? = (this?.getOrNull(i) as? JsonPrimitive)?.doubleOrNull
fun JsonArray?.longAt(i: Int): Long? = numAt(i)?.toLong()
