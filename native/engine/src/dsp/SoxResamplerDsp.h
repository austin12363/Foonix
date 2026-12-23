#pragma once

#include "DspNode.h"
#include <string>

namespace foonix {

class SoxResamplerDsp : public DspNode {
public:
    SoxResamplerDsp() = default;
    ~SoxResamplerDsp() override;

    [[nodiscard]] std::string id() const override { return "soxresampler"; }
    [[nodiscard]] std::string type() const override { return "soxresampler"; }
    [[nodiscard]] std::string displayName() const override { return "SoX Resampler"; }

    void setTargetSampleRate(int32_t targetRateHz);
    [[nodiscard]] int32_t targetSampleRate() const noexcept { return targetSampleRate_; }
    void setQuality(int32_t quality); // 0=Quick, 1=Low, 2=Med, 3=High, 4=VeryHigh

    void prepare(const AudioFormat& format) override;
    void reset() override;
    void configure(const std::map<std::string, std::string>& params) override;
    void process(const float* in, size_t frames, const AudioFormat& format, std::vector<float>& out) override;

private:
    void recreate();
    void destroy();

    int32_t targetSampleRate_ = 0; // 0 = passthrough
    int32_t quality_ = 3;
    int32_t activeInRate_ = 0;
    int32_t activeChannels_ = 0;
    void* soxr_ = nullptr; // opaque soxr_t
};

} // namespace foonix
