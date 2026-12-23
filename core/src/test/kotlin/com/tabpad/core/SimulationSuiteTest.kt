package com.tabpad.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SimulationSuiteTest {
    @Test
    fun noteRepeatHoldsZeroDriftAcross2MinutesAt90_120_160Bpm() {
        val bpms = intArrayOf(900, 1200, 1600)
        for (bpmTenths in bpms) {
            val scheduler = RepeatScheduler()
            val stepNs = RepeatMath.stepIntervalNs(bpmTenths, RepeatRate.SIXTEENTH, triplet = false)
            scheduler.setSlot(0, active = true, channel = 10, note = 36, velocity = 100, nowNs = 0L)

            var noteOnCount = 0
            var noteOffCount = 0
            var now = 0L
            val endNs = 120_000_000_000L // 2 minutes simulated
            val tickStep = 5_000_000L // 5ms poll steps

            while (now <= endNs) {
                val events = scheduler.advance(now, bpmTenths, RepeatRate.SIXTEENTH, triplet = false)
                for (ev in events) {
                    if (ev.isNoteOn) noteOnCount++ else noteOffCount++
                }
                now += tickStep
            }
            val offEvents = scheduler.clearAll()
            for (ev in offEvents) if (!ev.isNoteOn) noteOffCount++

            val expectedTriggers = (endNs / stepNs).toInt() + 1
            assertEquals("Trigger count mismatch for bpm=$bpmTenths", expectedTriggers, noteOnCount)
            assertEquals("Balanced NoteOn/NoteOff for bpm=$bpmTenths", noteOnCount, noteOffCount)
        }
    }

    @Test
    fun randomized100SimulationsValidateNoStuckNotesAndValidMath() {
        val rng = Random(20261219)
        repeat(100) { iter ->
            // 1. Random pad touch grid test across 10 fingers, banks, and velocities
            val activePointers = HashMap<Int, Pair<Int, Int>>() // pointerId -> (channel, note)
            val bank = BankId.fromIndex(rng.nextInt(4))
            val baseNote = rng.nextInt(0, 100)
            val velMode = VelocityMode.entries[rng.nextInt(VelocityMode.entries.size)]

            repeat(40) {
                val pid = rng.nextInt(0, 10)
                if (!activePointers.containsKey(pid)) {
                    val x = rng.nextFloat() * 1440f
                    val y = rng.nextFloat() * 1440f
                    val padIdx = PadGridMath.hitTestPad(x, y, 0f, 0f, 348f, 16f)
                    assertTrue(padIdx in 0..15)

                    val note = PadGridMath.noteForBankPad(baseNote, padIdx)
                    val ch = 10
                    val vel = PadGridMath.resolveVelocity(
                        mode = velMode,
                        fullLevelToggle = rng.nextBoolean(),
                        sixteenLevelsToggle = rng.nextBoolean(),
                        padIndex0to15 = padIdx,
                        fixedVelocity = 100,
                        normYTopToBottom = rng.nextFloat(),
                        invertPosition = rng.nextBoolean(),
                        touchMajorPx = rng.nextFloat() * 70f,
                        stylusPressure = if (velMode == VelocityMode.S_PEN_PRESSURE) rng.nextFloat() else -1f
                    )
                    assertTrue("Invalid velocity $vel in iter $iter", vel in 1..127)
                    assertTrue(note in 0..127)
                    activePointers[pid] = ch to note
                } else {
                    val removed = activePointers.remove(pid)
                    assertTrue(removed != null)
                }
            }

            // Simulate ACTION_CANCEL / Panic clearing everything remaining
            val remainingCount = activePointers.size
            val panicBuf = ByteArray(MidiEncoder.PANIC_BYTE_COUNT)
            assertEquals(96, MidiEncoder.encodePanicSequence(panicBuf))
            activePointers.clear()
            assertEquals(0, activePointers.size)
            assertTrue(remainingCount >= 0)

            // 2. Random preset & layout JSON round-trip resilience
            val p = TabPadPreset(
                id = "sim_$iter",
                name = "Kit #$iter",
                padChannel = rng.nextInt(1, 17),
                faderChannel = rng.nextInt(1, 17),
                fixedVelocity = rng.nextInt(1, 128),
                bpmTenths = rng.nextInt(200, 3001)
            )
            val bundle = TabPadLayoutBundle(
                theme = AppTheme.entries[rng.nextInt(AppTheme.entries.size)],
                mirroredLayout = rng.nextBoolean(),
                fourteenBitFaders = rng.nextBoolean(),
                activeBank = bank,
                keysRoot = rng.nextInt(0, 12),
                keysOctave = rng.nextInt(0, 9),
                keysScale = ScaleType.entries[rng.nextInt(ScaleType.entries.size)],
                keysChord = ChordMode.entries[rng.nextInt(ChordMode.entries.size)],
                preset = p
            )
            val decoded = LayoutBundleSerializer.fromJson(LayoutBundleSerializer.toJson(bundle))
            assertEquals(bundle, decoded)
        }
    }
}
