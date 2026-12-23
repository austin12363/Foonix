#pragma once

#include "DecoderInterface.h"
#include <string>

namespace foonix {

class OpenMptDecoder : public DecoderInterface {
public:
    OpenMptDecoder() = default;
    ~OpenMptDecoder() override;

    [[nodiscard]] std::string id() const override { return "openmpt"; }
    bool open(const std::string& path, const DecoderOpenOptions& options = {}) override;
    void close() override;
    size_t readFrames(float* outBuffer, size_t maxFrames) override;
    bool seekMs(int64_t positionMs) override;

    [[nodiscard]] AudioFormat format() const override { return format_; }
    [[nodiscard]] int64_t durationMs() const override { return durationMs_; }
    [[nodiscard]] int64_t positionMs() const override { return positionMs_; }
    [[nodiscard]] std::string codecName() const override { return "Module"; }

private:
    void* mod_ = nullptr; // openmpt_module*
    AudioFormat format_{48000, 2, 32, SampleFormat::Float32};
    int64_t durationMs_ = 0;
    int64_t positionMs_ = 0;
};

} // namespace foonix
