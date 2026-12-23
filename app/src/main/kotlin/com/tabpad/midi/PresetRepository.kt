package com.tabpad.midi

import android.content.Context
import com.tabpad.core.BankId
import com.tabpad.core.PresetSerializer
import com.tabpad.core.TabPadPreset
import java.io.File
import java.util.UUID

class PresetRepository(context: Context) {
    companion object {
        private const val PREFS_NAME = "tabpad_presets_prefs"
        private const val KEY_ACTIVE_PRESET_ID = "active_preset_id"
        private const val DEFAULT_ID = "default"
        private const val GM_ID = "gm_drums"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val dir = File(context.filesDir, "presets").apply { mkdirs() }

    init {
        ensureSeedPresets()
    }

    private fun ensureSeedPresets() {
        val sitalaFile = fileFor(TabPadPreset.SITALA_808_ID)
        if (!sitalaFile.exists()) {
            savePreset(TabPadPreset.sitalaClean808())
            setActivePresetId(TabPadPreset.SITALA_808_ID)
        }
        val defFile = fileFor(DEFAULT_ID)
        if (!defFile.exists()) {
            savePreset(TabPadPreset(id = DEFAULT_ID, name = "Default Kit"))
        }
        val gmFile = fileFor(GM_ID)
        if (!gmFile.exists()) {
            val gmPads = TabPadPreset.default64Pads().toMutableList()
            savePreset(
                TabPadPreset(
                    id = GM_ID,
                    name = "GM Drums",
                    padChannel = 10,
                    bankBaseNotes = listOf(36, 52, 68, 84),
                    pads = gmPads
                )
            )
        }
    }

    fun getActivePresetId(): String = prefs.getString(KEY_ACTIVE_PRESET_ID, TabPadPreset.SITALA_808_ID) ?: TabPadPreset.SITALA_808_ID

    fun setActivePresetId(id: String) {
        prefs.edit().putString(KEY_ACTIVE_PRESET_ID, id).apply()
    }

    fun listPresets(): List<TabPadPreset> {
        val files = dir.listFiles { f -> f.isFile && f.extension == "json" } ?: return emptyList()
        return files.mapNotNull { file ->
            try {
                PresetSerializer.fromJson(file.readText())
            } catch (_: Throwable) {
                null
            }
        }.sortedWith(
            compareBy<TabPadPreset> { it.id != TabPadPreset.SITALA_808_ID }
                .thenBy { it.id != DEFAULT_ID }
                .thenBy { it.name.lowercase() }
        )
    }

    fun loadActivePreset(): TabPadPreset {
        val id = getActivePresetId()
        return loadPreset(id) ?: loadPreset(TabPadPreset.SITALA_808_ID) ?: loadPreset(DEFAULT_ID) ?: TabPadPreset.sitalaClean808()
    }

    fun loadPreset(id: String): TabPadPreset? {
        val file = fileFor(id)
        if (!file.exists()) return null
        return try {
            PresetSerializer.fromJson(file.readText())
        } catch (_: Throwable) {
            null
        }
    }

    fun savePreset(preset: TabPadPreset): TabPadPreset {
        val safeId = sanitizeId(preset.id)
        val normalized = preset.copy(id = safeId)
        val target = fileFor(safeId)
        val tmp = File(dir, "$safeId.json.tmp")
        tmp.writeText(PresetSerializer.toJson(normalized))
        if (!tmp.renameTo(target)) {
            target.writeText(tmp.readText())
            tmp.delete()
        }
        return normalized
    }

    fun createNewPreset(name: String, basedOn: TabPadPreset): TabPadPreset {
        val newId = "preset_" + UUID.randomUUID().toString().take(8)
        val created = savePreset(basedOn.copy(id = newId, name = name.ifBlank { "Custom Kit" }))
        setActivePresetId(created.id)
        return created
    }

    fun renamePreset(id: String, newName: String): TabPadPreset? {
        val existing = loadPreset(id) ?: return null
        return savePreset(existing.copy(name = newName.ifBlank { existing.name }))
    }

    fun duplicatePreset(id: String): TabPadPreset? {
        val existing = loadPreset(id) ?: return null
        return createNewPreset("${existing.name} Copy", existing)
    }

    fun deletePreset(id: String): Boolean {
        if (id == DEFAULT_ID || id == TabPadPreset.SITALA_808_ID) return false
        val deleted = fileFor(id).delete()
        if (deleted && getActivePresetId() == id) {
            setActivePresetId(TabPadPreset.SITALA_808_ID)
        }
        return deleted
    }

    fun exportPresetJson(id: String): String? = loadPreset(id)?.let { PresetSerializer.toJson(it) }

    fun importPresetJson(json: String): TabPadPreset {
        val parsed = PresetSerializer.fromJson(json)
        val targetId = if (parsed.id == DEFAULT_ID) {
            "imported_" + UUID.randomUUID().toString().take(8)
        } else {
            sanitizeId(parsed.id)
        }
        val saved = savePreset(parsed.copy(id = targetId))
        setActivePresetId(saved.id)
        return saved
    }

    private fun fileFor(id: String): File = File(dir, "${sanitizeId(id)}.json")

    private fun sanitizeId(id: String): String {
        val cleaned = id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return cleaned.ifBlank { "preset_${BankId.A.index}" }
    }
}
