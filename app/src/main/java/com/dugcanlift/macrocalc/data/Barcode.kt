package com.dugcanlift.macrocalc.data

/** What the scanner said it read. Only a scanner knows a UPC-E from an EAN-8. */
enum class Symbology { EAN13, EAN8, UPCE }

/**
 * A retail barcode read the one way every LIFT build reads it: digits only, the GS1 check digit
 * checked before anything is looked up, then leading zeros stripped so a product's UPC-A, EAN-13
 * and GTIN-14 spellings meet. A code that fails is *didn't scan cleanly* (null here), never *not
 * found*. All zeros passes the arithmetic and fails by rule. A port of LIFT iPhone's
 * `Barcode.swift`; `fixtures/barcodes.json` is the shared fixture.
 *
 * [normalised] is what is stored and looked up. [printed] is only for showing the person the digits
 * as their packet prints them.
 */
data class Barcode(val normalised: String, val printed: String) {

    companion object {
        private val RETAIL_LENGTHS = setOf(8, 12, 13, 14)

        /**
         * Reads an 8-digit code as EAN-8 only; it is expanded as UPC-E only when the scanner says
         * so. Under UPC-E a 12 or 13 digit payload is checked as it is, because the scanner may
         * hand over the expansion rather than the eight digits.
         */
        fun read(raw: String, symbology: Symbology? = null): Barcode? {
            val compact = compact(raw) ?: return null
            if (symbology == Symbology.UPCE) {
                if (compact.length == 12 || compact.length == 13) return checked(compact, compact)
                val full = expandUpce(compact) ?: return null
                return checked(full, compact)
            }
            // ZXing and Vision both report some UPC-A codes as EAN-13 with a leading 0.
            val printed = if (symbology == Symbology.EAN13 && compact.length == 13 && compact[0] == '0') {
                compact.drop(1)
            } else compact
            return checked(compact, printed)
        }

        /** The barcode in what was typed into food search, or null so it searches by name. */
        fun typed(query: String): Barcode? {
            val compact = compact(query) ?: return null
            return if (compact.length in 8..14) read(compact) else null
        }

        fun symbology(zxingFormatName: String?): Symbology? = when (zxingFormatName) {
            "EAN_13" -> Symbology.EAN13
            "EAN_8" -> Symbology.EAN8
            "UPC_E" -> Symbology.UPCE
            else -> null
        }

        /** True when [digits] passes the GS1 check digit and is not all zeros, whatever its length. */
        fun checksOut(digits: String): Boolean {
            if (digits.isEmpty() || digits.any { it !in '0'..'9' } || digits.all { it == '0' }) return false
            val values = digits.map { it - '0' }
            val sum = values.dropLast(1).reversed().withIndex().sumOf { (i, d) -> d * if (i % 2 == 0) 3 else 1 }
            return (10 - sum % 10) % 10 == values.last()
        }

        /** UPC-E (number system, six digits, check) to UPC-A. Null unless 8 digits, system 0 or 1. */
        fun expandUpce(code: String): String? {
            if (code.length != 8 || code.any { it !in '0'..'9' } || code[0] !in "01") return null
            val m = code.substring(1, 7)
            val body = when (m[5]) {
                '0', '1', '2' -> "${m[0]}${m[1]}${m[5]}0000${m[2]}${m[3]}${m[4]}"
                '3' -> "${m.substring(0, 3)}00000${m[3]}${m[4]}"
                '4' -> "${m.substring(0, 4)}00000${m[4]}"
                else -> "${m.substring(0, 5)}0000${m[5]}"
            }
            return "${code[0]}$body${code[7]}"
        }

        /** [raw] without spaces and dashes, or null when anything but ASCII digits is left. */
        private fun compact(raw: String): String? {
            val compact = raw.filterNot { it.isWhitespace() || it == '-' }
            return compact.takeIf { it.all { c -> c in '0'..'9' } }
        }

        private fun checked(digits: String, printed: String): Barcode? {
            if (digits.length !in RETAIL_LENGTHS || !checksOut(digits)) return null
            return Barcode(digits.trimStart('0'), printed)
        }
    }
}
