#pragma once

#include "DspNode.h"
#include <string>

namespace foonix {

class SoundTouchDsp : public DspNode {
public:
    SoundTouchDsp();
    ~SoundTouchDsp() override;

    [[nodiscard]] std::string id() const override { return "soundtouch"; }
    [[nodiscard]] std::string type() const override { return "soundtouch"; }
    [[nodiscard]] std::string displayName() const override { return "Tempo / Pitch / Rate"; }

    void setTempo(float tempo);           // 1.0 = normal
    void setPitchSemitones(float semi);   // 0.0 = normal
    void setRate(float rate);             // 1.0 = normal

    void prepare(const AudioFormat& format) override;
    void reset() override;
    void configure(const std::map<std::string, std::string>& params) override;
    void process(const float* in, size_t frames, const AudioFormat& format, std::vector<float>& out) override;

private:
    void applyParams();

    float tempo_ = 1.0f;
    float pitchSemitones_ = 0.0f;
    float rate_ = 1.0f;
    void* st_ = nullptr; // soundtouch::SoundTouch*
};

} // namespace foonix
