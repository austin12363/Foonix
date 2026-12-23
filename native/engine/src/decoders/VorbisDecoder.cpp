#include "VorbisDecoder.h"
#include <algorithm>
#include <cmath>

#if defined(FOONIX_HAS_VORBIS)
#include <vorbis/vorbisfile.h>
#endif

namespace foonix {

VorbisDecoder::~VorbisDecoder() {
    close();
}

bool VorbisDecoder::open(const std::string& path, const DecoderOpenOptions& options) {
    (void)options;
    close();
#if defined(FOONIX_HAS_VORBIS)
    auto* vf = new OggVorbis_File();
    if (ov_fopen(path.c_str(), vf) != 0) {
        delete vf;
        lastError_ = "ov_fopen failed";
        return false;
    }
    const vorbis_info* vi = ov_info(vf, -1);
    if (!vi) {
        ov_clear(vf);
        delete vf;
        lastError_ = "ov_info returned null";
        return false;
    }
    vf_ = vf;
    format_.sampleRate = static_cast<int32_t>(vi->rate > 0 ? vi->rate : 44100);
    format_.channels = std::max<int32_t>(1, vi->channels);
    format_.bitDepth = 32;
    format_.format = SampleFormat::Float32;
    const double secs = ov_time_total(vf, -1);
    durationMs_ = (secs > 0.0 && std::isfinite(secs)) ? static_cast<int64_t>(secs * 1000.0) : 0;
    bitrateKbps_ = static_cast<int32_t>(vi->bitrate_nominal > 0 ? vi->bitrate_nominal / 1000 : 0);
    positionMs_ = 0;
    currentSection_ = 0;
    return true;
#else
    (void)path;
    lastError_ = "libvorbisfile not compiled";
    return false;
#endif
}

void VorbisDecoder::close() {
#if defined(FOONIX_HAS_VORBIS)
    if (vf_) {
        auto* vf = static_cast<OggVorbis_File*>(vf_);
        ov_clear(vf);
        delete vf;
        vf_ = nullptr;
    }
#endif
}

size_t VorbisDecoder::readFrames(float* outBuffer, size_t maxFrames) {
#if defined(FOONIX_HAS_VORBIS)
    if (!vf_ || !outBuffer || maxFrames == 0) return 0;
    auto* vf = static_cast<OggVorbis_File*>(vf_);
    const int32_t ch = std::max(1, format_.channels);
    size_t written = 0;

    while (written < maxFrames) {
        float** pcm = nullptr;
        const long ret = ov_read_float(vf, &pcm, static_cast<int>(maxFrames - written), &currentSection_);
        if (ret == 0) break;
        if (ret < 0) continue; // hole in stream
        for (long i = 0; i < ret; ++i) {
            for (int32_t c = 0; c < ch; ++c) {
                outBuffer[(written + static_cast<size_t>(i)) * ch + c] = pcm[c][i];
            }
        }
        written += static_cast<size_t>(ret);
    }

    const double posSec = ov_time_tell(vf);
    if (posSec >= 0.0 && std::isfinite(posSec)) {
        positionMs_ = static_cast<int64_t>(posSec * 1000.0);
    }
    return written;
#else
    (void)outBuffer;
    (void)maxFrames;
    return 0;
#endif
}

bool VorbisDecoder::seekMs(int64_t positionMs) {
#if defined(FOONIX_HAS_VORBIS)
    if (!vf_) return false;
    auto* vf = static_cast<OggVorbis_File*>(vf_);
    const double secs = static_cast<double>(std::max<int64_t>(0, positionMs)) / 1000.0;
    if (ov_time_seek(vf, secs) != 0) return false;
    positionMs_ = std::max<int64_t>(0, positionMs);
    return true;
#else
    (void)positionMs;
    return false;
#endif
}

} // namespace foonix
