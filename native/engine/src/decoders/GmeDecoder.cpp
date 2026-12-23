#include "GmeDecoder.h"
#include <algorithm>
#include <vector>

#if defined(FOONIX_HAS_GME)
#include <gme/gme.h>
#endif

namespace foonix {

GmeDecoder::~GmeDecoder() {
    close();
}

bool GmeDecoder::open(const std::string& path, const DecoderOpenOptions& options) {
    close();
#if defined(FOONIX_HAS_GME)
    Music_Emu* emu = nullptr;
    const gme_err_t err = gme_open_file(path.c_str(), &emu, 44100);
    if (err || !emu) {
        lastError_ = err ? err : "gme_open_file failed";
        return false;
    }
    const int trackIdx = std::max(0, options.subsong >= 0 ? options.subsong : 0);
    gme_info_t* info = nullptr;
    if (gme_track_info(emu, &info, trackIdx) == nullptr && info) {
        if (info->play_length > 0) {
            durationMs_ = info->play_length;
        } else if (info->length > 0) {
            durationMs_ = info->length;
        } else {
            durationMs_ = 180000;
        }
        gme_free_info(info);
    } else {
        durationMs_ = 180000;
    }
    if (const gme_err_t serr = gme_start_track(emu, trackIdx)) {
        gme_delete(emu);
        lastError_ = serr;
        return false;
    }
    gme_set_fade(emu, static_cast<int>(durationMs_));
    emu_ = emu;
    format_ = {44100, 2, 32, SampleFormat::Float32};
    positionMs_ = 0;
    return true;
#else
    (void)path;
    (void)options;
    lastError_ = "libgme not compiled";
    return false;
#endif
}

void GmeDecoder::close() {
#if defined(FOONIX_HAS_GME)
    if (emu_) {
        gme_delete(static_cast<Music_Emu*>(emu_));
        emu_ = nullptr;
    }
#endif
}

size_t GmeDecoder::readFrames(float* outBuffer, size_t maxFrames) {
#if defined(FOONIX_HAS_GME)
    if (!emu_ || !outBuffer || maxFrames == 0) return 0;
    auto* emu = static_cast<Music_Emu*>(emu_);
    if (gme_track_ended(emu)) return 0;

    const size_t totalSamples = maxFrames * 2;
    std::vector<short> tmp(totalSamples);
    if (gme_play(emu, static_cast<int>(totalSamples), tmp.data()) != nullptr) {
        return 0;
    }
    constexpr float kInv = 1.0f / 32768.0f;
    for (size_t i = 0; i < totalSamples; ++i) {
        outBuffer[i] = static_cast<float>(tmp[i]) * kInv;
    }
    positionMs_ = gme_tell(emu);
    return maxFrames;
#else
    (void)outBuffer;
    (void)maxFrames;
    return 0;
#endif
}

bool GmeDecoder::seekMs(int64_t positionMs) {
#if defined(FOONIX_HAS_GME)
    if (!emu_) return false;
    if (gme_seek(static_cast<Music_Emu*>(emu_), static_cast<int>(std::max<int64_t>(0, positionMs))) != nullptr) {
        return false;
    }
    positionMs_ = std::max<int64_t>(0, positionMs);
    return true;
#else
    (void)positionMs;
    return false;
#endif
}

} // namespace foonix
