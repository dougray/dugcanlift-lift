package com.dugcanlift.macrocalc

import org.robolectric.RobolectricTestRunner
import org.junit.runner.RunWith
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "Import from a photo" (LIFT superproject plan `2026-11-12-recime-1-photo-import.md` Task 8): the
 * state the editor shows, and what the release build ships. The reading itself is the kit's
 * `:liftocr`, tested there on an emulator against the shared pictures.
 */
@RunWith(RobolectricTestRunner::class)
class PhotoImportTest {

    @Test
    fun cancellingThePickerChangesNothing() {
        val idle = PhotoImport()
        assertEquals(idle, idle.picked(0))
        assertNull(idle.picked(0).boxText)
        assertNull(idle.picked(0).note)
        // A box already filled from a photo stays as it was when the picker is cancelled again.
        val done = idle.picked(1).finished("2 eggs")
        assertEquals(done, done.picked(0))
    }

    @Test
    fun onlyAllEmptyIsAFailure() {
        val read = PhotoImport().picked(2).finished("")
        assertEquals(PhotoImport.Phase.NothingRead, read.phase)
        assertEquals("Couldn't read any text in that photo. Try a clearer or closer one.", read.note)
        assertNull(read.boxText)
        // Two pictures, one without text: the join drops the empty one, and that is not a failure.
        val one = PhotoImport().picked(2).finished(com.dugcanlift.kit.PhotoRecipeText.join(listOf(
            emptyList(), listOf(listOf("2 eggs"))
        )))
        assertEquals("2 eggs", one.boxText)
    }

    @Test
    fun textReplacesTheBox() {
        val read = PhotoImport().picked(1).finished("2 eggs")
        assertEquals("2 eggs", read.boxText)
        assertEquals("Check the numbers. A photo can misread them.", read.note)
    }

    @Test
    fun noSecondPickWhileReading() {
        val reading = PhotoImport().picked(4)
        assertFalse(reading.canPick)
        assertEquals("Reading the photo…", reading.note)
        assertTrue(reading.finished("x").canPick)
        assertTrue(PhotoImport().canPick)
    }

    @Test
    fun theWordsAreTheSpecs() {
        assertEquals("Import from a photo", PhotoImport.ROW)
        assertEquals(4, com.dugcanlift.kit.PhotoRecipeText.MAX_PICTURES)
    }

    @Test
    fun everyCpuTypeShipsPhotoImport() {
        // Doug, 2026-12-03: every CPU type ships, Tesseract included, so x86 Chromebooks keep the
        // app. The per-CPU splits are the only ABI rule: an ndk abiFilters beside them would strip
        // x86 from the universal APK, the one the website links to.
        val gradle = File("build.gradle.kts").readText()
        assertTrue(gradle.contains("""include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")"""))
        assertTrue(gradle.contains("isUniversalApk = true"))
        assertFalse(gradle.contains("abiFilters +="))
    }

    @Test
    fun thePhotoReaderIsTheKitsAndOffline() {
        // Linked by its own JitPack module, pinned like liftcore; never ML Kit or Play services.
        val gradle = File("build.gradle.kts").readText()
        assertTrue(gradle.contains("com.github.dougray.dugcanlift-kit-android:liftocr:"))
        assertFalse(gradle.contains("mlkit"))
        assertFalse(gradle.contains("play-services"))
    }
}
