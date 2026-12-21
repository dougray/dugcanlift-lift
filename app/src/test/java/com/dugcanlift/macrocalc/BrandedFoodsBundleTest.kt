package com.dugcanlift.macrocalc

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.security.MessageDigest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The app carries the database `app/branded-foods.json` names, and no other. */
@RunWith(RobolectricTestRunner::class)
class BrandedFoodsBundleTest {

    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Test fun `the bundled database hashes to the manifest`() {
        val manifest = JSONObject(File("branded-foods.json").readText())
        val digest = MessageDigest.getInstance("SHA-256")
        var bytes = 0L
        context.assets.open("branded-foods.db").use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
                bytes += read
            }
        }
        val db = manifest.getJSONObject("db")
        assertEquals(db.getLong("bytes"), bytes)
        assertEquals(db.getString("sha256"), digest.digest().joinToString("") { "%02x".format(it) })
        assertEquals(
            manifest.toString(),
            JSONObject(context.assets.open("branded-foods.json").use { it.readBytes().decodeToString() }).toString()
        )
    }
}
