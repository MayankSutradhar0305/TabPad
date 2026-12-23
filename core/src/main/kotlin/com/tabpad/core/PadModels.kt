package com.tabpad.core

enum class AppPage(val label: String) {
    PADS("PADS"),
    KEYS("KEYS"),
    MIX("MIX"),
    XY("XY"),
    SETTINGS("SETTINGS");

    companion object {
        fun fromName(name: String): AppPage = entries.firstOrNull { it.name == name } ?: PADS
    }
}

enum class AppTheme(
    val id: String,
    val label: String,
    val backgroundArgb: Long,
    val panelArgb: Long,
    val controlArgb: Long,
    val borderArgb: Long
) {
    OBSIDIAN("obsidian", "OBSIDIAN", 0xFF000000L, 0xFF0B0B0EL, 0xFF0E0E11L, 0xFF26262CL),
    EMBER("ember", "EMBER", 0xFF080504L, 0xFF140D0AL, 0xFF1A110EL, 0xFF3A251CL),
    COBALT("cobalt", "COBALT", 0xFF030712L, 0xFF0A1120L, 0xFF0F172AL, 0xFF263552L),
    HIGH_CONTRAST("contrast", "HIGH CONTRAST", 0xFF000000L, 0xFF0E0E12L, 0xFF16161CL, 0xFF5A5A6CL);

    companion object {
        fun fromId(id: String): AppTheme = entries.firstOrNull { it.id == id } ?: OBSIDIAN
    }
}

enum class BankId(
    val index: Int,
    val letter: String,
    val defaultBaseNote: Int,
    val accentArgb: Long
) {
    A(0, "A", 36, 0xFFFF453AL),
    B(1, "B", 52, 0xFFFFB020L),
    C(2, "C", 68, 0xFF20C9A8L),
    D(3, "D", 84, 0xFF4096FFL);

    companion object {
        fun fromIndex(idx: Int): BankId = entries.getOrElse(idx.coerceIn(0, 3)) { A }
    }
}

enum class VelocityMode(val code: Int, val chipLabel: String) {
    FIXED(0, "FIXED"),
    FULL_LEVEL(1, "FULL 127"),
    POSITION(2, "POSITION"),
    CONTACT_SIZE(3, "SIZE (EXP)"),
    S_PEN_PRESSURE(4, "S PEN"),
    SIXTEEN_LEVELS(5, "16 LEVELS");

    companion object {
        fun fromCode(code: Int): VelocityMode = entries.firstOrNull { it.code == code } ?: FIXED
    }
}

enum class NoteTriggerMode {
    MOMENTARY,
    LATCH
}

data class PadSlotConfig(
    val padIndex: Int, // 0..15 (0 = bottom-left Pad 1, 15 = top-right Pad 16)
    val note: Int,
    val label: String,
    val channel: Int? = null, // null -> use global pad channel
    val colorArgb: Long? = null, // null -> use active bank accent
    val triggerMode: NoteTriggerMode = NoteTriggerMode.MOMENTARY
)

object DefaultPadLabels {
    val BANK_A = arrayOf(
        "KICK", "SNARE", "CLAP", "RIM",
        "HAT C", "HAT O", "TOM L", "TOM H",
        "CRASH", "RIDE", "SHAKER", "COWBELL",
        "PERC 1", "PERC 2", "FX 1", "FX 2"
    )
    val BANK_B = arrayOf(
        "808", "SUB", "BASS", "PLUCK",
        "STAB", "CHORD", "PAD", "LEAD",
        "ARP", "VOX", "CHOP", "RISER",
        "IMPACT", "NOISE", "SWEEP", "DROP"
    )
    val BANK_C = Array(16) { "LOOP ${it + 1}" }
    val BANK_D = Array(16) { "FX ${it + 1}" }

    fun labelsForBank(bank: BankId): Array<String> = when (bank) {
        BankId.A -> BANK_A
        BankId.B -> BANK_B
        BankId.C -> BANK_C
        BankId.D -> BANK_D
    }
}
