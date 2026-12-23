#pragma once

#include <cstdint>
#include <cstddef>
#include <string>
#include <algorithm>
#include <cmath>

namespace foonix {

enum class SampleFormat : int32_t {
    Float32 = 0,
    Int16 = 1,
    Int24 = 2,
    Int32 = 3,
    Unknown = -1,
};

enum class OutputBackend : int32_t {
    AAudioLowLatency = 0,
    AAudioBalanced = 1,
    UsbDacHighRes = 2,
    OpenSLES = 3,
    AudioTrack = 4,
};

enum class ReplayGainMode : int32_t {
    Off = 0,
    Track = 1,
    Album = 2,
    TrackPeakOnly = 3,
    AlbumPeakOnly = 4,
};

struct AudioFormat {
    int32_t sampleRate = 48000;
    int32_t channels = 2;
    int32_t bitDepth = 32;
    SampleFormat format = SampleFormat::Float32;

    [[nodiscard]] bool isValid() const noexcept {
        return sampleRate > 0 && channels > 0 && channels <= 16;
    }

    [[nodiscard]] size_t bytesPerSample() const noexcept {
        switch (format) {
            case SampleFormat::Int16: return 2;
            case SampleFormat::Int24: return 3;
            case SampleFormat::Int32:
            case SampleFormat::Float32:
            default: return 4;
        }
    }

    [[nodiscard]] size_t bytesPerFrame() const noexcept {
        return bytesPerSample() * static_cast<size_t>(std::max(1, channels));
    }

    [[nodiscard]] int64_t framesToMs(int64_t frames) const noexcept {
        if (sampleRate <= 0) return 0;
        return (frames * 1000LL) / sampleRate;
    }

    [[nodiscard]] int64_t msToFrames(int64_t ms) const noexcept {
        if (sampleRate <= 0 || ms <= 0) return 0;
        return (ms * sampleRate) / 1000LL;
    }
};

struct OutputConfig {
    OutputBackend backend = OutputBackend::AAudioLowLatency;
    int32_t sampleRateHz = 0;       // 0 = auto/device native
    int32_t bufferSizeFrames = 0;   // 0 = auto
    int32_t bitDepth = 0;           // 0 = auto/float
    bool exclusiveMode = false;
    bool gaplessEnabled = true;
    int32_t fadeOnPauseMs = 150;
    int32_t fadeOnSeekMs = 50;
    ReplayGainMode replayGainMode = ReplayGainMode::Off;
    float replayGainPreampDb = 0.0f;
    float replayGainNoInfoPreampDb = 0.0f;
    bool replayGainPreventClipping = true;
    bool ditherEnabled = false;
    int32_t usbDeviceId = -1;
};

struct FadingConfig {
    bool enabled = true;
    int32_t fadeOnPlayMs = 50;
    int32_t fadeOnPauseMs = 150;
    int32_t fadeOnStopMs = 200;
    int32_t fadeOnSeekMs = 50;
    int32_t crossfadeMs = 0;
};

inline float dbToLinear(float db) noexcept {
    if (db <= -120.0f) return 0.0f;
    return std::pow(10.0f, db / 20.0f);
}

inline float linearToDb(float linear, float floorDb = -96.0f) noexcept {
    if (linear <= 0.0f) return floorDb;
    const float db = 20.0f * std::log10(linear);
    return std::max(floorDb, db);
}

inline float softLimit(float x) noexcept {
    // Smooth cubic/tanh soft limiter above 0.90 to prevent harsh digital clipping
    const float absX = std::fabs(x);
    if (absX <= 0.90f) return x;
    const float sign = x < 0.0f ? -1.0f : 1.0f;
    return sign * (0.90f + 0.10f * std::tanh((absX - 0.90f) / 0.10f));
}

} // namespace foonix
