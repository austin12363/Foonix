#pragma once

#include <cmath>
#include <complex>
#include <cstddef>
#include <vector>
#include <algorithm>

namespace foonix {

// Iterative in-place Cooley-Tukey Radix-2 FFT with Hann windowing helper.
class Fft {
public:
    static constexpr double kPi = 3.14159265358979323846;

    explicit Fft(size_t size = 2048) {
        resize(size);
    }

    void resize(size_t requestedSize) {
        size_t n = 1;
        while (n < requestedSize) n <<= 1;
        size_ = std::max<size_t>(2, n);
        window_.resize(size_);
        bitRev_.resize(size_);
        twiddles_.resize(size_ / 2);

        const double inv = 1.0 / static_cast<double>(size_ - 1);
        for (size_t i = 0; i < size_; ++i) {
            window_[i] = static_cast<float>(0.5 * (1.0 - std::cos(2.0 * kPi * static_cast<double>(i) * inv)));
        }

        size_t bits = 0;
        for (size_t t = size_; t > 1; t >>= 1) ++bits;
        for (size_t i = 0; i < size_; ++i) {
            size_t r = 0;
            size_t x = i;
            for (size_t b = 0; b < bits; ++b) {
                r = (r << 1) | (x & 1);
                x >>= 1;
            }
            bitRev_[i] = r;
        }

        for (size_t k = 0; k < size_ / 2; ++k) {
            const double angle = -2.0 * kPi * static_cast<double>(k) / static_cast<double>(size_);
            twiddles_[k] = std::complex<float>(
                static_cast<float>(std::cos(angle)),
                static_cast<float>(std::sin(angle)));
        }
    }

    [[nodiscard]] size_t size() const noexcept { return size_; }

    void forward(std::vector<std::complex<float>>& data) const {
        if (data.size() != size_) return;

        for (size_t i = 0; i < size_; ++i) {
            const size_t j = bitRev_[i];
            if (i < j) std::swap(data[i], data[j]);
        }

        for (size_t len = 2; len <= size_; len <<= 1) {
            const size_t half = len >> 1;
            const size_t step = size_ / len;
            for (size_t i = 0; i < size_; i += len) {
                for (size_t j = 0; j < half; ++j) {
                    const auto u = data[i + j];
                    const auto v = data[i + j + half] * twiddles_[j * step];
                    data[i + j] = u + v;
                    data[i + j + half] = u - v;
                }
            }
        }
    }

    void computeMagnitudes(const float* samples, size_t count, std::vector<float>& outMagnitudes,
                           bool applyWindow = true, bool inDb = false) const {
        std::vector<std::complex<float>> buf(size_, {0.0f, 0.0f});
        const size_t n = std::min(count, size_);
        for (size_t i = 0; i < n; ++i) {
            const float w = applyWindow ? window_[i] : 1.0f;
            buf[i] = {samples[i] * w, 0.0f};
        }

        forward(buf);

        const size_t bins = size_ / 2;
        outMagnitudes.resize(bins);
        const float norm = applyWindow ? (2.0f / (static_cast<float>(size_) * 0.5f))
                                       : (2.0f / static_cast<float>(size_));
        for (size_t i = 0; i < bins; ++i) {
            const float mag = std::abs(buf[i]) * norm;
            if (inDb) {
                outMagnitudes[i] = (mag > 1e-7f) ? (20.0f * std::log10(mag)) : -96.0f;
            } else {
                outMagnitudes[i] = mag;
            }
        }
    }

    // Convenience: map FFT bins to logarithmically spaced spectrum bands (0..1 normalized from floorDb..0 dB).
    void computeLogBands(const float* samples, size_t count, int32_t sampleRate,
                         size_t numBands, std::vector<float>& outBands,
                         float minFreq = 20.0f, float maxFreq = 20000.0f,
                         float floorDb = -72.0f) const {
        std::vector<float> mags;
        computeMagnitudes(samples, count, mags, true, false);
        outBands.assign(numBands, 0.0f);
        if (mags.empty() || numBands == 0 || sampleRate <= 0) return;

        const float nyquist = static_cast<float>(sampleRate) * 0.5f;
        const float hiFreq = std::min(maxFreq, nyquist);
        const float loFreq = std::min(minFreq, hiFreq * 0.5f);
        const float logMin = std::log10(std::max(1.0f, loFreq));
        const float logMax = std::log10(std::max(loFreq + 1.0f, hiFreq));
        const float binHz = nyquist / static_cast<float>(mags.size());

        for (size_t b = 0; b < numBands; ++b) {
            const float f0 = std::pow(10.0f, logMin + (logMax - logMin) * (static_cast<float>(b) / numBands));
            const float f1 = std::pow(10.0f, logMin + (logMax - logMin) * (static_cast<float>(b + 1) / numBands));
            size_t idx0 = std::min(mags.size() - 1, static_cast<size_t>(std::floor(f0 / binHz)));
            size_t idx1 = std::min(mags.size(), std::max(idx0 + 1, static_cast<size_t>(std::ceil(f1 / binHz))));

            float peak = 0.0f;
            for (size_t i = idx0; i < idx1; ++i) {
                peak = std::max(peak, mags[i]);
            }
            const float db = (peak > 1e-7f) ? (20.0f * std::log10(peak)) : floorDb;
            outBands[b] = std::clamp((db - floorDb) / (0.0f - floorDb), 0.0f, 1.0f);
        }
    }

private:
    size_t size_ = 2048;
    std::vector<float> window_;
    std::vector<size_t> bitRev_;
    std::vector<std::complex<float>> twiddles_;
};

} // namespace foonix
