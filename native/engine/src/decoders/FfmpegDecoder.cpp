#include "FfmpegDecoder.h"
#include <algorithm>
#include <cstring>

#if defined(FOONIX_HAS_FFMPEG)
extern "C" {
#include <libavcodec/avcodec.h>
#include <libavformat/avformat.h>
#include <libavutil/channel_layout.h>
#include <libavutil/opt.h>
#include <libswresample/swresample.h>
}
#endif

namespace foonix {

FfmpegDecoder::~FfmpegDecoder() {
    close();
}

bool FfmpegDecoder::open(const std::string& path, const DecoderOpenOptions& options) {
    (void)options;
    close();
#if defined(FOONIX_HAS_FFMPEG)
    AVFormatContext* fmt = nullptr;
    if (avformat_open_input(&fmt, path.c_str(), nullptr, nullptr) < 0) {
        lastError_ = "avformat_open_input failed";
        return false;
    }
    if (avformat_find_stream_info(fmt, nullptr) < 0) {
        avformat_close_input(&fmt);
        lastError_ = "avformat_find_stream_info failed";
        return false;
    }

    const AVCodec* codec = nullptr;
    const int idx = av_find_best_stream(fmt, AVMEDIA_TYPE_AUDIO, -1, -1, &codec, 0);
    if (idx < 0 || !codec) {
        avformat_close_input(&fmt);
        lastError_ = "No audio stream found";
        return false;
    }

    AVStream* stream = fmt->streams[idx];
    AVCodecContext* ctx = avcodec_alloc_context3(codec);
    if (!ctx) {
        avformat_close_input(&fmt);
        lastError_ = "avcodec_alloc_context3 failed";
        return false;
    }
    if (avcodec_parameters_to_context(ctx, stream->codecpar) < 0 || avcodec_open2(ctx, codec, nullptr) < 0) {
        avcodec_free_context(&ctx);
        avformat_close_input(&fmt);
        lastError_ = "avcodec_open2 failed";
        return false;
    }

    int outCh = ctx->ch_layout.nb_channels > 0 ? std::min(ctx->ch_layout.nb_channels, 2) : 2;
    AVChannelLayout outLayout{};
    av_channel_layout_default(&outLayout, outCh);
    AVChannelLayout inLayout{};
    if (ctx->ch_layout.nb_channels > 0) {
        av_channel_layout_copy(&inLayout, &ctx->ch_layout);
    } else {
        av_channel_layout_default(&inLayout, outCh);
    }

    SwrContext* swr = nullptr;
    if (swr_alloc_set_opts2(&swr,
                            &outLayout, AV_SAMPLE_FMT_FLT, ctx->sample_rate,
                            &inLayout, ctx->sample_fmt, ctx->sample_rate,
                            0, nullptr) < 0 || !swr || swr_init(swr) < 0) {
        av_channel_layout_uninit(&outLayout);
        av_channel_layout_uninit(&inLayout);
        if (swr) swr_free(&swr);
        avcodec_free_context(&ctx);
        avformat_close_input(&fmt);
        lastError_ = "swr_init failed";
        return false;
    }
    av_channel_layout_uninit(&outLayout);
    av_channel_layout_uninit(&inLayout);

    fmtCtx_ = fmt;
    codecCtx_ = ctx;
    swrCtx_ = swr;
    frame_ = av_frame_alloc();
    pkt_ = av_packet_alloc();
    streamIdx_ = idx;
    format_.sampleRate = ctx->sample_rate > 0 ? ctx->sample_rate : 48000;
    format_.channels = outCh;
    format_.bitDepth = 32;
    format_.format = SampleFormat::Float32;
    codecName_ = codec->name ? codec->name : "ffmpeg";
    bitrateKbps_ = static_cast<int32_t>(ctx->bit_rate > 0 ? ctx->bit_rate / 1000 : fmt->bit_rate / 1000);
    if (fmt->duration != AV_NOPTS_VALUE && fmt->duration > 0) {
        durationMs_ = (fmt->duration * 1000LL) / AV_TIME_BASE;
    } else if (stream->duration != AV_NOPTS_VALUE && stream->time_base.den > 0) {
        durationMs_ = av_rescale_q(stream->duration, stream->time_base, {1, 1000});
    } else {
        durationMs_ = 0;
    }
    positionMs_ = 0;
    pending_.clear();
    pendingPos_ = 0;
    eof_ = false;
    return true;
#else
    (void)path;
    lastError_ = "FFmpeg support not compiled";
    return false;
#endif
}

void FfmpegDecoder::close() {
#if defined(FOONIX_HAS_FFMPEG)
    if (pkt_) {
        auto* p = static_cast<AVPacket*>(pkt_);
        av_packet_free(&p);
        pkt_ = nullptr;
    }
    if (frame_) {
        auto* f = static_cast<AVFrame*>(frame_);
        av_frame_free(&f);
        frame_ = nullptr;
    }
    if (swrCtx_) {
        auto* s = static_cast<SwrContext*>(swrCtx_);
        swr_free(&s);
        swrCtx_ = nullptr;
    }
    if (codecCtx_) {
        auto* c = static_cast<AVCodecContext*>(codecCtx_);
        avcodec_free_context(&c);
        codecCtx_ = nullptr;
    }
    if (fmtCtx_) {
        auto* f = static_cast<AVFormatContext*>(fmtCtx_);
        avformat_close_input(&f);
        fmtCtx_ = nullptr;
    }
#endif
    streamIdx_ = -1;
    pending_.clear();
    pendingPos_ = 0;
    eof_ = false;
}

size_t FfmpegDecoder::readFrames(float* outBuffer, size_t maxFrames) {
#if defined(FOONIX_HAS_FFMPEG)
    if (!fmtCtx_ || !codecCtx_ || !swrCtx_ || !outBuffer || maxFrames == 0) return 0;
    auto* fmt = static_cast<AVFormatContext*>(fmtCtx_);
    auto* ctx = static_cast<AVCodecContext*>(codecCtx_);
    auto* swr = static_cast<SwrContext*>(swrCtx_);
    auto* frame = static_cast<AVFrame*>(frame_);
    auto* pkt = static_cast<AVPacket*>(pkt_);

    const size_t ch = static_cast<size_t>(std::max(1, format_.channels));
    size_t writtenFrames = 0;

    while (writtenFrames < maxFrames) {
        // Drain pending decoded samples first
        const size_t availSamples = pending_.size() - pendingPos_;
        if (availSamples >= ch) {
            const size_t availFrames = availSamples / ch;
            const size_t take = std::min(maxFrames - writtenFrames, availFrames);
            std::memcpy(outBuffer + writtenFrames * ch, pending_.data() + pendingPos_, take * ch * sizeof(float));
            pendingPos_ += take * ch;
            writtenFrames += take;
            if (pendingPos_ >= pending_.size()) {
                pending_.clear();
                pendingPos_ = 0;
            }
            continue;
        }

        // Pull next decoded frame
        const int r = avcodec_receive_frame(ctx, frame);
        if (r == 0) {
            if (frame->pts != AV_NOPTS_VALUE && streamIdx_ >= 0) {
                positionMs_ = av_rescale_q(frame->pts, fmt->streams[streamIdx_]->time_base, {1, 1000});
            }
            const int outCap = frame->nb_samples + 64;
            pending_.resize(static_cast<size_t>(outCap) * ch);
            pendingPos_ = 0;
            uint8_t* outPlanes[1] = {reinterpret_cast<uint8_t*>(pending_.data())};
            const int converted = swr_convert(swr, outPlanes, outCap,
                                              const_cast<const uint8_t**>(frame->extended_data),
                                              frame->nb_samples);
            av_frame_unref(frame);
            if (converted > 0) {
                pending_.resize(static_cast<size_t>(converted) * ch);
            } else {
                pending_.clear();
            }
            continue;
        }
        if (r == AVERROR_EOF) {
            break;
        }
        if (eof_) break;

        // Read next packet
        const int rd = av_read_frame(fmt, pkt);
        if (rd < 0) {
            eof_ = true;
            avcodec_send_packet(ctx, nullptr);
            continue;
        }
        if (pkt->stream_index == streamIdx_) {
            avcodec_send_packet(ctx, pkt);
        }
        av_packet_unref(pkt);
    }

    return writtenFrames;
#else
    (void)outBuffer;
    (void)maxFrames;
    return 0;
#endif
}

bool FfmpegDecoder::seekMs(int64_t positionMs) {
#if defined(FOONIX_HAS_FFMPEG)
    if (!fmtCtx_ || !codecCtx_ || streamIdx_ < 0) return false;
    auto* fmt = static_cast<AVFormatContext*>(fmtCtx_);
    auto* ctx = static_cast<AVCodecContext*>(codecCtx_);
    auto* swr = static_cast<SwrContext*>(swrCtx_);

    const int64_t targetTs = av_rescale_q(std::max<int64_t>(0, positionMs), {1, 1000}, fmt->streams[streamIdx_]->time_base);
    if (av_seek_frame(fmt, streamIdx_, targetTs, AVSEEK_FLAG_BACKWARD) < 0) {
        return false;
    }
    avcodec_flush_buffers(ctx);
    if (swr) swr_init(swr);
    pending_.clear();
    pendingPos_ = 0;
    eof_ = false;
    positionMs_ = std::max<int64_t>(0, positionMs);
    return true;
#else
    (void)positionMs;
    return false;
#endif
}

} // namespace foonix
