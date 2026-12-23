package com.tabpad.midi.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import com.tabpad.core.AppPage
import com.tabpad.core.BankId
import com.tabpad.core.EngineTelemetry
import com.tabpad.core.LatencyStatsSnapshot
import com.tabpad.core.LayoutBundleSerializer
import com.tabpad.core.LinkStatus
import com.tabpad.core.MidiDeviceDescriptor
import com.tabpad.core.MidiEncoder
import com.tabpad.core.NoteTriggerMode
import com.tabpad.core.PanelStateSnapshot
import com.tabpad.core.PanelUndoHistory
import com.tabpad.core.RepeatMath
import com.tabpad.core.RepeatRate
import com.tabpad.core.SendPath
import com.tabpad.core.TabPadLayoutBundle
import com.tabpad.core.TabPadPreset
import com.tabpad.core.TempoSource
import com.tabpad.core.VelocityMode
import com.tabpad.midi.AppSettingsStore
import com.tabpad.midi.BleMidiTransport
import com.tabpad.midi.BleScanCandidate
import com.tabpad.midi.NativeMidiBridge
import com.tabpad.midi.PresetRepository
import com.tabpad.midi.RtpMidiTransport
import com.tabpad.midi.UsbMidiTransport
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun TabPadAppScreen(
    transport: UsbMidiTransport,
    bleTransport: BleMidiTransport,
    rtpTransport: RtpMidiTransport,
    wifiStatusMessage: String,
    settingsStore: AppSettingsStore,
    presetRepository: PresetRepository,
    onRequestBlePermissions: () -> Unit,
    onExportJsonDocument: (fileName: String, json: String) -> Unit,
    onImportJsonDocument: ((String) -> Unit) -> Unit,
    onPadViewReady: (PadGridView?) -> Unit,
    onKeysViewReady: (KeysGridView?) -> Unit
) {
    var appTheme by remember { mutableStateOf(settingsStore.getAppTheme()) }
    TabPadColors.applyTheme(appTheme)

    MaterialTheme(colorScheme = buildDarkColorScheme(appTheme)) {
        val status by transport.status.collectAsState()
        val linkType by transport.linkType.collectAsState()
        val activeDevice by transport.activeDevice.collectAsState()
        val devices by transport.availableDevices.collectAsState()
        val telemetry by transport.telemetry.collectAsState()

        var activePreset by remember { mutableStateOf(presetRepository.loadActivePreset()) }
        var presetList by remember { mutableStateOf(presetRepository.listPresets()) }

        var currentPage by remember { mutableStateOf(settingsStore.getLastPage()) }
        var activeBank by remember { mutableStateOf(settingsStore.getActiveBank()) }

        var padChannel by remember { mutableIntStateOf(activePreset.padChannel) }
        var faderChannel by remember { mutableIntStateOf(activePreset.faderChannel) }
        var fixedVelocity by remember { mutableIntStateOf(activePreset.fixedVelocity) }
        var velocityMode by remember { mutableStateOf(activePreset.velocityMode) }
        var fullLevelToggle by remember { mutableStateOf(velocityMode == VelocityMode.FULL_LEVEL) }
        var sixteenLevelsToggle by remember { mutableStateOf(velocityMode == VelocityMode.SIXTEEN_LEVELS) }
        var noteRepeatToggle by remember { mutableStateOf(false) }
        var repeatHoldToggle by remember { mutableStateOf(activePreset.repeatHold) }
        var repeatRate by remember { mutableStateOf(activePreset.repeatRate) }
        var repeatTriplet by remember { mutableStateOf(activePreset.repeatTriplet) }
        var bpmTenths by remember { mutableIntStateOf(activePreset.bpmTenths) }
        var tempoSource by remember { mutableStateOf(activePreset.tempoSource) }
        var bankBaseNotes by remember { mutableStateOf(activePreset.bankBaseNotes.toIntArray()) }
        var padOctaveOffset by remember { mutableIntStateOf(activePreset.padOctaveOffset) }
        var invertPosVel by remember { mutableStateOf(activePreset.invertPositionVelocity) }
        var xySpringToCenter by remember { mutableStateOf(activePreset.xySpringToCenter) }

        var aftertouchMode by remember { mutableIntStateOf(settingsStore.getAftertouchMode()) }
        var contactSoftPx by remember { mutableFloatStateOf(settingsStore.getContactSoftPx()) }
        var contactHardPx by remember { mutableFloatStateOf(settingsStore.getContactHardPx()) }
        var mirroredLayout by remember { mutableStateOf(settingsStore.isMirroredLayout()) }
        var fourteenBitFaders by remember { mutableStateOf(settingsStore.isFourteenBitFaders()) }
        var feedbackFollowEnabled by remember { mutableStateOf(settingsStore.isFeedbackFollowEnabled()) }

        var keysRoot by remember { mutableIntStateOf(settingsStore.getKeysRoot()) }
        var keysOctave by remember { mutableIntStateOf(settingsStore.getKeysOctave()) }
        var keysScale by remember { mutableStateOf(settingsStore.getKeysScale()) }
        var keysChord by remember { mutableStateOf(settingsStore.getKeysChord()) }
        var keysHold by remember { mutableStateOf(false) }

        var editMode by remember { mutableStateOf(false) }
        var selectedPadIndex by remember { mutableIntStateOf(0) }
        var editingGlobalPadIdx by remember { mutableIntStateOf(-1) }

        var palmRejection by remember { mutableStateOf(settingsStore.isPalmRejectionEnabled()) }
        var palmThresholdPx by remember { mutableFloatStateOf(settingsStore.getPalmThresholdPx()) }
        var lastPalmMajorPx by remember { mutableFloatStateOf(0f) }
        var unbuffered by remember { mutableStateOf(settingsStore.isUnbufferedDispatchEnabled()) }
        var debugOverlay by remember { mutableStateOf(settingsStore.isDebugOverlayEnabled()) }
        var hapticsEnabled by remember { mutableStateOf(settingsStore.isHapticsEnabled()) }
        var sendPath by remember { mutableStateOf(transport.currentSendPath()) }
        var screenLocked by remember { mutableStateOf(false) }
        var lastStatusLine by remember { mutableStateOf("${activePreset.name} · ch$padChannel · vel $fixedVelocity") }

        var recLit by remember { mutableStateOf(false) }
        var playLit by remember { mutableStateOf(false) }
        var loopLit by remember { mutableStateOf(true) }
        var metLit by remember { mutableStateOf(false) }

        var faderValues by remember { mutableStateOf(settingsStore.getMixerFaders(activePreset.mixerFaders.toIntArray())) }
        var faderSyncGen by remember { mutableIntStateOf(0) }
        val rxFadersTmp = remember { IntArray(8) }
        var muteStates by remember { mutableStateOf(BooleanArray(8)) }
        var soloStates by remember { mutableStateOf(BooleanArray(8)) }
        var armStates by remember { mutableStateOf(BooleanArray(8)) }
        var xyX by remember { mutableIntStateOf(64) }
        var xyY by remember { mutableIntStateOf(64) }
        var pitchVal by remember { mutableIntStateOf(8192) }
        var modVal by remember { mutableIntStateOf(0) }

        val tapTimestampsMs = remember { LongArray(6) }
        var tapCount by remember { mutableIntStateOf(0) }

        var showDevicePicker by remember { mutableStateOf(false) }
        var showUsbGuide by remember { mutableStateOf(false) }
        var showBpmDialog by remember { mutableStateOf(false) }
        var showPresetsDialog by remember { mutableStateOf(false) }
        var showContactCalibration by remember { mutableStateOf(false) }
        var showBlePairing by remember { mutableStateOf(false) }
        var showMidiMonitor by remember { mutableStateOf(false) }
        var showLatencyTool by remember { mutableStateOf(false) }
        var showReaperWizard by remember { mutableStateOf(false) }
        var showWifiRtpDialog by remember { mutableStateOf(false) }

        var bleCandidates by remember { mutableStateOf<List<BleScanCandidate>>(emptyList()) }
        var bleScanStatus by remember { mutableStateOf("Tap SCAN BLE MIDI to discover wireless peripherals.") }

        var padGridRef by remember { mutableStateOf<PadGridView?>(null) }
        var deliveryStats by remember { mutableStateOf(LatencyStatsSnapshot()) }
        var handoffStats by remember { mutableStateOf(LatencyStatsSnapshot()) }
        var nowMonoNs by remember { mutableLongStateOf(0L) }
        val panelUndoHistory = remember { PanelUndoHistory(maxSteps = 40) }
        var canUndoPanel by remember { mutableStateOf(false) }
        val auditionScope = rememberCoroutineScope()

        fun syncNativeRepeatConfig(
            bpm: Int = bpmTenths,
            rate: RepeatRate = repeatRate,
            trip: Boolean = repeatTriplet,
            src: TempoSource = tempoSource
        ) {
            NativeMidiBridge.nativeConfigureRepeat(bpm, rate.code, trip, src.code)
        }

        fun persistPresetChanges(updated: TabPadPreset) {
            activePreset = presetRepository.savePreset(updated)
            presetList = presetRepository.listPresets()
        }

        fun applyLoadedPreset(loaded: TabPadPreset) {
            presetRepository.setActivePresetId(loaded.id)
            activePreset = loaded
            padChannel = loaded.padChannel
            faderChannel = loaded.faderChannel
            fixedVelocity = loaded.fixedVelocity
            velocityMode = loaded.velocityMode
            fullLevelToggle = loaded.velocityMode == VelocityMode.FULL_LEVEL
            sixteenLevelsToggle = loaded.velocityMode == VelocityMode.SIXTEEN_LEVELS
            invertPosVel = loaded.invertPositionVelocity
            bankBaseNotes = loaded.bankBaseNotes.toIntArray()
            padOctaveOffset = loaded.padOctaveOffset
            bpmTenths = loaded.bpmTenths
            repeatRate = loaded.repeatRate
            repeatTriplet = loaded.repeatTriplet
            repeatHoldToggle = loaded.repeatHold
            tempoSource = loaded.tempoSource
            xySpringToCenter = loaded.xySpringToCenter
            faderValues = loaded.mixerFaders.toIntArray()
            settingsStore.setMixerFaders(faderValues)
            faderSyncGen++
            panelUndoHistory.clear()
            canUndoPanel = false
            syncNativeRepeatConfig(loaded.bpmTenths, loaded.repeatRate, loaded.repeatTriplet, loaded.tempoSource)
            lastStatusLine = "${loaded.name} · ch${loaded.padChannel} · vel ${loaded.fixedVelocity}"
        }

        fun commitPanelEdit(nextPreset: TabPadPreset, nextKeysOctave: Int = keysOctave, recordUndo: Boolean = true) {
            if (recordUndo) {
                panelUndoHistory.push(
                    PanelStateSnapshot(
                        preset = activePreset.copy(
                            padChannel = padChannel,
                            faderChannel = faderChannel,
                            fixedVelocity = fixedVelocity,
                            bankBaseNotes = bankBaseNotes.toList(),
                            padOctaveOffset = padOctaveOffset
                        ),
                        keysOctave = keysOctave
                    )
                )
                canUndoPanel = panelUndoHistory.canUndo
            }
            padGridRef?.releaseAllActiveNotes()
            padChannel = nextPreset.padChannel
            faderChannel = nextPreset.faderChannel
            fixedVelocity = nextPreset.fixedVelocity
            bankBaseNotes = nextPreset.bankBaseNotes.toIntArray()
            padOctaveOffset = nextPreset.padOctaveOffset
            val clampedKeysOct = nextKeysOctave.coerceIn(0, 8)
            if (clampedKeysOct != keysOctave) {
                keysOctave = clampedKeysOct
                settingsStore.setKeysOctave(clampedKeysOct)
            }
            persistPresetChanges(nextPreset)
        }

        fun shiftWholePanelOctave(delta: Int) {
            val nextPadOct = TabPadPreset.clampOctaveOffset(padOctaveOffset + delta)
            val actualDelta = nextPadOct - padOctaveOffset
            if (actualDelta == 0) return
            val nextKeysOct = (keysOctave + actualDelta).coerceIn(0, 8)
            commitPanelEdit(
                nextPreset = activePreset.copy(padOctaveOffset = nextPadOct),
                nextKeysOctave = nextKeysOct,
                recordUndo = true
            )
            lastStatusLine = "PANEL OCT ${if (nextPadOct > 0) "+" else ""}$nextPadOct · KEYS OCT $nextKeysOct"
        }

        fun undoLastPanelEdit() {
            val snap = panelUndoHistory.pop() ?: return
            canUndoPanel = panelUndoHistory.canUndo
            commitPanelEdit(nextPreset = snap.preset, nextKeysOctave = snap.keysOctave, recordUndo = false)
            lastStatusLine = "UNDONE · OCT ${if (snap.preset.padOctaveOffset > 0) "+" else ""}${snap.preset.padOctaveOffset}"
        }

        fun resetPanelToDefaults() {
            val factoryPreset = TabPadPreset.factoryDefaultPanel(activePreset)
            commitPanelEdit(nextPreset = factoryPreset, nextKeysOctave = 3, recordUndo = true)
            lastStatusLine = "RESET TO DEFAULTS · UNDO READY"
        }

        fun auditionMidiNote(effNote: Int, channel: Int) {
            val statusOn = MidiEncoder.STATUS_NOTE_ON or MidiEncoder.clampChannelIndex(channel)
            val statusOff = MidiEncoder.STATUS_NOTE_OFF or MidiEncoder.clampChannelIndex(channel)
            val n = effNote.coerceIn(0, 127)
            NativeMidiBridge.nativeSubmitShortMessage(statusOn, n, fixedVelocity.coerceIn(1, 127), 3, false, 0)
            auditionScope.launch {
                delay(175L)
                NativeMidiBridge.nativeSubmitShortMessage(statusOff, n, 0, 3, false, 0)
            }
        }

        fun applyImportedLayoutBundle(bundle: TabPadLayoutBundle) {
            appTheme = bundle.theme
            TabPadColors.applyTheme(bundle.theme)
            settingsStore.setAppTheme(bundle.theme)

            mirroredLayout = bundle.mirroredLayout
            settingsStore.setMirroredLayout(bundle.mirroredLayout)

            fourteenBitFaders = bundle.fourteenBitFaders
            settingsStore.setFourteenBitFaders(bundle.fourteenBitFaders)

            activeBank = bundle.activeBank
            settingsStore.setActiveBank(bundle.activeBank)

            keysRoot = bundle.keysRoot
            settingsStore.setKeysRoot(bundle.keysRoot)
            keysOctave = bundle.keysOctave
            settingsStore.setKeysOctave(bundle.keysOctave)
            keysScale = bundle.keysScale
            settingsStore.setKeysScale(bundle.keysScale)
            keysChord = bundle.keysChord
            settingsStore.setKeysChord(bundle.keysChord)

            aftertouchMode = bundle.aftertouchMode
            settingsStore.setAftertouchMode(bundle.aftertouchMode)
            palmRejection = bundle.palmRejectionEnabled
            settingsStore.setPalmRejectionEnabled(bundle.palmRejectionEnabled)
            palmThresholdPx = bundle.palmThresholdPx
            settingsStore.setPalmThresholdPx(bundle.palmThresholdPx)
            contactSoftPx = bundle.contactSoftPx
            settingsStore.setContactSoftPx(bundle.contactSoftPx)
            contactHardPx = bundle.contactHardPx
            settingsStore.setContactHardPx(bundle.contactHardPx)

            val savedPreset = presetRepository.savePreset(bundle.preset)
            applyLoadedPreset(savedPreset)
            presetList = presetRepository.listPresets()
        }

        LaunchedEffect(Unit) {
            syncNativeRepeatConfig()
        }

        LaunchedEffect(padChannel, faderChannel, activeBank, bankBaseNotes, padOctaveOffset) {
            NativeMidiBridge.nativeConfigureFeedbackMapping(
                padChannel,
                faderChannel,
                (bankBaseNotes[activeBank.index] + padOctaveOffset * 12).coerceIn(0, 112)
            )
        }

        LaunchedEffect(debugOverlay, currentPage, padGridRef, showLatencyTool, feedbackFollowEnabled) {
            while (isActive) {
                nowMonoNs = NativeMidiBridge.nativeNowMonotonicNs()
                if (feedbackFollowEnabled) {
                    val dirty = NativeMidiBridge.nativeReadRxFaderFeedback(rxFadersTmp)
                    if (dirty != 0) {
                        val updated = faderValues.copyOf()
                        for (i in 0 until 8) {
                            if ((dirty and (1 shl i)) != 0) {
                                updated[i] = rxFadersTmp[i].coerceIn(0, 127)
                            }
                        }
                        faderValues = updated
                        settingsStore.setMixerFaders(updated)
                        faderSyncGen++
                    }
                }
                if (debugOverlay || currentPage == AppPage.SETTINGS || showLatencyTool) {
                    padGridRef?.let { pv ->
                        deliveryStats = pv.readDeliveryMsStats()
                        handoffStats = pv.readHandoffUsStats()
                    }
                }
                delay(75L)
            }
        }

        val bankStart = activeBank.index * 16
        val bankCustomNotes = remember(activeBank, activePreset, padOctaveOffset) {
            IntArray(16) { idx -> TabPadPreset.effectivePadNote(activePreset.pads[bankStart + idx].note, padOctaveOffset) }
        }
        val bankCustomLabels = remember(activeBank, activePreset) { Array(16) { idx -> activePreset.pads[bankStart + idx].label } }
        val bankCustomChannels = remember(activeBank, activePreset, padChannel) { IntArray(16) { idx -> activePreset.pads[bankStart + idx].channel ?: padChannel } }
        val bankCustomColors = remember(activeBank, activePreset) { IntArray(16) { idx -> activePreset.pads[bankStart + idx].colorArgb?.toInt() ?: 0 } }
        val bankCustomModes = remember(activeBank, activePreset) { Array(16) { idx -> activePreset.pads[bankStart + idx].triggerMode } }

        val effectiveDisplayBpmTenths = if (tempoSource == TempoSource.REAPER_CLOCK && telemetry.bpmTenths > 0) {
            telemetry.bpmTenths
        } else {
            bpmTenths
        }

        val fbTransMask = if (feedbackFollowEnabled) telemetry.transportFeedbackMask else 0
        val effectivePlayLit = if (feedbackFollowEnabled && fbTransMask != 0) ((fbTransMask and 1) != 0 && (fbTransMask and 2) == 0) else playLit
        val effectiveRecLit = recLit || (feedbackFollowEnabled && (fbTransMask and 4) != 0)
        val effectiveLoopLit = loopLit || (feedbackFollowEnabled && (fbTransMask and 8) != 0)
        val effectiveMetLit = metLit || (feedbackFollowEnabled && (fbTransMask and 16) != 0)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(TabPadColors.BgBlack)
                .displayCutoutPadding()
        ) {
            Phase4TopBar(
                status = status,
                currentPage = currentPage,
                telemetry = telemetry,
                nowMonoNs = nowMonoNs,
                screenLocked = screenLocked,
                bpmTenths = effectiveDisplayBpmTenths,
                tempoSource = tempoSource,
                recLit = effectiveRecLit,
                playLit = effectivePlayLit,
                loopLit = effectiveLoopLit,
                metLit = effectiveMetLit,
                onSelectPage = { page ->
                    if (!screenLocked) {
                        currentPage = page
                        settingsStore.setLastPage(page)
                    }
                },
                onStatusClick = {
                    if (!screenLocked) {
                        when (status) {
                            LinkStatus.CABLE_NOT_MIDI, LinkStatus.NO_DEVICE -> showUsbGuide = true
                            else -> {
                                currentPage = AppPage.SETTINGS
                                settingsStore.setLastPage(AppPage.SETTINGS)
                            }
                        }
                    }
                },
                onTransportCc = { cc, pressed ->
                    val statusByte = MidiEncoder.STATUS_CONTROL_CHANGE or MidiEncoder.clampChannelIndex(faderChannel)
                    NativeMidiBridge.nativeSubmitShortMessage(statusByte, cc, if (pressed) 127 else 0, 3, false, 0)
                    if (pressed) {
                        when (cc) {
                            104 -> recLit = !recLit
                            102 -> playLit = !playLit
                            103 -> { playLit = false; recLit = false }
                            105 -> loopLit = !loopLit
                            106 -> metLit = !metLit
                        }
                    }
                },
                onBpmClick = { if (!screenLocked) showBpmDialog = true },
                onTapClick = {
                    if (!screenLocked) {
                        val now = System.currentTimeMillis()
                        if (tapCount > 0 && (now - tapTimestampsMs[tapCount - 1]) > 2500L) tapCount = 0
                        if (tapCount < tapTimestampsMs.size) {
                            tapTimestampsMs[tapCount++] = now
                        } else {
                            for (i in 0 until tapTimestampsMs.size - 1) tapTimestampsMs[i] = tapTimestampsMs[i + 1]
                            tapTimestampsMs[tapTimestampsMs.size - 1] = now
                        }
                        val nextTenths = RepeatMath.computeTapTempoTenths(tapTimestampsMs, tapCount)
                        if (nextTenths != null) {
                            bpmTenths = nextTenths
                            tempoSource = TempoSource.TAP
                            syncNativeRepeatConfig(bpm = nextTenths, src = TempoSource.TAP)
                            persistPresetChanges(activePreset.copy(bpmTenths = nextTenths, tempoSource = TempoSource.TAP))
                        }
                    }
                },
                onToggleLockLongPress = { screenLocked = !screenLocked },
                onSettingsClick = {
                    if (!screenLocked) {
                        currentPage = if (currentPage == AppPage.SETTINGS) AppPage.PADS else AppPage.SETTINGS
                        settingsStore.setLastPage(currentPage)
                    }
                }
            )

            HorizontalDivider(color = TabPadColors.DividerDark, thickness = 1.dp)

            Box(modifier = Modifier.fillMaxSize().background(TabPadColors.BgBlack)) {
                when (currentPage) {
                    AppPage.PADS -> {
                        PadsWorkspace(
                            activeBank = activeBank,
                            bankBaseNotes = bankBaseNotes,
                            padOctaveOffset = padOctaveOffset,
                            canUndoPanel = canUndoPanel,
                            padChannel = padChannel,
                            faderChannel = faderChannel,
                            fixedVelocity = fixedVelocity,
                            velocityMode = velocityMode,
                            fullLevelToggle = fullLevelToggle,
                            sixteenLevelsToggle = sixteenLevelsToggle,
                            noteRepeatToggle = noteRepeatToggle,
                            repeatHoldToggle = repeatHoldToggle,
                            repeatRate = repeatRate,
                            repeatTriplet = repeatTriplet,
                            bpmTenths = effectiveDisplayBpmTenths,
                            editMode = editMode,
                            selectedPadIndex = selectedPadIndex,
                            invertPosVel = invertPosVel,
                            contactSoftPx = contactSoftPx,
                            contactHardPx = contactHardPx,
                            aftertouchMode = aftertouchMode,
                            unbuffered = unbuffered,
                            palmRejection = palmRejection,
                            palmThresholdPx = palmThresholdPx,
                            hapticsEnabled = hapticsEnabled,
                            mirroredLayout = mirroredLayout,
                            externalFeedbackMask = if (feedbackFollowEnabled) telemetry.externalPadFeedbackMask else 0,
                            xySpring = xySpringToCenter,
                            xyCcX = activePreset.xyCcX,
                            xyCcY = activePreset.xyCcY,
                            modCc = activePreset.modCc,
                            screenLocked = screenLocked,
                            lastStatusLine = lastStatusLine,
                            pitchVal = pitchVal,
                            modVal = modVal,
                            xyX = xyX,
                            xyY = xyY,
                            customNotes = bankCustomNotes,
                            customLabels = bankCustomLabels,
                            customChannels = bankCustomChannels,
                            customColors = bankCustomColors,
                            customTriggerModes = bankCustomModes,
                            onSelectBank = { bank ->
                                if (!screenLocked) {
                                    activeBank = bank
                                    settingsStore.setActiveBank(bank)
                                }
                            },
                            onToggleFullLevel = {
                                if (!screenLocked) {
                                    fullLevelToggle = !fullLevelToggle
                                    if (fullLevelToggle) {
                                        sixteenLevelsToggle = false
                                        velocityMode = VelocityMode.FULL_LEVEL
                                    } else if (velocityMode == VelocityMode.FULL_LEVEL) {
                                        velocityMode = VelocityMode.FIXED
                                    }
                                    persistPresetChanges(activePreset.copy(velocityMode = velocityMode))
                                }
                            },
                            onToggleSixteenLevels = {
                                if (!screenLocked) {
                                    sixteenLevelsToggle = !sixteenLevelsToggle
                                    if (sixteenLevelsToggle) {
                                        fullLevelToggle = false
                                        velocityMode = VelocityMode.SIXTEEN_LEVELS
                                    } else if (velocityMode == VelocityMode.SIXTEEN_LEVELS) {
                                        velocityMode = VelocityMode.FIXED
                                    }
                                    persistPresetChanges(activePreset.copy(velocityMode = velocityMode))
                                }
                            },
                            onToggleNoteRepeat = { if (!screenLocked) noteRepeatToggle = !noteRepeatToggle },
                            onToggleRepeatHold = {
                                if (!screenLocked) {
                                    repeatHoldToggle = !repeatHoldToggle
                                    persistPresetChanges(activePreset.copy(repeatHold = repeatHoldToggle))
                                }
                            },
                            onSelectRepeatRate = { rate ->
                                if (!screenLocked) {
                                    repeatRate = rate
                                    syncNativeRepeatConfig(rate = rate)
                                    persistPresetChanges(activePreset.copy(repeatRate = rate))
                                }
                            },
                            onToggleTriplet = {
                                if (!screenLocked) {
                                    repeatTriplet = !repeatTriplet
                                    syncNativeRepeatConfig(trip = repeatTriplet)
                                    persistPresetChanges(activePreset.copy(repeatTriplet = repeatTriplet))
                                }
                            },
                            onToggleEdit = {
                                if (!screenLocked) {
                                    editMode = !editMode
                                    lastStatusLine = if (editMode) "EDIT · tap pad for Piano Roll" else "ch$padChannel · pad ${selectedPadIndex + 1} · vel $fixedVelocity"
                                }
                            },
                            onShiftPanelOctave = { delta ->
                                if (!screenLocked) shiftWholePanelOctave(delta)
                            },
                            onUndoPanelEdit = {
                                if (!screenLocked) undoLastPanelEdit()
                            },
                            onResetPanelDefaults = {
                                if (!screenLocked) resetPanelToDefaults()
                            },
                            onPanic = {
                                padGridRef?.releaseAllActiveNotes()
                                transport.panic()
                                lastStatusLine = "ALL NOTES OFF"
                            },
                            onSelectVelocityChip = { mode ->
                                if (!screenLocked) {
                                    velocityMode = mode
                                    fullLevelToggle = (mode == VelocityMode.FULL_LEVEL)
                                    sixteenLevelsToggle = (mode == VelocityMode.SIXTEEN_LEVELS)
                                    persistPresetChanges(activePreset.copy(velocityMode = mode))
                                }
                            },
                            onPitchChanged = { pitchVal = it },
                            onModChanged = { modVal = it },
                            onXyChanged = { x, y -> xyX = x; xyY = y },
                            onPadFeedback = { padIdx, note, ch, vel, selectedOnly ->
                                selectedPadIndex = padIdx
                                lastStatusLine = if (selectedOnly) "EDIT · pad ${padIdx + 1} · note $note (ch$ch)" else "ch$ch · note $note · vel $vel"
                            },
                            onPadEditRequested = { padIdx -> editingGlobalPadIdx = activeBank.index * 16 + padIdx },
                            onPalmRejected = { major -> lastPalmMajorPx = major },
                            onViewReady = { view ->
                                padGridRef = view
                                onPadViewReady(view)
                            }
                        )
                    }

                    AppPage.KEYS -> {
                        KeysPage(
                            channel1to16 = faderChannel,
                            rootPitchClass = keysRoot,
                            octave = keysOctave,
                            scaleType = keysScale,
                            chordMode = keysChord,
                            holdEnabled = keysHold,
                            velocityMode = velocityMode,
                            fixedVelocity = fixedVelocity,
                            contactSoftPx = contactSoftPx,
                            contactHardPx = contactHardPx,
                            aftertouchMode = aftertouchMode,
                            unbufferedDispatch = unbuffered,
                            palmRejection = palmRejection,
                            palmThresholdPx = palmThresholdPx,
                            hapticsEnabled = hapticsEnabled,
                            mirroredLayout = mirroredLayout,
                            onRootChange = { keysRoot = it; settingsStore.setKeysRoot(it) },
                            onOctaveChange = { keysOctave = it; settingsStore.setKeysOctave(it) },
                            onScaleChange = { keysScale = it; settingsStore.setKeysScale(it) },
                            onChordModeChange = { keysChord = it; settingsStore.setKeysChord(it) },
                            onHoldChange = { keysHold = it },
                            onViewReady = onKeysViewReady
                        )
                    }

                    AppPage.MIX -> {
                        MixPage(
                            faderChannel = faderChannel,
                            faderValues = faderValues,
                            faderLabels = activePreset.faderLabels,
                            faderExternalSyncGen = faderSyncGen,
                            muteStates = muteStates,
                            soloStates = soloStates,
                            armStates = armStates,
                            unbufferedDispatch = unbuffered,
                            fourteenBitFaders = fourteenBitFaders,
                            onFaderChanged = { track, val7 ->
                                val next = faderValues.copyOf()
                                next[track] = val7
                                faderValues = next
                                settingsStore.setMixerFaders(next)
                            },
                            onToggleMute = { track ->
                                val next = muteStates.copyOf()
                                next[track] = !next[track]
                                muteStates = next
                                val statusByte = MidiEncoder.STATUS_CONTROL_CHANGE or MidiEncoder.clampChannelIndex(2)
                                NativeMidiBridge.nativeSubmitShortMessage(statusByte, 20 + track, if (next[track]) 127 else 0, 3, false, 0)
                            },
                            onToggleSolo = { track ->
                                val next = soloStates.copyOf()
                                next[track] = !next[track]
                                soloStates = next
                                val statusByte = MidiEncoder.STATUS_CONTROL_CHANGE or MidiEncoder.clampChannelIndex(3)
                                NativeMidiBridge.nativeSubmitShortMessage(statusByte, 20 + track, if (next[track]) 127 else 0, 3, false, 0)
                            },
                            onToggleArm = { track ->
                                val next = armStates.copyOf()
                                next[track] = !next[track]
                                armStates = next
                                val statusByte = MidiEncoder.STATUS_CONTROL_CHANGE or MidiEncoder.clampChannelIndex(4)
                                NativeMidiBridge.nativeSubmitShortMessage(statusByte, 20 + track, if (next[track]) 127 else 0, 3, false, 0)
                            },
                            onTransportCc = { cc, pressed ->
                                val statusByte = MidiEncoder.STATUS_CONTROL_CHANGE or MidiEncoder.clampChannelIndex(faderChannel)
                                NativeMidiBridge.nativeSubmitShortMessage(statusByte, cc, if (pressed) 127 else 0, 3, false, 0)
                            }
                        )
                    }

                    AppPage.XY -> {
                        XyPage(
                            channel1to16 = faderChannel,
                            ccX = activePreset.xyCcX,
                            ccY = activePreset.xyCcY,
                            modCc = activePreset.modCc,
                            xVal = xyX,
                            yVal = xyY,
                            pitchVal = pitchVal,
                            modVal = modVal,
                            springToCenter = xySpringToCenter,
                            unbufferedDispatch = unbuffered,
                            mirroredLayout = mirroredLayout,
                            onXyChanged = { x, y -> xyX = x; xyY = y },
                            onSpringChange = { spr ->
                                xySpringToCenter = spr
                                persistPresetChanges(activePreset.copy(xySpringToCenter = spr))
                            },
                            onPitchChanged = { pitchVal = it },
                            onModChanged = { modVal = it }
                        )
                    }

                    AppPage.SETTINGS -> {
                        SettingsScreen(
                            status = status,
                            linkType = linkType,
                            activeDevice = activeDevice,
                            activePreset = activePreset,
                            appTheme = appTheme,
                            sendPath = sendPath,
                            unbufferedDispatch = unbuffered,
                            debugOverlay = debugOverlay,
                            hapticsEnabled = hapticsEnabled,
                            palmRejectionEnabled = palmRejection,
                            palmThresholdPx = palmThresholdPx,
                            lastPalmMajorPx = lastPalmMajorPx,
                            invertPositionVelocity = invertPosVel,
                            aftertouchMode = aftertouchMode,
                            contactSoftPx = contactSoftPx,
                            contactHardPx = contactHardPx,
                            mirroredLayout = mirroredLayout,
                            fourteenBitFaders = fourteenBitFaders,
                            feedbackFollowEnabled = feedbackFollowEnabled,
                            padChannel = padChannel,
                            faderChannel = faderChannel,
                            fixedVelocity = fixedVelocity,
                            padOctaveOffset = padOctaveOffset,
                            canUndoPanel = canUndoPanel,
                            velocityMode = velocityMode,
                            tempoSource = tempoSource,
                            bankBaseNotes = bankBaseNotes,
                            deliveryStats = deliveryStats,
                            handoffStats = handoffStats,
                            telemetry = telemetry,
                            onSelectUsbLink = {
                                rtpTransport.disconnect()
                                transport.switchToUsbMode()
                            },
                            onOpenBlePairing = {
                                rtpTransport.disconnect()
                                bleCandidates = bleTransport.bondedCandidates()
                                showBlePairing = true
                            },
                            onOpenWifiDialog = { showWifiRtpDialog = true },
                            onThemeChange = { t ->
                                appTheme = t
                                TabPadColors.applyTheme(t)
                                settingsStore.setAppTheme(t)
                            },
                            onSendPathChange = { sendPath = it; transport.setSendPath(it) },
                            onUnbufferedChange = { unbuffered = it; settingsStore.setUnbufferedDispatchEnabled(it) },
                            onDebugOverlayChange = { debugOverlay = it; settingsStore.setDebugOverlayEnabled(it) },
                            onHapticsChange = { hapticsEnabled = it; settingsStore.setHapticsEnabled(it) },
                            onPalmRejectionChange = { palmRejection = it; settingsStore.setPalmRejectionEnabled(it) },
                            onPalmThresholdChange = { palmThresholdPx = it; settingsStore.setPalmThresholdPx(it) },
                            onInvertPositionChange = {
                                invertPosVel = it
                                persistPresetChanges(activePreset.copy(invertPositionVelocity = it))
                            },
                            onAftertouchModeChange = { aftertouchMode = it; settingsStore.setAftertouchMode(it) },
                            onMirroredLayoutChange = { mirroredLayout = it; settingsStore.setMirroredLayout(it) },
                            onFourteenBitFadersChange = { fourteenBitFaders = it; settingsStore.setFourteenBitFaders(it) },
                            onFeedbackFollowChange = { feedbackFollowEnabled = it; settingsStore.setFeedbackFollowEnabled(it) },
                            onOpenContactCalibration = { showContactCalibration = true },
                            onPadChannelChange = { ch -> commitPanelEdit(activePreset.copy(padChannel = ch)) },
                            onFaderChannelChange = { ch -> commitPanelEdit(activePreset.copy(faderChannel = ch)) },
                            onFixedVelocityChange = { v -> commitPanelEdit(activePreset.copy(fixedVelocity = v)) },
                            onShiftPanelOctave = { delta -> shiftWholePanelOctave(delta) },
                            onUndoPanelEdit = { undoLastPanelEdit() },
                            onResetPanelDefaults = { resetPanelToDefaults() },
                            onVelocityModeChange = { mode ->
                                velocityMode = mode
                                fullLevelToggle = (mode == VelocityMode.FULL_LEVEL)
                                sixteenLevelsToggle = (mode == VelocityMode.SIXTEEN_LEVELS)
                                persistPresetChanges(activePreset.copy(velocityMode = mode))
                            },
                            onTempoSourceChange = { src ->
                                tempoSource = src
                                syncNativeRepeatConfig(src = src)
                                persistPresetChanges(activePreset.copy(tempoSource = src))
                            },
                            onBankBaseNoteChange = { bank, base ->
                                val nextBases = bankBaseNotes.copyOf()
                                nextBases[bank.index] = base
                                val nextPads = activePreset.pads.toMutableList()
                                val bStart = bank.index * 16
                                for (i in 0 until 16) {
                                    nextPads[bStart + i] = nextPads[bStart + i].copy(note = (base + i).coerceIn(0, 127))
                                }
                                commitPanelEdit(activePreset.copy(bankBaseNotes = nextBases.toList(), pads = nextPads))
                            },
                            onOpenPresets = { showPresetsDialog = true },
                            onExportLayout = {
                                val bundle = TabPadLayoutBundle(
                                    theme = appTheme,
                                    mirroredLayout = mirroredLayout,
                                    fourteenBitFaders = fourteenBitFaders,
                                    activeBank = activeBank,
                                    keysRoot = keysRoot,
                                    keysOctave = keysOctave,
                                    keysScale = keysScale,
                                    keysChord = keysChord,
                                    aftertouchMode = aftertouchMode,
                                    palmRejectionEnabled = palmRejection,
                                    palmThresholdPx = palmThresholdPx,
                                    contactSoftPx = contactSoftPx,
                                    contactHardPx = contactHardPx,
                                    preset = activePreset.copy(padOctaveOffset = padOctaveOffset, mixerFaders = faderValues.toList())
                                )
                                onExportJsonDocument(
                                    "TabPad-layout-${activePreset.name.replace(" ", "_")}.layout.json",
                                    LayoutBundleSerializer.toJson(bundle)
                                )
                            },
                            onImportLayout = {
                                onImportJsonDocument { jsonText ->
                                    val bundle = LayoutBundleSerializer.fromJson(jsonText)
                                    applyImportedLayoutBundle(bundle)
                                }
                            },
                            onOpenMidiMonitor = { showMidiMonitor = true },
                            onOpenLatencyTool = { showLatencyTool = true },
                            onOpenReaperWizard = { showReaperWizard = true },
                            onOpenDevicePicker = { showDevicePicker = true },
                            onRescanUsb = { transport.rescan() },
                            onResetLatencyStats = {
                                padGridRef?.resetLatencyStats()
                                NativeMidiBridge.nativeResetStats()
                                deliveryStats = LatencyStatsSnapshot()
                                handoffStats = LatencyStatsSnapshot()
                            }
                        )
                    }
                }

                if (debugOverlay && (currentPage == AppPage.PADS || currentPage == AppPage.KEYS)) {
                    DebugLatencyOverlay(
                        modifier = Modifier
                            .align(if (mirroredLayout) Alignment.TopStart else Alignment.TopEnd)
                            .padding(top = 12.dp, start = 12.dp, end = 12.dp),
                        sendPath = sendPath,
                        unbuffered = unbuffered,
                        delivery = deliveryStats,
                        handoff = handoffStats,
                        telemetry = telemetry
                    )
                }
            }
        }

        if (showWifiRtpDialog) {
            WifiRtpDialog(
                initialHost = settingsStore.getWifiHost(),
                initialPort = settingsStore.getWifiPort(),
                statusMessage = wifiStatusMessage,
                isConnected = rtpTransport.isConnected,
                onConnect = { host, port ->
                    settingsStore.setWifiHost(host)
                    settingsStore.setWifiPort(port)
                    rtpTransport.connect(host, port)
                },
                onDisconnect = {
                    rtpTransport.disconnect()
                    transport.setWifiLinkState(false, "Wi-Fi RTP-MIDI idle")
                },
                onSwitchToUsb = {
                    rtpTransport.disconnect()
                    transport.switchToUsbMode()
                    showWifiRtpDialog = false
                },
                onDismiss = { showWifiRtpDialog = false }
            )
        }

        if (showBlePairing) {
            BlePairingDialog(
                hasPermissions = bleTransport.hasBlePermissions(),
                bluetoothEnabled = bleTransport.isBluetoothReady(),
                candidates = bleCandidates,
                scanStatus = bleScanStatus,
                onRequestPermissions = onRequestBlePermissions,
                onStartScan = {
                    bleTransport.startScan(
                        onDevicesUpdated = { list -> bleCandidates = list },
                        onStatusMessage = { msg -> bleScanStatus = msg }
                    )
                },
                onConnectCandidate = { cand ->
                    bleScanStatus = "Opening ${cand.name}..."
                    bleTransport.openBleDevice(cand) { dev, desc, msg ->
                        bleScanStatus = msg
                        if (dev != null && desc != null) {
                            transport.attachExternalBleDevice(dev, desc)
                            showBlePairing = false
                        }
                    }
                },
                onSwitchBackToUsb = {
                    bleTransport.stopScan()
                    transport.switchToUsbMode()
                    showBlePairing = false
                },
                onDismiss = {
                    bleTransport.stopScan()
                    showBlePairing = false
                }
            )
        }

        if (showContactCalibration) {
            ContactCalibrationDialog(
                currentSoftPx = contactSoftPx,
                currentHardPx = contactHardPx,
                onApplyCalibration = { soft, hard ->
                    contactSoftPx = soft
                    contactHardPx = hard
                    settingsStore.setContactSoftPx(soft)
                    settingsStore.setContactHardPx(hard)
                },
                onDismiss = { showContactCalibration = false }
            )
        }

        if (showMidiMonitor) {
            MidiMonitorDialog(onDismiss = { showMidiMonitor = false })
        }

        if (showLatencyTool) {
            LatencyToolDialog(telemetry = telemetry, onDismiss = { showLatencyTool = false })
        }

        if (showReaperWizard) {
            ReaperWizardDialog(
                onSendTestNote = {
                    val statusOn = MidiEncoder.STATUS_NOTE_ON or MidiEncoder.clampChannelIndex(padChannel)
                    val statusOff = MidiEncoder.STATUS_NOTE_OFF or MidiEncoder.clampChannelIndex(padChannel)
                    NativeMidiBridge.nativeSubmitShortMessage(statusOn, 36, 110, 3, false, 0)
                    NativeMidiBridge.nativeSubmitShortMessage(statusOff, 36, 0, 3, false, 0)
                },
                onSendTestTransport = {
                    val st = MidiEncoder.STATUS_CONTROL_CHANGE or MidiEncoder.clampChannelIndex(faderChannel)
                    NativeMidiBridge.nativeSubmitShortMessage(st, 102, 127, 3, false, 0)
                    NativeMidiBridge.nativeSubmitShortMessage(st, 102, 0, 3, false, 0)
                },
                onDismiss = { showReaperWizard = false }
            )
        }

        if (editingGlobalPadIdx in 0 until 64) {
            PadEditorDialog(
                initialGlobalPadIdx = editingGlobalPadIdx,
                preset = activePreset.copy(padOctaveOffset = padOctaveOffset),
                globalPadChannel = padChannel,
                canUndo = canUndoPanel,
                onActivePadChanged = { gIdx ->
                    editingGlobalPadIdx = gIdx
                    val targetBank = BankId.fromIndex(gIdx / 16)
                    if (activeBank != targetBank) {
                        activeBank = targetBank
                        settingsStore.setActiveBank(targetBank)
                    }
                    selectedPadIndex = gIdx % 16
                },
                onAuditionNote = { effNote, ch -> auditionMidiNote(effNote, ch) },
                onUpdatePadSlot = { gIdx, updatedSlot ->
                    val nextPads = activePreset.pads.toMutableList()
                    nextPads[gIdx] = updatedSlot
                    commitPanelEdit(activePreset.copy(pads = nextPads))
                },
                onResetSinglePad = { gIdx ->
                    val b = BankId.fromIndex(gIdx / 16)
                    val s = gIdx % 16
                    val defaults = TabPadPreset.default64Pads()[gIdx].copy(
                        note = (bankBaseNotes[b.index] + s).coerceIn(0, 127)
                    )
                    val nextPads = activePreset.pads.toMutableList()
                    nextPads[gIdx] = defaults
                    commitPanelEdit(activePreset.copy(pads = nextPads))
                },
                onUndo = { undoLastPanelEdit() },
                onResetAllDefaults = { resetPanelToDefaults() },
                onDismiss = { editingGlobalPadIdx = -1 }
            )
        }

        if (showBpmDialog) {
            BpmAndClockDialog(
                bpmTenths = bpmTenths,
                reaperClockBpmTenths = telemetry.bpmTenths,
                tempoSource = tempoSource,
                onBpmTenthsChange = { nextBpm ->
                    bpmTenths = nextBpm
                    if (tempoSource == TempoSource.REAPER_CLOCK) tempoSource = TempoSource.MANUAL
                    syncNativeRepeatConfig(bpm = nextBpm, src = tempoSource)
                    persistPresetChanges(activePreset.copy(bpmTenths = nextBpm, tempoSource = tempoSource))
                },
                onTempoSourceChange = { src ->
                    tempoSource = src
                    syncNativeRepeatConfig(src = src)
                    persistPresetChanges(activePreset.copy(tempoSource = src))
                },
                onDismiss = { showBpmDialog = false }
            )
        }

        if (showPresetsDialog) {
            PresetsDialog(
                presets = presetList,
                activePresetId = activePreset.id,
                onSelectPreset = {
                    applyLoadedPreset(it)
                    showPresetsDialog = false
                },
                onSaveCurrent = {
                    persistPresetChanges(
                        activePreset.copy(
                            padChannel = padChannel,
                            faderChannel = faderChannel,
                            fixedVelocity = fixedVelocity,
                            padOctaveOffset = padOctaveOffset,
                            velocityMode = velocityMode,
                            invertPositionVelocity = invertPosVel,
                            bankBaseNotes = bankBaseNotes.toList(),
                            bpmTenths = bpmTenths,
                            repeatRate = repeatRate,
                            repeatTriplet = repeatTriplet,
                            repeatHold = repeatHoldToggle,
                            tempoSource = tempoSource,
                            xySpringToCenter = xySpringToCenter,
                            mixerFaders = faderValues.toList()
                        )
                    )
                },
                onSaveAsNew = { name ->
                    val created = presetRepository.createNewPreset(
                        name,
                        activePreset.copy(
                            padChannel = padChannel,
                            faderChannel = faderChannel,
                            fixedVelocity = fixedVelocity,
                            padOctaveOffset = padOctaveOffset,
                            velocityMode = velocityMode,
                            invertPositionVelocity = invertPosVel,
                            bankBaseNotes = bankBaseNotes.toList(),
                            bpmTenths = bpmTenths,
                            repeatRate = repeatRate,
                            repeatTriplet = repeatTriplet,
                            repeatHold = repeatHoldToggle,
                            tempoSource = tempoSource,
                            xySpringToCenter = xySpringToCenter,
                            mixerFaders = faderValues.toList()
                        )
                    )
                    applyLoadedPreset(created)
                    presetList = presetRepository.listPresets()
                },
                onRenamePreset = { id, newName ->
                    val renamed = presetRepository.renamePreset(id, newName)
                    if (renamed != null && renamed.id == activePreset.id) activePreset = renamed
                    presetList = presetRepository.listPresets()
                },
                onDuplicatePreset = { id ->
                    presetRepository.duplicatePreset(id)?.let { dup -> applyLoadedPreset(dup) }
                    presetList = presetRepository.listPresets()
                },
                onDeletePreset = { id ->
                    presetRepository.deletePreset(id)
                    presetList = presetRepository.listPresets()
                    if (activePreset.id == id) applyLoadedPreset(presetRepository.loadActivePreset())
                },
                onExportJsonClick = { id ->
                    val p = presetRepository.loadPreset(id)
                    val json = presetRepository.exportPresetJson(id)
                    if (p != null && json != null) onExportJsonDocument("${p.name.replace(" ", "_")}.tabpad.json", json)
                },
                onImportJsonClick = {
                    onImportJsonDocument { jsonText ->
                        val imported = presetRepository.importPresetJson(jsonText)
                        applyLoadedPreset(imported)
                        presetList = presetRepository.listPresets()
                    }
                },
                onDismiss = { showPresetsDialog = false }
            )
        }

        if (showUsbGuide) {
            UsbGuideDialog(
                status = status,
                onRescan = { transport.rescan() },
                onOpenPicker = {
                    showUsbGuide = false
                    showDevicePicker = true
                },
                onDismiss = { showUsbGuide = false }
            )
        }

        if (showDevicePicker) {
            DevicePickerDialog(
                devices = devices,
                activeDeviceId = activeDevice?.id,
                onPick = { dev ->
                    transport.selectDevice(dev.id)
                    showDevicePicker = false
                },
                onRescan = { transport.rescan() },
                onOpenUsbGuide = {
                    showDevicePicker = false
                    showUsbGuide = true
                },
                onDismiss = { showDevicePicker = false }
            )
        }
    }
}

