#pragma once

#include <atomic>
#include <cstddef>
#include <cstdint>

namespace tabpad {

struct MidiPacket {
    uint8_t bytes[3] = {0, 0, 0};
    uint8_t len = 0;
    uint8_t isContinuous = 0; // non-zero for droppable CC/PB/aftertouch on >4ms stall
    uint32_t controlKey = 0;
    int64_t enqueueNs = 0;
};

/**
 * Lock-free Single-Producer Single-Consumer (SPSC) circular ring buffer.
 * Capacity must be a power of two. Zero dynamic allocations.
 */
template <size_t Capacity = 1024>
class SpscRingBuffer {
    static_assert((Capacity & (Capacity - 1)) == 0, "Capacity must be a power of two");

public:
    bool tryPush(const MidiPacket& pkt) noexcept {
        const size_t tail = tail_.load(std::memory_order_relaxed);
        const size_t nextTail = (tail + 1) & kMask;
        if (nextTail == head_.load(std::memory_order_acquire)) {
            return false;
        }
        buffer_[tail] = pkt;
        tail_.store(nextTail, std::memory_order_release);
        return true;
    }

    bool tryPop(MidiPacket& out) noexcept {
        const size_t head = head_.load(std::memory_order_relaxed);
        if (head == tail_.load(std::memory_order_acquire)) {
            return false;
        }
        out = buffer_[head];
        head_.store((head + 1) & kMask, std::memory_order_release);
        return true;
    }

    /**
     * Consumer-only snapshot of tail used to shed droppable non-note traffic upon stall.
     */
    size_t consumerSnapshotTail() const noexcept {
        return tail_.load(std::memory_order_acquire);
    }

    bool consumerAtOrPastTail(size_t targetTail) const noexcept {
        return head_.load(std::memory_order_relaxed) == targetTail;
    }

    void resetConsumerToTail() noexcept {
        head_.store(tail_.load(std::memory_order_acquire), std::memory_order_release);
    }

private:
    static constexpr size_t kMask = Capacity - 1;

    alignas(64) std::atomic<size_t> head_{0};
    alignas(64) std::atomic<size_t> tail_{0};
    MidiPacket buffer_[Capacity]{};
};

} // namespace tabpad
