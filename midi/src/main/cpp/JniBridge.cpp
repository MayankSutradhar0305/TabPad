#include <jni.h>
#include "MidiEngine.hpp"

namespace {
tabpad::MidiEngine gEngine;
}

extern "C" JNIEXPORT void JNICALL
Java_com_tabpad_midi_NativeMidiBridge_nativeStart(JNIEnv*, jobject) {
    gEngine.start();
}

extern "C" JNIEXPORT void JNICALL
Java_com_tabpad_midi_NativeMidiBridge_nativeStop(JNIEnv*, jobject) {
    gEngine.stop();
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_tabpad_midi_NativeMidiBridge_nativeAttachDevice(
    JNIEnv* env,
    jobject,
    jobject midiDevice,
    jint inputPortNum,
    jint outputPortNum
) {
    return gEngine.attachDevice(env, midiDevice, inputPortNum, outputPortNum) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_tabpad_midi_NativeMidiBridge_nativeDetachDevice(JNIEnv*, jobject) {
    gEngine.detachDevice();
}

extern "C" JNIEXPORT void JNICALL
Java_com_tabpad_midi_NativeMidiBridge_nativeSetRtpTarget(
    JNIEnv* env,
    jobject,
    jint udpFd,
    jstring hostIp,
    jint dataPort,
    jint localSsrc,
    jlong startTimeMs
) {
    const char* ipChars = hostIp ? env->GetStringUTFChars(hostIp, nullptr) : nullptr;
    gEngine.setRtpSocketTarget(udpFd, ipChars, dataPort, static_cast<uint32_t>(localSsrc), startTimeMs);
    if (hostIp && ipChars) {
        env->ReleaseStringUTFChars(hostIp, ipChars);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_tabpad_midi_NativeMidiBridge_nativeClearRtpTarget(JNIEnv*, jobject) {
    gEngine.clearRtpSocketTarget();
}

extern "C" JNIEXPORT void JNICALL
Java_com_tabpad_midi_NativeMidiBridge_nativeSetSendPath(JNIEnv*, jobject, jint modeCode) {
    gEngine.setSendPath(modeCode == 1 ? tabpad::SendPathMode::DIRECT : tabpad::SendPathMode::QUEUED);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tabpad_midi_NativeMidiBridge_nativeConfigureRepeat(
    JNIEnv*,
    jobject,
    jint bpmTenths,
    jint rateCode,
    jboolean triplet,
    jint tempoSourceCode
) {
    gEngine.configureRepeat(bpmTenths, rateCode, triplet == JNI_TRUE, tempoSourceCode);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tabpad_midi_NativeMidiBridge_nativeSetRepeatSlot(
    JNIEnv*,
    jobject,
    jint slotIdx,
    jboolean active,
    jint channel,
    jint note,
    jint velocity
) {
    gEngine.setRepeatSlot(slotIdx, active == JNI_TRUE, channel, note, velocity);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tabpad_midi_NativeMidiBridge_nativeClearAllRepeatSlots(JNIEnv*, jobject) {
    gEngine.clearAllRepeatSlots();
}

extern "C" JNIEXPORT void JNICALL
Java_com_tabpad_midi_NativeMidiBridge_nativeSetMonitorEnabled(JNIEnv*, jobject, jboolean enabled) {
    gEngine.setMonitorEnabled(enabled == JNI_TRUE);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_tabpad_midi_NativeMidiBridge_nativeReadMonitorEntries(JNIEnv* env, jobject, jlongArray outPairs, jint maxEntries) {
    if (!outPairs || maxEntries <= 0) return 0;
    const jint capped = maxEntries > 256 ? 256 : maxEntries;
    int64_t tmp[512]{};
    const int32_t count = gEngine.readMonitorEntries(tmp, capped);
    if (count > 0) {
        env->SetLongArrayRegion(outPairs, 0, count * 2, reinterpret_cast<const jlong*>(tmp));
    }
    return count;
}

extern "C" JNIEXPORT void JNICALL
Java_com_tabpad_midi_NativeMidiBridge_nativeClearMonitor(JNIEnv*, jobject) {
    gEngine.clearMonitor();
}

extern "C" JNIEXPORT void JNICALL
Java_com_tabpad_midi_NativeMidiBridge_nativeConfigureFeedbackMapping(
    JNIEnv*,
    jobject,
    jint padChannel,
    jint faderChannel,
    jint activeBankBaseNote
) {
    gEngine.configureFeedbackMapping(padChannel, faderChannel, activeBankBaseNote);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tabpad_midi_NativeMidiBridge_nativeInjectExternalRxMidi(
    JNIEnv* env,
    jobject,
    jbyteArray data,
    jint len
) {
    if (!data || len <= 0) return;
    const jint capped = len > 256 ? 256 : len;
    jbyte tmp[256]{};
    env->GetByteArrayRegion(data, 0, capped, tmp);
    gEngine.injectExternalRxMidi(reinterpret_cast<const uint8_t*>(tmp), static_cast<size_t>(capped));
}

extern "C" JNIEXPORT jint JNICALL
Java_com_tabpad_midi_NativeMidiBridge_nativeReadRxFaderFeedback(
    JNIEnv* env,
    jobject,
    jintArray out8
) {
    if (!out8) return 0;
    int32_t tmp[8]{};
    const int32_t dirty = gEngine.readRxFaderFeedback(tmp);
    if (dirty != 0) {
        env->SetIntArrayRegion(out8, 0, 8, reinterpret_cast<const jint*>(tmp));
    }
    return dirty;
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_tabpad_midi_NativeMidiBridge_nativeSubmitShortMessage(
    JNIEnv*,
    jobject,
    jint b0,
    jint b1,
    jint b2,
    jint len,
    jboolean isContinuous,
    jint valueKeyForDedup
) {
    return static_cast<jlong>(gEngine.submitShortMessage(
        static_cast<uint8_t>(b0 & 0xFF),
        static_cast<uint8_t>(b1 & 0xFF),
        static_cast<uint8_t>(b2 & 0xFF),
        static_cast<uint8_t>(len),
        isContinuous == JNI_TRUE,
        static_cast<int32_t>(valueKeyForDedup)
    ));
}

extern "C" JNIEXPORT void JNICALL
Java_com_tabpad_midi_NativeMidiBridge_nativeSendPanic(JNIEnv*, jobject) {
    gEngine.sendPanic();
}

extern "C" JNIEXPORT void JNICALL
Java_com_tabpad_midi_NativeMidiBridge_nativeResetStats(JNIEnv*, jobject) {
    gEngine.resetStats();
}

extern "C" JNIEXPORT void JNICALL
Java_com_tabpad_midi_NativeMidiBridge_nativeReadTelemetry(JNIEnv* env, jobject, jlongArray outArr) {
    if (!outArr) return;
    int64_t tmp[20]{};
    gEngine.readTelemetry(tmp);
    env->SetLongArrayRegion(outArr, 0, 20, reinterpret_cast<const jlong*>(tmp));
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_tabpad_midi_NativeMidiBridge_nativeNowMonotonicNs(JNIEnv*, jobject) {
    return static_cast<jlong>(tabpad::MidiEngine::nowMonotonicNs());
}
