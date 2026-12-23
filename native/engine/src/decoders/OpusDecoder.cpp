#include "OpusDecoder.h"
#include <algorithm>
#include <cstdio>
#include <cstring>

#if defined(FOONIX_HAS_OPUS) && defined(FOONIX_HAS_OGG)
#include <ogg/ogg.h>
#include <opus/opus.h>
#endif

namespace foonix {

OpusDecoder::~OpusDecoder() {
    close();
}

bool OpusDecoder::openOggOpus(const std::string& path) {
#if defined(FOONIX_HAS_OPUS) && defined(FOONIX_HAS_OGG)
    FILE* fp = std::fopen(path.c_str(), "rb");
    if (!fp) return false;

    auto* oy = new ogg_sync_state();
    ogg_sync_init(oy);
    auto* os = new ogg_stream_state();
    bool osInited = false;
    bool gotHeader = false;
    int32_t channels = 2;
    int32_t preSkip = 0;

    ogg_page og;
    ogg_packet op;
    for (int tries = 0; tries < 16 && !gotHeader; ++tries) {
        char* buf = ogg_sync_buffer(oy, 4096);
        const size_t bytes = std::fread(buf, 1, 4096, fp);
        if (bytes == 0) break;
        ogg_sync_wrote(oy, static_cast<long>(bytes));

        while (ogg_sync_pageout(oy, &og) == 1) {
            if (!osInited) {
                ogg_stream_init(os, ogg_page_serialno(&og));
                osInited = true;
            }
            ogg_stream_pagein(os, &og);
            while (ogg_stream_packetout(os, &op) == 1) {
                if (op.bytes >= 19 && std::memcmp(op.packet, "OpusHead", 8) == 0) {
                    channels = std::clamp<int32_t>(op.packet[9], 1, 2);
                    preSkip = static_cast<int32_t>(op.packet[10] | (op.packet[11] << 8));
                    gotHeader = true;
                    break;
                }
            }
            if (gotHeader) break;
        }
    }

    if (!gotHeader) {
        if (osInited) ogg_stream_clear(os);
        delete os;
        ogg_sync_clear(oy);
        delete oy;
        std::fclose(fp);
        return false;
    }

    int err = 0;
    ::OpusDecoder* dec = opus_decoder_create(48000, channels, &err);
    if (err != OPUS_OK || !dec) {
        if (osInited) ogg_stream_clear(os);
        delete os;
        ogg_sync_clear(oy);
        delete oy;
        std::fclose(fp);
        return false;
    }

    oggFile_ = fp;
    oggSync_ = oy;
    oggStream_ = os;
    opusDec_ = dec;
    streamInit_ = osInited;
    format_ = {48000, channels, 32, SampleFormat::Float32};
    preSkip_ = preSkip;
    decodedSamples_ = 0;
    durationMs_ = 0;
    useDirectOpus_ = true;
    eos_ = false;
    return true;
#else
    (void)path;
    return false;
#endif
}

bool OpusDecoder::open(const std::string& path, const DecoderOpenOptions& options) {
    close();
    // Prefer FFmpeg fallback for accurate duration + fast seeking in Opus files,
    // or fall back to direct libopus Ogg demuxer if FFmpeg is unavailable.
    ffmpegFallback_ = std::make_unique<FfmpegDecoder>();
    if (ffmpegFallback_->open(path, options)) {
        useDirectOpus_ = false;
        return true;
    }
    ffmpegFallback_.reset();
    if (openOggOpus(path)) {
        return true;
    }
    lastError_ = "Failed to open Opus file";
    return false;
}

void OpusDecoder::close() {
    ffmpegFallback_.reset();
#if defined(FOONIX_HAS_OPUS) && defined(FOONIX_HAS_OGG)
    if (opusDec_) {
        opus_decoder_destroy(static_cast<::OpusDecoder*>(opusDec_));
        opusDec_ = nullptr;
    }
    if (oggStream_) {
        auto* os = static_cast<ogg_stream_state*>(oggStream_);
        if (streamInit_) ogg_stream_clear(os);
        delete os;
        oggStream_ = nullptr;
    }
    if (oggSync_) {
        auto* oy = static_cast<ogg_sync_state*>(oggSync_);
        ogg_sync_clear(oy);
        delete oy;
        oggSync_ = nullptr;
    }
    if (oggFile_) {
        std::fclose(static_cast<FILE*>(oggFile_));
        oggFile_ = nullptr;
    }
#endif
    streamInit_ = false;
    useDirectOpus_ = false;
    pending_.clear();
    pendingPos_ = 0;
    eos_ = false;
}

size_t OpusDecoder::readFrames(float* outBuffer, size_t maxFrames) {
    if (!useDirectOpus_) {
        return ffmpegFallback_ ? ffmpegFallback_->readFrames(outBuffer, maxFrames) : 0;
    }
#if defined(FOONIX_HAS_OPUS) && defined(FOONIX_HAS_OGG)
    auto* fp = static_cast<FILE*>(oggFile_);
    auto* oy = static_cast<ogg_sync_state*>(oggSync_);
    auto* os = static_cast<ogg_stream_state*>(oggStream_);
    auto* dec = static_cast<::OpusDecoder*>(opusDec_);
    const size_t ch = static_cast<size_t>(format_.channels);
    size_t written = 0;
    std::vector<float> tmp(5760 * ch);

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
        if (eos_) break;

        ogg_packet op;
        const int pr = ogg_stream_packetout(os, &op);
        if (pr == 1) {
            if (op.bytes >= 8 && std::memcmp(op.packet, "OpusTags", 8) == 0) continue;
            const int frames = opus_decode_float(dec, op.packet, static_cast<opus_int32>(op.bytes), tmp.data(), 5760, 0);
            if (frames > 0) {
                int skip = std::min(frames, preSkip_);
                preSkip_ -= skip;
                if (frames > skip) {
                    pending_.assign(tmp.begin() + static_cast<ptrdiff_t>(skip * ch),
                                    tmp.begin() + static_cast<ptrdiff_t>(frames * ch));
                    pendingPos_ = 0;
                }
            }
            continue;
        }
        ogg_page og;
        if (ogg_sync_pageout(oy, &og) == 1) {
            ogg_stream_pagein(os, &og);
            continue;
        }
        char* buf = ogg_sync_buffer(oy, 4096);
        const size_t bytes = std::fread(buf, 1, 4096, fp);
        if (bytes == 0) {
            eos_ = true;
            break;
        }
        ogg_sync_wrote(oy, static_cast<long>(bytes));
    }
    return written;
#else
    (void)outBuffer;
    (void)maxFrames;
    return 0;
#endif
}

bool OpusDecoder::seekMs(int64_t positionMs) {
    if (!useDirectOpus_) {
        return ffmpegFallback_ ? ffmpegFallback_->seekMs(positionMs) : false;
    }
    return false;
}

AudioFormat OpusDecoder::format() const {
    return useDirectOpus_ ? format_ : (ffmpegFallback_ ? ffmpegFallback_->format() : format_);
}

int64_t OpusDecoder::durationMs() const {
    return useDirectOpus_ ? durationMs_ : (ffmpegFallback_ ? ffmpegFallback_->durationMs() : 0);
}

int64_t OpusDecoder::positionMs() const {
    if (!useDirectOpus_) return ffmpegFallback_ ? ffmpegFallback_->positionMs() : 0;
    return (decodedSamples_ * 1000LL) / 48000LL;
}

} // namespace foonix
