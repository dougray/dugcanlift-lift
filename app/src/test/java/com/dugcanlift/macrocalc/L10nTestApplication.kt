package com.dugcanlift.macrocalc

import android.app.Application

/**
 * The Application every Robolectric test runs under (`robolectric.properties`): a plain one, as
 * before, plus the string table [L10n] reads outside composition. Not [LiftApplication], whose
 * MapLibre guard needs native code.
 */
class L10nTestApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        L10n.init(this)
    }
}
