package com.dugcanlift.macrocalc

/**
 * "Import from a photo": the state of reading up to four pictures into the caption editor's box,
 * with no view in it (spec section 1; plan 1 Task 8, the same state as LIFT iPhone's
 * `PhotoImport`). The reading is the kit's `:liftocr` (Tesseract, on the phone); this decides what
 * the box and the line under it say.
 *
 * - Cancelling the picker, or picking nothing, changes nothing.
 * - While a read runs, the row is not offered again.
 * - Text replaces the box, as a paste does, and the note under it says to check the numbers.
 * - Nothing read from every picture is the one failure; a picture with no text beside one with
 *   text is not ([com.dugcanlift.kit.PhotoRecipeText.join] drops it).
 *
 * The picture never leaves the phone and is never kept: it is read from the picker's grant and
 * released. Nothing is saved from a photo; the person reads the box, checks the split and saves.
 * A value: each step returns the next state.
 */
data class PhotoImport(val phase: Phase = Phase.Idle) {

    sealed interface Phase {
        data object Idle : Phase
        data object Reading : Phase
        data class Done(val text: String) : Phase
        data object NothingRead : Phase
    }

    /** The picker returned [count] pictures; none is a cancel. */
    fun picked(count: Int): PhotoImport = if (count <= 0) this else PhotoImport(Phase.Reading)

    /** The read finished with [text], the pictures' text joined in picker order. */
    fun finished(text: String): PhotoImport =
        PhotoImport(if (text.isBlank()) Phase.NothingRead else Phase.Done(text))

    fun cancelled(): PhotoImport = if (phase == Phase.Reading) PhotoImport() else this

    /** What goes in the box, replacing what was there; null leaves the box alone. */
    val boxText: String? get() = (phase as? Phase.Done)?.text

    /** The line under the box. */
    val note: String?
        get() = when (phase) {
            Phase.Reading -> READING
            is Phase.Done -> CHECK_NUMBERS
            Phase.NothingRead -> NOTHING_READ
            Phase.Idle -> null
        }

    val canPick: Boolean get() = phase != Phase.Reading

    companion object {
        /* The words every build shows, approved 2026-11-30. */
        val ROW: String get() = L10n.s(R.string.photo_import_row)
        val READING: String get() = L10n.s(R.string.photo_import_reading)
        val NOTHING_READ: String get() = L10n.s(R.string.photo_import_nothing)
        val CHECK_NUMBERS: String get() = L10n.s(R.string.photo_import_check)
    }
}
