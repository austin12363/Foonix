#pragma once

#include "DecoderInterface.h"
#include <string>

namespace foonix {

class GmeDecoder : public DecoderInterface {
public:
    GmeDecoder() = default;
    ~GmeDecoder() override;

    [[nodiscard]] std::string id() const override { return "gme"; }
    bool open(const std::string& path, const DecoderOpenOptions& options = {}) override;
    void close() override;
    size_t readFrames(float* outBuffer, size_t maxFrames) override;
    bool seekMs(int64_t positionMs) override;

    [[nodiscard]] AudioFormat format() const override { return format_; }
    [[nodiscard]] int64_t durationMs() const override { return durationMs_; }
    [[nodiscard]] int64_t positionMs() const override { return positionMs_; }
    [[nodiscard]] std::string codecName() const override { return "Chiptune"; }

private:
    void* emu_ = nullptr; // Music_Emu*
    AudioFormat format_{44100, 2, 32, SampleFormat::Float32};
    int64_t durationMs_ = 180000;
    int64_t positionMs_ = 0;
};

} // namespace foonix
