package com.dugcanlift.macrocalc.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.dugcanlift.kit.DayKey
import com.dugcanlift.kit.ShareDecodeResult
import com.dugcanlift.kit.ShareLinkCodec
import com.dugcanlift.kit.TapeSite
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Calendar

/**
 * Tape measurements (spec item 25): the kit's sites, the backup's `data.tape`, and SHARE-FORMAT
 * `tm` checked against what **LIFT web's encoder** wrote (`tape-share-expected.json`, from the
 * site repo's `lift/fixtures/`), never regenerated from this code.
 */
@RunWith(RobolectricTestRunner::class)
class TapeTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    @After
    fun resetSingletons() {
        listOf(CoachStore::class.java, SettingsStore::class.java, TapeStore::class.java).forEach {
            val field = it.getDeclaredField("instance")
            field.isAccessible = true
            field.set(null, null)
        }
    }

    @Test fun `the sites are the kit's, in its order`() {
        assertTrue(TrainFixtures.checksumMatches("tape-sites.json"))
        val sites = TrainFixtures.objects(TrainFixtures.json("tape-sites.json").getJSONArray("sites"))
        assertEquals(sites.map { Triple(it.getString("label"), it.getString("wire"), it.getString("backup")) },
            TapeSite.entries.map { Triple(it.label, it.wireCode, it.backupName) })
    }

    @Test fun `backup round trip, in inches, junk skipped`() {
        val input = JSONObject(TrainFixtures.text("tape-share-input.json")).getJSONObject("tape")
        val days = Tape.fromBackup(input)
        assertEquals(4, days.size)
        assertEquals(14.76, days.getValue("2026-11-28").getValue(TapeSite.LEFT_ARM), 0.0)
        val again = Tape.fromBackup(Tape.toBackup(days))
        assertEquals(days, again)

        val junk = JSONObject("""{"2026-12-01":{"waist":"32","hips":-1,"chin":12,"neck":15.004},"not a day":{"waist":30},"2026-12-02":[1]}""")
        assertEquals(mapOf("2026-12-01" to mapOf(TapeSite.NECK to 15.0)), Tape.fromBackup(junk))
    }

    @Test fun `saving replaces a day's readings, and restore never overwrites this phone's`() {
        val store = TapeStore.get(context)
        store.save("2026-12-01", mapOf(TapeSite.WAIST to 32.5, TapeSite.HIPS to 0.0))
        assertEquals(mapOf(TapeSite.WAIST to 32.5), store.all()["2026-12-01"])
        store.save("2026-12-01", mapOf(TapeSite.NECK to 15.0))
        assertEquals(mapOf(TapeSite.NECK to 15.0), store.all()["2026-12-01"])
        val added = store.restore(mapOf("2026-12-01" to mapOf(TapeSite.NECK to 16.0, TapeSite.CHEST to 40.0), "2026-11-01" to mapOf(TapeSite.WAIST to 33.0)))
        assertEquals(2, added)
        assertEquals(15.0, store.all().getValue("2026-12-01").getValue(TapeSite.NECK), 0.0)
        store.save("2026-12-01", emptyMap())
        assertFalse("a day with none is removed", "2026-12-01" in store.all())
    }

    @Test fun `latest per site and a site's 90 days`() {
        val days = Tape.fromBackup(JSONObject(TrainFixtures.text("tape-share-input.json")).getJSONObject("tape"))
        val latest = Tape.latest(days)
        assertEquals(Tape.Latest(TapeSite.WAIST, 32.5, "2026-11-28"), latest.first { it.site == TapeSite.WAIST })
        assertEquals(Tape.Latest(TapeSite.RIGHT_THIGH, 23.75, "2026-12-01"), latest.first { it.site == TapeSite.RIGHT_THIGH })
        assertEquals(listOf("2026-11-03" to 33.5, "2026-11-17" to 33.0, "2026-11-28" to 32.5), Tape.history(days, TapeSite.WAIST, "2026-12-02"))
        assertEquals("32.5 in", Tape.text(32.5))
        assertEquals("Measure the same way each time: relaxed, tape level, not pulled tight.", Tape.FOOTER)
    }

    private val nowMs: Long = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 2, 12, 0, 0)
    }.timeInMillis

    @Test fun `Send to Coach writes what LIFT web wrote`() {
        val tape = Tape.fromBackup(JSONObject(TrainFixtures.text("tape-share-input.json")).getJSONObject("tape"))
        val store = CoachStore.get(context).apply {
            restoreLifterId("tape1")
            lifterName = "Tape Fixture"
            weeks = 5
        }
        val json = ShareLinkCodec.buildJson(
            CoachShare.buildSharePayload(store, SettingsStore.get(context), null, emptyList(), emptyList(), emptyMap(), emptyList(), nowMs, tape = tape)
        )
        val r = json.getString("r")
        val sent = TrainFixtures.objects(json.getJSONArray("d")).filter { it.has("tm") }
            .associate { DayKey.adding(it.getInt("k"), r) to it.getJSONObject("tm").toString() }
        val expected = TrainFixtures.objects(JSONObject(TrainFixtures.text("tape-share-expected.json")).getJSONArray("days"))
            .associate { it.getString("date") to it.getJSONObject("tm").toString() }
        // Text, so the site order is compared too.
        assertEquals(expected, sent)
    }

    @Test fun `LIFT web's link decodes to the same readings`() {
        val link = TrainFixtures.text("tape-share-link.txt").trim()
        val result = ShareLinkCodec.decode(link.substringAfter("#")) as ShareDecodeResult.Success
        val decoded = result.payload.days.filter { it.tape != null }
            .associate { DayKey.adding(it.dayOffset, result.payload.startDay) to it.tape }
        val expected = Tape.fromBackup(JSONObject(TrainFixtures.text("tape-share-input.json")).getJSONObject("tape"))
        assertEquals(expected, decoded)
    }

    @Test fun `the summary names tape measurements only when there are some`() {
        val store = CoachStore.get(context)
        assertFalse(CoachShare.includedSummary(store, null, false).contains("tape"))
        assertTrue(CoachShare.includedSummary(store, null, false, hasTape = true).contains("tape measurements"))
    }
}
