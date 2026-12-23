#include "SkipSilenceDsp.h"
#include "../core/AudioFormat.h"
#include <algorithm>
#include <cmath>
#include <cstdlib>

namespace foonix {

void SkipSilenceDsp::setThresholdDb(float db) {
    thresholdDb_ = std::clamp(db, -96.0f, -6.0f);
    thresholdLinear_ = dbToLinear(thresholdDb_);
}

void SkipSilenceDsp::setMinDurationMs(int32_t ms) {
    minDurationMs_ = std::max(10, ms);
    minSilentFrames_ = (static_cast<int64_t>(minDurationMs_) * std::max(8000, format_.sampleRate)) / 1000LL;
}

void SkipSilenceDsp::prepare(const AudioFormat& format) {
    format_ = format;
    minSilentFrames_ = (static_cast<int64_t>(minDurationMs_) * std::max(8000, format_.sampleRate)) / 1000LL;
    thresholdLinear_ = dbToLinear(thresholdDb_);
    silentFrames_ = 0;
}

void SkipSilenceDsp::reset() {
    silentFrames_ = 0;
}

void SkipSilenceDsp::configure(const std::map<std::string, std::string>& params) {
    if (auto it = params.find("thresholdDb"); it != params.end()) {
        setThresholdDb(static_cast<float>(std::strtod(it->second.c_str(), nullptr)));
    }
    if (auto it = params.find("minDurationMs"); it != params.end()) {
        setMinDurationMs(static_cast<int32_t>(std::strtol(it->second.c_str(), nullptr, 10)));
    }
}

void SkipSilenceDsp::process(const float* in, size_t frames, const AudioFormat& format, std::vector<float>& out) {
    const int32_t ch = std::max(1, format.channels);
    if (!enabled_ || !in || frames == 0) {
        out.assign(in, in + frames * static_cast<size_t>(ch));
        return;
    }

    if (format.sampleRate != format_.sampleRate) {
        format_.sampleRate = format.sampleRate;
        minSilentFrames_ = (static_cast<int64_t>(minDurationMs_) * std::max(8000, format_.sampleRate)) / 1000LL;
    }

    out.clear();
    out.reserve(frames * static_cast<size_t>(ch));

    for (size_t i = 0; i < frames; ++i) {
        float maxAbs = 0.0f;
        for (int32_t c = 0; c < ch; ++c) {
            maxAbs = std::max(maxAbs, std::fabs(in[i * ch + c]));
        }
        if (maxAbs < thresholdLinear_) {
            ++silentFrames_;
            if (silentFrames_ > minSilentFrames_) {
                continue; // skip prolonged silence
            }
        } else {
            silentFrames_ = 0;
        }
        for (int32_t c = 0; c < ch; ++c) {
            out.push_back(in[i * ch + c]);
        }
    }
}

} // namespace foonix
