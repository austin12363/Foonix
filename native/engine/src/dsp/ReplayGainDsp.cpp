#include "ReplayGainDsp.h"
#include <algorithm>
#include <cmath>
#include <cstdlib>

namespace foonix {

void ReplayGainDsp::setConfig(ReplayGainMode mode, float preampDb, float noInfoPreampDb, bool preventClipping) {
    mode_ = mode;
    preampDb_ = std::clamp(preampDb, -24.0f, 24.0f);
    noInfoPreampDb_ = std::clamp(noInfoPreampDb, -24.0f, 24.0f);
    preventClipping_ = preventClipping;
    recompute();
}

void ReplayGainDsp::setTrackGain(bool hasTrack, float trackGainDb, float trackPeak,
                                 bool hasAlbum, float albumGainDb, float albumPeak) {
    hasTrack_ = hasTrack;
    trackGainDb_ = trackGainDb;
    trackPeak_ = trackPeak > 0.0f ? trackPeak : 1.0f;
    hasAlbum_ = hasAlbum;
    albumGainDb_ = albumGainDb;
    albumPeak_ = albumPeak > 0.0f ? albumPeak : 1.0f;
    recompute();
}

void ReplayGainDsp::setDirectGain(float gainDb, float peak, bool preventClipping) {
    preventClipping_ = preventClipping;
    float linear = dbToLinear(gainDb);
    if (preventClipping_ && peak > 0.0f && linear * peak > 1.0f) {
        linear = 1.0f / peak;
    }
    linearGain_ = linear;
    enabled_ = true;
}

void ReplayGainDsp::recompute() {
    if (mode_ == ReplayGainMode::Off) {
        linearGain_ = 1.0f;
        return;
    }

    float gainDb = noInfoPreampDb_;
    float peak = 1.0f;
    bool hasGain = false;

    if (mode_ == ReplayGainMode::Album && hasAlbum_) {
        gainDb = albumGainDb_ + preampDb_;
        peak = albumPeak_;
        hasGain = true;
    } else if ((mode_ == ReplayGainMode::Track || mode_ == ReplayGainMode::Album) && hasTrack_) {
        gainDb = trackGainDb_ + preampDb_;
        peak = trackPeak_;
        hasGain = true;
    } else if (mode_ == ReplayGainMode::AlbumPeakOnly && hasAlbum_) {
        gainDb = 0.0f;
        peak = albumPeak_;
        hasGain = true;
    } else if ((mode_ == ReplayGainMode::TrackPeakOnly || mode_ == ReplayGainMode::AlbumPeakOnly) && hasTrack_) {
        gainDb = 0.0f;
        peak = trackPeak_;
        hasGain = true;
    }

    float linear = dbToLinear(gainDb);
    if (preventClipping_ && hasGain && peak > 0.0f && linear * peak > 1.0f) {
        linear = 1.0f / peak;
    }
    linearGain_ = linear;
}

void ReplayGainDsp::configure(const std::map<std::string, std::string>& params) {
    if (auto it = params.find("gainDb"); it != params.end()) {
        const float g = static_cast<float>(std::strtod(it->second.c_str(), nullptr));
        float pk = 1.0f;
        if (auto p = params.find("peak"); p != params.end()) {
            pk = static_cast<float>(std::strtod(p->second.c_str(), nullptr));
        }
        bool clip = preventClipping_;
        if (auto c = params.find("preventClipping"); c != params.end()) {
            clip = (c->second == "true" || c->second == "1");
        }
        setDirectGain(g, pk, clip);
    }
}

void ReplayGainDsp::processInPlace(float* data, size_t frames, const AudioFormat& format) const noexcept {
    if (!enabled_ || !data || frames == 0 || std::fabs(linearGain_ - 1.0f) < 1e-4f) return;
    const size_t total = frames * static_cast<size_t>(std::max(1, format.channels));
    for (size_t i = 0; i < total; ++i) {
        data[i] *= linearGain_;
    }
}

void ReplayGainDsp::process(const float* in, size_t frames, const AudioFormat& format, std::vector<float>& out) {
    const size_t total = frames * static_cast<size_t>(std::max(1, format.channels));
    out.assign(in, in + total);
    processInPlace(out.data(), frames, format);
}

} // namespace foonix
