package com.dugcanlift.macrocalc.data

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/**
 * The kit's Train fixtures (dugcanlift-kit `data/`), copied byte for byte with their `.sha256` into
 * `src/test/resources/fixtures/`. Never edited here, never regenerated from this code.
 */
internal object TrainFixtures {
    fun bytes(name: String): ByteArray =
        TrainFixtures::class.java.classLoader!!.getResourceAsStream("fixtures/$name")!!.readBytes()

    fun text(name: String): String = String(bytes(name), Charsets.UTF_8)

    fun json(name: String): JSONObject = JSONObject(text(name))

    /** The `.sha256` beside [jsonName] names exactly its bytes. */
    fun checksumMatches(jsonName: String): Boolean {
        val sum = text(jsonName.removeSuffix(".json") + ".sha256").trim().split(Regex("\\s+")).first()
        val actual = MessageDigest.getInstance("SHA-256").digest(bytes(jsonName)).joinToString("") { "%02x".format(it) }
        return sum == actual
    }

    fun objects(a: JSONArray): List<JSONObject> = (0 until a.length()).map { a.getJSONObject(it) }

    fun strings(a: JSONArray): List<String> = (0 until a.length()).map { a.getString(it) }

    fun doubles(a: JSONArray): List<Double> = (0 until a.length()).map { a.getDouble(it) }

    /** A JSON value that may be null. */
    fun JSONObject.doubleOrNull(key: String): Double? = if (isNull(key)) null else getDouble(key)
    fun JSONObject.stringOrNull(key: String): String? = if (!has(key) || isNull(key)) null else getString(key)
}
