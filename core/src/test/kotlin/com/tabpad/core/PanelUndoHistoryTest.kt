package com.tabpad.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelUndoHistoryTest {
    @Test
    fun pushPopDeduplicatesAndCapsHistory() {
        val history = PanelUndoHistory(maxSteps = 3)
        assertFalse(history.canUndo)
        assertNull(history.pop())

        val base = TabPadPreset(id = "k", name = "K")
        val s0 = PanelStateSnapshot(base, keysOctave = 3)
        val s1 = PanelStateSnapshot(base.copy(padOctaveOffset = 1), keysOctave = 4)
        val s2 = PanelStateSnapshot(base.copy(padOctaveOffset = 2), keysOctave = 5)
        val s3 = PanelStateSnapshot(base.copy(padOctaveOffset = 3), keysOctave = 6)

        history.push(s0)
        history.push(s0) // duplicate ignored
        assertEquals(1, history.size)

        history.push(s1)
        history.push(s2)
        history.push(s3)
        assertEquals(3, history.size) // capped to 3 (s0 evicted)

        assertTrue(history.canUndo)
        assertEquals(s3, history.pop())
        assertEquals(s2, history.pop())
        assertEquals(s1, history.pop())
        assertFalse(history.canUndo)
        assertNull(history.pop())
    }
}
