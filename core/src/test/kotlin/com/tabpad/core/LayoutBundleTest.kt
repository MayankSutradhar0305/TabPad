package com.tabpad.core

import org.junit.Assert.assertEquals
import org.junit.Test

class LayoutBundleTest {
    @Test
    fun roundTripsCompleteLayoutAndNestedPresetCleanly() {
        val orig = TabPadLayoutBundle(
            theme = AppTheme.COBALT,
            mirroredLayout = true,
            fourteenBitFaders = true,
            activeBank = BankId.C,
            keysRoot = 7,
            keysOctave = 4,
            keysScale = ScaleType.DORIAN,
            keysChord = ChordMode.TRIAD,
            aftertouchMode = 1,
            palmRejectionEnabled = false,
            palmThresholdPx = 145f,
            contactSoftPx = 14f,
            contactHardPx = 68f,
            preset = TabPadPreset(id = "lefty_stage", name = "Lefty Stage Kit", padChannel = 11)
        )
        val json = LayoutBundleSerializer.toJson(orig)
        val decoded = LayoutBundleSerializer.fromJson(json)
        assertEquals(orig, decoded)
    }
}
