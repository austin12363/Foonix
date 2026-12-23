#pragma once

#include "Fft.h"
#include "RingBuffer.h"
#include <atomic>
#include <cstdint>
#include <mutex>
#include <vector>

namespace foonix {

struct AudioAnalysisSnapshot {
    int64_t timestampMs = 0;
    int32_t sampleRate = 48000;
    int32_t channels = 2;
    std::vector<float> spectrumMagnitudes;
    std::vector<float> waveformLeft;
    std::vector<float> waveformRight;
    float vuLeftDb = -60.0f;
    float vuRightDb = -60.0f;
    float peakLeftDb = -60.0f;
    float peakRightDb = -60.0f;
};

// Lock-free write path from the real-time audio callback; analysis FFT/VU
// computed on demand (e.g., 60fps UI poll) from the latest captured frames.
class AudioAnalysisBus {
public:
    static constexpr size_t kFftSize = 2048;
    static constexpr size_t kSpectrumBands = 64;
    static constexpr size_t kWaveformPoints = 256;

    AudioAnalysisBus();

    // Real-time safe: pushes interleaved float PCM frames from audio callback.
    void pushInterleaved(const float* pcm, size_t frames, int32_t channels, int32_t sampleRate) noexcept;

    // UI thread (up to 60fps): consumes captured samples and computes spectrum + waveform + Peak/RMS VU.
    AudioAnalysisSnapshot snapshot(size_t spectrumBands = kSpectrumBands, size_t waveformPoints = kWaveformPoints);

    void reset() noexcept;

private:
    RingBuffer<float> leftRing_;
    RingBuffer<float> rightRing_;
    std::atomic<int32_t> sampleRate_{48000};
    std::atomic<int32_t> channels_{2};

    std::atomic<float> peakLeft_{0.0f};
    std::atomic<float> peakRight_{0.0f};
    std::atomic<float> rmsSqLeft_{0.0f};
    std::atomic<float> rmsSqRight_{0.0f};

    std::mutex analysisMutex_;
    Fft fft_{kFftSize};
    std::vector<float> leftWindow_;
    std::vector<float> rightWindow_;
    std::vector<float> monoWindow_;
    std::vector<float> smoothedSpectrum_;
    float smoothedVuLeftDb_ = -60.0f;
    float smoothedVuRightDb_ = -60.0f;
    float smoothedPeakLeftDb_ = -60.0f;
    float smoothedPeakRightDb_ = -60.0f;
};

} // namespace foonix
