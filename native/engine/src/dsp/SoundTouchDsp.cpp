#include "SoundTouchDsp.h"
#include <algorithm>
#include <cmath>
#include <cstdlib>

#if defined(FOONIX_HAS_SOUNDTOUCH)
#include <soundtouch/SoundTouch.h>
#endif

namespace foonix {

SoundTouchDsp::SoundTouchDsp() {
#if defined(FOONIX_HAS_SOUNDTOUCH)
    st_ = new soundtouch::SoundTouch();
    applyParams();
#endif
}

SoundTouchDsp::~SoundTouchDsp() {
#if defined(FOONIX_HAS_SOUNDTOUCH)
    delete static_cast<soundtouch::SoundTouch*>(st_);
    st_ = nullptr;
#endif
}

void SoundTouchDsp::setTempo(float tempo) {
    tempo_ = std::clamp(tempo, 0.25f, 4.0f);
    applyParams();
}

void SoundTouchDsp::setPitchSemitones(float semi) {
    pitchSemitones_ = std::clamp(semi, -24.0f, 24.0f);
    applyParams();
}

void SoundTouchDsp::setRate(float rate) {
    rate_ = std::clamp(rate, 0.25f, 4.0f);
    applyParams();
}

void SoundTouchDsp::applyParams() {
#if defined(FOONIX_HAS_SOUNDTOUCH)
    if (!st_) return;
    auto* st = static_cast<soundtouch::SoundTouch*>(st_);
    st->setSampleRate(static_cast<unsigned>(std::max(8000, format_.sampleRate)));
    st->setChannels(static_cast<unsigned>(std::max(1, format_.channels)));
    st->setTempo(tempo_);
    st->setPitchSemiTones(pitchSemitones_);
    st->setRate(rate_);
#endif
}

void SoundTouchDsp::prepare(const AudioFormat& format) {
    format_ = format;
    applyParams();
    reset();
}

void SoundTouchDsp::reset() {
#if defined(FOONIX_HAS_SOUNDTOUCH)
    if (st_) static_cast<soundtouch::SoundTouch*>(st_)->clear();
#endif
}

void SoundTouchDsp::configure(const std::map<std::string, std::string>& params) {
    if (auto it = params.find("tempo"); it != params.end()) {
        tempo_ = std::clamp(static_cast<float>(std::strtod(it->second.c_str(), nullptr)), 0.25f, 4.0f);
    }
    if (auto it = params.find("pitch"); it != params.end()) {
        pitchSemitones_ = std::clamp(static_cast<float>(std::strtod(it->second.c_str(), nullptr)), -24.0f, 24.0f);
    } else if (auto it2 = params.find("pitchSemitones"); it2 != params.end()) {
        pitchSemitones_ = std::clamp(static_cast<float>(std::strtod(it2->second.c_str(), nullptr)), -24.0f, 24.0f);
    }
    if (auto it = params.find("rate"); it != params.end()) {
        rate_ = std::clamp(static_cast<float>(std::strtod(it->second.c_str(), nullptr)), 0.25f, 4.0f);
    }
    applyParams();
}

void SoundTouchDsp::process(const float* in, size_t frames, const AudioFormat& format, std::vector<float>& out) {
    const int32_t ch = std::max(1, format.channels);
    const bool neutral = std::fabs(tempo_ - 1.0f) < 1e-3f &&
                         std::fabs(pitchSemitones_) < 1e-3f &&
                         std::fabs(rate_ - 1.0f) < 1e-3f;
    if (!enabled_ || neutral || !in || frames == 0) {
        out.assign(in, in + frames * static_cast<size_t>(ch));
        return;
    }

#if defined(FOONIX_HAS_SOUNDTOUCH)
    if (st_) {
        auto* st = static_cast<soundtouch::SoundTouch*>(st_);
        if (format.sampleRate != format_.sampleRate || format.channels != format_.channels) {
            format_ = format;
            applyParams();
        }
        st->putSamples(in, static_cast<unsigned>(frames));
        out.clear();
        std::vector<float> tmp(4096 * static_cast<size_t>(ch));
        unsigned got = 0;
        while ((got = st->receiveSamples(tmp.data(), 4096)) > 0) {
            out.insert(out.end(), tmp.begin(), tmp.begin() + static_cast<ptrdiff_t>(got * static_cast<unsigned>(ch)));
        }
        return;
    }
#endif

    out.assign(in, in + frames * static_cast<size_t>(ch));
}

} // namespace foonix
