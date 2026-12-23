package com.tabpad.core

data class PanelStateSnapshot(
    val preset: TabPadPreset,
    val keysOctave: Int
)

/**
 * Pure bounded LIFO undo stack for whole-panel edits (octave changes, pad notes, channels, resets).
 */
class PanelUndoHistory(private val maxSteps: Int = 40) {
    private val stack = ArrayDeque<PanelStateSnapshot>()

    val canUndo: Boolean get() = stack.isNotEmpty()
    val size: Int get() = stack.size

    fun push(snapshot: PanelStateSnapshot) {
        if (stack.lastOrNull() == snapshot) return
        stack.addLast(snapshot)
        while (stack.size > maxSteps) {
            stack.removeFirst()
        }
    }

    fun pop(): PanelStateSnapshot? {
        return if (stack.isEmpty()) null else stack.removeLast()
    }

    fun clear() {
        stack.clear()
    }
}
