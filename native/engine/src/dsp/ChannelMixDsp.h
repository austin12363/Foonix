#pragma once

#include "DspNode.h"
#include <string>

namespace foonix {

enum class ChannelMixMode {
    Passthrough,
    DownmixToMono,
    DownmixToStereo,
    MonoToStereo,
    ReverseStereo,
};

class ChannelMixDsp : public DspNode {
public:
    ChannelMixDsp() = default;

    [[nodiscard]] std::string id() const override { return "channelmix"; }
    [[nodiscard]] std::string type() const override { return "channelmix"; }
    [[nodiscard]] std::string displayName() const override { return "Channel Mixer"; }

    void setMode(ChannelMixMode mode) { mode_ = mode; }
    [[nodiscard]] ChannelMixMode mode() const noexcept { return mode_; }

    void configure(const std::map<std::string, std::string>& params) override;
    void process(const float* in, size_t frames, const AudioFormat& format, std::vector<float>& out) override;

private:
    ChannelMixMode mode_ = ChannelMixMode::Passthrough;
};

} // namespace foonix
