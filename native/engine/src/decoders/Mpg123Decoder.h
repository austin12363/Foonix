#pragma once

#include "DecoderInterface.h"
#include <string>

namespace foonix {

class Mpg123Decoder : public DecoderInterface {
public:
    Mpg123Decoder() = default;
    ~Mpg123Decoder() override;

    [[nodiscard]] std::string id() const override { return "mpg123"; }
    bool open(const std::string& path, const DecoderOpenOptions& options = {}) override;
    void close() override;
    size_t readFrames(float* outBuffer, size_t maxFrames) override;
    bool seekMs(int64_t positionMs) override;

    [[nodiscard]] AudioFormat format() const override { return format_; }
    [[nodiscard]] int64_t durationMs() const override { return durationMs_; }
    [[nodiscard]] int64_t positionMs() const override { return positionMs_; }
    [[nodiscard]] int32_t bitrateKbps() const override { return bitrateKbps_; }
    [[nodiscard]] std::string codecName() const override { return "MP3"; }

private:
    void* mh_ = nullptr; // mpg123_handle*
    AudioFormat format_{44100, 2, 32, SampleFormat::Float32};
    int64_t durationMs_ = 0;
    int64_t positionMs_ = 0;
    int32_t bitrateKbps_ = 0;
};

} // namespace foonix
