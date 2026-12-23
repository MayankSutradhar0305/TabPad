package com.tabpad.core

/**
 * Pure Kotlin/JVM dependency-free JSON serializer & parser for TabPad presets.
 */
object PresetSerializer {
    fun toJson(preset: TabPadPreset): String {
        val sb = StringBuilder(2048)
        sb.append("{\n")
        appendField(sb, "id", escape(preset.id), quote = true, trailingComma = true)
        appendField(sb, "name", escape(preset.name), quote = true, trailingComma = true)
        appendField(sb, "padChannel", preset.padChannel.toString(), quote = false, trailingComma = true)
        appendField(sb, "faderChannel", preset.faderChannel.toString(), quote = false, trailingComma = true)
        appendField(sb, "fixedVelocity", preset.fixedVelocity.toString(), quote = false, trailingComma = true)
        appendField(sb, "velocityMode", preset.velocityMode.name, quote = true, trailingComma = true)
        appendField(sb, "invertPositionVelocity", preset.invertPositionVelocity.toString(), quote = false, trailingComma = true)
        appendField(sb, "bankBaseNotes", "[${preset.bankBaseNotes.joinToString(",")}]", quote = false, trailingComma = true)
        appendField(sb, "padOctaveOffset", preset.padOctaveOffset.toString(), quote = false, trailingComma = true)
        appendField(sb, "bpmTenths", preset.bpmTenths.toString(), quote = false, trailingComma = true)
        appendField(sb, "repeatRate", preset.repeatRate.name, quote = true, trailingComma = true)
        appendField(sb, "repeatTriplet", preset.repeatTriplet.toString(), quote = false, trailingComma = true)
        appendField(sb, "repeatHold", preset.repeatHold.toString(), quote = false, trailingComma = true)
        appendField(sb, "tempoSource", preset.tempoSource.name, quote = true, trailingComma = true)
        appendField(sb, "xySpringToCenter", preset.xySpringToCenter.toString(), quote = false, trailingComma = true)
        appendField(sb, "xyCcX", preset.xyCcX.toString(), quote = false, trailingComma = true)
        appendField(sb, "xyCcY", preset.xyCcY.toString(), quote = false, trailingComma = true)
        appendField(sb, "modCc", preset.modCc.toString(), quote = false, trailingComma = true)
        appendField(sb, "mixerFaders", "[${preset.mixerFaders.joinToString(",")}]", quote = false, trailingComma = true)
        appendField(
            sb,
            "faderLabels",
            "[${preset.faderLabels.joinToString(",") { "\"${escape(it)}\"" }}]",
            quote = false,
            trailingComma = true
        )
        sb.append("  \"pads\": [\n")
        preset.pads.forEachIndexed { idx, p ->
            sb.append("    {")
            sb.append("\"padIndex\":${p.padIndex},")
            sb.append("\"note\":${p.note},")
            sb.append("\"label\":\"${escape(p.label)}\",")
            sb.append("\"channel\":${p.channel ?: "null"},")
            sb.append("\"colorArgb\":${p.colorArgb ?: "null"},")
            sb.append("\"triggerMode\":\"${p.triggerMode.name}\"")
            sb.append("}")
            if (idx < preset.pads.lastIndex) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ]\n")
        sb.append("}")
        return sb.toString()
    }

    fun fromJson(json: String): TabPadPreset {
        val root = JsonCursor(json).parseObject()
        val id = (root["id"] as? String)?.ifBlank { null } ?: "default"
        val name = (root["name"] as? String)?.ifBlank { null } ?: "Default Kit"
        val padChannel = ((root["padChannel"] as? Number)?.toInt() ?: 10).coerceIn(1, 16)
        val faderChannel = ((root["faderChannel"] as? Number)?.toInt() ?: 1).coerceIn(1, 16)
        val fixedVelocity = ((root["fixedVelocity"] as? Number)?.toInt() ?: 100).coerceIn(1, 127)
        val velName = root["velocityMode"] as? String
        val velocityMode = VelocityMode.entries.firstOrNull { it.name == velName } ?: VelocityMode.FIXED
        val invertPos = (root["invertPositionVelocity"] as? Boolean) ?: false
        val baseNotesRaw = (root["bankBaseNotes"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt()?.coerceIn(0, 112) }
        val bankBaseNotes = if (baseNotesRaw != null && baseNotesRaw.size == 4) baseNotesRaw else listOf(36, 52, 68, 84)
        val padOctaveOffset = TabPadPreset.clampOctaveOffset((root["padOctaveOffset"] as? Number)?.toInt() ?: 0)
        val bpmTenths = ((root["bpmTenths"] as? Number)?.toInt() ?: 1200).coerceIn(200, 3000)
        val rateName = root["repeatRate"] as? String
        val repeatRate = RepeatRate.entries.firstOrNull { it.name == rateName } ?: RepeatRate.SIXTEENTH
        val repeatTriplet = (root["repeatTriplet"] as? Boolean) ?: false
        val repeatHold = (root["repeatHold"] as? Boolean) ?: false
        val srcName = root["tempoSource"] as? String
        val tempoSource = TempoSource.entries.firstOrNull { it.name == srcName } ?: TempoSource.MANUAL
        val xySpring = (root["xySpringToCenter"] as? Boolean) ?: false
        val xyCcX = ((root["xyCcX"] as? Number)?.toInt() ?: MidiEncoder.CC_FILTER_CUTOFF).coerceIn(0, 127)
        val xyCcY = ((root["xyCcY"] as? Number)?.toInt() ?: MidiEncoder.CC_RESONANCE).coerceIn(0, 127)
        val modCc = ((root["modCc"] as? Number)?.toInt() ?: MidiEncoder.CC_MOD_WHEEL).coerceIn(0, 127)
        val fadersRaw = (root["mixerFaders"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt()?.coerceIn(0, 127) }
        val faders = if (fadersRaw != null && fadersRaw.size == 8) fadersRaw else listOf(100, 90, 80, 75, 70, 64, 60, 100)
        val faderLabelsRaw = (root["faderLabels"] as? List<*>)?.mapNotNull { (it as? String)?.ifBlank { null } }
        val faderLabels = if (faderLabelsRaw != null && faderLabelsRaw.size == 8) faderLabelsRaw else TabPadPreset.DEFAULT_FADER_LABELS

        val defaultPads = TabPadPreset.default64Pads().toMutableList()
        val rawPads = root["pads"] as? List<*>
        rawPads?.forEach { item ->
            val obj = item as? Map<*, *> ?: return@forEach
            val idx = ((obj["padIndex"] as? Number)?.toInt() ?: -1)
            if (idx in 0 until 64) {
                val note = ((obj["note"] as? Number)?.toInt() ?: defaultPads[idx].note).coerceIn(0, 127)
                val label = (obj["label"] as? String)?.ifBlank { defaultPads[idx].label } ?: defaultPads[idx].label
                val ch = (obj["channel"] as? Number)?.toInt()?.coerceIn(1, 16)
                val color = (obj["colorArgb"] as? Number)?.toLong()
                val trigName = obj["triggerMode"] as? String
                val trig = NoteTriggerMode.entries.firstOrNull { it.name == trigName } ?: NoteTriggerMode.MOMENTARY
                defaultPads[idx] = PadSlotConfig(idx, note, label, ch, color, trig)
            }
        }

        return TabPadPreset(
            id = id,
            name = name,
            padChannel = padChannel,
            faderChannel = faderChannel,
            fixedVelocity = fixedVelocity,
            velocityMode = velocityMode,
            invertPositionVelocity = invertPos,
            bankBaseNotes = bankBaseNotes,
            padOctaveOffset = padOctaveOffset,
            bpmTenths = bpmTenths,
            repeatRate = repeatRate,
            repeatTriplet = repeatTriplet,
            repeatHold = repeatHold,
            tempoSource = tempoSource,
            xySpringToCenter = xySpring,
            xyCcX = xyCcX,
            xyCcY = xyCcY,
            modCc = modCc,
            pads = defaultPads,
            mixerFaders = faders,
            faderLabels = faderLabels
        )
    }

    private fun appendField(sb: StringBuilder, key: String, value: String, quote: Boolean, trailingComma: Boolean) {
        sb.append("  \"").append(key).append("\": ")
        if (quote) sb.append('"').append(value).append('"') else sb.append(value)
        if (trailingComma) sb.append(',')
        sb.append('\n')
    }

    private fun escape(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) {
            when (c) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    private class JsonCursor(private val s: String) {
        private var pos = 0

        fun parseObject(): Map<String, Any?> {
            skipWs()
            expect('{')
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (peek() == '}') {
                pos++
                return map
            }
            while (pos < s.length) {
                skipWs()
                val k = parseString()
                skipWs()
                expect(':')
                val v = parseValue()
                map[k] = v
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
                }
            }
            throw IllegalArgumentException("Unterminated object")
        }

        private fun parseArray(): List<Any?> {
            expect('[')
            val list = ArrayList<Any?>()
            skipWs()
            if (peek() == ']') {
                pos++
                return list
            }
            while (pos < s.length) {
                list.add(parseValue())
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
                }
            }
            throw IllegalArgumentException("Unterminated array")
        }

        private fun parseValue(): Any? {
            skipWs()
            if (pos >= s.length) throw IllegalArgumentException("Unexpected EOF")
            return when (val c = s[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> {
                    consumeLiteral("true")
                    true
                }
                'f' -> {
                    consumeLiteral("false")
                    false
                }
                'n' -> {
                    consumeLiteral("null")
                    null
                }
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected char '$c' at $pos")
            }
        }

        private fun parseString(): String {
            expect('"')
            val sb = StringBuilder()
            while (pos < s.length) {
                val c = s[pos++]
                if (c == '"') return sb.toString()
                if (c == '\\' && pos < s.length) {
                    val esc = s[pos++]
                    when (esc) {
                        '"', '\\', '/' -> sb.append(esc)
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            val hex = s.substring(pos, (pos + 4).coerceAtMost(s.length))
                            pos += hex.length
                            sb.append(hex.toInt(16).toChar())
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(c)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (s[pos] == '-') pos++
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.' || s[pos] == 'e' || s[pos] == 'E' || s[pos] == '+' || s[pos] == '-')) {
                pos++
            }
            val raw = s.substring(start, pos)
            return raw.toLongOrNull() ?: raw.toDouble()
        }

        private fun consumeLiteral(lit: String) {
            if (!s.startsWith(lit, pos)) throw IllegalArgumentException("Expected '$lit' at $pos")
            pos += lit.length
        }

        private fun skipWs() {
            while (pos < s.length && s[pos].isWhitespace()) pos++
        }

        private fun peek(): Char = if (pos < s.length) s[pos] else '\u0000'

        private fun expect(expected: Char) {
            skipWs()
            if (pos >= s.length || s[pos] != expected) {
                throw IllegalArgumentException("Expected '$expected' at $pos")
            }
            pos++
        }
    }
}
