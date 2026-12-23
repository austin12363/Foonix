#pragma once

#include "DecoderInterface.h"
#include <string>
#include <vector>

namespace foonix {

class VorbisDecoder : public DecoderInterface {
public:
    VorbisDecoder() = default;
    ~VorbisDecoder() override;

    [[nodiscard]] std::string id() const override { return "vorbis"; }
    bool open(const std::string& path, const DecoderOpenOptions& options = {}) override;
    void close() override;
    size_t readFrames(float* outBuffer, size_t maxFrames) override;
    bool seekMs(int64_t positionMs) override;

    [[nodiscard]] AudioFormat format() const override { return format_; }
    [[nodiscard]] int64_t durationMs() const override { return durationMs_; }
    [[nodiscard]] int64_t positionMs() const override { return positionMs_; }
    [[nodiscard]] int32_t bitrateKbps() const override { return bitrateKbps_; }
    [[nodiscard]] std::string codecName() const override { return "Vorbis"; }

private:
    void* vf_ = nullptr; // OggVorbis_File*
    AudioFormat format_{44100, 2, 32, SampleFormat::Float32};
    int64_t durationMs_ = 0;
    int64_t positionMs_ = 0;
    int32_t bitrateKbps_ = 0;
    int currentSection_ = 0;
};

} // namespace foonix
