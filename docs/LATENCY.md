# TabPad Latency Measurement Guide

No touch-to-sound latency figure is claimed upfront because the tablet's touch digitizer scan rate, OS USB driver scheduling, and PC ASIO audio buffer dominate total latency. Instead, TabPad instruments every software stage we own so you can measure and optimize empirically on your real Samsung Galaxy Tab S4 + Windows/REAPER setup.

---

## 1. On-Device Breakdown (`Debug Latency Overlay`)

Enable **Settings -> Debug latency overlay** to inspect live **min / avg / max** statistics (sampled off the hot path via primitive atomics; no heap allocations on touch):

1. **Delivery delay (ms)**
   $$\text{deliveryMs} = \text{SystemClock.uptimeMillis}() - \text{MotionEvent.getEventTime}()$$
   Measures elapsed time from the kernel input event timestamp until `FullScreenPadView.onTouchEvent()` receives the event. Toggle **Settings -> Unbuffered touch** (`ON` vs `OFF`) to compare `requestUnbufferedDispatch(event)` impact on `MOVE` and `DOWN` latency.

2. **Touch handoff (us)**
   Time in microseconds (`System.nanoTime()`) inside `onTouchEvent` from note dispatch start until JNI returns:
   - In **`QUEUED`** mode: covers MIDI byte build + lock-free SPSC ring push + `eventfd` wakeup write.
   - In **`DIRECT`** mode: covers MIDI byte build + full synchronous `AMidiInputPort_send()` call.

3. **AMidi write (us)**
   C++ `CLOCK_MONOTONIC` elapsed time across `AMidiInputPort_send()` itself (plus total enqueue-to-send duration in `QUEUED` mode). If any single `AMidiInputPort_send()` exceeds **4,000 us (4 ms)** or fails (`< 0`), the stall watchdog increments **Stalls**, drops queued non-note CC traffic, and flashes **`MIDI stalled`** in red on the top status chip.

---

## 2. End-to-End Acoustic Nail-Tap Test (Ground Truth)

Software timers stop when bytes enter the Android USB MIDI stack. To measure true touch-to-sound latency on the Tab S4 -> Windows -> REAPER -> Audio Interface chain:

1. Place a microphone equidistant (~20 cm) from the Tab S4 glass and your monitor speaker/headphone cup.
2. Arm a microphone track in REAPER and a VSTi drum track triggered by TabPad (`Note 36, Ch 10`).
3. Hit record and tap Pad 1 sharply with a **fingernail** 20 times so both the glass tap click and the VSTi transient appear on the recorded waveform.
4. Zoom into the REAPER timeline and measure the time delta between the **fingernail click transient** and the **audio onset**. Use the **median** of 20 hits.
5. Repeat an **A/B matrix** and keep your fastest stable configuration:
   - `Send path`: `QUEUED` vs `DIRECT`
   - `Unbuffered touch`: `ON` vs `OFF`
   - PC interface: ASIO buffer `64` / `128` samples, direct motherboard USB-C/USB-A port (no hub), tablet battery saver `OFF`.
