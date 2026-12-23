#include "SndfileDecoder.h"
#include <algorithm>

#if defined(FOONIX_HAS_SNDFILE)
#include <sndfile.h>
#endif

namespace foonix {

SndfileDecoder::~SndfileDecoder() {
    close();
}

bool SndfileDecoder::open(const std::string& path, const DecoderOpenOptions& options) {
    (void)options;
    close();
#if defined(FOONIX_HAS_SNDFILE)
    SF_INFO info{};
    SNDFILE* sf = sf_open(path.c_str(), SFM_READ, &info);
    if (!sf) {
        lastError_ = sf_strerror(nullptr);
        return false;
    }
    sf_ = sf;
    format_.sampleRate = info.samplerate > 0 ? info.samplerate : 44100;
    format_.channels = std::max(1, info.channels);
    format_.format = SampleFormat::Float32;

    const int sub = info.format & SF_FORMAT_SUBMASK;
    switch (sub) {
        case SF_FORMAT_PCM_S8:
        case SF_FORMAT_PCM_U8: format_.bitDepth = 8; break;
        case SF_FORMAT_PCM_16: format_.bitDepth = 16; break;
        case SF_FORMAT_PCM_24: format_.bitDepth = 24; break;
        case SF_FORMAT_PCM_32:
        case SF_FORMAT_FLOAT:  format_.bitDepth = 32; break;
        case SF_FORMAT_DOUBLE: format_.bitDepth = 64; break;
        default: format_.bitDepth = 16; break;
    }
    const int maj = info.format & SF_FORMAT_TYPEMASK;
    if (maj == SF_FORMAT_AIFF) codecName_ = "AIFF";
    else if (maj == SF_FORMAT_FLAC) codecName_ = "FLAC";
    else if (maj == SF_FORMAT_WAV || maj == SF_FORMAT_WAVEX || maj == SF_FORMAT_RF64) codecName_ = "WAV";
    else codecName_ = "PCM";

    durationMs_ = (format_.sampleRate > 0 && info.frames > 0)
                      ? (static_cast<int64_t>(info.frames) * 1000LL) / format_.sampleRate
                      : 0;
    curFrame_ = 0;
    positionMs_ = 0;
    return true;
#else
    (void)path;
    lastError_ = "libsndfile not compiled";
    return false;
#endif
}

void SndfileDecoder::close() {
#if defined(FOONIX_HAS_SNDFILE)
    if (sf_) {
        sf_close(static_cast<SNDFILE*>(sf_));
        sf_ = nullptr;
    }
#endif
}

size_t SndfileDecoder::readFrames(float* outBuffer, size_t maxFrames) {
#if defined(FOONIX_HAS_SNDFILE)
    if (!sf_ || !outBuffer || maxFrames == 0) return 0;
    const sf_count_t read = sf_readf_float(static_cast<SNDFILE*>(sf_), outBuffer, static_cast<sf_count_t>(maxFrames));
    if (read <= 0) return 0;
    curFrame_ += static_cast<int64_t>(read);
    if (format_.sampleRate > 0) {
        positionMs_ = (curFrame_ * 1000LL) / format_.sampleRate;
    }
    return static_cast<size_t>(read);
#else
    (void)outBuffer;
    (void)maxFrames;
    return 0;
#endif
}

bool SndfileDecoder::seekMs(int64_t positionMs) {
#if defined(FOONIX_HAS_SNDFILE)
    if (!sf_ || format_.sampleRate <= 0) return false;
    const sf_count_t frame = static_cast<sf_count_t>((std::max<int64_t>(0, positionMs) * format_.sampleRate) / 1000LL);
    if (sf_seek(static_cast<SNDFILE*>(sf_), frame, SEEK_SET) < 0) return false;
    curFrame_ = static_cast<int64_t>(frame);
    positionMs_ = std::max<int64_t>(0, positionMs);
    return true;
#else
    (void)positionMs;
    return false;
#endif
}

} // namespace foonix
