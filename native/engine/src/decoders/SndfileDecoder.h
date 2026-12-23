#pragma once

#include "DecoderInterface.h"
#include <string>

namespace foonix {

class SndfileDecoder : public DecoderInterface {
public:
    SndfileDecoder() = default;
    ~SndfileDecoder() override;

    [[nodiscard]] std::string id() const override { return "sndfile"; }
    bool open(const std::string& path, const DecoderOpenOptions& options = {}) override;
    void close() override;
    size_t readFrames(float* outBuffer, size_t maxFrames) override;
    bool seekMs(int64_t positionMs) override;

    [[nodiscard]] AudioFormat format() const override { return format_; }
    [[nodiscard]] int64_t durationMs() const override { return durationMs_; }
    [[nodiscard]] int64_t positionMs() const override { return positionMs_; }
    [[nodiscard]] std::string codecName() const override { return codecName_; }

private:
    void* sf_ = nullptr; // SNDFILE*
    AudioFormat format_{44100, 2, 16, SampleFormat::Float32};
    int64_t durationMs_ = 0;
    int64_t positionMs_ = 0;
    int64_t curFrame_ = 0;
    std::string codecName_ = "PCM";
};

} // namespace foonix
