#pragma once

#include <atomic>
#include <cstdint>
#include <algorithm>

namespace foonix {

class AudioClock {
public:
    void setSampleRate(int32_t sampleRate) noexcept {
        sampleRate_.store(std::max(1, sampleRate), std::memory_order_relaxed);
    }

    [[nodiscard]] int32_t sampleRate() const noexcept {
        return sampleRate_.load(std::memory_order_relaxed);
    }

    void reset(int64_t positionMs = 0) noexcept {
        const int32_t sr = sampleRate();
        const int64_t frames = (std::max<int64_t>(0, positionMs) * sr) / 1000LL;
        playedFrames_.store(frames, std::memory_order_release);
        basePositionMs_.store(std::max<int64_t>(0, positionMs), std::memory_order_release);
        latencyFrames_.store(0, std::memory_order_relaxed);
    }

    void setLatencyFrames(int64_t frames) noexcept {
        latencyFrames_.store(std::max<int64_t>(0, frames), std::memory_order_relaxed);
    }

    void advanceFrames(int64_t frames) noexcept {
        if (frames > 0) {
            playedFrames_.fetch_add(frames, std::memory_order_release);
        }
    }

    void setPositionMs(int64_t ms) noexcept {
        reset(ms);
    }

    [[nodiscard]] int64_t positionFrames() const noexcept {
        const int64_t f = playedFrames_.load(std::memory_order_acquire);
        const int64_t lat = latencyFrames_.load(std::memory_order_relaxed);
        return std::max<int64_t>(0, f - lat);
    }

    [[nodiscard]] int64_t positionMs() const noexcept {
        const int32_t sr = sampleRate();
        if (sr <= 0) return basePositionMs_.load(std::memory_order_acquire);
        const int64_t frames = positionFrames();
        return (frames * 1000LL) / sr;
    }

private:
    std::atomic<int32_t> sampleRate_{48000};
    std::atomic<int64_t> playedFrames_{0};
    std::atomic<int64_t> latencyFrames_{0};
    std::atomic<int64_t> basePositionMs_{0};
};

} // namespace foonix
