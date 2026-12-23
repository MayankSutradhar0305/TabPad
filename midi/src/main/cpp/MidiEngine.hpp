#pragma once

#include <jni.h>
#include <amidi/AMidi.h>
#include <atomic>
#include <cstdint>
#include <mutex>
#include <thread>
#include <netinet/in.h>
#include "SpscRingBuffer.hpp"

namespace tabpad {

enum class SendPathMode : int32_t {
    QUEUED = 0,
    DIRECT = 1
};

enum class TempoSourceMode : int32_t {
    MANUAL = 0,
    TAP = 1,
    REAPER_CLOCK = 2
};

struct AtomicLatencyStat {
    std::atomic<int64_t> minVal{INT64_MAX};
    std::atomic<int64_t> maxVal{0};
    std::atomic<int64_t> sumVal{0};
    std::atomic<int64_t> count{0};

    void record(int64_t v) noexcept {
        if (v < 0) return;
        int64_t curMin = minVal.load(std::memory_order_relaxed);
        while (v < curMin && !minVal.compare_exchange_weak(curMin, v, std::memory_order_relaxed)) {}

        int64_t curMax = maxVal.load(std::memory_order_relaxed);
        while (v > curMax && !maxVal.compare_exchange_weak(curMax, v, std::memory_order_relaxed)) {}

        sumVal.fetch_add(v, std::memory_order_relaxed);
        count.fetch_add(1, std::memory_order_relaxed);
    }

    void reset() noexcept {
        minVal.store(INT64_MAX, std::memory_order_relaxed);
        maxVal.store(0, std::memory_order_relaxed);
        sumVal.store(0, std::memory_order_relaxed);
        count.store(0, std::memory_order_relaxed);
    }
};

struct ControlThrottleEntry {
    uint32_t controlKey = 0;
    int32_t lastValue = -1;
    int64_t lastSentNs = 0;
    bool used = false;
};

struct NativeClockEstimator {
    static constexpr int kWindowTicks = 48;
    static constexpr int kBufLen = kWindowTicks + 1;
    int64_t timestampsNs[kBufLen]{};
    int head = 0;
    int count = 0;
    std::atomic<int32_t> bpmTenths{0};
    std::atomic<bool> playing{false};
    std::atomic<uint64_t> tickCounter{0};
    std::atomic<int64_t> lastTickNs{0};

    void reset() noexcept;
    void onRealtimeByte(uint8_t statusByte, int64_t tsNs) noexcept;
};

struct RepeatSlot {
    bool active = false;
    bool dirtyActivate = false;
    bool dirtyDeactivate = false;
    bool noteSounding = false;
    uint8_t channel = 10;
    uint8_t note = 36;
    uint8_t velocity = 100;
    int64_t nextTriggerNs = 0;
    int64_t noteOffNs = 0;
    uint64_t nextTriggerTick = 0;
};

struct MonitorEntry {
    uint64_t packedMeta = 0; // bit63=isRx, bits56..58=len, bits0..23=b0|b1|b2, bits24..55=seq32
    int64_t timestampNs = 0;
};

class MidiEngine {
public:
    static constexpr int64_t kStallThresholdNs = 4'000'000LL; // 4 ms
    static constexpr int64_t kStallDisplayHoldNs = 2'500'000'000LL; // 2.5 s
    static constexpr int64_t kControlThrottleNs = 1'000'000LL; // 1 ms per continuous control
    static constexpr int64_t kClockActiveTimeoutNs = 350'000'000LL; // 350 ms
    static constexpr size_t kMonitorCap = 256;

    MidiEngine();
    ~MidiEngine();

    void start();
    void stop();

    bool attachDevice(JNIEnv* env, jobject javaMidiDevice, int32_t inputPortNum, int32_t outputPortNum);
    void detachDevice();

    // Optional Wi-Fi RTP-MIDI native UDP target (Phase 4)
    void setRtpSocketTarget(int32_t udpFd, const char* hostIp, int32_t dataPort, uint32_t localSsrc, int64_t startTimeMs) noexcept;
    void clearRtpSocketTarget() noexcept;

    void setSendPath(SendPathMode mode) noexcept;
    SendPathMode getSendPath() const noexcept;

    void configureRepeat(int32_t bpmTenths, int32_t rateCode, bool triplet, int32_t tempoSourceCode) noexcept;
    void setRepeatSlot(int32_t slotIdx, bool active, int32_t channel, int32_t note, int32_t velocity) noexcept;
    void clearAllRepeatSlots() noexcept;

    void setMonitorEnabled(bool enabled) noexcept;
    int32_t readMonitorEntries(int64_t* outPairs, int32_t maxEntries) const noexcept;
    void clearMonitor() noexcept;

    void configureFeedbackMapping(int32_t padChannel, int32_t faderChannel, int32_t activeBankBaseNote) noexcept;
    void injectExternalRxMidi(const uint8_t* data, size_t len) noexcept;
    int32_t readRxFaderFeedback(int32_t* out8) noexcept;

