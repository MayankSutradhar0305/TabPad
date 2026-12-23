package com.tabpad.midi

import android.content.Context
import com.tabpad.core.AppPage
import com.tabpad.core.AppTheme
import com.tabpad.core.BankId
import com.tabpad.core.ChordMode
import com.tabpad.core.RepeatRate
import com.tabpad.core.ScaleType
import com.tabpad.core.TempoSource
import com.tabpad.core.VelocityMode

class AppSettingsStore(context: Context) {
    companion object {
        private const val PREFS_NAME = "tabpad_ui_prefs"
        private const val KEY_UNBUFFERED = "unbuffered_dispatch"
        private const val KEY_DEBUG_OVERLAY = "debug_overlay"
        private const val KEY_PAD_CHANNEL = "pad_channel"
        private const val KEY_FADER_CHANNEL = "fader_channel"
        private const val KEY_FIXED_VELOCITY = "fixed_velocity"
        private const val KEY_VELOCITY_MODE = "velocity_mode"
        private const val KEY_INVERT_POSITION = "invert_position_vel"
        private const val KEY_PALM_REJECTION = "palm_rejection_enabled"
        private const val KEY_PALM_THRESHOLD_PX = "palm_threshold_px"
        private const val KEY_HAPTICS = "haptics_enabled"
        private const val KEY_ACTIVE_BANK = "active_bank"
        private const val KEY_BANK_BASE_PREFIX = "bank_base_"
        private const val KEY_BPM_TENTHS = "bpm_tenths"
        private const val KEY_REPEAT_RATE = "repeat_rate"
        private const val KEY_REPEAT_TRIPLET = "repeat_triplet"
        private const val KEY_REPEAT_HOLD = "repeat_hold"
        private const val KEY_TEMPO_SOURCE = "tempo_source"
        private const val KEY_XY_SPRING = "xy_spring"
        private const val KEY_AFTERTOUCH_MODE = "aftertouch_mode"
        private const val KEY_CONTACT_SOFT = "contact_soft_px"
        private const val KEY_CONTACT_HARD = "contact_hard_px"
        private const val KEY_MIRRORED = "mirrored_layout"
        private const val KEY_14BIT_FADERS = "fourteen_bit_faders"
        private const val KEY_LAST_PAGE = "last_page"
        private const val KEY_THEME = "app_theme"
        private const val KEY_FEEDBACK_FOLLOW = "reaper_feedback_follow"
        private const val KEY_WIFI_HOST = "wifi_rtp_host"
        private const val KEY_WIFI_PORT = "wifi_rtp_port"
        private const val KEY_KEYS_ROOT = "keys_root"
        private const val KEY_KEYS_OCTAVE = "keys_octave"
        private const val KEY_KEYS_SCALE = "keys_scale"
        private const val KEY_KEYS_CHORD = "keys_chord"
        private const val KEY_MIXER_FADERS_CSV = "mixer_faders_csv"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isUnbufferedDispatchEnabled(): Boolean = prefs.getBoolean(KEY_UNBUFFERED, true)
    fun setUnbufferedDispatchEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_UNBUFFERED, enabled).apply()

