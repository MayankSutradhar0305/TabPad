package com.tabpad.core

/**
 * Pure Kotlin/JVM deterministic Note Repeat scheduler matching our C++ sender-thread clock.
 * Designed for direct unit testing with a fake nanosecond clock.
 */
class RepeatScheduler {
    data class SlotEvent(
        val slotIndex: Int,
        val channel: Int,
        val note: Int,
        val velocity: Int,
        val isNoteOn: Boolean
    )

    private class ActiveSlot {
        var active = false
        var channel = 10
        var note = 36
        var velocity = 100
        var noteSounding = false
        var nextTriggerNs = 0L
        var noteOffNs = 0L
    }

    private val slots = Array(16) { ActiveSlot() }

    fun setSlot(slotIndex: Int, active: Boolean, channel: Int, note: Int, velocity: Int, nowNs: Long) {
        if (slotIndex !in 0..15) return
        val s = slots[slotIndex]
        if (active) {
            s.channel = channel.coerceIn(1, 16)
            s.note = note.coerceIn(0, 127)
            s.velocity = velocity.coerceIn(1, 127)
            if (!s.active) {
                s.active = true
                s.nextTriggerNs = nowNs
                s.noteSounding = false
                s.noteOffNs = 0L
            }
        } else {
            s.active = false
        }
    }

    fun isSlotActive(slotIndex: Int): Boolean = slotIndex in 0..15 && slots[slotIndex].active

    fun clearAll(): List<SlotEvent> {
        val out = ArrayList<SlotEvent>()
        for (i in 0 until 16) {
            val s = slots[i]
            if (s.noteSounding) {
                out.add(SlotEvent(i, s.channel, s.note, 0, isNoteOn = false))
            }
            s.active = false
            s.noteSounding = false
            s.noteOffNs = 0L
            s.nextTriggerNs = 0L
        }
        return out
    }

    fun advance(
        nowNs: Long,
        bpmTenths: Int,
        rate: RepeatRate,
        triplet: Boolean
    ): List<SlotEvent> {
        val stepNs = RepeatMath.stepIntervalNs(bpmTenths, rate, triplet)
        val gateNs = RepeatMath.gateDurationNs(stepNs)
        val out = ArrayList<SlotEvent>()

        for (i in 0 until 16) {
            val s = slots[i]
            if (s.noteSounding && nowNs >= s.noteOffNs) {
                out.add(SlotEvent(i, s.channel, s.note, 0, isNoteOn = false))
                s.noteSounding = false
            }

            if (s.active && nowNs >= s.nextTriggerNs) {
                if (s.noteSounding) {
                    out.add(SlotEvent(i, s.channel, s.note, 0, isNoteOn = false))
                    s.noteSounding = false
                }
                out.add(SlotEvent(i, s.channel, s.note, s.velocity, isNoteOn = true))
                s.noteSounding = true
                s.noteOffNs = s.nextTriggerNs + gateNs
                // Advance cleanly by exact stepNs to maintain zero cumulative phase drift
                var next = s.nextTriggerNs + stepNs
                if (nowNs - next > stepNs * 2L) {
                    next = nowNs + stepNs
                }
                s.nextTriggerNs = next
            }
        }
        return out
    }
}
