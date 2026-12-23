#pragma once

#include "DspNode.h"
#include <string>

namespace foonix {

class SkipSilenceDsp : public DspNode {
public:
    SkipSilenceDsp() = default;

    [[nodiscard]] std::string id() const override { return "skipsilence"; }
    [[nodiscard]] std::string type() const override { return "skipsilence"; }
    [[nodiscard]] std::string displayName() const override { return "Skip Silence"; }

    void setThresholdDb(float db);
    void setMinDurationMs(int32_t ms);

    void prepare(const AudioFormat& format) override;
    void reset() override;
    void configure(const std::map<std::string, std::string>& params) override;
    void process(const float* in, size_t frames, const AudioFormat& format, std::vector<float>& out) override;

private:
    float thresholdDb_ = -50.0f;
    float thresholdLinear_ = 0.00316227f;
    int32_t minDurationMs_ = 500;
    int64_t silentFrames_ = 0;
    int64_t minSilentFrames_ = 24000;
};

} // namespace foonix
