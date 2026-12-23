#pragma once

#include "DecoderInterface.h"
#include <string>
#include <vector>

namespace foonix {

class FlacDecoder : public DecoderInterface {
public:
    FlacDecoder() = default;
    ~FlacDecoder() override;

    [[nodiscard]] std::string id() const override { return "flac"; }
    bool open(const std::string& path, const DecoderOpenOptions& options = {}) override;
    void close() override;
    size_t readFrames(float* outBuffer, size_t maxFrames) override;
    bool seekMs(int64_t positionMs) override;

    [[nodiscard]] AudioFormat format() const override { return format_; }
    [[nodiscard]] int64_t durationMs() const override { return durationMs_; }
    [[nodiscard]] int64_t positionMs() const override { return positionMs_; }
    [[nodiscard]] std::string codecName() const override { return "FLAC"; }

    // Internal callback sink for libFLAC
    void onFlacMetadata(int32_t sampleRate, int32_t channels, int32_t bps, int64_t totalSamples);
    void onFlacSamples(const int32_t* const buffer[], uint32_t blocksize);

private:
    void* decoder_ = nullptr; // FLAC__StreamDecoder*
    AudioFormat format_{44100, 2, 16, SampleFormat::Float32};
    int64_t totalSamples_ = 0;
    int64_t decodedSamples_ = 0;
    int64_t durationMs_ = 0;
    int64_t positionMs_ = 0;
    std::vector<float> pending_;
    size_t pendingPos_ = 0;
    bool eof_ = false;
};

} // namespace foonix
