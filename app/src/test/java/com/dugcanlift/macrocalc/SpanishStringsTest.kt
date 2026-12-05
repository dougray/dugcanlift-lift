package com.dugcanlift.macrocalc

import androidx.test.core.app.ApplicationProvider
import com.dugcanlift.macrocalc.data.SideBalance
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Spanish strings are wired, not just written: under `es` a screen's own
 * words come back in Spanish, through `stringResource`'s lookup and through
 * [L10n], which the data layer uses. Every other test runs pinned to en-US
 * (robolectric.properties). That every English key has a Spanish entry is
 * Lint's job: `MissingTranslation` is an error in app/build.gradle.kts.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es")
class SpanishStringsTest {

    @Test
    fun aScreenStringResolvesToSpanish() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertEquals("Entrenar", context.getString(R.string.tab_train))
        assertEquals("Cancelar", context.getString(R.string.common_cancel))
    }

    @Test
    fun aDataLayerSentenceResolvesToSpanish() {
        assertEquals(
            "Necesita 3 sesiones por lado · 0 izquierda, 0 derecha hasta ahora",
            SideBalance.lines(emptyList()).detail
        )
        assertEquals("3 series", L10n.p(R.plurals.count_sets, 3, 3))
    }
}
