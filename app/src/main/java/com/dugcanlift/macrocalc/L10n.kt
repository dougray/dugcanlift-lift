package com.dugcanlift.macrocalc

import android.annotation.SuppressLint
import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * The string table outside composition: the rules in `data/` that write a sentence a person reads,
 * notifications, the rest timer and anything else with no `stringResource` to hand.
 *
 * It reads the application context's resources on every call, never a cached `Resources`, so a
 * language picked in the system's per-app language screen (Android 13+) reaches it as it reaches
 * the screens. [LiftApplication] sets it before anything else runs; unit tests set it through
 * their own Application (`src/test/resources/robolectric.properties`).
 *
 * The one field is the application context, which lives as long as the process, so holding it
 * leaks nothing (hence the StaticFieldLeak suppression).
 */
@SuppressLint("StaticFieldLeak")
object L10n {
    @Volatile
    private var context: Context? = null

    fun init(context: Context) {
        this.context = context.applicationContext ?: context
    }

    private val resources
        get() = checkNotNull(context) { "L10n.init has not run" }.resources

    fun s(@StringRes id: Int): String = resources.getString(id)

    fun s(@StringRes id: Int, vararg args: Any): String = resources.getString(id, *args)

    fun p(@PluralsRes id: Int, count: Int, vararg args: Any): String =
        resources.getQuantityString(id, count, *args)

    /** The language the screens are in now: the per-app language, else the phone's. */
    fun locale(): Locale = resources.configuration.locales[0]

    /**
     * A date format for a person to read. In English it is exactly the pattern the screen has
     * always used, in US English, so English screens do not change; in any other language it is
     * that language's own arrangement of [skeleton] ("EEEMMMd"), with its own day and month names.
     */
    fun dateFormat(englishPattern: String, skeleton: String): SimpleDateFormat {
        val locale = locale()
        return if (locale.language == "en") SimpleDateFormat(englishPattern, Locale.US)
        else SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton), locale)
    }
}
