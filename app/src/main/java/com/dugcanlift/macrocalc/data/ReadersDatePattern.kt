package com.dugcanlift.macrocalc.data

import java.text.SimpleDateFormat
import java.util.Locale

// The one Android framework call behind [VO2MaxText]'s date, kept out of that pure file so it
// compiles and tests on the JVM with a plain pattern handed in.

/** "MMM d" the way the reader's locale orders it ("Nov 8", "8 Nov"). */
internal fun readersMonthDayPattern(locale: Locale): String =
    android.text.format.DateFormat.getBestDateTimePattern(locale, "MMMd")

/** "October 2026" the way the reader writes it, from a "yyyy-MM-dd" release date. */
internal fun readersMonthYear(isoDay: String, locale: Locale = Locale.getDefault()): String {
    val day = runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(isoDay) }.getOrNull() ?: return isoDay
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "MMMMyyyy")
    return SimpleDateFormat(pattern, locale).format(day)
}
