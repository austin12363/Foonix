#pragma once

#include "DecoderInterface.h"
#include <cstdio>
#include <string>

namespace foonix {

// Plays raw headerless signed 16-bit LE stereo PCM (default 44.1kHz; configurable via options/subsong encoding).
class RawAudioDecoder : public DecoderInterface {
public:
    RawAudioDecoder() = default;
    ~RawAudioDecoder() override;

    [[nodiscard]] std::string id() const override { return "rawaudio"; }
    bool open(const std::string& path, const DecoderOpenOptions& options = {}) override;
    void close() override;
    size_t readFrames(float* outBuffer, size_t maxFrames) override;
    bool seekMs(int64_t positionMs) override;

    [[nodiscard]] AudioFormat format() const override { return format_; }
    [[nodiscard]] int64_t durationMs() const override { return durationMs_; }
    [[nodiscard]] int64_t positionMs() const override { return positionMs_; }
    [[nodiscard]] std::string codecName() const override { return "Raw PCM"; }

private:
    std::FILE* fp_ = nullptr;
    AudioFormat format_{44100, 2, 16, SampleFormat::Int16};
    int64_t fileBytes_ = 0;
    int64_t curFrame_ = 0;
    int64_t durationMs_ = 0;
    int64_t positionMs_ = 0;
};

} // namespace foonix