    fun isDebugOverlayEnabled(): Boolean = prefs.getBoolean(KEY_DEBUG_OVERLAY, false)
    fun setDebugOverlayEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_DEBUG_OVERLAY, enabled).apply()

    fun getPadChannel(): Int = prefs.getInt(KEY_PAD_CHANNEL, 10).coerceIn(1, 16)
    fun setPadChannel(channel: Int) = prefs.edit().putInt(KEY_PAD_CHANNEL, channel.coerceIn(1, 16)).apply()

    fun getFaderChannel(): Int = prefs.getInt(KEY_FADER_CHANNEL, 1).coerceIn(1, 16)
    fun setFaderChannel(channel: Int) = prefs.edit().putInt(KEY_FADER_CHANNEL, channel.coerceIn(1, 16)).apply()

    fun getFixedVelocity(): Int = prefs.getInt(KEY_FIXED_VELOCITY, 100).coerceIn(1, 127)
    fun setFixedVelocity(vel: Int) = prefs.edit().putInt(KEY_FIXED_VELOCITY, vel.coerceIn(1, 127)).apply()

    fun getVelocityMode(): VelocityMode = VelocityMode.fromCode(prefs.getInt(KEY_VELOCITY_MODE, VelocityMode.FIXED.code))
    fun setVelocityMode(mode: VelocityMode) = prefs.edit().putInt(KEY_VELOCITY_MODE, mode.code).apply()

    fun isInvertPositionVelocity(): Boolean = prefs.getBoolean(KEY_INVERT_POSITION, false)
    fun setInvertPositionVelocity(invert: Boolean) = prefs.edit().putBoolean(KEY_INVERT_POSITION, invert).apply()

    fun isPalmRejectionEnabled(): Boolean = prefs.getBoolean(KEY_PALM_REJECTION, true)
    fun setPalmRejectionEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_PALM_REJECTION, enabled).apply()

    fun getPalmThresholdPx(): Float = prefs.getFloat(KEY_PALM_THRESHOLD_PX, 110f).coerceIn(40f, 300f)
    fun setPalmThresholdPx(px: Float) = prefs.edit().putFloat(KEY_PALM_THRESHOLD_PX, px.coerceIn(40f, 300f)).apply()

    fun isHapticsEnabled(): Boolean = prefs.getBoolean(KEY_HAPTICS, false)
    fun setHapticsEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_HAPTICS, enabled).apply()

    fun getActiveBank(): BankId = BankId.fromIndex(prefs.getInt(KEY_ACTIVE_BANK, 0))
    fun setActiveBank(bank: BankId) = prefs.edit().putInt(KEY_ACTIVE_BANK, bank.index).apply()

    fun getBankBaseNote(bank: BankId): Int =
        prefs.getInt("$KEY_BANK_BASE_PREFIX${bank.letter}", bank.defaultBaseNote).coerceIn(0, 112)
    fun setBankBaseNote(bank: BankId, baseNote: Int) =
        prefs.edit().putInt("$KEY_BANK_BASE_PREFIX${bank.letter}", baseNote.coerceIn(0, 112)).apply()

    fun getBpmTenths(): Int = prefs.getInt(KEY_BPM_TENTHS, 1200).coerceIn(200, 3000)
    fun setBpmTenths(tenths: Int) = prefs.edit().putInt(KEY_BPM_TENTHS, tenths.coerceIn(200, 3000)).apply()

    fun getRepeatRate(): RepeatRate = RepeatRate.fromCode(prefs.getInt(KEY_REPEAT_RATE, RepeatRate.SIXTEENTH.code))
    fun setRepeatRate(rate: RepeatRate) = prefs.edit().putInt(KEY_REPEAT_RATE, rate.code).apply()

    fun isRepeatTriplet(): Boolean = prefs.getBoolean(KEY_REPEAT_TRIPLET, false)
    fun setRepeatTriplet(triplet: Boolean) = prefs.edit().putBoolean(KEY_REPEAT_TRIPLET, triplet).apply()

    fun isRepeatHold(): Boolean = prefs.getBoolean(KEY_REPEAT_HOLD, false)
    fun setRepeatHold(hold: Boolean) = prefs.edit().putBoolean(KEY_REPEAT_HOLD, hold).apply()

    fun getTempoSource(): TempoSource = TempoSource.fromCode(prefs.getInt(KEY_TEMPO_SOURCE, TempoSource.MANUAL.code))
    fun setTempoSource(source: TempoSource) = prefs.edit().putInt(KEY_TEMPO_SOURCE, source.code).apply()

    fun isXySpringToCenter(): Boolean = prefs.getBoolean(KEY_XY_SPRING, false)
    fun setXySpringToCenter(spring: Boolean) = prefs.edit().putBoolean(KEY_XY_SPRING, spring).apply()

    fun getAftertouchMode(): Int = prefs.getInt(KEY_AFTERTOUCH_MODE, 0).coerceIn(0, 2)
    fun setAftertouchMode(mode: Int) = prefs.edit().putInt(KEY_AFTERTOUCH_MODE, mode.coerceIn(0, 2)).apply()

    fun getContactSoftPx(): Float = prefs.getFloat(KEY_CONTACT_SOFT, 10f).coerceIn(2f, 120f)
    fun setContactSoftPx(px: Float) = prefs.edit().putFloat(KEY_CONTACT_SOFT, px.coerceIn(2f, 120f)).apply()

    fun getContactHardPx(): Float = prefs.getFloat(KEY_CONTACT_HARD, 55f).coerceIn(5f, 200f)
    fun setContactHardPx(px: Float) = prefs.edit().putFloat(KEY_CONTACT_HARD, px.coerceIn(5f, 200f)).apply()

    fun isMirroredLayout(): Boolean = prefs.getBoolean(KEY_MIRRORED, false)
    fun setMirroredLayout(mirrored: Boolean) = prefs.edit().putBoolean(KEY_MIRRORED, mirrored).apply()

    fun isFourteenBitFaders(): Boolean = prefs.getBoolean(KEY_14BIT_FADERS, false)
    fun setFourteenBitFaders(enabled: Boolean) = prefs.edit().putBoolean(KEY_14BIT_FADERS, enabled).apply()

    fun getLastPage(): AppPage = AppPage.fromName(prefs.getString(KEY_LAST_PAGE, AppPage.PADS.name) ?: AppPage.PADS.name)
    fun setLastPage(page: AppPage) = prefs.edit().putString(KEY_LAST_PAGE, page.name).apply()

    fun getAppTheme(): AppTheme = AppTheme.fromId(prefs.getString(KEY_THEME, AppTheme.OBSIDIAN.id) ?: AppTheme.OBSIDIAN.id)
    fun setAppTheme(theme: AppTheme) = prefs.edit().putString(KEY_THEME, theme.id).apply()

    fun isFeedbackFollowEnabled(): Boolean = prefs.getBoolean(KEY_FEEDBACK_FOLLOW, true)
    fun setFeedbackFollowEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_FEEDBACK_FOLLOW, enabled).apply()

    fun getWifiHost(): String = prefs.getString(KEY_WIFI_HOST, "192.168.1.100") ?: "192.168.1.100"
    fun setWifiHost(host: String) = prefs.edit().putString(KEY_WIFI_HOST, host.trim()).apply()

    fun getWifiPort(): Int = prefs.getInt(KEY_WIFI_PORT, 5004).coerceIn(1024, 65534)
    fun setWifiPort(port: Int) = prefs.edit().putInt(KEY_WIFI_PORT, port.coerceIn(1024, 65534)).apply()

    fun getKeysRoot(): Int = prefs.getInt(KEY_KEYS_ROOT, 0).coerceIn(0, 11)
    fun setKeysRoot(root: Int) = prefs.edit().putInt(KEY_KEYS_ROOT, root.coerceIn(0, 11)).apply()

    fun getKeysOctave(): Int = prefs.getInt(KEY_KEYS_OCTAVE, 3).coerceIn(0, 8)
    fun setKeysOctave(oct: Int) = prefs.edit().putInt(KEY_KEYS_OCTAVE, oct.coerceIn(0, 8)).apply()

    fun getKeysScale(): ScaleType = ScaleType.fromId(prefs.getString(KEY_KEYS_SCALE, ScaleType.MINOR.id) ?: ScaleType.MINOR.id)
    fun setKeysScale(scale: ScaleType) = prefs.edit().putString(KEY_KEYS_SCALE, scale.id).apply()

    fun getKeysChord(): ChordMode = ChordMode.fromCode(prefs.getInt(KEY_KEYS_CHORD, ChordMode.SINGLE.code))
    fun setKeysChord(chord: ChordMode) = prefs.edit().putInt(KEY_KEYS_CHORD, chord.code).apply()

    fun getMixerFaders(defaults: IntArray): IntArray {
        val csv = prefs.getString(KEY_MIXER_FADERS_CSV, null) ?: return defaults
        val parts = csv.split(',')
        if (parts.size != 8) return defaults
        return IntArray(8) { idx -> parts[idx].toIntOrNull()?.coerceIn(0, 127) ?: defaults[idx] }
    }

    fun setMixerFaders(values: IntArray) {
        if (values.size == 8) {
            prefs.edit().putString(KEY_MIXER_FADERS_CSV, values.joinToString(",")).apply()
        }
    }
}
