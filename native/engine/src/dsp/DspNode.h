#pragma once

#include "../core/AudioFormat.h"
#include <cstddef>
#include <map>
#include <string>
#include <vector>

namespace foonix {

struct DspNodeConfig {
    std::string id;
    std::string type;
    std::string displayName;
    bool enabled = true;
    std::map<std::string, std::string> params;
};

class DspNode {
public:
    virtual ~DspNode() = default;

    [[nodiscard]] virtual std::string id() const = 0;
    [[nodiscard]] virtual std::string type() const = 0;
    [[nodiscard]] virtual std::string displayName() const = 0;

    virtual void setEnabled(bool enabled) { enabled_ = enabled; }
    [[nodiscard]] virtual bool isEnabled() const noexcept { return enabled_; }

    virtual void prepare(const AudioFormat& format) { format_ = format; }
    virtual void reset() {}
    virtual void configure(const std::map<std::string, std::string>& params) { (void)params; }

    // Processes `frames` of interleaved float32 PCM. May change frame count/channels (e.g., resampler/SoundTouch/SkipSilence).
    virtual void process(const float* in, size_t frames, const AudioFormat& format, std::vector<float>& out) = 0;

protected:
    bool enabled_ = true;
    AudioFormat format_{48000, 2, 32, SampleFormat::Float32};
};

} // namespace foonix
