#include <jni.h>

#include <algorithm>
#include <memory>
#include <mutex>
#include <string>
#include <vector>

#include "../conversion/AudioConverter.h"
#include "../core/AudioEngine.h"
#include "../decoders/ArchiveInput.h"
#include "../decoders/DecoderRegistry.h"
#include "../tools/ReplayGainScanner.h"
#include "../tools/TagLibBridge.h"
#include "../tools/TrackVerifier.h"
#include "../tools/WaveBarGenerator.h"

namespace {

std::mutex gEngineMutex;
std::unique_ptr<foonix::AudioEngine> gEngine;

foonix::AudioEngine* getEngine() {
    std::lock_guard<std::mutex> lock(gEngineMutex);
    return gEngine.get();
}

std::string jstringToStd(JNIEnv* env, jstring s) {
    if (!s) return "";
    const char* chars = env->GetStringUTFChars(s, nullptr);
    if (!chars) return "";
    std::string out(chars);
    env->ReleaseStringUTFChars(s, chars);
    return out;
}

jstring stdToJstring(JNIEnv* env, const std::string& s) {
    return env->NewStringUTF(s.c_str());
}

foonix::TrackOpenRequest parseTrackRequest(
    JNIEnv* env, jstring path, jint subsong, jlong offsetMs, jlong durationMs) {
    foonix::TrackOpenRequest req;
    const std::string raw = jstringToStd(env, path);
    const auto sep = raw.find("::");
    if (sep != std::string::npos) {
        req.archivePath = raw.substr(0, sep);
        req.archiveEntry = raw.substr(sep + 2);
        req.path = req.archivePath;
    } else {
        req.path = raw;
    }
    req.subsong = static_cast<int32_t>(subsong);
    req.startMs = static_cast<int64_t>(offsetMs);
    req.endMs = (durationMs > 0) ? (req.startMs + static_cast<int64_t>(durationMs)) : 0;
    return req;
}

} // namespace

