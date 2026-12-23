#include "AudioAnalysisBus.h"
#include "AudioFormat.h"

#include <algorithm>
#include <chrono>
#include <cmath>

namespace foonix {

namespace {
int64_t nowMs() {
    using namespace std::chrono;
    return duration_cast<milliseconds>(steady_clock::now().time_since_epoch()).count();
}
} // namespace

AudioAnalysisBus::AudioAnalysisBus()
    : leftRing_(16384),
      rightRing_(16384),
      leftWindow_(kFftSize, 0.0f),
      rightWindow_(kFftSize, 0.0f),
      monoWindow_(kFftSize, 0.0f),
      smoothedSpectrum_(kSpectrumBands, 0.0f) {}

void AudioAnalysisBus::pushInterleaved(const float* pcm, size_t frames, int32_t channels, int32_t sampleRate) noexcept {
    if (!pcm || frames == 0 || channels <= 0) return;

    sampleRate_.store(sampleRate > 0 ? sampleRate : 48000, std::memory_order_relaxed);
    channels_.store(channels, std::memory_order_relaxed);

    float localPeakL = 0.0f;
    float localPeakR = 0.0f;
    float sumSqL = 0.0f;
    float sumSqR = 0.0f;

    constexpr size_t kChunk = 256;
    float lBuf[kChunk];
    float rBuf[kChunk];
    size_t idx = 0;

    while (idx < frames) {
        const size_t n = std::min(kChunk, frames - idx);
        for (size_t i = 0; i < n; ++i) {
            const float l = pcm[(idx + i) * channels];
            const float r = (channels >= 2) ? pcm[(idx + i) * channels + 1] : l;
            lBuf[i] = l;
            rBuf[i] = r;
            const float al = std::fabs(l);
            const float ar = std::fabs(r);
            if (al > localPeakL) localPeakL = al;
            if (ar > localPeakR) localPeakR = ar;
            sumSqL += l * l;
            sumSqR += r * r;
        }
        // Drop oldest if ring buffer fills (never block audio thread)
        if (leftRing_.availableWrite() < n) {
            leftRing_.skip(n - leftRing_.availableWrite());
        }
        if (rightRing_.availableWrite() < n) {
            rightRing_.skip(n - rightRing_.availableWrite());
        }
        leftRing_.write(lBuf, n);
        rightRing_.write(rBuf, n);
        idx += n;
    }

    // Update atomic peak & RMS with relaxed hold (UI thread decays smoothly)
    float prevPL = peakLeft_.load(std::memory_order_relaxed);
    while (localPeakL > prevPL && !peakLeft_.compare_exchange_weak(prevPL, localPeakL, std::memory_order_relaxed)) {}

    float prevPR = peakRight_.load(std::memory_order_relaxed);
    while (localPeakR > prevPR && !peakRight_.compare_exchange_weak(prevPR, localPeakR, std::memory_order_relaxed)) {}

    const float inv = 1.0f / static_cast<float>(frames);
    rmsSqLeft_.store(sumSqL * inv, std::memory_order_relaxed);
    rmsSqRight_.store(sumSqR * inv, std::memory_order_relaxed);
}

AudioAnalysisSnapshot AudioAnalysisBus::snapshot(size_t spectrumBands, size_t waveformPoints) {
    std::lock_guard<std::mutex> lock(analysisMutex_);

    AudioAnalysisSnapshot out;
    out.timestampMs = nowMs();
    out.sampleRate = sampleRate_.load(std::memory_order_relaxed);
    out.channels = channels_.load(std::memory_order_relaxed);

    // Drain available audio into rolling FFT window (keeping most recent kFftSize samples)
    float scratchL[1024];
    float scratchR[1024];
    size_t got = 0;
    while ((got = std::min(leftRing_.availableRead(), rightRing_.availableRead())) > 0) {
        const size_t n = std::min<size_t>(got, 1024);
        const size_t rL = leftRing_.read(scratchL, n);
        const size_t rR = rightRing_.read(scratchR, n);
        const size_t r = std::min(rL, rR);
        if (r == 0) break;

        if (r >= kFftSize) {
            std::copy(scratchL + (r - kFftSize), scratchL + r, leftWindow_.begin());
            std::copy(scratchR + (r - kFftSize), scratchR + r, rightWindow_.begin());
        } else {
            std::move(leftWindow_.begin() + static_cast<ptrdiff_t>(r), leftWindow_.end(), leftWindow_.begin());
            std::move(rightWindow_.begin() + static_cast<ptrdiff_t>(r), rightWindow_.end(), rightWindow_.begin());
            std::copy(scratchL, scratchL + r, leftWindow_.end() - static_cast<ptrdiff_t>(r));
            std::copy(scratchR, scratchR + r, rightWindow_.end() - static_cast<ptrdiff_t>(r));
        }
    }

    for (size_t i = 0; i < kFftSize; ++i) {
        monoWindow_[i] = 0.5f * (leftWindow_[i] + rightWindow_[i]);
    }

    // Spectrum (smooth attack/decay)
    std::vector<float> rawBands;
    fft_.computeLogBands(monoWindow_.data(), monoWindow_.size(), out.sampleRate, spectrumBands, rawBands);
    if (smoothedSpectrum_.size() != spectrumBands) {
        smoothedSpectrum_.assign(spectrumBands, 0.0f);
    }
    for (size_t i = 0; i < spectrumBands; ++i) {
        const float target = rawBands[i];
        const float prev = smoothedSpectrum_[i];
        smoothedSpectrum_[i] = (target > prev) ? (prev * 0.2f + target * 0.8f)
                                               : (prev * 0.78f + target * 0.22f);
    }
    out.spectrumMagnitudes = smoothedSpectrum_;

    // Waveform downsampled from end of rolling window
    const size_t wfLen = std::min(waveformPoints, kFftSize);
    const size_t start = kFftSize - wfLen;
    out.waveformLeft.resize(wfLen);
    out.waveformRight.resize(wfLen);
    for (size_t i = 0; i < wfLen; ++i) {
        out.waveformLeft[i] = leftWindow_[start + i];
        out.waveformRight[i] = rightWindow_[start + i];
    }

    // VU & Peak dBFS with smooth ballistics
    const float rawPeakL = peakLeft_.exchange(0.0f, std::memory_order_relaxed);
    const float rawPeakR = peakRight_.exchange(0.0f, std::memory_order_relaxed);
    const float rawRmsL = std::sqrt(std::max(0.0f, rmsSqLeft_.load(std::memory_order_relaxed)));
    const float rawRmsR = std::sqrt(std::max(0.0f, rmsSqRight_.load(std::memory_order_relaxed)));

    const float vuLDb = linearToDb(rawRmsL, -60.0f);
    const float vuRDb = linearToDb(rawRmsR, -60.0f);
    const float pkLDb = linearToDb(rawPeakL, -60.0f);
    const float pkRDb = linearToDb(rawPeakR, -60.0f);

    smoothedVuLeftDb_ = (vuLDb > smoothedVuLeftDb_) ? (smoothedVuLeftDb_ * 0.25f + vuLDb * 0.75f)
                                                    : (smoothedVuLeftDb_ * 0.82f + vuLDb * 0.18f);
    smoothedVuRightDb_ = (vuRDb > smoothedVuRightDb_) ? (smoothedVuRightDb_ * 0.25f + vuRDb * 0.75f)
                                                      : (smoothedVuRightDb_ * 0.82f + vuRDb * 0.18f);
    smoothedPeakLeftDb_ = std::max(pkLDb, smoothedPeakLeftDb_ - 1.2f);
    smoothedPeakRightDb_ = std::max(pkRDb, smoothedPeakRightDb_ - 1.2f);

    out.vuLeftDb = std::clamp(smoothedVuLeftDb_, -60.0f, 6.0f);
    out.vuRightDb = std::clamp(smoothedVuRightDb_, -60.0f, 6.0f);
    out.peakLeftDb = std::clamp(smoothedPeakLeftDb_, -60.0f, 6.0f);
    out.peakRightDb = std::clamp(smoothedPeakRightDb_, -60.0f, 6.0f);

    return out;
}

void AudioAnalysisBus::reset() noexcept {
    leftRing_.clear();
    rightRing_.clear();
    peakLeft_.store(0.0f, std::memory_order_relaxed);
    peakRight_.store(0.0f, std::memory_order_relaxed);
    rmsSqLeft_.store(0.0f, std::memory_order_relaxed);
    rmsSqRight_.store(0.0f, std::memory_order_relaxed);
    std::lock_guard<std::mutex> lock(analysisMutex_);
    std::fill(leftWindow_.begin(), leftWindow_.end(), 0.0f);
    std::fill(rightWindow_.begin(), rightWindow_.end(), 0.0f);
    std::fill(monoWindow_.begin(), monoWindow_.end(), 0.0f);
    std::fill(smoothedSpectrum_.begin(), smoothedSpectrum_.end(), 0.0f);
    smoothedVuLeftDb_ = -60.0f;
    smoothedVuRightDb_ = -60.0f;
    smoothedPeakLeftDb_ = -60.0f;
    smoothedPeakRightDb_ = -60.0f;
}

} // namespace foonix
