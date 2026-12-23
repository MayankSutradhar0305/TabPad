#include "MidiEngine.hpp"

#include <android/log.h>
#include <arpa/inet.h>
#include <poll.h>
#include <sys/eventfd.h>
#include <sys/prctl.h>
#include <sys/resource.h>
#include <sys/socket.h>
#include <time.h>
#include <unistd.h>
#include <algorithm>
#include <cstring>

#define LOG_TAG "TabPadMidi"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)

namespace tabpad {

int64_t MidiEngine::nowMonotonicNs() noexcept {
    struct timespec ts{};
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return static_cast<int64_t>(ts.tv_sec) * 1'000'000'000LL + static_cast<int64_t>(ts.tv_nsec);
}

void NativeClockEstimator::reset() noexcept {
    head = 0;
    count = 0;
    bpmTenths.store(0, std::memory_order_release);
    playing.store(false, std::memory_order_release);
    tickCounter.store(0, std::memory_order_release);
    lastTickNs.store(0, std::memory_order_release);
}

void NativeClockEstimator::onRealtimeByte(uint8_t statusByte, int64_t tsNs) noexcept {
    switch (statusByte) {
        case 0xFA:
            playing.store(true, std::memory_order_release);
            tickCounter.store(0, std::memory_order_release);
            head = 0;
            count = 0;
            break;
        case 0xFB:
            playing.store(true, std::memory_order_release);
            break;
        case 0xFC:
            playing.store(false, std::memory_order_release);
            head = 0;
            count = 0;
            break;
        case 0xF8: {
            tickCounter.fetch_add(1, std::memory_order_release);
            lastTickNs.store(tsNs, std::memory_order_release);

            if (count > 0) {
                const int prevIdx = (head - 1 + kBufLen) % kBufLen;
                const int64_t dt = tsNs - timestampsNs[prevIdx];
                if (dt <= 0 || dt > 500'000'000LL) {
                    count = 0;
                    head = 0;
                }
            }
            timestampsNs[head] = tsNs;
            head = (head + 1) % kBufLen;
            if (count < kBufLen) count++;

            if (count >= 2) {
                const int oldestIdx = (count < kBufLen) ? 0 : head;
                const int newestIdx = (head - 1 + kBufLen) % kBufLen;
                const int intervals = count - 1;
                const int64_t spanNs = timestampsNs[newestIdx] - timestampsNs[oldestIdx];
                if (spanNs > 0) {
                    const double bpm = (60'000'000'000.0 * static_cast<double>(intervals)) /
                                       (24.0 * static_cast<double>(spanNs));
                    const int32_t tenths = static_cast<int32_t>(bpm * 10.0 + 0.5);
                    if (tenths >= 200 && tenths <= 4000) {
                        bpmTenths.store(tenths, std::memory_order_release);
                    }
                }
            }
            break;
        }
        default:
            break;
    }
}

MidiEngine::MidiEngine() = default;

MidiEngine::~MidiEngine() {
    stop();
}

void MidiEngine::start() {
    if (running_.exchange(true)) return;
    wakeFd_ = eventfd(0, EFD_NONBLOCK | EFD_CLOEXEC);
    senderThread_ = std::thread(&MidiEngine::senderLoop, this);
    receiverThread_ = std::thread(&MidiEngine::receiverLoop, this);
}

void MidiEngine::stop() {
    if (!running_.exchange(false)) return;
    wakeSender();
    if (senderThread_.joinable()) senderThread_.join();
    if (receiverThread_.joinable()) receiverThread_.join();
    detachDevice();
    clearRtpSocketTarget();
    if (wakeFd_ >= 0) {
        close(wakeFd_);
        wakeFd_ = -1;
    }
}

bool MidiEngine::attachDevice(JNIEnv* env, jobject javaMidiDevice, int32_t inputPortNum, int32_t outputPortNum) {
    detachDevice();
    if (!env || !javaMidiDevice || inputPortNum < 0) {
        return false;
    }

    AMidiDevice* dev = nullptr;
    if (AMidiDevice_fromJava(env, javaMidiDevice, &dev) != AMEDIA_OK || dev == nullptr) {
        LOGW("AMidiDevice_fromJava failed");
        return false;
    }

    AMidiInputPort* inPort = nullptr;
    if (AMidiInputPort_open(dev, inputPortNum, &inPort) != AMEDIA_OK || inPort == nullptr) {
        LOGW("AMidiInputPort_open(%d) failed", inputPortNum);
        AMidiDevice_release(dev);
        return false;
    }

    AMidiOutputPort* outPort = nullptr;
    if (outputPortNum >= 0) {
        const ssize_t numOut = AMidiDevice_getNumOutputPorts(dev);
        if (outputPortNum < numOut) {
            if (AMidiOutputPort_open(dev, outputPortNum, &outPort) != AMEDIA_OK) {
                LOGW("AMidiOutputPort_open(%d) failed (continuing TX-only)", outputPortNum);
                outPort = nullptr;
            }
        }
    }

    {
        std::lock_guard<std::mutex> lock(portMutex_);
        device_ = dev;
        inputPort_ = inPort;
        outputPort_ = outPort;
    }

    fatalWriteError_.store(false, std::memory_order_release);
    lastStallNs_.store(0, std::memory_order_release);
    externalPadFeedbackMask_.store(0, std::memory_order_release);
    clock_.reset();
    {
        std::lock_guard<std::mutex> lock(throttleMutex_);
        for (auto& e : controlTable_) {
            e.used = false;
            e.lastValue = -1;
            e.lastSentNs = 0;
        }
    }

    LOGI("Attached AMidi device (in=%d, out=%d)", inputPortNum, outputPortNum);
    return true;
}

void MidiEngine::detachDevice() {
    clearAllRepeatSlots();
    std::lock_guard<std::mutex> lock(portMutex_);
    if (inputPort_) {
        AMidiInputPort_close(inputPort_);
        inputPort_ = nullptr;
    }
    if (outputPort_) {
        AMidiOutputPort_close(outputPort_);
        outputPort_ = nullptr;
    }
    if (device_) {
        AMidiDevice_release(device_);
        device_ = nullptr;
    }
    fatalWriteError_.store(false, std::memory_order_release);
    externalPadFeedbackMask_.store(0, std::memory_order_release);
    clock_.reset();
}

void MidiEngine::setRtpSocketTarget(
    int32_t udpFd,
    const char* hostIp,
    int32_t dataPort,
    uint32_t localSsrc,
    int64_t startTimeMs
) noexcept {
    std::lock_guard<std::mutex> lock(portMutex_);
    if (udpFd < 0 || !hostIp || dataPort <= 0) {
        rtpActive_ = false;
        rtpUdpFd_ = -1;
        return;
    }
    std::memset(&rtpDestAddr_, 0, sizeof(rtpDestAddr_));
    rtpDestAddr_.sin_family = AF_INET;
    rtpDestAddr_.sin_port = htons(static_cast<uint16_t>(dataPort));
    if (inet_pton(AF_INET, hostIp, &rtpDestAddr_.sin_addr) != 1) {
        rtpActive_ = false;
        rtpUdpFd_ = -1;
        return;
    }
    rtpUdpFd_ = udpFd;
    rtpSsrc_ = localSsrc;
    rtpStartMs_ = startTimeMs;
    rtpActive_ = true;
}

void MidiEngine::clearRtpSocketTarget() noexcept {
    std::lock_guard<std::mutex> lock(portMutex_);
    rtpActive_ = false;
    rtpUdpFd_ = -1;
}

void MidiEngine::setSendPath(SendPathMode mode) noexcept {
    sendPath_.store(static_cast<int32_t>(mode), std::memory_order_release);
}

SendPathMode MidiEngine::getSendPath() const noexcept {
    return (sendPath_.load(std::memory_order_acquire) == static_cast<int32_t>(SendPathMode::DIRECT))
        ? SendPathMode::DIRECT
        : SendPathMode::QUEUED;
}

void MidiEngine::configureRepeat(
    int32_t bpmTenths,
    int32_t rateCode,
    bool triplet,
    int32_t tempoSourceCode
) noexcept {
    repeatBpmTenths_.store(std::clamp(bpmTenths, 200, 3000), std::memory_order_release);
    repeatRateCode_.store(std::clamp(rateCode, 0, 3), std::memory_order_release);
    repeatTriplet_.store(triplet, std::memory_order_release);
    tempoSource_.store(std::clamp(tempoSourceCode, 0, 2), std::memory_order_release);
    wakeSender();
}

void MidiEngine::setRepeatSlot(int32_t slotIdx, bool active, int32_t channel, int32_t note, int32_t velocity) noexcept {
    if (slotIdx < 0 || slotIdx >= 16) return;
    {
        std::lock_guard<std::mutex> lock(repeatMutex_);
        RepeatSlot& s = repeatSlots_[slotIdx];
        if (active) {
            s.channel = static_cast<uint8_t>(std::clamp(channel, 1, 16));
            s.note = static_cast<uint8_t>(std::clamp(note, 0, 127));
            s.velocity = static_cast<uint8_t>(std::clamp(velocity, 1, 127));
            s.dirtyDeactivate = false;
            if (!s.active) {
                s.active = true;
                s.dirtyActivate = true;
            }
        } else {
            s.active = false;
            s.dirtyActivate = false;
            if (s.noteSounding) {
                s.dirtyDeactivate = true;
            }
        }
        int32_t mask = 0;
        for (int i = 0; i < 16; ++i) {
            if (repeatSlots_[i].active) mask |= (1 << i);
        }
        activeRepeatMask_.store(mask, std::memory_order_release);
    }
    wakeSender();
}

void MidiEngine::clearAllRepeatSlots() noexcept {
    uint8_t offBuf[16 * 3];
    int offLen = 0;
    {
        std::lock_guard<std::mutex> lock(repeatMutex_);
        for (auto& s : repeatSlots_) {
            if (s.noteSounding) {
                offBuf[offLen++] = static_cast<uint8_t>(0x80 | ((s.channel - 1) & 0x0F));
                offBuf[offLen++] = static_cast<uint8_t>(s.note & 0x7F);
                offBuf[offLen++] = 0;
            }
            s.active = false;
            s.dirtyActivate = false;
            s.dirtyDeactivate = false;
            s.noteSounding = false;
            s.nextTriggerNs = 0;
            s.noteOffNs = 0;
        }
        activeRepeatMask_.store(0, std::memory_order_release);
    }
    if (offLen > 0) {
        sendRawLocked(offBuf, static_cast<size_t>(offLen), nowMonotonicNs(), false);
    }
    wakeSender();
}

void MidiEngine::setMonitorEnabled(bool enabled) noexcept {
    monitorEnabled_.store(enabled, std::memory_order_release);
}

void MidiEngine::clearMonitor() noexcept {
    std::lock_guard<std::mutex> lock(monitorMutex_);
    monitorWriteSeq_ = 0;
    for (auto& m : monitorRing_) {
        m.packedMeta = 0;
        m.timestampNs = 0;
    }
}

void MidiEngine::appendMonitorLocked(bool isRx, const uint8_t* bytes, size_t len, int64_t tsNs) noexcept {
    if (!monitorEnabled_.load(std::memory_order_relaxed) || !bytes || len == 0) return;
    const size_t clampedLen = std::min<size_t>(len, 3);
    const uint64_t b0 = bytes[0];
    const uint64_t b1 = (clampedLen >= 2) ? bytes[1] : 0ULL;
    const uint64_t b2 = (clampedLen >= 3) ? bytes[2] : 0ULL;

    std::lock_guard<std::mutex> lock(monitorMutex_);
    const uint64_t seq = ++monitorWriteSeq_;
    const size_t idx = static_cast<size_t>(seq % kMonitorCap);
    const uint64_t meta =
        (isRx ? (1ULL << 63) : 0ULL) |
        (static_cast<uint64_t>(clampedLen & 0x7ULL) << 56) |
        ((seq & 0xFFFFFFFFULL) << 24) |
        (b0 << 16) | (b1 << 8) | b2;
    monitorRing_[idx].packedMeta = meta;
    monitorRing_[idx].timestampNs = tsNs;
}

int32_t MidiEngine::readMonitorEntries(int64_t* outPairs, int32_t maxEntries) const noexcept {
    if (!outPairs || maxEntries <= 0) return 0;
    std::lock_guard<std::mutex> lock(monitorMutex_);
    const uint64_t total = monitorWriteSeq_;
    if (total == 0) return 0;
    const uint64_t count = std::min<uint64_t>({total, kMonitorCap, static_cast<uint64_t>(maxEntries)});
    const uint64_t firstSeq = total - count + 1;
    int32_t written = 0;
    for (uint64_t s = firstSeq; s <= total; ++s) {
        const size_t idx = static_cast<size_t>(s % kMonitorCap);
        outPairs[written * 2] = static_cast<int64_t>(monitorRing_[idx].packedMeta);
        outPairs[written * 2 + 1] = monitorRing_[idx].timestampNs;
        written++;
    }
    return written;
}

void MidiEngine::configureFeedbackMapping(int32_t padChannel, int32_t faderChannel, int32_t activeBankBaseNote) noexcept {
    fbPadChannel_.store(std::clamp(padChannel, 1, 16), std::memory_order_release);
    fbFaderChannel_.store(std::clamp(faderChannel, 1, 16), std::memory_order_release);
    fbBankBaseNote_.store(std::clamp(activeBankBaseNote, 0, 112), std::memory_order_release);
}

void MidiEngine::injectExternalRxMidi(const uint8_t* data, size_t len) noexcept {
    if (!data || len == 0) return;
    const int64_t ts = nowMonotonicNs();
    rxCount_.fetch_add(1, std::memory_order_relaxed);
    lastRxNs_.store(ts, std::memory_order_release);
    processIncomingMidiMessage(data, len, ts);
}

int32_t MidiEngine::readRxFaderFeedback(int32_t* out8) noexcept {
    const int32_t dirty = rxFaderDirtyMask_.exchange(0, std::memory_order_acq_rel);
    if (dirty != 0 && out8) {
        for (int i = 0; i < 8; ++i) {
            out8[i] = rxFaderValues_[i].load(std::memory_order_acquire);
        }
    }
    return dirty;
}

void MidiEngine::processIncomingMidiMessage(const uint8_t* data, size_t len, int64_t localTs) noexcept {
    if (!data || len == 0) return;

    size_t i = 0;
    while (i < len) {
        const uint8_t b = data[i];
        if (b >= 0xF8) {
            clock_.onRealtimeByte(b, localTs);
            if (b == 0xF8 && activeRepeatMask_.load(std::memory_order_relaxed) != 0) {
                wakeSender();
            }
            if (b == 0xFA || b == 0xFC) {
                int32_t mask = transportFeedbackMask_.load(std::memory_order_relaxed);
                if (b == 0xFA) mask = (mask | 1) & ~2;
                else mask = (mask & ~1) | 2;
                transportFeedbackMask_.store(mask, std::memory_order_release);
            }
            appendMonitorLocked(true, &b, 1, localTs);
            i += 1;
            continue;
        }
        if ((b & 0x80) == 0) {
            i += 1;
            continue;
        }
        const uint8_t msgType = b & 0xF0;
        const size_t expectedLen = (msgType == 0xC0 || msgType == 0xD0) ? 2 : 3;
        if (i + expectedLen > len) break;

        appendMonitorLocked(true, &data[i], expectedLen, localTs);

        const int ch1to16 = static_cast<int>(b & 0x0F) + 1;
        const uint8_t d1 = data[i + 1];
        const uint8_t d2 = (expectedLen >= 3) ? data[i + 2] : 0;

        if (ch1to16 == fbPadChannel_.load(std::memory_order_relaxed)) {
            const int base = fbBankBaseNote_.load(std::memory_order_relaxed);
            if (msgType == 0x90 && d2 > 0) {
                const int offset = static_cast<int>(d1) - base;
                if (offset >= 0 && offset < 16) {
                    externalPadFeedbackMask_.fetch_or(1 << offset, std::memory_order_release);
                }
            } else if (msgType == 0x80 || (msgType == 0x90 && d2 == 0)) {
                const int offset = static_cast<int>(d1) - base;
                if (offset >= 0 && offset < 16) {
                    externalPadFeedbackMask_.fetch_and(~(1 << offset), std::memory_order_release);
                }
            }
        }
        if (msgType == 0xB0 && ch1to16 == fbFaderChannel_.load(std::memory_order_relaxed)) {
            if (d1 >= 20 && d1 <= 27) {
                const int idx = static_cast<int>(d1) - 20;
                rxFaderValues_[idx].store(static_cast<int32_t>(d2 & 0x7F), std::memory_order_release);
                rxFaderDirtyMask_.fetch_or(1 << idx, std::memory_order_release);
            } else if (d1 >= 102 && d1 <= 106) {
                const int bit = 1 << (d1 - 102);
                if (d2 >= 64) {
                    transportFeedbackMask_.fetch_or(bit, std::memory_order_release);
                } else {
                    transportFeedbackMask_.fetch_and(~bit, std::memory_order_release);
                }
            }
        }
        i += expectedLen;
    }
}

uint32_t MidiEngine::makeControlKey(uint8_t status, uint8_t d1) noexcept {
    const uint32_t msgType = status & 0xF0U;
    const uint32_t ch = status & 0x0FU;
    if (msgType == 0xB0U || msgType == 0xA0U) {
        return (msgType << 16) | (ch << 8) | static_cast<uint32_t>(d1 & 0x7FU);
    }
    return (msgType << 16) | (ch << 8);
}

bool MidiEngine::allowContinuousSend(uint32_t controlKey, int32_t val, int64_t nowNs) noexcept {
    std::lock_guard<std::mutex> lock(throttleMutex_);
    const size_t start = static_cast<size_t>(controlKey % kMaxControls);
    for (size_t i = 0; i < kMaxControls; ++i) {
        ControlThrottleEntry& entry = controlTable_[(start + i) % kMaxControls];
        if (!entry.used) {
            entry.used = true;
            entry.controlKey = controlKey;
            entry.lastValue = val;
            entry.lastSentNs = nowNs;
            return true;
        }
        if (entry.controlKey == controlKey) {
            if (entry.lastValue == val) return false;
            if ((nowNs - entry.lastSentNs) < kControlThrottleNs) return false;
            entry.lastValue = val;
            entry.lastSentNs = nowNs;
            return true;
        }
    }
    return true;
}

int64_t MidiEngine::submitShortMessage(
    uint8_t b0,
    uint8_t b1,
    uint8_t b2,
    uint8_t len,
    bool isContinuous,
    int32_t valueKeyForDedup
) noexcept {
    const int64_t tStart = nowMonotonicNs();
    if (len == 0 || len > 3) {
        return nowMonotonicNs() - tStart;
    }

    const uint32_t ctrlKey = isContinuous ? makeControlKey(b0, b1) : 0U;
    if (isContinuous && !allowContinuousSend(ctrlKey, valueKeyForDedup, tStart)) {
        return nowMonotonicNs() - tStart;
    }

    MidiPacket pkt;
    pkt.bytes[0] = b0;
    pkt.bytes[1] = b1;
    pkt.bytes[2] = b2;
    pkt.len = len;
    pkt.isContinuous = isContinuous ? 1 : 0;
    pkt.controlKey = ctrlKey;
    pkt.enqueueNs = tStart;

    if (getSendPath() == SendPathMode::DIRECT) {
        transmitPacket(pkt);
        return nowMonotonicNs() - tStart;
    }

    if (!ring_.tryPush(pkt)) {
        if (pkt.isContinuous) {
            droppedNonNoteCount_.fetch_add(1, std::memory_order_relaxed);
        } else {
            transmitPacket(pkt);
        }
    } else {
        wakeSender();
    }
    return nowMonotonicNs() - tStart;
}

void MidiEngine::sendPanic() noexcept {
    clearAllRepeatSlots();
    uint8_t panicBuf[16 * 6];
    int pos = 0;
    for (int ch = 0; ch < 16; ++ch) {
        panicBuf[pos++] = static_cast<uint8_t>(0xB0 | ch);
        panicBuf[pos++] = 120;
        panicBuf[pos++] = 0;
        panicBuf[pos++] = static_cast<uint8_t>(0xB0 | ch);
        panicBuf[pos++] = 123;
        panicBuf[pos++] = 0;
    }
    sendRawLocked(panicBuf, static_cast<size_t>(pos), nowMonotonicNs(), false);
}

void MidiEngine::resetStats() noexcept {
    amidiWriteUs_.reset();
    queueToSendUs_.reset();
    stallCount_.store(0, std::memory_order_relaxed);
    droppedNonNoteCount_.store(0, std::memory_order_relaxed);
    lastStallNs_.store(0, std::memory_order_release);
}

void MidiEngine::readTelemetry(int64_t* out20) const noexcept {
    if (!out20) return;
    const int64_t nowNs = nowMonotonicNs();
    const int64_t lastStall = lastStallNs_.load(std::memory_order_acquire);
    const bool stalled = fatalWriteError_.load(std::memory_order_acquire) ||
                         (lastStall > 0 && (nowNs - lastStall) < kStallDisplayHoldNs);

    out20[0] = txCount_.load(std::memory_order_relaxed);
    out20[1] = rxCount_.load(std::memory_order_relaxed);
    out20[2] = lastTxNs_.load(std::memory_order_relaxed);
    out20[3] = lastRxNs_.load(std::memory_order_relaxed);
    out20[4] = stallCount_.load(std::memory_order_relaxed);
    out20[5] = droppedNonNoteCount_.load(std::memory_order_relaxed);
    out20[6] = stalled ? 1 : 0;
    out20[7] = static_cast<int64_t>(clock_.bpmTenths.load(std::memory_order_acquire));
    out20[8] = clock_.playing.load(std::memory_order_acquire) ? 1 : 0;

    const int64_t aCount = amidiWriteUs_.count.load(std::memory_order_relaxed);
    out20[9] = (aCount > 0) ? amidiWriteUs_.minVal.load(std::memory_order_relaxed) : 0;
    out20[10] = (aCount > 0) ? (amidiWriteUs_.sumVal.load(std::memory_order_relaxed) / aCount) : 0;
    out20[11] = (aCount > 0) ? amidiWriteUs_.maxVal.load(std::memory_order_relaxed) : 0;
    out20[12] = aCount;

    const int64_t qCount = queueToSendUs_.count.load(std::memory_order_relaxed);
    out20[13] = (qCount > 0) ? queueToSendUs_.minVal.load(std::memory_order_relaxed) : 0;
    out20[14] = (qCount > 0) ? (queueToSendUs_.sumVal.load(std::memory_order_relaxed) / qCount) : 0;
    out20[15] = (qCount > 0) ? queueToSendUs_.maxVal.load(std::memory_order_relaxed) : 0;
    out20[16] = qCount;
    out20[17] = static_cast<int64_t>(activeRepeatMask_.load(std::memory_order_acquire));
    out20[18] = static_cast<int64_t>(externalPadFeedbackMask_.load(std::memory_order_acquire));
    out20[19] = static_cast<int64_t>(transportFeedbackMask_.load(std::memory_order_acquire));
}

void MidiEngine::transmitPacket(const MidiPacket& pkt) noexcept {
    sendRawLocked(pkt.bytes, pkt.len, pkt.enqueueNs, pkt.isContinuous != 0);
}

void MidiEngine::sendRawLocked(const uint8_t* bytes, size_t len, int64_t enqueueNs, bool /*droppable*/) noexcept {
    if (!bytes || len == 0) return;
    int64_t tAfter = nowMonotonicNs();
    bool sentAnything = false;

    {
        std::lock_guard<std::mutex> lock(portMutex_);
        if (inputPort_) {
            const int64_t tBefore = nowMonotonicNs();
            const ssize_t sent = AMidiInputPort_send(inputPort_, bytes, len);
            tAfter = nowMonotonicNs();

            const int64_t sendNs = tAfter - tBefore;
            amidiWriteUs_.record(sendNs / 1000LL);
            if (enqueueNs > 0 && tAfter >= enqueueNs) {
                queueToSendUs_.record((tAfter - enqueueNs) / 1000LL);
            }

            if (sent < 0 || static_cast<size_t>(sent) != len) {
                stallCount_.fetch_add(1, std::memory_order_relaxed);
                lastStallNs_.store(tAfter, std::memory_order_release);
                fatalWriteError_.store(true, std::memory_order_release);
                shedPendingNonNotes_.store(true, std::memory_order_release);
                wakeSender();
                return;
            }
            if (sendNs > kStallThresholdNs) {
                stallCount_.fetch_add(1, std::memory_order_relaxed);
                lastStallNs_.store(tAfter, std::memory_order_release);
                shedPendingNonNotes_.store(true, std::memory_order_release);
                wakeSender();
            }
            sentAnything = true;
        }

        if (rtpActive_ && rtpUdpFd_ >= 0 && len > 0 && len <= 128) {
            // Native zero-alloc RFC 6295 RTP-MIDI packet with per-message 0x00 delta framing
            uint8_t cmdBuf[256];
            size_t cmdLen = 0;
            size_t pos = 0;
            size_t msgIdx = 0;
            while (pos < len && cmdLen < sizeof(cmdBuf)) {
                const uint8_t st = bytes[pos];
                if ((st & 0x80) == 0) break;
                if (msgIdx > 0) {
                    cmdBuf[cmdLen++] = 0x00;
                    if (cmdLen >= sizeof(cmdBuf)) break;
                }
                if (st == 0xF0) {
                    while (pos < len && cmdLen < sizeof(cmdBuf)) {
                        const uint8_t b = bytes[pos++];
                        cmdBuf[cmdLen++] = b;
                        if (b == 0xF7) break;
                    }
                } else {
                    size_t totalBytes = 3;
                    if (st >= 0xF8 || (st >= 0xF4 && st <= 0xF7)) {
                        totalBytes = 1;
                    } else if (st == 0xF1 || st == 0xF3 || (st & 0xF0) == 0xC0 || (st & 0xF0) == 0xD0) {
                        totalBytes = 2;
                    }
                    const size_t take = std::min<size_t>({totalBytes, len - pos, sizeof(cmdBuf) - cmdLen});
                    std::memcpy(&cmdBuf[cmdLen], &bytes[pos], take);
                    pos += take;
                    cmdLen += take;
                }
                msgIdx++;
            }

            if (cmdLen > 0) {
                uint8_t rtp[16 + 256];
                rtp[0] = 0x80; // V=2
                rtp[1] = 0x61; // PT=97
                const uint16_t seq = rtpSeq_++;
                rtp[2] = static_cast<uint8_t>((seq >> 8) & 0xFF);
                rtp[3] = static_cast<uint8_t>(seq & 0xFF);

                const uint32_t ts = static_cast<uint32_t>((tAfter / 100'000LL) & 0xFFFFFFFFULL);
                rtp[4] = static_cast<uint8_t>((ts >> 24) & 0xFF);
                rtp[5] = static_cast<uint8_t>((ts >> 16) & 0xFF);
                rtp[6] = static_cast<uint8_t>((ts >> 8) & 0xFF);
                rtp[7] = static_cast<uint8_t>(ts & 0xFF);

                rtp[8] = static_cast<uint8_t>((rtpSsrc_ >> 24) & 0xFF);
                rtp[9] = static_cast<uint8_t>((rtpSsrc_ >> 16) & 0xFF);
                rtp[10] = static_cast<uint8_t>((rtpSsrc_ >> 8) & 0xFF);
                rtp[11] = static_cast<uint8_t>(rtpSsrc_ & 0xFF);

                size_t headerLen = 13;
                if (cmdLen <= 15) {
                    rtp[12] = static_cast<uint8_t>(cmdLen & 0x0F);
                } else {
                    rtp[12] = static_cast<uint8_t>(0x80 | ((cmdLen >> 8) & 0x0F));
                    rtp[13] = static_cast<uint8_t>(cmdLen & 0xFF);
                    headerLen = 14;
                }
                std::memcpy(&rtp[headerLen], cmdBuf, cmdLen);
                const ssize_t uSent = sendto(
                    rtpUdpFd_,
                    rtp,
                    headerLen + cmdLen,
                    MSG_DONTWAIT,
                    reinterpret_cast<const sockaddr*>(&rtpDestAddr_),
                    sizeof(rtpDestAddr_)
                );
                if (uSent > 0) {
                    sentAnything = true;
                }
            }
        }
    }

    if (sentAnything) {
        txCount_.fetch_add(1, std::memory_order_relaxed);
        lastTxNs_.store(tAfter, std::memory_order_release);
        appendMonitorLocked(false, bytes, len, tAfter);
    }
}

void MidiEngine::shedPendingNonNotesOnStall() noexcept {
    const size_t targetTail = ring_.consumerSnapshotTail();
    MidiPacket skipped;
    while (!ring_.consumerAtOrPastTail(targetTail)) {
        if (!ring_.tryPop(skipped)) break;
        if (skipped.isContinuous != 0) {
            droppedNonNoteCount_.fetch_add(1, std::memory_order_relaxed);
        } else {
            std::lock_guard<std::mutex> lock(portMutex_);
            if (inputPort_) {
                const ssize_t r = AMidiInputPort_send(inputPort_, skipped.bytes, skipped.len);
                if (r > 0) {
                    const int64_t ts = nowMonotonicNs();
                    txCount_.fetch_add(1, std::memory_order_relaxed);
                    lastTxNs_.store(ts, std::memory_order_release);
                    appendMonitorLocked(false, skipped.bytes, skipped.len, ts);
                }
            }
        }
    }
}

int32_t MidiEngine::currentEffectiveBpmTenths() const noexcept {
    const int32_t manual = repeatBpmTenths_.load(std::memory_order_acquire);
    if (tempoSource_.load(std::memory_order_acquire) == static_cast<int32_t>(TempoSourceMode::REAPER_CLOCK)) {
        const int32_t ext = clock_.bpmTenths.load(std::memory_order_acquire);
        if (ext >= 200) return ext;
    }
    return manual;
}

int64_t MidiEngine::currentStepIntervalNs(int32_t bpmTenths) const noexcept {
    const int32_t clamped = std::clamp(bpmTenths, 200, 3000);
    const int64_t beatNs = 600'000'000'000LL / static_cast<int64_t>(clamped);
    static constexpr int64_t kSteps[4] = {1, 2, 4, 8};
    const int64_t div = kSteps[std::clamp(repeatRateCode_.load(std::memory_order_acquire), 0, 3)];
    if (!repeatTriplet_.load(std::memory_order_acquire)) {
        return beatNs / div;
    }
    return (beatNs * 2LL) / (3LL * div);
}

int32_t MidiEngine::currentTicksPerStep() const noexcept {
    static constexpr int32_t kStdTicks[4] = {24, 12, 6, 3};
    static constexpr int32_t kTrpTicks[4] = {16, 8, 4, 2};
    const int idx = std::clamp(repeatRateCode_.load(std::memory_order_acquire), 0, 3);
    return repeatTriplet_.load(std::memory_order_acquire) ? kTrpTicks[idx] : kStdTicks[idx];
}

int32_t MidiEngine::processNoteRepeat(int64_t nowNs) noexcept {
    const int32_t src = tempoSource_.load(std::memory_order_acquire);
    const int64_t lastTickNs = clock_.lastTickNs.load(std::memory_order_acquire);
    const uint64_t curTick = clock_.tickCounter.load(std::memory_order_acquire);
    const bool useReaperTickLock =
        (src == static_cast<int32_t>(TempoSourceMode::REAPER_CLOCK)) &&
        (lastTickNs > 0) &&
        ((nowNs - lastTickNs) < kClockActiveTimeoutNs);

    const int32_t bpmTenths = currentEffectiveBpmTenths();
    const int64_t stepNs = currentStepIntervalNs(bpmTenths);
    const int64_t gateNs = std::clamp(stepNs / 2LL, 3'000'000LL, stepNs - 1'000'000LL);
    const uint64_t ticksPerStep = static_cast<uint64_t>(currentTicksPerStep());

    uint8_t outBuf[16 * 6];
    int outLen = 0;
    int64_t earliestWakeNs = INT64_MAX;

    {
        std::lock_guard<std::mutex> lock(repeatMutex_);
        for (int i = 0; i < 16; ++i) {
            RepeatSlot& s = repeatSlots_[i];
            if (s.dirtyActivate) {
                s.dirtyActivate = false;
                s.nextTriggerNs = nowNs;
                s.nextTriggerTick = curTick;
            }

            if (s.noteSounding && (s.dirtyDeactivate || nowNs >= s.noteOffNs)) {
                outBuf[outLen++] = static_cast<uint8_t>(0x80 | ((s.channel - 1) & 0x0F));
                outBuf[outLen++] = static_cast<uint8_t>(s.note & 0x7F);
                outBuf[outLen++] = 0;
                s.noteSounding = false;
                s.dirtyDeactivate = false;
            }
            s.dirtyDeactivate = false;

            if (s.active) {
                const bool fireNow = useReaperTickLock
                    ? (curTick >= s.nextTriggerTick)
                    : (nowNs >= s.nextTriggerNs);

                if (fireNow) {
                    if (s.noteSounding) {
                        outBuf[outLen++] = static_cast<uint8_t>(0x80 | ((s.channel - 1) & 0x0F));
                        outBuf[outLen++] = static_cast<uint8_t>(s.note & 0x7F);
                        outBuf[outLen++] = 0;
                        s.noteSounding = false;
                    }
                    outBuf[outLen++] = static_cast<uint8_t>(0x90 | ((s.channel - 1) & 0x0F));
                    outBuf[outLen++] = static_cast<uint8_t>(s.note & 0x7F);
                    outBuf[outLen++] = static_cast<uint8_t>(s.velocity & 0x7F);
                    s.noteSounding = true;
                    s.noteOffNs = nowNs + gateNs;

                    if (useReaperTickLock) {
                        s.nextTriggerTick += ticksPerStep;
                        if (curTick > s.nextTriggerTick + ticksPerStep * 2ULL) {
                            s.nextTriggerTick = curTick + ticksPerStep;
                        }
                    }
                    s.nextTriggerNs += stepNs;
                    if (nowNs - s.nextTriggerNs > stepNs * 2LL) {
                        s.nextTriggerNs = nowNs + stepNs;
                    }
                }

                if (s.noteSounding) earliestWakeNs = std::min(earliestWakeNs, s.noteOffNs);
                if (!useReaperTickLock) earliestWakeNs = std::min(earliestWakeNs, s.nextTriggerNs);
            } else if (s.noteSounding) {
                earliestWakeNs = std::min(earliestWakeNs, s.noteOffNs);
            }
        }
    }

    if (outLen > 0) {
        sendRawLocked(outBuf, static_cast<size_t>(outLen), nowNs, false);
    }

    if (earliestWakeNs == INT64_MAX) return -1;
    const int64_t waitNs = earliestWakeNs - nowMonotonicNs();
    if (waitNs <= 0) return 0;
    const int32_t waitMs = static_cast<int32_t>((waitNs + 999'999LL) / 1'000'000LL);
    return std::clamp(waitMs, 1, 200);
}

void MidiEngine::wakeSender() noexcept {
    if (wakeFd_ >= 0) {
        const uint64_t val = 1ULL;
        const ssize_t ignored = write(wakeFd_, &val, sizeof(val));
        (void)ignored;
    }
}

void MidiEngine::senderLoop() {
    prctl(PR_SET_NAME, "TabPadMidiTx", 0, 0, 0);
    setpriority(PRIO_PROCESS, static_cast<id_t>(gettid()), -19);
    prctl(PR_SET_TIMERSLACK, 1, 0, 0, 0);

    MidiPacket pkt;
    struct pollfd pfd{};
    pfd.fd = wakeFd_;
    pfd.events = POLLIN;

    while (running_.load(std::memory_order_acquire)) {
        if (shedPendingNonNotes_.exchange(false, std::memory_order_acq_rel)) {
            shedPendingNonNotesOnStall();
        }
        while (ring_.tryPop(pkt)) {
            if (shedPendingNonNotes_.exchange(false, std::memory_order_acq_rel)) {
                if (pkt.isContinuous != 0) {
                    droppedNonNoteCount_.fetch_add(1, std::memory_order_relaxed);
                    shedPendingNonNotesOnStall();
                    continue;
                }
                transmitPacket(pkt);
                shedPendingNonNotesOnStall();
                continue;
            }
            transmitPacket(pkt);
        }

        const int32_t timeoutMs = processNoteRepeat(nowMonotonicNs());
        if (!running_.load(std::memory_order_acquire)) break;

        if (wakeFd_ >= 0) {
            const int rc = poll(&pfd, 1, timeoutMs);
            if (rc > 0 && (pfd.revents & POLLIN)) {
                uint64_t drained = 0;
                while (read(wakeFd_, &drained, sizeof(drained)) > 0) {}
            }
        } else {
            struct timespec ts{0, 1'000'000L};
            nanosleep(&ts, nullptr);
        }
    }
}

void MidiEngine::receiverLoop() {
    prctl(PR_SET_NAME, "TabPadMidiRx", 0, 0, 0);
    setpriority(PRIO_PROCESS, static_cast<id_t>(gettid()), 5);
    uint8_t buf[256];
    struct timespec sleepTs{0, 1'200'000L};

    while (running_.load(std::memory_order_acquire)) {
        bool hadAny = false;
        {
            std::lock_guard<std::mutex> lock(portMutex_);
            if (outputPort_) {
                int32_t opcode = 0;
                size_t received = 0;
                int64_t tsNs = 0;
                while (true) {
                    const ssize_t count = AMidiOutputPort_receive(
                        outputPort_, &opcode, buf, sizeof(buf), &received, &tsNs
                    );
                    if (count <= 0) break;
                    hadAny = true;
                    if (opcode == AMIDI_OPCODE_DATA && received > 0) {
                        const int64_t localTs = nowMonotonicNs();
                        rxCount_.fetch_add(1, std::memory_order_relaxed);
                        lastRxNs_.store(localTs, std::memory_order_release);
                        processIncomingMidiMessage(buf, received, localTs);
                    }
                }
            }
        }
        if (!hadAny) {
            nanosleep(&sleepTs, nullptr);
        }
    }
}

} // namespace tabpad
