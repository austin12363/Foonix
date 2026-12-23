#include "SoxResamplerDsp.h"
#include <algorithm>
#include <cmath>
#include <cstdlib>

#if defined(FOONIX_HAS_SOXR)
#include <soxr.h>
#endif

namespace foonix {

SoxResamplerDsp::~SoxResamplerDsp() {
    destroy();
}

void SoxResamplerDsp::setTargetSampleRate(int32_t targetRateHz) {
    targetSampleRate_ = std::max(0, targetRateHz);
    recreate();
}

void SoxResamplerDsp::setQuality(int32_t quality) {
    quality_ = std::clamp(quality, 0, 4);
    recreate();
}

void SoxResamplerDsp::prepare(const AudioFormat& format) {
    format_ = format;
    recreate();
}

void SoxResamplerDsp::reset() {
#if defined(FOONIX_HAS_SOXR)
    if (soxr_) {
        soxr_clear(static_cast<soxr_t>(soxr_));
    }
#endif
}

void SoxResamplerDsp::destroy() {
#if defined(FOONIX_HAS_SOXR)
    if (soxr_) {
        soxr_delete(static_cast<soxr_t>(soxr_));
        soxr_ = nullptr;
    }
#endif
    activeInRate_ = 0;
    activeChannels_ = 0;
}

void SoxResamplerDsp::recreate() {
    destroy();
#if defined(FOONIX_HAS_SOXR)
    if (!enabled_ || targetSampleRate_ <= 0 || format_.sampleRate <= 0 ||
        targetSampleRate_ == format_.sampleRate || format_.channels <= 0) {
        return;
    }
    unsigned long qRecipe = SOXR_HQ;
    switch (quality_) {
        case 0: qRecipe = SOXR_QQ; break;
        case 1: qRecipe = SOXR_LQ; break;
        case 2: qRecipe = SOXR_MQ; break;
        case 3: qRecipe = SOXR_HQ; break;
        case 4: qRecipe = SOXR_VHQ; break;
        default: break;
    }
    soxr_io_spec_t ioSpec = soxr_io_spec(SOXR_FLOAT32_I, SOXR_FLOAT32_I);
    soxr_quality_spec_t qSpec = soxr_quality_spec(qRecipe, 0);
    soxr_error_t err = nullptr;
    soxr_t handle = soxr_create(
        static_cast<double>(format_.sampleRate),
        static_cast<double>(targetSampleRate_),
        static_cast<unsigned>(format_.channels),
        &err, &ioSpec, &qSpec, nullptr);
    if (!err && handle) {
        soxr_ = handle;
        activeInRate_ = format_.sampleRate;
        activeChannels_ = format_.channels;
    }
#endif
}

void SoxResamplerDsp::configure(const std::map<std::string, std::string>& params) {
    if (auto it = params.find("targetSampleRateHz"); it != params.end()) {
        targetSampleRate_ = std::max(0, static_cast<int32_t>(std::strtol(it->second.c_str(), nullptr, 10)));
    } else if (auto it2 = params.find("sampleRate"); it2 != params.end()) {
        targetSampleRate_ = std::max(0, static_cast<int32_t>(std::strtol(it2->second.c_str(), nullptr, 10)));
    }
    if (auto it = params.find("quality"); it != params.end()) {
        quality_ = std::clamp(static_cast<int32_t>(std::strtol(it->second.c_str(), nullptr, 10)), 0, 4);
    }
    recreate();
}

void SoxResamplerDsp::process(const float* in, size_t frames, const AudioFormat& format, std::vector<float>& out) {
    const int32_t ch = std::max(1, format.channels);
    if (!enabled_ || !in || frames == 0 || targetSampleRate_ <= 0 || targetSampleRate_ == format.sampleRate) {
        out.assign(in, in + frames * static_cast<size_t>(ch));
        return;
    }

#if defined(FOONIX_HAS_SOXR)
    if (!soxr_ || activeInRate_ != format.sampleRate || activeChannels_ != ch) {
        format_ = format;
        recreate();
    }
    if (soxr_) {
        const double ratio = static_cast<double>(targetSampleRate_) / static_cast<double>(format.sampleRate);
        const size_t estOutFrames = static_cast<size_t>(std::ceil(static_cast<double>(frames) * ratio)) + 64;
        out.resize(estOutFrames * static_cast<size_t>(ch));
        size_t idone = 0;
        size_t odone = 0;
        const soxr_error_t err = soxr_process(
            static_cast<soxr_t>(soxr_),
            in, frames, &idone,
            out.data(), estOutFrames, &odone);
        if (!err) {
            out.resize(odone * static_cast<size_t>(ch));
            return;
        }
    }
#endif

    // Linear fallback if libsoxr unavailable
    const double ratio = static_cast<double>(format.sampleRate) / static_cast<double>(targetSampleRate_);
    const size_t outFrames = static_cast<size_t>(std::max(1.0, std::floor(static_cast<double>(frames) / ratio)));
    out.resize(outFrames * static_cast<size_t>(ch));
    for (size_t i = 0; i < outFrames; ++i) {
        const double pos = static_cast<double>(i) * ratio;
        const size_t i0 = std::min(frames - 1, static_cast<size_t>(pos));
        const size_t i1 = std::min(frames - 1, i0 + 1);
        const float frac = static_cast<float>(pos - static_cast<double>(i0));
        for (int32_t c = 0; c < ch; ++c) {
            const float a = in[i0 * ch + c];
            const float b = in[i1 * ch + c];
            out[i * ch + c] = a + (b - a) * frac;
        }
    }
}

} // namespace foonix
