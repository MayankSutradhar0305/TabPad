package com.tabpad.core

data class TabPadLayoutBundle(
    val version: Int = 1,
    val theme: AppTheme = AppTheme.OBSIDIAN,
    val mirroredLayout: Boolean = false,
    val fourteenBitFaders: Boolean = false,
    val activeBank: BankId = BankId.A,
    val keysRoot: Int = 0,
    val keysOctave: Int = 3,
    val keysScale: ScaleType = ScaleType.MINOR,
    val keysChord: ChordMode = ChordMode.SINGLE,
    val aftertouchMode: Int = 0,
    val palmRejectionEnabled: Boolean = true,
    val palmThresholdPx: Float = 110f,
    val contactSoftPx: Float = 10f,
    val contactHardPx: Float = 55f,
    val preset: TabPadPreset = TabPadPreset(id = "layout_kit", name = "Layout Kit")
)

object LayoutBundleSerializer {
    fun toJson(bundle: TabPadLayoutBundle): String {
        val sb = StringBuilder(2560)
        sb.append("{\n")
        sb.append("  \"version\": ${bundle.version},\n")
        sb.append("  \"theme\": \"${bundle.theme.id}\",\n")
        sb.append("  \"mirroredLayout\": ${bundle.mirroredLayout},\n")
        sb.append("  \"fourteenBitFaders\": ${bundle.fourteenBitFaders},\n")
        sb.append("  \"activeBank\": \"${bundle.activeBank.letter}\",\n")
        sb.append("  \"keysRoot\": ${bundle.keysRoot},\n")
        sb.append("  \"keysOctave\": ${bundle.keysOctave},\n")
        sb.append("  \"keysScale\": \"${bundle.keysScale.id}\",\n")
        sb.append("  \"keysChord\": \"${bundle.keysChord.name}\",\n")
        sb.append("  \"aftertouchMode\": ${bundle.aftertouchMode},\n")
        sb.append("  \"palmRejectionEnabled\": ${bundle.palmRejectionEnabled},\n")
        sb.append("  \"palmThresholdPx\": ${bundle.palmThresholdPx},\n")
        sb.append("  \"contactSoftPx\": ${bundle.contactSoftPx},\n")
        sb.append("  \"contactHardPx\": ${bundle.contactHardPx},\n")
        sb.append("  \"preset\": ").append(PresetSerializer.toJson(bundle.preset)).append("\n")
        sb.append("}")
        return sb.toString()
    }

    fun fromJson(json: String): TabPadLayoutBundle {
        val presetIdx = json.indexOf("\"preset\"")
        val presetJson = if (presetIdx >= 0) {
            val braceStart = json.indexOf('{', presetIdx)
            val braceEnd = findMatchingBrace(json, braceStart)
            if (braceStart >= 0 && braceEnd > braceStart) json.substring(braceStart, braceEnd + 1) else "{}"
        } else {
            json
        }
        val preset = PresetSerializer.fromJson(presetJson)
        val headerOnly = if (presetIdx >= 0) json.substring(0, presetIdx) else json

        val themeMatch = Regex("\"theme\"\\s*:\\s*\"([^\"]+)\"").find(headerOnly)?.groupValues?.get(1) ?: "obsidian"
        val mirrored = Regex("\"mirroredLayout\"\\s*:\\s*(true|false)").find(headerOnly)?.groupValues?.get(1)?.toBoolean() ?: false
        val bit14 = Regex("\"fourteenBitFaders\"\\s*:\\s*(true|false)").find(headerOnly)?.groupValues?.get(1)?.toBoolean() ?: false
        val bankLetter = Regex("\"activeBank\"\\s*:\\s*\"([ABCD])\"").find(headerOnly)?.groupValues?.get(1) ?: "A"
        val keysRoot = Regex("\"keysRoot\"\\s*:\\s*(\\d+)").find(headerOnly)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(0, 11) ?: 0
        val keysOct = Regex("\"keysOctave\"\\s*:\\s*(\\d+)").find(headerOnly)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(0, 8) ?: 3
        val scaleId = Regex("\"keysScale\"\\s*:\\s*\"([^\"]+)\"").find(headerOnly)?.groupValues?.get(1) ?: "minor"
        val chordName = Regex("\"keysChord\"\\s*:\\s*\"([^\"]+)\"").find(headerOnly)?.groupValues?.get(1) ?: "SINGLE"
        val atMode = Regex("\"aftertouchMode\"\\s*:\\s*(\\d+)").find(headerOnly)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(0, 2) ?: 0
        val palmEn = Regex("\"palmRejectionEnabled\"\\s*:\\s*(true|false)").find(headerOnly)?.groupValues?.get(1)?.toBoolean() ?: true
        val palmPx = Regex("\"palmThresholdPx\"\\s*:\\s*([0-9.]+)").find(headerOnly)?.groupValues?.get(1)?.toFloatOrNull()?.coerceIn(40f, 300f) ?: 110f
        val softPx = Regex("\"contactSoftPx\"\\s*:\\s*([0-9.]+)").find(headerOnly)?.groupValues?.get(1)?.toFloatOrNull()?.coerceIn(2f, 120f) ?: 10f
        val hardPx = Regex("\"contactHardPx\"\\s*:\\s*([0-9.]+)").find(headerOnly)?.groupValues?.get(1)?.toFloatOrNull()?.coerceIn(5f, 220f) ?: 55f

        val bank = BankId.entries.firstOrNull { it.letter == bankLetter } ?: BankId.A
        val scale = ScaleType.fromId(scaleId)
        val chord = ChordMode.entries.firstOrNull { it.name == chordName } ?: ChordMode.SINGLE

        return TabPadLayoutBundle(
            theme = AppTheme.fromId(themeMatch),
            mirroredLayout = mirrored,
            fourteenBitFaders = bit14,
            activeBank = bank,
            keysRoot = keysRoot,
            keysOctave = keysOct,
            keysScale = scale,
            keysChord = chord,
            aftertouchMode = atMode,
            palmRejectionEnabled = palmEn,
            palmThresholdPx = palmPx,
            contactSoftPx = softPx,
            contactHardPx = hardPx,
            preset = preset
        )
    }

    private fun findMatchingBrace(s: String, openIdx: Int): Int {
        if (openIdx < 0 || openIdx >= s.length || s[openIdx] != '{') return -1
        var depth = 0
        var inString = false
        var i = openIdx
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && inString) {
                i += 2
                continue
            }
            if (c == '"') {
                inString = !inString
            } else if (!inString) {
                if (c == '{') depth++
                else if (c == '}') {
                    depth--
                    if (depth == 0) return i
                }
            }
            i++
        }
        return -1
    }
}
