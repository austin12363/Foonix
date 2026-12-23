#include "Mpg123Decoder.h"
#include <algorithm>

#if defined(FOONIX_HAS_MPG123)
#include <mpg123.h>
#endif

namespace foonix {

Mpg123Decoder::~Mpg123Decoder() {
    close();
}

bool Mpg123Decoder::open(const std::string& path, const DecoderOpenOptions& options) {
    (void)options;
    close();
#if defined(FOONIX_HAS_MPG123)
    static bool sInit = (mpg123_init() == MPG123_OK);
    (void)sInit;

    int err = MPG123_OK;
    mpg123_handle* mh = mpg123_new(nullptr, &err);
    if (!mh || err != MPG123_OK) {
        lastError_ = "mpg123_new failed";
        return false;
    }

    mpg123_param(mh, MPG123_ADD_FLAGS, MPG123_FORCE_FLOAT | MPG123_GAPLESS | MPG123_SEEKBUFFER, 0.0);
    if (mpg123_open(mh, path.c_str()) != MPG123_OK) {
        lastError_ = mpg123_strerror(mh);
        mpg123_delete(mh);
        return false;
    }

    long rate = 0;
    int channels = 0;
    int encoding = 0;
    if (mpg123_getformat(mh, &rate, &channels, &encoding) != MPG123_OK) {
        lastError_ = "mpg123_getformat failed";
        mpg123_close(mh);
        mpg123_delete(mh);
        return false;
    }

    mpg123_format_none(mh);
    mpg123_format(mh, rate, channels, MPG123_ENC_FLOAT_32);

    mh_ = mh;
    format_.sampleRate = static_cast<int32_t>(rate > 0 ? rate : 44100);
    format_.channels = std::max(1, channels);
    format_.bitDepth = 32;
    format_.format = SampleFormat::Float32;

    mpg123_scan(mh);
    const off_t totalSamples = mpg123_length(mh);
    if (totalSamples > 0 && format_.sampleRate > 0) {
        durationMs_ = (static_cast<int64_t>(totalSamples) * 1000LL) / format_.sampleRate;
    } else {
        durationMs_ = 0;
    }

    mpg123_frameinfo info{};
    if (mpg123_info(mh, &info) == MPG123_OK) {
        bitrateKbps_ = info.bitrate;
    }
    positionMs_ = 0;
    return true;
#else
    (void)path;
    lastError_ = "libmpg123 not compiled";
    return false;
#endif
}

void Mpg123Decoder::close() {
#if defined(FOONIX_HAS_MPG123)
    if (mh_) {
        auto* mh = static_cast<mpg123_handle*>(mh_);
        mpg123_close(mh);
        mpg123_delete(mh);
        mh_ = nullptr;
    }
#endif
}

size_t Mpg123Decoder::readFrames(float* outBuffer, size_t maxFrames) {
#if defined(FOONIX_HAS_MPG123)
    if (!mh_ || !outBuffer || maxFrames == 0) return 0;
    auto* mh = static_cast<mpg123_handle*>(mh_);
    const size_t ch = static_cast<size_t>(std::max(1, format_.channels));
    const size_t bytesRequested = maxFrames * ch * sizeof(float);
    size_t done = 0;
    const int ret = mpg123_read(mh, reinterpret_cast<unsigned char*>(outBuffer), bytesRequested, &done);
    if (ret != MPG123_OK && ret != MPG123_DONE && ret != MPG123_NEW_FORMAT) {
        if (done == 0) return 0;
    }
    const off_t posSamples = mpg123_tell(mh);
    if (posSamples >= 0 && format_.sampleRate > 0) {
        positionMs_ = (static_cast<int64_t>(posSamples) * 1000LL) / format_.sampleRate;
    }
    return done / (ch * sizeof(float));
#else
    (void)outBuffer;
    (void)maxFrames;
    return 0;
#endif
}

bool Mpg123Decoder::seekMs(int64_t positionMs) {
#if defined(FOONIX_HAS_MPG123)
    if (!mh_ || format_.sampleRate <= 0) return false;
    auto* mh = static_cast<mpg123_handle*>(mh_);
    const off_t sample = static_cast<off_t>((std::max<int64_t>(0, positionMs) * format_.sampleRate) / 1000LL);
    if (mpg123_seek(mh, sample, SEEK_SET) < 0) return false;
    positionMs_ = std::max<int64_t>(0, positionMs);
    return true;
#else
    (void)positionMs;
    return false;
#endif
}

} // namespace foonix
