#pragma once

#include "DecoderInterface.h"
#include "FfmpegDecoder.h"
#include <memory>
#include <string>
#include <vector>

namespace foonix {

// Uses libopus when Ogg/Opus packet reader is active; falls back cleanly to FFmpeg libopus demuxer
// (since native-deps built libopus without libopusfile).
class OpusDecoder : public DecoderInterface {
public:
    OpusDecoder() = default;
    ~OpusDecoder() override;

    [[nodiscard]] std::string id() const override { return "opus"; }
    bool open(const std::string& path, const DecoderOpenOptions& options = {}) override;
    void close() override;
    size_t readFrames(float* outBuffer, size_t maxFrames) override;
    bool seekMs(int64_t positionMs) override;

    [[nodiscard]] AudioFormat format() const override;
    [[nodiscard]] int64_t durationMs() const override;
    [[nodiscard]] int64_t positionMs() const override;
    [[nodiscard]] std::string codecName() const override { return "Opus"; }

private:
    bool openOggOpus(const std::string& path);

    std::unique_ptr<FfmpegDecoder> ffmpegFallback_;
    void* oggFile_ = nullptr;   // FILE*
    void* oggSync_ = nullptr;   // ogg_sync_state*
    void* oggStream_ = nullptr; // ogg_stream_state*
    void* opusDec_ = nullptr;   // OpusDecoder*
    bool useDirectOpus_ = false;
    AudioFormat format_{48000, 2, 32, SampleFormat::Float32};
    int64_t durationMs_ = 0;
    int64_t decodedSamples_ = 0;
    int32_t preSkip_ = 0;
    std::vector<float> pending_;
    size_t pendingPos_ = 0;
    bool eos_ = false;
    bool streamInit_ = false;
};

} // namespace foonix
