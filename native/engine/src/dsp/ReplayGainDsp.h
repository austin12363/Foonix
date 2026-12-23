#pragma once

#include "DspNode.h"
#include "../core/AudioFormat.h"
#include <string>

namespace foonix {

class ReplayGainDsp : public DspNode {
public:
    ReplayGainDsp() = default;

    [[nodiscard]] std::string id() const override { return "replaygain"; }
    [[nodiscard]] std::string type() const override { return "replaygain"; }
    [[nodiscard]] std::string displayName() const override { return "ReplayGain"; }

    void setConfig(ReplayGainMode mode, float preampDb, float noInfoPreampDb, bool preventClipping);
    void setTrackGain(bool hasTrack, float trackGainDb, float trackPeak,
                      bool hasAlbum, float albumGainDb, float albumPeak);
    void setDirectGain(float gainDb, float peak, bool preventClipping);

    [[nodiscard]] float computedLinearGain() const noexcept { return linearGain_; }

    void configure(const std::map<std::string, std::string>& params) override;
    void process(const float* in, size_t frames, const AudioFormat& format, std::vector<float>& out) override;
    void processInPlace(float* data, size_t frames, const AudioFormat& format) const noexcept;

private:
    void recompute();

    ReplayGainMode mode_ = ReplayGainMode::Off;
    float preampDb_ = 0.0f;
    float noInfoPreampDb_ = 0.0f;
    bool preventClipping_ = true;

    bool hasTrack_ = false;
    float trackGainDb_ = 0.0f;
    float trackPeak_ = 1.0f;
    bool hasAlbum_ = false;
    float albumGainDb_ = 0.0f;
    float albumPeak_ = 1.0f;

    float linearGain_ = 1.0f;
};

} // namespace foonix
