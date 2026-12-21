package com.dugcanlift.macrocalc.data

import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Reading a barcode the one way every LIFT build reads it. `fixtures/barcodes.json` and its
 * `.sha256` are dugcanlift-kit's bytes, written by hand there; never regenerate them from this code.
 */
class BarcodeTest {

    private fun bytes(name: String) = javaClass.classLoader!!.getResource("fixtures/$name")!!.readBytes()
    private val fixture = JSONObject(bytes("barcodes.json").decodeToString())
    private fun cases(key: String): List<JSONObject> {
        val array: JSONArray = fixture.getJSONArray(key)
        return (0 until array.length()).map { array.getJSONObject(it) }
    }

    @Test fun `the fixture is the kit's bytes`() {
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes("barcodes.json"))
            .joinToString("") { "%02x".format(it) }
        assertEquals(bytes("barcodes.sha256").decodeToString().trim(), hash)
    }

    @Test fun `every valid code normalizes as the fixture says`() {
        cases("valid").forEach {
            assertEquals(it.getString("note"), it.getString("normalised"), Barcode.read(it.getString("raw"))?.normalised)
        }
    }

    @Test fun `every UPC-E expands before it is checked`() {
        cases("upce").forEach {
            val raw = it.getString("raw")
            assertEquals(it.getString("note"), it.getString("normalised"), Barcode.read(raw, Symbology.UPCE)?.normalised)
            assertEquals(raw, Barcode.read(raw, Symbology.UPCE)?.printed)
            // A scanner may hand over the expansion instead of the eight digits.
            assertEquals(it.getString("normalised"), Barcode.read(it.getString("expandsTo"), Symbology.UPCE)?.normalised)
        }
    }

    @Test fun `every invalid code did not scan cleanly`() {
        cases("invalid").forEach { assertNull(it.getString("note"), Barcode.read(it.getString("raw"))) }
    }

    @Test fun `a UPC-A reported as EAN-13 shows the packet's twelve digits`() {
        assertEquals("036000291452", Barcode.read("0036000291452", Symbology.EAN13)?.printed)
        assertEquals("0036000291452", Barcode.read("0036000291452")?.printed)
    }

    @Test fun `ZXing's format names`() {
        assertEquals(Symbology.EAN13, Barcode.symbology("EAN_13"))
        assertEquals(Symbology.EAN8, Barcode.symbology("EAN_8"))
        assertEquals(Symbology.UPCE, Barcode.symbology("UPC_E"))
        assertNull(Barcode.symbology("UPC_A"))
        assertNull(Barcode.symbology(null))
    }

    @Test fun `typed digits are a barcode only when they check out`() {
        assertEquals("36000291452", Barcode.typed(" 0-36000-29145-2 ")?.normalised)
        assertNull(Barcode.typed("036000291453"))
        assertNull(Barcode.typed("cheerios"))
        assertNull(Barcode.typed("cheerios 036000291452"))
        assertNull(Barcode.typed("1234567"))
    }
}