@Composable
private fun Phase4TopBar(
    status: LinkStatus,
    currentPage: AppPage,
    telemetry: EngineTelemetry,
    nowMonoNs: Long,
    screenLocked: Boolean,
    bpmTenths: Int,
    tempoSource: TempoSource,
    recLit: Boolean,
    playLit: Boolean,
    loopLit: Boolean,
    metLit: Boolean,
    onSelectPage: (AppPage) -> Unit,
    onStatusClick: () -> Unit,
    onTransportCc: (cc: Int, pressed: Boolean) -> Unit,
    onBpmClick: () -> Unit,
    onTapClick: () -> Unit,
    onToggleLockLongPress: () -> Unit,
    onSettingsClick: () -> Unit
) {
    val (accent, bg, border) = when (status) {
        LinkStatus.NO_DEVICE -> Triple(TabPadColors.GreyAccent, TabPadColors.CardDark, TabPadColors.BorderDark)
        LinkStatus.CABLE_NOT_MIDI -> Triple(TabPadColors.AmberAccent, TabPadColors.AmberBg, TabPadColors.AmberAccent.copy(alpha = 0.6f))
        LinkStatus.USB_CONNECTED -> Triple(TabPadColors.GreenAccent, TabPadColors.GreenBg, TabPadColors.GreenBorder)
        LinkStatus.BLE_CONNECTED, LinkStatus.WIFI_CONNECTED -> Triple(TabPadColors.BlueAccent, TabPadColors.BlueBg, TabPadColors.BlueAccent)
        LinkStatus.STALLED -> Triple(TabPadColors.RedAccent, TabPadColors.PanicBg, TabPadColors.PanicBorder)
    }

    val txLit = telemetry.lastTxNs > 0L && nowMonoNs > telemetry.lastTxNs && (nowMonoNs - telemetry.lastTxNs) < 150_000_000L
    val rxLit = telemetry.lastRxNs > 0L && nowMonoNs > telemetry.lastRxNs && (nowMonoNs - telemetry.lastRxNs) < 150_000_000L

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(TabPadColors.BgBlack)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier
                .height(42.dp)
                .clip(RoundedCornerShape(21.dp))
                .background(bg)
                .border(1.dp, border, RoundedCornerShape(21.dp))
                .clickable(enabled = !screenLocked, onClick = onStatusClick)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(accent))
            Text(
                text = when (status) {
                    LinkStatus.USB_CONNECTED -> "USB MIDI"
                    LinkStatus.BLE_CONNECTED -> "BLE MIDI"
                    LinkStatus.WIFI_CONNECTED -> "WI-FI MIDI"
                    LinkStatus.STALLED -> "MIDI stalled"
                    LinkStatus.CABLE_NOT_MIDI -> "NOT MIDI"
                    else -> status.label
                },
                color = TabPadColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
            Text("TX", color = TabPadColors.TextMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace, maxLines = 1, softWrap = false)
            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(if (txLit) TabPadColors.GreenAccent else Color(0xFF2B3A31)))
            Text("RX", color = TabPadColors.TextMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace, maxLines = 1, softWrap = false)
            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(if (rxLit) TabPadColors.AmberAccent else Color(0xFF2B3A31)))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            listOf(AppPage.PADS, AppPage.KEYS, AppPage.MIX, AppPage.XY).forEach { page ->
                val selected = currentPage == page
                Box(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) TabPadColors.ActiveTabBg else Color.Transparent)
                        .clickable(enabled = !screenLocked) { onSelectPage(page) }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = page.label,
                        color = if (selected) Color.White else TabPadColors.TextMuted,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 15.sp,
                        letterSpacing = 0.8.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .width(26.dp)
                                .height(3.dp)
                                .background(TabPadColors.TextPrimary)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TransportButton("REC", recLit, TabPadColors.RedAccent, TabPadColors.PanicBg, !screenLocked) { p -> onTransportCc(104, p) }
            TransportButton("PLAY", playLit, TabPadColors.GreenAccent, TabPadColors.GreenBg, !screenLocked) { p -> onTransportCc(102, p) }
            TransportButton("STOP", false, TabPadColors.TextPrimary, TabPadColors.CardDark, !screenLocked) { p -> onTransportCc(103, p) }
            TransportButton("LOOP", loopLit, TabPadColors.AmberAccent, TabPadColors.AmberBg, !screenLocked) { p -> onTransportCc(105, p) }
            TransportButton("MET", metLit, TabPadColors.AmberAccent, TabPadColors.AmberBg, !screenLocked) { p -> onTransportCc(106, p) }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            val clockSynced = tempoSource == TempoSource.REAPER_CLOCK && telemetry.bpmTenths > 0
            Box(
                modifier = Modifier
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (clockSynced) TabPadColors.GreenBg else TabPadColors.CardDark)
                    .border(1.dp, if (clockSynced) TabPadColors.GreenBorder else TabPadColors.BorderDark, RoundedCornerShape(12.dp))
                    .clickable(enabled = !screenLocked, onClick = onBpmClick)
                    .padding(horizontal = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${bpmTenths / 10}.${bpmTenths % 10} BPM",
                    color = if (clockSynced) TabPadColors.GreenAccent else TabPadColors.TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Box(
                modifier = Modifier
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (tempoSource == TempoSource.TAP) TabPadColors.AmberBg else TabPadColors.CardDark)
                    .border(1.dp, if (tempoSource == TempoSource.TAP) TabPadColors.AmberAccent else TabPadColors.BorderDark, RoundedCornerShape(12.dp))
                    .clickable(enabled = !screenLocked, onClick = onTapClick)
                    .padding(horizontal = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "TAP",
                    color = if (tempoSource == TempoSource.TAP) TabPadColors.AmberAccent else TabPadColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        val lockScope = rememberCoroutineScope()
        var holdingLock by remember { mutableStateOf(false) }
        var lockJob by remember { mutableStateOf<Job?>(null) }

        Box(
            modifier = Modifier
                .height(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(when { holdingLock -> TabPadColors.AmberBg; screenLocked -> TabPadColors.PanicBg; else -> TabPadColors.CardDark })
                .border(1.dp, when { holdingLock -> TabPadColors.AmberAccent; screenLocked -> TabPadColors.RedAccent; else -> TabPadColors.BorderDark }, RoundedCornerShape(12.dp))
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            holdingLock = true
                            lockJob?.cancel()
                            lockJob = lockScope.launch {
                                delay(950L)
                                onToggleLockLongPress()
                                holdingLock = false
                            }
                            tryAwaitRelease()
                            lockJob?.cancel()
                            holdingLock = false
                        }
                    )
                }
                .padding(horizontal = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (screenLocked) "LOCKED" else "LOCK",
                color = if (screenLocked) TabPadColors.RedAccent else TabPadColors.TextMuted,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                maxLines = 1,
                softWrap = false
            )
        }

        val settingsOpen = currentPage == AppPage.SETTINGS
        Box(
            modifier = Modifier
                .height(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (settingsOpen) TabPadColors.ActiveTabBg else TabPadColors.CardDark)
                .border(1.dp, if (settingsOpen) TabPadColors.TextPrimary else TabPadColors.BorderDark, RoundedCornerShape(12.dp))
                .clickable(enabled = !screenLocked, onClick = onSettingsClick)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (settingsOpen) "BACK" else "SETTINGS",
                color = if (settingsOpen) Color.White else TabPadColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun TransportButton(label: String, lit: Boolean, accent: Color, litBg: Color, enabled: Boolean, onPressChanged: (Boolean) -> Unit) {
    Box(
        modifier = Modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (lit) litBg else TabPadColors.CardDark)
            .border(1.dp, if (lit) accent else TabPadColors.BorderDark, RoundedCornerShape(12.dp))
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(onPress = { onPressChanged(true); tryAwaitRelease(); onPressChanged(false) })
            }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (lit) accent else TabPadColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun PadsWorkspace(
    activeBank: BankId,
    bankBaseNotes: IntArray,
    padOctaveOffset: Int,
    canUndoPanel: Boolean,
    padChannel: Int,
    faderChannel: Int,
    fixedVelocity: Int,
    velocityMode: VelocityMode,
    fullLevelToggle: Boolean,
    sixteenLevelsToggle: Boolean,
    noteRepeatToggle: Boolean,
    repeatHoldToggle: Boolean,
    repeatRate: RepeatRate,
    repeatTriplet: Boolean,
    bpmTenths: Int,
    editMode: Boolean,
    selectedPadIndex: Int,
    invertPosVel: Boolean,
    contactSoftPx: Float,
    contactHardPx: Float,
    aftertouchMode: Int,
    unbuffered: Boolean,
    palmRejection: Boolean,
    palmThresholdPx: Float,
    hapticsEnabled: Boolean,
    mirroredLayout: Boolean,
    externalFeedbackMask: Int,
    xySpring: Boolean,
    xyCcX: Int,
    xyCcY: Int,
    modCc: Int,
    screenLocked: Boolean,
    lastStatusLine: String,
    pitchVal: Int,
    modVal: Int,
    xyX: Int,
    xyY: Int,
    customNotes: IntArray,
    customLabels: Array<String>,
    customChannels: IntArray,
    customColors: IntArray,
    customTriggerModes: Array<NoteTriggerMode>,
    onSelectBank: (BankId) -> Unit,
    onToggleFullLevel: () -> Unit,
    onToggleSixteenLevels: () -> Unit,
    onToggleNoteRepeat: () -> Unit,
    onToggleRepeatHold: () -> Unit,
    onSelectRepeatRate: (RepeatRate) -> Unit,
    onToggleTriplet: () -> Unit,
    onToggleEdit: () -> Unit,
    onShiftPanelOctave: (Int) -> Unit,
    onUndoPanelEdit: () -> Unit,
    onResetPanelDefaults: () -> Unit,
    onPanic: () -> Unit,
    onSelectVelocityChip: (VelocityMode) -> Unit,
    onPitchChanged: (Int) -> Unit,
    onModChanged: (Int) -> Unit,
    onXyChanged: (Int, Int) -> Unit,
    onPadFeedback: (padIdx: Int, note: Int, ch: Int, vel: Int, selectedOnly: Boolean) -> Unit,
    onPadEditRequested: (Int) -> Unit,
    onPalmRejected: (Float) -> Unit,
    onViewReady: (PadGridView) -> Unit
) {
    val activeAccent = TabPadColors.bankAccent(activeBank)

    val railBlock: @Composable () -> Unit = {
        Column(modifier = Modifier.width(132.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            BankId.entries.forEach { bank ->
                val isSelected = activeBank == bank
                val bankAccent = TabPadColors.bankAccent(bank)
                val base = TabPadPreset.effectivePadNote(bankBaseNotes[bank.index], padOctaveOffset)
                val endNote = TabPadPreset.effectivePadNote(bankBaseNotes[bank.index] + 15, padOctaveOffset)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) bankAccent.copy(alpha = 0.18f) else TabPadColors.ControlDark)
                        .border(if (isSelected) 2.dp else 1.dp, if (isSelected) bankAccent else TabPadColors.BorderControl, RoundedCornerShape(12.dp))
                        .clickable(enabled = !screenLocked) { onSelectBank(bank) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(bank.letter, color = bankAccent, fontSize = 28.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp)
                    Text("$base-$endNote", color = TabPadColors.TextMuted, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                }
            }

            // Whole-panel Octave shift (-4..+4 octaves = +-48 semitones)
            val octShifted = padOctaveOffset != 0
            Row(
                modifier = Modifier
                    .height(42.dp)
                    .fillMaxWidth()
                    .alpha(if (!screenLocked) 1f else 0.42f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (octShifted) TabPadColors.AmberBg else TabPadColors.ControlDark)
                    .border(1.dp, if (octShifted) TabPadColors.AmberAccent else TabPadColors.BorderControl, RoundedCornerShape(12.dp)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight().clickable(enabled = !screenLocked && padOctaveOffset > TabPadPreset.MIN_OCTAVE_OFFSET) { onShiftPanelOctave(-1) },
                    contentAlignment = Alignment.Center
                ) { Text("-", color = TabPadColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp) }
                Text(
                    text = if (padOctaveOffset > 0) "OCT+${padOctaveOffset}" else "OCT $padOctaveOffset",
                    color = if (octShifted) TabPadColors.AmberAccent else TabPadColors.TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    maxLines = 1,
                    softWrap = false
                )
                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight().clickable(enabled = !screenLocked && padOctaveOffset < TabPadPreset.MAX_OCTAVE_OFFSET) { onShiftPanelOctave(1) },
                    contentAlignment = Alignment.Center
                ) { Text("+", color = TabPadColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp) }
            }

            RailToggleButton("FULL LEVEL", fullLevelToggle, enabled = !screenLocked, onClick = onToggleFullLevel)
            RailToggleButton("16 LEVELS", sixteenLevelsToggle, enabled = !screenLocked, onClick = onToggleSixteenLevels)
            RailToggleButton("NOTE REPEAT", noteRepeatToggle, enabled = !screenLocked, onClick = onToggleNoteRepeat)
            RailToggleButton("EDIT", editMode, enabled = !screenLocked, onClick = onToggleEdit)

            // Undo & Reset-to-Default row (Undo restores even accidental Reset to Default)
            Row(modifier = Modifier.height(40.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val undoActive = canUndoPanel && !screenLocked
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .alpha(if (undoActive) 1f else 0.42f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (undoActive) TabPadColors.BlueBg else TabPadColors.ControlDark)
                        .border(1.dp, if (undoActive) TabPadColors.BlueAccent else TabPadColors.BorderControl, RoundedCornerShape(10.dp))
                        .clickable(enabled = undoActive, onClick = onUndoPanelEdit),
                    contentAlignment = Alignment.Center
                ) { Text("UNDO", color = if (undoActive) TabPadColors.BlueText else TabPadColors.TextSecondary, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1, softWrap = false) }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .alpha(if (!screenLocked) 1f else 0.42f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(TabPadColors.ControlDark)
                        .border(1.dp, TabPadColors.BorderControl, RoundedCornerShape(10.dp))
                        .clickable(enabled = !screenLocked, onClick = onResetPanelDefaults),
                    contentAlignment = Alignment.Center
                ) { Text("DEFAULT", color = TabPadColors.AmberAccent, fontWeight = FontWeight.Bold, fontSize = 10.sp, maxLines = 1, softWrap = false) }
            }

            Box(
                modifier = Modifier
                    .height(48.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(TabPadColors.PanicBg)
                    .border(1.dp, TabPadColors.PanicBorder, RoundedCornerShape(12.dp))
                    .clickable(onClick = onPanic),
                contentAlignment = Alignment.Center
            ) {
                Text("PANIC", color = TabPadColors.PanicText, fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 1.8.sp)
            }
        }
    }

    val gridBlock: @Composable () -> Unit = {
        Box(modifier = Modifier.fillMaxHeight().aspectRatio(1f), contentAlignment = Alignment.Center) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    PadGridView(ctx).also { view ->
                        view.feedbackListener = object : PadGridView.PadFeedbackListener {
                            override fun onPadTriggered(padIndex0to15: Int, note: Int, channel: Int, velocity: Int, selectedOnly: Boolean) {
                                onPadFeedback(padIndex0to15, note, channel, velocity, selectedOnly)
                            }
                            override fun onPadEditRequested(padIndex0to15: Int) { onPadEditRequested(padIndex0to15) }
                            override fun onPalmRejected(touchMajorPx: Float) { onPalmRejected(touchMajorPx) }
                            override fun onContactSample(touchMajorPx: Float) {}
                        }
                        view.applyConfiguration(
                            bank = activeBank, baseNote = bankBaseNotes[activeBank.index], padChannel = padChannel,
                            velocityMode = velocityMode, fullLevel = fullLevelToggle, sixteenLevels = sixteenLevelsToggle,
                            noteRepeat = noteRepeatToggle, repeatHold = repeatHoldToggle, editMode = editMode,
                            fixedVel = fixedVelocity, invertPos = invertPosVel, contactSoft = contactSoftPx,
                            contactHard = contactHardPx, aftertouchModeCode = aftertouchMode,
                            selectedPad = selectedPadIndex, unbuffered = unbuffered, palmRejection = palmRejection,
                            palmThreshPx = palmThresholdPx, haptics = hapticsEnabled, mirrored = mirroredLayout,
                            feedbackMask = externalFeedbackMask, customLabels = customLabels, customNotes = customNotes,
                            customChannels = customChannels, customColors = customColors, customTriggerModes = customTriggerModes
                        )
                        onViewReady(view)
                    }
                },
                update = { view ->
                    view.applyConfiguration(
                        bank = activeBank, baseNote = bankBaseNotes[activeBank.index], padChannel = padChannel,
                        velocityMode = velocityMode, fullLevel = fullLevelToggle, sixteenLevels = sixteenLevelsToggle,
                        noteRepeat = noteRepeatToggle, repeatHold = repeatHoldToggle, editMode = editMode,
                        fixedVel = fixedVelocity, invertPos = invertPosVel, contactSoft = contactSoftPx,
                        contactHard = contactHardPx, aftertouchModeCode = aftertouchMode,
                        selectedPad = selectedPadIndex, unbuffered = unbuffered, palmRejection = palmRejection,
                        palmThreshPx = palmThresholdPx, haptics = hapticsEnabled, mirrored = mirroredLayout,
                        feedbackMask = externalFeedbackMask, customLabels = customLabels, customNotes = customNotes,
                        customChannels = customChannels, customColors = customColors, customTriggerModes = customTriggerModes
                    )
                }
            )
        }
    }

    val rightPanelBlock: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("NOTE REPEAT RATE", color = TabPadColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Text(if (noteRepeatToggle) "ON · ${bpmTenths / 10}.${bpmTenths % 10} BPM" else "OFF", color = if (noteRepeatToggle) TabPadColors.AmberAccent else TabPadColors.TextMuted, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    RepeatRate.entries.forEach { rate ->
                        val picked = repeatRate == rate
                        Box(
                            modifier = Modifier
                                .weight(1f).height(46.dp).clip(RoundedCornerShape(10.dp))
                                .background(if (picked) TabPadColors.AmberBg else TabPadColors.ControlDark)
                                .border(1.dp, if (picked) TabPadColors.AmberAccent else TabPadColors.BorderControl, RoundedCornerShape(10.dp))
                                .clickable(enabled = !screenLocked) { onSelectRepeatRate(rate) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (repeatTriplet) rate.tripletLabel else rate.label, color = if (picked) TabPadColors.AmberAccent else TabPadColors.TextSecondary, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                    Box(
                        modifier = Modifier.height(46.dp).clip(RoundedCornerShape(10.dp)).background(if (repeatTriplet) TabPadColors.AmberBg else TabPadColors.ControlDark).border(1.dp, if (repeatTriplet) TabPadColors.AmberAccent else TabPadColors.BorderControl, RoundedCornerShape(10.dp)).clickable(enabled = !screenLocked, onClick = onToggleTriplet).padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("TRIP", color = if (repeatTriplet) TabPadColors.AmberAccent else TabPadColors.TextSecondary, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                    Box(
                        modifier = Modifier.height(46.dp).clip(RoundedCornerShape(10.dp)).background(if (repeatHoldToggle) TabPadColors.BlueBg else TabPadColors.ControlDark).border(1.dp, if (repeatHoldToggle) TabPadColors.BlueAccent else TabPadColors.BorderControl, RoundedCornerShape(10.dp)).clickable(enabled = !screenLocked, onClick = onToggleRepeatHold).padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("HOLD", color = if (repeatHoldToggle) TabPadColors.BlueText else TabPadColors.TextSecondary, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                }
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("VELOCITY", color = TabPadColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Text(lastStatusLine, color = activeAccent, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VelocityChip("FIXED $fixedVelocity", velocityMode == VelocityMode.FIXED && !fullLevelToggle && !sixteenLevelsToggle, !screenLocked) { onSelectVelocityChip(VelocityMode.FIXED) }
                    VelocityChip("FULL 127", fullLevelToggle || velocityMode == VelocityMode.FULL_LEVEL, !screenLocked) { onSelectVelocityChip(VelocityMode.FULL_LEVEL) }
                    VelocityChip("POSITION", velocityMode == VelocityMode.POSITION && !fullLevelToggle && !sixteenLevelsToggle, !screenLocked) { onSelectVelocityChip(VelocityMode.POSITION) }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VelocityChip("16 LEVELS", sixteenLevelsToggle || velocityMode == VelocityMode.SIXTEEN_LEVELS, !screenLocked) { onSelectVelocityChip(VelocityMode.SIXTEEN_LEVELS) }
                    VelocityChip("SIZE (EXP)", velocityMode == VelocityMode.CONTACT_SIZE && !fullLevelToggle && !sixteenLevelsToggle, !screenLocked) { onSelectVelocityChip(VelocityMode.CONTACT_SIZE) }
                    VelocityChip("S PEN", velocityMode == VelocityMode.S_PEN_PRESSURE && !fullLevelToggle && !sixteenLevelsToggle, !screenLocked) { onSelectVelocityChip(VelocityMode.S_PEN_PRESSURE) }
                }
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("PITCH BEND", color = TabPadColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Text("PB $pitchVal", color = TabPadColors.TextMuted, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
                Spacer(modifier = Modifier.height(4.dp))
                AndroidView(
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    factory = { ctx ->
                        RibbonStripView(ctx).apply {
                            mode = RibbonStripView.Mode.PITCH_BEND; orientation = RibbonStripView.Orientation.HORIZONTAL
                            unbufferedDispatchEnabled = unbuffered; channel1to16 = faderChannel; accentColor = 0xFF4096FF.toInt()
                            valueListener = object : RibbonStripView.ValueListener { override fun onValueChanged(rawValue: Int) { onPitchChanged(rawValue) } }
                        }
                    },
                    update = { view ->
                        view.unbufferedDispatchEnabled = unbuffered; view.channel1to16 = faderChannel
                        if (view.syncThemeColors()) view.invalidate()
                    }
                )
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("MOD WHEEL", color = TabPadColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Text("CC$modCc $modVal", color = TabPadColors.TextMuted, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
                Spacer(modifier = Modifier.height(4.dp))
                AndroidView(
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    factory = { ctx ->
                        RibbonStripView(ctx).apply {
                            mode = RibbonStripView.Mode.MOD_WHEEL; orientation = RibbonStripView.Orientation.HORIZONTAL
                            unbufferedDispatchEnabled = unbuffered; channel1to16 = faderChannel; this.modCc = modCc; accentColor = activeBank.accentArgb.toInt()
                            syncExternalRawValue(modVal)
                            valueListener = object : RibbonStripView.ValueListener { override fun onValueChanged(rawValue: Int) { onModChanged(rawValue) } }
                        }
                    },
                    update = { view ->
                        view.unbufferedDispatchEnabled = unbuffered; view.channel1to16 = faderChannel; view.modCc = modCc; view.accentColor = activeBank.accentArgb.toInt()
                        view.syncExternalRawValue(modVal)
                        if (view.syncThemeColors()) view.invalidate()
                    }
                )
            }

            Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("XY PAD", color = TabPadColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Text("X CC$xyCcX $xyX · Y CC$xyCcY $xyY", color = TabPadColors.TextMuted, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
                Spacer(modifier = Modifier.height(4.dp))
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        XyPadView(ctx).apply {
                            unbufferedDispatchEnabled = unbuffered; channel1to16 = faderChannel; ccX = xyCcX; ccY = xyCcY
                            springToCenter = xySpring; showCornerLabels = false; dotColor = activeBank.accentArgb.toInt()
                            syncExternalXy(xyX, xyY)
                            valueListener = object : XyPadView.ValueListener { override fun onXyChanged(x7: Int, y7: Int) { onXyChanged(x7, y7) } }
                        }
                    },
                    update = { view ->
                        view.unbufferedDispatchEnabled = unbuffered; view.channel1to16 = faderChannel; view.ccX = xyCcX; view.ccY = xyCcY; view.springToCenter = xySpring; view.dotColor = activeBank.accentArgb.toInt()
                        view.syncExternalXy(xyX, xyY)
                        if (view.syncThemeColors()) view.invalidate()
                    }
                )
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(TabPadColors.BgBlack)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!mirroredLayout) {
            railBlock()
            gridBlock()
            rightPanelBlock()
        } else {
            rightPanelBlock()
            gridBlock()
            railBlock()
        }
    }
}

@Composable
private fun RailToggleButton(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(44.dp).fillMaxWidth().alpha(if (enabled) 1f else 0.42f).clip(RoundedCornerShape(12.dp))
            .background(if (selected) TabPadColors.AmberBg else TabPadColors.ControlDark)
            .border(1.dp, if (selected) TabPadColors.AmberAccent else TabPadColors.BorderControl, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(label, color = if (selected) TabPadColors.AmberAccent else TabPadColors.TextSecondary, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 0.6.sp, maxLines = 1, softWrap = false) }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.VelocityChip(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .weight(1f).height(44.dp).alpha(if (enabled) 1f else 0.42f).clip(RoundedCornerShape(12.dp))
            .background(if (selected) Color(0xFF1D1D24) else TabPadColors.ControlDark)
            .border(1.dp, if (selected) TabPadColors.TextPrimary else TabPadColors.BorderControl, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(label, color = if (selected) Color.White else TabPadColors.TextSecondary, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false) }
}

@Composable
private fun DebugLatencyOverlay(
    modifier: Modifier,
    sendPath: SendPath,
    unbuffered: Boolean,
    delivery: LatencyStatsSnapshot,
    handoff: LatencyStatsSnapshot,
    telemetry: EngineTelemetry
) {
    Surface(modifier = modifier, color = Color(0xDC0B0B0E), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, TabPadColors.BorderDark)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("LATENCY · ${sendPath.label} · UNBUF=${if (unbuffered) "ON" else "OFF"}", color = TabPadColors.BlueAccent, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            Text("Delivery ms: ${delivery.minValue}/${delivery.avgValue}/${delivery.maxValue} (n=${delivery.sampleCount})", color = TabPadColors.TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            Text("Touch->JNI us: ${handoff.minValue}/${handoff.avgValue}/${handoff.maxValue}", color = TabPadColors.TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            Text("AMidi Send us: ${telemetry.amidiWriteUs.minValue}/${telemetry.amidiWriteUs.avgValue}/${telemetry.amidiWriteUs.maxValue}", color = TabPadColors.TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            Text("TX=${telemetry.txCount} RX=${telemetry.rxCount} Stalls=${telemetry.stallCount}", color = if (telemetry.stallCount > 0) TabPadColors.RedAccent else TabPadColors.GreenAccent, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
        }
    }
}

@Composable
private fun UsbGuideDialog(status: LinkStatus, onRescan: () -> Unit, onOpenPicker: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(color = TabPadColors.PanelDark, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, TabPadColors.BorderDark)) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("ENABLE USB MIDI", color = TabPadColors.AmberAccent, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text("Status: ${status.label}", color = TabPadColors.TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                Text("1. Plug USB-C data cable directly into your PC.", color = TabPadColors.TextPrimary, fontSize = 14.sp)
                Text("2. Pull down notification shade -> tap USB entry -> choose MIDI.", color = TabPadColors.TextPrimary, fontSize = 14.sp)
                Text("3. In REAPER: Preferences -> MIDI Devices -> enable input + clock for \"MIDI function\".", color = TabPadColors.TextMuted, fontSize = 14.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onOpenPicker) { Text("DEVICES", color = TabPadColors.TextMuted) }
                    TextButton(onClick = onRescan) { Text("RESCAN", color = TabPadColors.BlueAccent) }
                    TextButton(onClick = onDismiss) { Text("CLOSE", color = TabPadColors.TextPrimary) }
                }
            }
        }
    }
}

@Composable
private fun DevicePickerDialog(devices: List<MidiDeviceDescriptor>, activeDeviceId: Int?, onPick: (MidiDeviceDescriptor) -> Unit, onRescan: () -> Unit, onOpenUsbGuide: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(color = TabPadColors.PanelDark, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, TabPadColors.BorderDark)) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("MIDI OUTPUT DEVICES", color = TabPadColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                val sendable = devices.filter { it.inputPortCount > 0 }
                if (sendable.isEmpty()) {
                    Text("No writable MIDI ports detected.", color = TabPadColors.AmberAccent, fontSize = 14.sp)
                } else {
                    sendable.forEach { dev ->
                        val isSelected = dev.id == activeDeviceId
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable { onPick(dev) },
                            color = if (isSelected) TabPadColors.BlueBg else TabPadColors.CardDark,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (isSelected) TabPadColors.BlueAccent else TabPadColors.BorderDark)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(dev.name + if (dev.isPeripheralPreferred) " [Peripheral]" else "", color = TabPadColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text("inPorts=${dev.inputPortCount} outPorts=${dev.outputPortCount} · ${dev.product}", color = TabPadColors.TextMuted, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                            }
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onOpenUsbGuide) { Text("USB GUIDE", color = TabPadColors.AmberAccent) }
                    TextButton(onClick = onRescan) { Text("RESCAN", color = TabPadColors.BlueAccent) }
                    TextButton(onClick = onDismiss) { Text("CLOSE", color = TabPadColors.TextPrimary) }
                }
            }
        }
    }
}
