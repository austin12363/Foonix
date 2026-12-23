#include "FlacDecoder.h"
#include <algorithm>
#include <cstring>

#if defined(FOONIX_HAS_FLAC)
#include <FLAC/stream_decoder.h>

namespace {
FLAC__StreamDecoderWriteStatus flacWriteCb(const FLAC__StreamDecoder*,
                                           const FLAC__Frame* frame,
                                           const FLAC__int32* const buffer[],
                                           void* clientData) {
    auto* self = static_cast<foonix::FlacDecoder*>(clientData);
    if (self && frame) {
        self->onFlacSamples(buffer, frame->header.blocksize);
    }
    return FLAC__STREAM_DECODER_WRITE_STATUS_CONTINUE;
}

void flacMetadataCb(const FLAC__StreamDecoder*,
                    const FLAC__StreamMetadata* metadata,
                    void* clientData) {
    auto* self = static_cast<foonix::FlacDecoder*>(clientData);
    if (self && metadata && metadata->type == FLAC__METADATA_TYPE_STREAMINFO) {
        const auto& si = metadata->data.stream_info;
        self->onFlacMetadata(static_cast<int32_t>(si.sample_rate),
                             static_cast<int32_t>(si.channels),
                             static_cast<int32_t>(si.bits_per_sample),
                             static_cast<int64_t>(si.total_samples));
    }
}

void flacErrorCb(const FLAC__StreamDecoder*, FLAC__StreamDecoderErrorStatus, void*) {}
} // namespace
#endif

namespace foonix {

FlacDecoder::~FlacDecoder() {
    close();
}

void FlacDecoder::onFlacMetadata(int32_t sampleRate, int32_t channels, int32_t bps, int64_t totalSamples) {
    format_.sampleRate = sampleRate > 0 ? sampleRate : 44100;
    format_.channels = std::max(1, channels);
    format_.bitDepth = bps > 0 ? bps : 16;
    format_.format = SampleFormat::Float32;
    totalSamples_ = totalSamples;
    durationMs_ = (format_.sampleRate > 0 && totalSamples > 0)
                      ? (totalSamples * 1000LL) / format_.sampleRate
                      : 0;
}

void FlacDecoder::onFlacSamples(const int32_t* const buffer[], uint32_t blocksize) {
    const int32_t ch = std::max(1, format_.channels);
    const float scale = (format_.bitDepth > 1)
                            ? (1.0f / static_cast<float>(1LL << (format_.bitDepth - 1)))
                            : (1.0f / 32768.0f);
    const size_t base = pending_.size();
    pending_.resize(base + static_cast<size_t>(blocksize) * static_cast<size_t>(ch));
    for (uint32_t i = 0; i < blocksize; ++i) {
        for (int32_t c = 0; c < ch; ++c) {
            pending_[base + static_cast<size_t>(i) * ch + c] = static_cast<float>(buffer[c][i]) * scale;
        }
    }
}

bool FlacDecoder::open(const std::string& path, const DecoderOpenOptions& options) {
    (void)options;
    close();
#if defined(FOONIX_HAS_FLAC)
    FLAC__StreamDecoder* dec = FLAC__stream_decoder_new();
    if (!dec) {
        lastError_ = "FLAC__stream_decoder_new failed";
        return false;
    }
    FLAC__stream_decoder_set_md5_checking(dec, false);
    const auto status = FLAC__stream_decoder_init_file(
        dec, path.c_str(), flacWriteCb, flacMetadataCb, flacErrorCb, this);
    if (status != FLAC__STREAM_DECODER_INIT_STATUS_OK) {
        FLAC__stream_decoder_delete(dec);
        lastError_ = std::string("FLAC init failed: ") + FLAC__StreamDecoderInitStatusString[status];
        return false;
    }
    decoder_ = dec;
    if (!FLAC__stream_decoder_process_until_end_of_metadata(dec)) {
        close();
        lastError_ = "FLAC metadata parse failed";
        return false;
    }
    decodedSamples_ = 0;
    positionMs_ = 0;
    eof_ = false;
    return true;
#else
    (void)path;
    lastError_ = "libFLAC not compiled";
    return false;
#endif
}

void FlacDecoder::close() {
#if defined(FOONIX_HAS_FLAC)
    if (decoder_) {
        auto* dec = static_cast<FLAC__StreamDecoder*>(decoder_);
        FLAC__stream_decoder_finish(dec);
        FLAC__stream_decoder_delete(dec);
        decoder_ = nullptr;
    }
#endif
    pending_.clear();
    pendingPos_ = 0;
    eof_ = false;
}

size_t FlacDecoder::readFrames(float* outBuffer, size_t maxFrames) {
#if defined(FOONIX_HAS_FLAC)
    if (!decoder_ || !outBuffer || maxFrames == 0) return 0;
    auto* dec = static_cast<FLAC__StreamDecoder*>(decoder_);
    const size_t ch = static_cast<size_t>(std::max(1, format_.channels));
    size_t written = 0;

    while (written < maxFrames) {
        const size_t avail = (pending_.size() - pendingPos_) / ch;
        if (avail > 0) {
            const size_t take = std::min(maxFrames - written, avail);
            std::memcpy(outBuffer + written * ch, pending_.data() + pendingPos_, take * ch * sizeof(float));
            pendingPos_ += take * ch;
            written += take;
            decodedSamples_ += static_cast<int64_t>(take);
            if (pendingPos_ >= pending_.size()) {
                pending_.clear();
                pendingPos_ = 0;
            }
            continue;
        }
        if (eof_) break;
        const auto st = FLAC__stream_decoder_get_state(dec);
        if (st == FLAC__STREAM_DECODER_END_OF_STREAM || st == FLAC__STREAM_DECODER_ABORTED) {
            eof_ = true;
            break;
        }
        if (!FLAC__stream_decoder_process_single(dec)) {
            eof_ = true;
            break;
        }
    }

    if (format_.sampleRate > 0) {
        positionMs_ = (decodedSamples_ * 1000LL) / format_.sampleRate;
    }
    return written;
#else
    (void)outBuffer;
    (void)maxFrames;
    return 0;
#endif
}

bool FlacDecoder::seekMs(int64_t positionMs) {
#if defined(FOONIX_HAS_FLAC)
    if (!decoder_ || format_.sampleRate <= 0) return false;
    auto* dec = static_cast<FLAC__StreamDecoder*>(decoder_);
    const uint64_t target = static_cast<uint64_t>((std::max<int64_t>(0, positionMs) * format_.sampleRate) / 1000LL);
    pending_.clear();
    pendingPos_ = 0;
    eof_ = false;
    if (!FLAC__stream_decoder_seek_absolute(dec, target)) {
        FLAC__stream_decoder_flush(dec);
        return false;
    }
    decodedSamples_ = static_cast<int64_t>(target);
    positionMs_ = std::max<int64_t>(0, positionMs);
    return true;
#else
    (void)positionMs;
    return false;
#endif
}

} // namespace foonix