extern "C" {

// -------------------------- Lifecycle --------------------------

JNIEXPORT jboolean JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeInitEngine(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(gEngineMutex);
    if (!gEngine) {
        gEngine = std::make_unique<foonix::AudioEngine>();
    }
    return gEngine->init() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeDestroyEngine(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(gEngineMutex);
    if (gEngine) {
        gEngine->shutdown();
        gEngine.reset();
    }
}

// -------------------------- Playback --------------------------

JNIEXPORT jboolean JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeOpenTrack(
    JNIEnv* env, jobject, jstring path, jint subsong, jlong offsetMs, jlong durationMs) {
    auto* eng = getEngine();
    if (!eng) return JNI_FALSE;
    return eng->openTrack(parseTrackRequest(env, path, subsong, offsetMs, durationMs)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativePreloadNextTrack(
    JNIEnv* env, jobject, jstring path, jint subsong, jlong offsetMs, jlong durationMs) {
    auto* eng = getEngine();
    if (!eng) return JNI_FALSE;
    return eng->preloadNextTrack(parseTrackRequest(env, path, subsong, offsetMs, durationMs)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativePlay(JNIEnv*, jobject) {
    if (auto* eng = getEngine()) eng->play();
}

JNIEXPORT void JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativePause(JNIEnv*, jobject) {
    if (auto* eng = getEngine()) eng->pause();
}

JNIEXPORT void JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeStop(JNIEnv*, jobject) {
    if (auto* eng = getEngine()) eng->stop();
}

JNIEXPORT jboolean JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeSeekMs(JNIEnv*, jobject, jlong positionMs) {
    auto* eng = getEngine();
    return (eng && eng->seekMs(static_cast<int64_t>(positionMs))) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeSetVolume(JNIEnv*, jobject, jfloat volume) {
    if (auto* eng = getEngine()) eng->setVolume(static_cast<float>(volume));
}

JNIEXPORT void JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeSetOutputConfig(
    JNIEnv*, jobject, jint backendId, jint sampleRateHz, jint bufferSizeFrames, jint bitDepth, jboolean exclusiveMode) {
    auto* eng = getEngine();
    if (!eng) return;
    foonix::OutputConfig cfg = eng->outputConfig();
    cfg.backend = static_cast<foonix::OutputBackend>(std::clamp<int>(backendId, 0, 4));
    cfg.sampleRateHz = static_cast<int32_t>(sampleRateHz);
    cfg.bufferSizeFrames = static_cast<int32_t>(bufferSizeFrames);
    cfg.bitDepth = static_cast<int32_t>(bitDepth);
    cfg.exclusiveMode = (exclusiveMode == JNI_TRUE);
    eng->setOutputConfig(cfg);
}

JNIEXPORT void JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeSetFadingConfig(
    JNIEnv*, jobject, jint fadeOnPauseMs, jint fadeOnSeekMs, jint crossfadeMs) {
    auto* eng = getEngine();
    if (!eng) return;
    foonix::FadingConfig fc = eng->fadingConfig();
    fc.fadeOnPauseMs = std::max(0, static_cast<int32_t>(fadeOnPauseMs));
    fc.fadeOnSeekMs = std::max(0, static_cast<int32_t>(fadeOnSeekMs));
    fc.crossfadeMs = std::max(0, static_cast<int32_t>(crossfadeMs));
    fc.enabled = (fc.fadeOnPauseMs > 0 || fc.fadeOnSeekMs > 0 || fc.crossfadeMs > 0);
    eng->setFadingConfig(fc);
}

JNIEXPORT void JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeSetReplayGain(
    JNIEnv*, jobject, jfloat gainDb, jfloat peak, jboolean preventClipping) {
    if (auto* eng = getEngine()) {
        eng->setReplayGain(static_cast<float>(gainDb), static_cast<float>(peak), preventClipping == JNI_TRUE);
    }
}

JNIEXPORT jlong JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeGetPositionMs(JNIEnv*, jobject) {
    auto* eng = getEngine();
    return eng ? static_cast<jlong>(eng->positionMs()) : 0L;
}

JNIEXPORT jlong JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeGetDurationMs(JNIEnv*, jobject) {
    auto* eng = getEngine();
    return eng ? static_cast<jlong>(eng->durationMs()) : 0L;
}

JNIEXPORT jint JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeGetPlaybackState(JNIEnv*, jobject) {
    auto* eng = getEngine();
    return eng ? static_cast<jint>(eng->state()) : 0;
}

JNIEXPORT jboolean JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeGetAudioAnalysis(
    JNIEnv* env, jobject,
    jfloatArray outSpectrum, jfloatArray outWaveLeft, jfloatArray outWaveRight, jfloatArray outLevels) {
    auto* eng = getEngine();
    if (!eng) return JNI_FALSE;

    const auto snap = eng->getAudioAnalysis();

    if (outSpectrum) {
        const jsize len = env->GetArrayLength(outSpectrum);
        const jsize n = std::min(len, static_cast<jsize>(snap.spectrumMagnitudes.size()));
        if (n > 0) env->SetFloatArrayRegion(outSpectrum, 0, n, snap.spectrumMagnitudes.data());
    }
    if (outWaveLeft) {
        const jsize len = env->GetArrayLength(outWaveLeft);
        const jsize n = std::min(len, static_cast<jsize>(snap.waveformLeft.size()));
        if (n > 0) env->SetFloatArrayRegion(outWaveLeft, 0, n, snap.waveformLeft.data());
    }
    if (outWaveRight) {
        const jsize len = env->GetArrayLength(outWaveRight);
        const jsize n = std::min(len, static_cast<jsize>(snap.waveformRight.size()));
        if (n > 0) env->SetFloatArrayRegion(outWaveRight, 0, n, snap.waveformRight.data());
    }
    if (outLevels) {
        const jsize len = env->GetArrayLength(outLevels);
        if (len >= 6) {
            const float levels[6] = {
                snap.vuLeftDb,
                snap.vuRightDb,
                snap.peakLeftDb,
                snap.peakRightDb,
                static_cast<float>(snap.sampleRate),
                static_cast<float>(snap.channels),
            };
            env->SetFloatArrayRegion(outLevels, 0, 6, levels);
        }
    }
    return JNI_TRUE;
}

JNIEXPORT jint JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativePullAudioTrackPcm(
    JNIEnv* env, jobject, jfloatArray outPcm, jint frames) {
    auto* eng = getEngine();
    if (!eng || !outPcm || frames <= 0) return 0;

    const jsize len = env->GetArrayLength(outPcm);
    const int32_t ch = std::max(1, eng->channels());
    const size_t maxFramesByLen = static_cast<size_t>(std::max(0, len)) / static_cast<size_t>(ch);
    const size_t reqFrames = std::min(static_cast<size_t>(frames), maxFramesByLen);
    if (reqFrames == 0) return 0;

    std::vector<float> tmp(reqFrames * static_cast<size_t>(ch));
    const size_t rendered = eng->pullPcm(tmp.data(), reqFrames);
    env->SetFloatArrayRegion(outPcm, 0, static_cast<jsize>(rendered * static_cast<size_t>(ch)), tmp.data());
    return static_cast<jint>(rendered);
}

// -------------------------- DSP --------------------------

JNIEXPORT jboolean JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeSetDspChainJson(JNIEnv* env, jobject, jstring json) {
    auto* eng = getEngine();
    if (!eng || !json) return JNI_FALSE;
    eng->setDspChainJson(jstringToStd(env, json));
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeSetEqualiserJson(JNIEnv* env, jobject, jstring json) {
    auto* eng = getEngine();
    if (!eng || !json) return JNI_FALSE;
    eng->setEqualiserJson(jstringToStd(env, json));
    return JNI_TRUE;
}

// -------------------------- Decoders & Archives --------------------------

JNIEXPORT jstring JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeListDecoders(JNIEnv* env, jobject) {
    return stdToJstring(env, foonix::DecoderRegistry::instance().listDecodersJson());
}

JNIEXPORT jstring JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeListArchiveEntries(JNIEnv* env, jobject, jstring archivePath) {
    return stdToJstring(env, foonix::ArchiveInput::listEntriesJson(jstringToStd(env, archivePath)));
}

// -------------------------- Converter --------------------------

JNIEXPORT jboolean JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeStartConversion(JNIEnv* env, jobject, jstring jobJson) {
    return foonix::AudioConverter::instance().startJobFromJson(jstringToStd(env, jobJson)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeGetConversionProgressJson(JNIEnv* env, jobject, jstring jobId) {
    return stdToJstring(env, foonix::AudioConverter::instance().getProgressJson(jstringToStd(env, jobId)));
}

JNIEXPORT void JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeCancelConversion(JNIEnv* env, jobject, jstring jobId) {
    foonix::AudioConverter::instance().cancelJob(jstringToStd(env, jobId));
}

// -------------------------- Tools --------------------------

JNIEXPORT jstring JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeReadTagsJson(JNIEnv* env, jobject, jstring path, jint subsong) {
    return stdToJstring(env, foonix::TagLibBridge::readTagsJson(jstringToStd(env, path), static_cast<int32_t>(subsong)));
}

JNIEXPORT jboolean JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeWriteTagsJson(JNIEnv* env, jobject, jstring path, jstring tagsJson) {
    return foonix::TagLibBridge::writeTagsJson(jstringToStd(env, path), jstringToStd(env, tagsJson)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jbyteArray JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeReadEmbeddedArt(JNIEnv* env, jobject, jstring path) {
    const auto bytes = foonix::TagLibBridge::readEmbeddedArt(jstringToStd(env, path));
    if (bytes.empty()) return nullptr;
    jbyteArray arr = env->NewByteArray(static_cast<jsize>(bytes.size()));
    if (!arr) return nullptr;
    env->SetByteArrayRegion(arr, 0, static_cast<jsize>(bytes.size()), reinterpret_cast<const jbyte*>(bytes.data()));
    return arr;
}

JNIEXPORT jboolean JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeWriteEmbeddedArt(
    JNIEnv* env, jobject, jstring path, jbyteArray data, jstring mimeType) {
    if (!data) return JNI_FALSE;
    const jsize len = env->GetArrayLength(data);
    if (len <= 0) return JNI_FALSE;
    std::vector<uint8_t> buf(static_cast<size_t>(len));
    env->GetByteArrayRegion(data, 0, len, reinterpret_cast<jbyte*>(buf.data()));
    return foonix::TagLibBridge::writeEmbeddedArt(
               jstringToStd(env, path), buf.data(), buf.size(), jstringToStd(env, mimeType))
               ? JNI_TRUE
               : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeRemoveEmbeddedArt(JNIEnv* env, jobject, jstring path) {
    return foonix::TagLibBridge::removeEmbeddedArt(jstringToStd(env, path)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeScanReplayGainJson(
    JNIEnv* env, jobject, jobjectArray paths, jboolean isAlbum, jboolean writeTags) {
    std::vector<std::string> list;
    if (paths) {
        const jsize count = env->GetArrayLength(paths);
        list.reserve(static_cast<size_t>(count));
        for (jsize i = 0; i < count; ++i) {
            auto jstr = static_cast<jstring>(env->GetObjectArrayElement(paths, i));
            if (jstr) {
                list.push_back(jstringToStd(env, jstr));
                env->DeleteLocalRef(jstr);
            }
        }
    }
    return stdToJstring(env, foonix::ReplayGainScanner::scanFilesJson(list, isAlbum == JNI_TRUE, writeTags == JNI_TRUE));
}

JNIEXPORT jfloatArray JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeGenerateWaveBar(
    JNIEnv* env, jobject, jstring path, jint subsong, jlong offsetMs, jlong durationMs, jint bucketCount) {
    const auto data = foonix::WaveBarGenerator::generate(
        jstringToStd(env, path),
        static_cast<int32_t>(subsong),
        static_cast<int64_t>(offsetMs),
        static_cast<int64_t>(durationMs),
        static_cast<int32_t>(bucketCount));
    if (data.empty()) return nullptr;
    jfloatArray arr = env->NewFloatArray(static_cast<jsize>(data.size()));
    if (!arr) return nullptr;
    env->SetFloatArrayRegion(arr, 0, static_cast<jsize>(data.size()), data.data());
    return arr;
}

JNIEXPORT jstring JNICALL
Java_org_foonix_core_engine_FoonixNativeBridge_nativeVerifyTrackJson(
    JNIEnv* env, jobject, jstring path, jint subsong, jlong offsetMs, jlong durationMs) {
    return stdToJstring(env, foonix::TrackVerifier::verifyJson(
        jstringToStd(env, path),
        static_cast<int32_t>(subsong),
        static_cast<int64_t>(offsetMs),
        static_cast<int64_t>(durationMs)));
}

} // extern "C"
