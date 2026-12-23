#pragma once

#include "DecoderInterface.h"
#include <string>
#include <vector>

namespace foonix {

class FfmpegDecoder : public DecoderInterface {
public:
    FfmpegDecoder() = default;
    ~FfmpegDecoder() override;

    [[nodiscard]] std::string id() const override { return "ffmpeg"; }
    bool open(const std::string& path, const DecoderOpenOptions& options = {}) override;
    void close() override;
    size_t readFrames(float* outBuffer, size_t maxFrames) override;
    bool seekMs(int64_t positionMs) override;

    [[nodiscard]] AudioFormat format() const override { return format_; }
    [[nodiscard]] int64_t durationMs() const override { return durationMs_; }
    [[nodiscard]] int64_t positionMs() const override { return positionMs_; }
    [[nodiscard]] int32_t bitrateKbps() const override { return bitrateKbps_; }
    [[nodiscard]] std::string codecName() const override { return codecName_; }

private:
    void* fmtCtx_ = nullptr;   // AVFormatContext*
    void* codecCtx_ = nullptr; // AVCodecContext*
    void* swrCtx_ = nullptr;   // SwrContext*
    void* frame_ = nullptr;    // AVFrame*
    void* pkt_ = nullptr;      // AVPacket*
    int32_t streamIdx_ = -1;
    AudioFormat format_{48000, 2, 32, SampleFormat::Float32};
    int64_t durationMs_ = 0;
    int64_t positionMs_ = 0;
    int32_t bitrateKbps_ = 0;
    std::string codecName_ = "ffmpeg";
    std::vector<float> pending_;
    size_t pendingPos_ = 0;
    bool eof_ = false;
};

} // namespace foonix
