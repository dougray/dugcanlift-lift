package com.dugcanlift.macrocalc.data

/** What a scanned or typed code turns out to be. */
sealed interface BarcodeOutcome {
    data class Remembered(val food: RememberedFood, val barcode: Barcode) : BarcodeOutcome
    data class Branded(val product: BrandedProduct, val barcode: Barcode) : BarcodeOutcome
    data class Unknown(val barcode: Barcode) : BarcodeOutcome
    data object DidNotScanCleanly : BarcodeOutcome
}

/** Remembered foods first, then the bundled database. Nothing here asks a server. */
object BarcodeLookup {
    fun look(
        raw: String,
        symbology: Symbology?,
        remembered: (String) -> RememberedFood?,
        branded: (Barcode) -> BrandedProduct?
    ): BarcodeOutcome {
        val barcode = Barcode.read(raw, symbology) ?: return BarcodeOutcome.DidNotScanCleanly
        remembered(barcode.normalised)?.let { return BarcodeOutcome.Remembered(it, barcode) }
        branded(barcode)?.let { return BarcodeOutcome.Branded(it, barcode) }
        return BarcodeOutcome.Unknown(barcode)
    }
}
