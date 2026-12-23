#pragma once

#include "DecoderInterface.h"
#include <memory>
#include <string>

namespace foonix {

// Sample-accurate subtrack decoder for CUE sheet ranges and virtual CDDA tracks.
class CueSubtrackDecoder : public DecoderInterface {
public:
    CueSubtrackDecoder() = default;
    ~CueSubtrackDecoder() override { close(); }

    [[nodiscard]] std::string id() const override { return "cdda"; }
    bool open(const std::string& path, const DecoderOpenOptions& options = {}) override;
    void close() override;
    size_t readFrames(float* outBuffer, size_t maxFrames) override;
    bool seekMs(int64_t positionMs) override;

    [[nodiscard]] AudioFormat format() const override;
    [[nodiscard]] int64_t durationMs() const override { return durationMs_; }
    [[nodiscard]] int64_t positionMs() const override;
    [[nodiscard]] std::string codecName() const override;

private:
    std::unique_ptr<DecoderInterface> inner_;
    int64_t startMs_ = 0;
    int64_t endMs_ = 0;
    int64_t durationMs_ = 0;
    int64_t startFrame_ = 0;
    int64_t endFrame_ = 0;
    int64_t curFrame_ = 0;
};

} // namespace foonix