    int64_t submitShortMessage(uint8_t b0, uint8_t b1, uint8_t b2, uint8_t len, bool isContinuous, int32_t valueKeyForDedup) noexcept;
    void sendPanic() noexcept;
    void resetStats() noexcept;

    /**
     * Fills telemetry array (length >= 20):
     * [0]=txCount, [1]=rxCount, [2]=lastTxNs, [3]=lastRxNs, [4]=stallCount,
     * [5]=droppedNonNoteCount, [6]=currentlyStalled (0/1), [7]=bpmTenths, [8]=clockPlaying (0/1),
     * [9..11]=amidiWriteMin/Avg/MaxUs, [12]=amidiCount,
     * [13..15]=queueToSendMin/Avg/MaxUs, [16]=queueCount,
     * [17]=activeRepeatSlotMask, [18]=externalPadFeedbackMask, [19]=transportFeedbackMask
     */
    void readTelemetry(int64_t* out20) const noexcept;

    static int64_t nowMonotonicNs() noexcept;

private:
    static uint32_t makeControlKey(uint8_t status, uint8_t d1) noexcept;
    bool allowContinuousSend(uint32_t controlKey, int32_t val, int64_t nowNs) noexcept;
    void transmitPacket(const MidiPacket& pkt) noexcept;
    void sendRawLocked(const uint8_t* bytes, size_t len, int64_t enqueueNs, bool droppable) noexcept;
    void shedPendingNonNotesOnStall() noexcept;
    void appendMonitorLocked(bool isRx, const uint8_t* bytes, size_t len, int64_t tsNs) noexcept;
    void processIncomingMidiMessage(const uint8_t* data, size_t len, int64_t localTs) noexcept;

    int32_t currentEffectiveBpmTenths() const noexcept;
    int64_t currentStepIntervalNs(int32_t bpmTenths) const noexcept;
    int32_t currentTicksPerStep() const noexcept;
    int32_t processNoteRepeat(int64_t nowNs) noexcept;

    void senderLoop();
    void receiverLoop();
    void wakeSender() noexcept;

    std::atomic<bool> running_{false};
    std::atomic<int32_t> sendPath_{static_cast<int32_t>(SendPathMode::QUEUED)};
    int wakeFd_{-1};

    std::thread senderThread_;
    std::thread receiverThread_;

    SpscRingBuffer<1024> ring_;

    static constexpr size_t kMaxControls = 256;
    ControlThrottleEntry controlTable_[kMaxControls]{};
    std::mutex throttleMutex_;

    mutable std::mutex portMutex_;
    AMidiDevice* device_{nullptr};
    AMidiInputPort* inputPort_{nullptr};
    AMidiOutputPort* outputPort_{nullptr};

    // Native UDP socket for zero-alloc RTP-MIDI (Phase 4)
    int rtpUdpFd_{-1};
    sockaddr_in rtpDestAddr_{};
    bool rtpActive_{false};
    uint32_t rtpSsrc_{0};
    uint16_t rtpSeq_{0};
    int64_t rtpStartMs_{0};

    NativeClockEstimator clock_;

    std::atomic<int32_t> repeatBpmTenths_{1200};
    std::atomic<int32_t> repeatRateCode_{2};
    std::atomic<bool> repeatTriplet_{false};
    std::atomic<int32_t> tempoSource_{static_cast<int32_t>(TempoSourceMode::MANUAL)};
    std::mutex repeatMutex_;
    RepeatSlot repeatSlots_[16]{};
    std::atomic<int32_t> activeRepeatMask_{0};

    // Off-hot-path monitor ring (written AFTER AMidi send/receive completes)
    std::atomic<bool> monitorEnabled_{false};
    mutable std::mutex monitorMutex_;
    MonitorEntry monitorRing_[kMonitorCap]{};
    uint64_t monitorWriteSeq_{0};

    // Feedback from DAW (Phase 4)
    std::atomic<int32_t> fbPadChannel_{10};
    std::atomic<int32_t> fbFaderChannel_{1};
    std::atomic<int32_t> fbBankBaseNote_{36};
    std::atomic<int32_t> externalPadFeedbackMask_{0};
    std::atomic<int32_t> transportFeedbackMask_{0}; // bit0=Play(102), bit1=Stop(103), bit2=Rec(104), bit3=Loop(105), bit4=Met(106)
    std::atomic<int32_t> rxFaderValues_[8]{};
    std::atomic<int32_t> rxFaderDirtyMask_{0};

    std::atomic<int64_t> txCount_{0};
    std::atomic<int64_t> rxCount_{0};
    std::atomic<int64_t> lastTxNs_{0};
    std::atomic<int64_t> lastRxNs_{0};
    std::atomic<int64_t> stallCount_{0};
    std::atomic<int64_t> lastStallNs_{0};
    std::atomic<bool> fatalWriteError_{false};
    std::atomic<bool> shedPendingNonNotes_{false};
    std::atomic<int64_t> droppedNonNoteCount_{0};

    AtomicLatencyStat amidiWriteUs_;
    AtomicLatencyStat queueToSendUs_;
};

} // namespace tabpad
