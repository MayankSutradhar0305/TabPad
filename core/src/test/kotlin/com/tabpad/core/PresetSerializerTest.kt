package com.tabpad.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetSerializerTest {
    @Test
    fun roundTripsFullPresetWithCustomPadsEscapesOctaveFaderLabelsAndSettings() {
        val pads = TabPadPreset.default64Pads().toMutableList()
        pads[0] = PadSlotConfig(
            padIndex = 0,
            note = 42,
            label = "808 \"Boom\"\\Kick",
            channel = 11,
            colorArgb = 0xFF20C9A8L,
            triggerMode = NoteTriggerMode.LATCH
        )
        val original = TabPadPreset(
            id = "live_set_1",
            name = "Live Set \"A\"",
            padChannel = 12,
            faderChannel = 5,
            fixedVelocity = 118,
            velocityMode = VelocityMode.POSITION,
            invertPositionVelocity = true,
            bankBaseNotes = listOf(36, 48, 60, 72),
            padOctaveOffset = -2,
            bpmTenths = 1385,
            repeatRate = RepeatRate.EIGHTH,
            repeatTriplet = true,
            repeatHold = true,
            tempoSource = TempoSource.REAPER_CLOCK,
            xySpringToCenter = true,
            xyCcX = 74,
            xyCcY = 71,
            modCc = 1,
            pads = pads,
            mixerFaders = listOf(127, 100, 90, 80, 70, 60, 50, 40),
            faderLabels = listOf("SHAPE", "TUNING", "VOLUME", "COMP", "TONE", "PAN", "FX", "MAIN")
        )

        val json = PresetSerializer.toJson(original)
        val decoded = PresetSerializer.fromJson(json)

        assertEquals(original, decoded)
    }

    @Test
    fun noteNamesOctaveShiftingAndSitala808FactoryMatchMidiSpec() {
        assertEquals("C-1", TabPadPreset.noteNameWithOctave(0))
        assertEquals("C2", TabPadPreset.noteNameWithOctave(36))
        assertEquals("C#2", TabPadPreset.noteNameWithOctave(37))
        assertEquals("C4", TabPadPreset.noteNameWithOctave(60))
        assertEquals("G9", TabPadPreset.noteNameWithOctave(127))

        assertTrue(TabPadPreset.isBlackKey(37))
        assertFalse(TabPadPreset.isBlackKey(36))

        assertEquals(48, TabPadPreset.effectivePadNote(36, 1))
        assertEquals(24, TabPadPreset.effectivePadNote(36, -1))
        assertEquals(0, TabPadPreset.effectivePadNote(12, -4))
        assertEquals(127, TabPadPreset.effectivePadNote(100, 3))

        val sitala = TabPadPreset.sitalaClean808()
        assertEquals(TabPadPreset.SITALA_808_ID, sitala.id)
        assertEquals(64, sitala.pads.size)
        // Bank A: exact 1:1 Sitala Clean 808 strips 1..16 (36..51)
        assertEquals("KICK", sitala.pads[0].label)
        assertEquals(36, sitala.pads[0].note)
        assertEquals("CLAP", sitala.pads[11].label)
        assertEquals(47, sitala.pads[11].note)
        assertEquals("RIMSHOT", sitala.pads[15].label)
        assertEquals(51, sitala.pads[15].note)
        // Bank B: ergonomic 2-hand Clean 808 covers 36..51 uniquely
        val bankBNotes = sitala.pads.subList(16, 32).map { it.note }.toSet()
        assertEquals((36..51).toSet(), bankBNotes)
        assertEquals(listOf("SHAPE", "TUNING", "VOLUME", "COMP", "TONE", "PAN", "SITALA FX", "TRACK 11"), sitala.faderLabels)
        assertEquals(sitala, PresetSerializer.fromJson(PresetSerializer.toJson(sitala)))

        val sitalaReset = TabPadPreset.factoryDefaultPanel(sitala.copy(padOctaveOffset = 2, padChannel = 4))
        assertEquals(0, sitalaReset.padOctaveOffset)
        assertEquals(10, sitalaReset.padChannel)
        assertEquals("RIMSHOT", sitalaReset.pads[15].label)

        val modified = TabPadPreset(
            id = "custom_kit",
            name = "My Kit",
            padChannel = 15,
            padOctaveOffset = 2,
            bankBaseNotes = listOf(40, 56, 72, 88)
        )
        val reset = TabPadPreset.factoryDefaultPanel(modified)
        assertEquals("custom_kit", reset.id)
        assertEquals("My Kit", reset.name)
        assertEquals(10, reset.padChannel)
        assertEquals(0, reset.padOctaveOffset)
        assertEquals(listOf(36, 52, 68, 84), reset.bankBaseNotes)
        assertEquals(36, reset.pads[0].note)
    }
}
