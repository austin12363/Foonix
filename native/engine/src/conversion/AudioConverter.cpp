#include "AudioConverter.h"
#include "../core/AudioFormat.h"
#include "../decoders/DecoderRegistry.h"
#include "../dsp/DspChain.h"
#include "../dsp/JsonUtil.h"
#include "../dsp/ReplayGainDsp.h"
#include "../tools/TagLibBridge.h"

#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <filesystem>
#include <random>
#include <sstream>
#include <vector>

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

namespace {
// Triangular PDF dither (-1..+1 LSB) for clean bit-depth reduction.
inline float tpdfDither(std::mt19937& rng, float lsb) {
    static thread_local std::uniform_real_distribution<float> dist(0.0f, 1.0f);
    return (dist(rng) - dist(rng)) * lsb;
}

std::vector<std::pair<std::string, std::string>> parseExtraArgs(const std::string& extra) {
    std::vector<std::pair<std::string, std::string>> opts;
    if (extra.empty()) return opts;
    std::istringstream iss(extra);
    std::string tok;
    while (iss >> tok) {
        if (tok[0] == '-' && tok.size() > 1) {
            std::string val;
            if (iss >> val) opts.emplace_back(tok.substr(1), val);
        }
    }
    return opts;
}

std::string sanitizeFilename(const std::string& s) {
    std::string out;
    out.reserve(s.size());
    for (char c : s) {
        if (c == '<' || c == '>' || c == ':' || c == '"' || c == '|' || c == '?' || c == '*') {
            out.push_back('_');
        } else {
            out.push_back(c);
        }
    }
    return out;
}
} // namespace

AudioConverter& AudioConverter::instance() {
    static AudioConverter conv;
    return conv;
}

AudioConverter::~AudioConverter() {
    std::lock_guard<std::mutex> lock(jobsMutex_);
    for (auto& [_, st] : jobs_) {
        st->cancelled.store(true);
        if (st->coordinatorThread.joinable()) {
            st->coordinatorThread.join();
        }
    }
}

bool AudioConverter::transcodeSingleTrack(
    const ConversionTrackItem& item,
    const EncoderProfileSpec& profile,
    const ConversionJobSpec& jobSpec,
    std::atomic<bool>& cancelFlag,
    std::function<void(float progress)> onProgress,
    std::string& outError) {
#if defined(FOONIX_HAS_FFMPEG)
    auto dec = DecoderRegistry::instance().createDecoder(item.inputPath, "", "", item.subsong);
    if (!dec) {
        outError = "No decoder for: " + item.inputPath;
        return false;
    }

    DecoderOpenOptions decOpts;
    decOpts.subsong = item.subsong;
    decOpts.startMs = item.offsetMs;
    decOpts.endMs = (item.durationMs > 0) ? (item.offsetMs + item.durationMs) : 0;
    if (jobSpec.previewDurationMs > 0) {
        const int64_t previewEnd = item.offsetMs + jobSpec.previewDurationMs;
        if (decOpts.endMs == 0 || previewEnd < decOpts.endMs) decOpts.endMs = previewEnd;
    }

    if (!dec->open(item.inputPath, decOpts)) {
        outError = "Failed to open input: " + dec->lastError();
        return false;
    }

    const auto inFmt = dec->format();
    const int32_t outSampleRate = (jobSpec.targetSampleRateHz > 0) ? jobSpec.targetSampleRateHz
                                  : (profile.sampleRateHz > 0) ? profile.sampleRateHz
                                  : (profile.codec == "libopus" || profile.codec == "opus") ? 48000
                                  : std::max(8000, inFmt.sampleRate);
    const int32_t outChannels = (profile.channels > 0) ? std::clamp(profile.channels, 1, 2)
                                                       : std::clamp(inFmt.channels, 1, 2);
    const int32_t targetBitDepth = (jobSpec.targetBitDepth > 0) ? jobSpec.targetBitDepth
                                   : (profile.bitDepth > 0) ? profile.bitDepth : 16;

    const std::string codecName = EncoderRegistry::instance().resolveFfmpegCodec(profile);
    const AVCodec* encCodec = avcodec_find_encoder_by_name(codecName.c_str());
    if (!encCodec) encCodec = avcodec_find_encoder_by_name(profile.codec.c_str());
    if (!encCodec) {
        outError = "FFmpeg encoder not found: " + codecName;
        return false;
    }

    // Prepare atomic temp file in same directory as final outputPath
    std::filesystem::path finalPath(item.outputPath);
    std::error_code ec;
    if (finalPath.has_parent_path()) {
        std::filesystem::create_directories(finalPath.parent_path(), ec);
    }
    const std::string tempPath = item.outputPath + ".foonix_tmp";
    const std::string muxName = EncoderRegistry::instance().resolveFfmpegMuxer(profile);

    AVFormatContext* outFmtCtx = nullptr;
    if (avformat_alloc_output_context2(&outFmtCtx, nullptr, muxName.empty() ? nullptr : muxName.c_str(), tempPath.c_str()) < 0 || !outFmtCtx) {
        outError = "Failed to allocate output context for: " + item.outputPath;
        return false;
    }

    AVStream* stream = avformat_new_stream(outFmtCtx, nullptr);
    AVCodecContext* encCtx = avcodec_alloc_context3(encCodec);
    if (!stream || !encCtx) {
        if (encCtx) avcodec_free_context(&encCtx);
        avformat_free_context(outFmtCtx);
        outError = "Failed to allocate encoder context";
        return false;
    }

    encCtx->sample_rate = outSampleRate;
    av_channel_layout_default(&encCtx->ch_layout, outChannels);
    encCtx->time_base = {1, outSampleRate};

    // Select compatible sample format
    AVSampleFormat chosenFmt = AV_SAMPLE_FMT_FLTP;
    const enum AVSampleFormat* fmts = nullptr;
    int numFmts = 0;
#if LIBAVCODEC_VERSION_MAJOR >= 61
    avcodec_get_supported_config(encCtx, encCodec, AV_CODEC_CONFIG_SAMPLE_FORMAT, 0, reinterpret_cast<const void**>(&fmts), &numFmts);
#else
    fmts = encCodec->sample_fmts;
#endif
    if (fmts) {
        auto hasFmt = [&](AVSampleFormat f) {
            for (int i = 0; (numFmts > 0 ? i < numFmts : fmts[i] != AV_SAMPLE_FMT_NONE); ++i) {
                if (fmts[i] == f) return true;
            }
            return false;
        };
        if (targetBitDepth == 16 && hasFmt(AV_SAMPLE_FMT_S16)) chosenFmt = AV_SAMPLE_FMT_S16;
        else if (targetBitDepth == 16 && hasFmt(AV_SAMPLE_FMT_S16P)) chosenFmt = AV_SAMPLE_FMT_S16P;
        else if (targetBitDepth >= 24 && hasFmt(AV_SAMPLE_FMT_S32)) chosenFmt = AV_SAMPLE_FMT_S32;
        else if (targetBitDepth >= 24 && hasFmt(AV_SAMPLE_FMT_S32P)) chosenFmt = AV_SAMPLE_FMT_S32P;
        else if (hasFmt(AV_SAMPLE_FMT_FLTP)) chosenFmt = AV_SAMPLE_FMT_FLTP;
        else if (hasFmt(AV_SAMPLE_FMT_FLT)) chosenFmt = AV_SAMPLE_FMT_FLT;
        else if (hasFmt(AV_SAMPLE_FMT_S16P)) chosenFmt = AV_SAMPLE_FMT_S16P;
        else if (hasFmt(AV_SAMPLE_FMT_S16)) chosenFmt = AV_SAMPLE_FMT_S16;
        else if (fmts[0] != AV_SAMPLE_FMT_NONE) chosenFmt = fmts[0];
    }
    encCtx->sample_fmt = chosenFmt;

    if (profile.bitrateKbps > 0 && !profile.isLossless) {
        encCtx->bit_rate = static_cast<int64_t>(profile.bitrateKbps) * 1000LL;
    }
    if (codecName == "flac" && profile.qualityLevel >= 0.0f) {
        av_opt_set_int(encCtx->priv_data, "compression_level", std::clamp(static_cast<int>(profile.qualityLevel), 0, 12), 0);
    } else if (codecName == "libmp3lame" && profile.vbr && profile.bitrateKbps == 0) {
        encCtx->flags |= AV_CODEC_FLAG_QSCALE;
        encCtx->global_quality = FF_QP2LAMBDA * std::clamp(static_cast<int>(profile.qualityLevel), 0, 9);
    } else if (codecName == "libvorbis" && profile.vbr && profile.qualityLevel > 0.0f) {
        encCtx->flags |= AV_CODEC_FLAG_QSCALE;
        encCtx->global_quality = static_cast<int>(FF_QP2LAMBDA * std::clamp(profile.qualityLevel, 0.0f, 10.0f));
    }

    for (const auto& [k, v] : parseExtraArgs(profile.extraArgs)) {
        av_opt_set(encCtx->priv_data, k.c_str(), v.c_str(), 0);
        av_opt_set(encCtx, k.c_str(), v.c_str(), 0);
    }

    if (outFmtCtx->oformat->flags & AVFMT_GLOBALHEADER) {
        encCtx->flags |= AV_CODEC_FLAG_GLOBAL_HEADER;
    }

    if (avcodec_open2(encCtx, encCodec, nullptr) < 0) {
        avcodec_free_context(&encCtx);
        avformat_free_context(outFmtCtx);
        outError = "avcodec_open2 failed for " + codecName;
        return false;
    }
    if (avcodec_parameters_from_context(stream->codecpar, encCtx) < 0) {
        avcodec_free_context(&encCtx);
        avformat_free_context(outFmtCtx);
        outError = "avcodec_parameters_from_context failed";
        return false;
    }
    stream->time_base = encCtx->time_base;

    if (!(outFmtCtx->oformat->flags & AVFMT_NOFILE)) {
        if (avio_open(&outFmtCtx->pb, tempPath.c_str(), AVIO_FLAG_WRITE) < 0) {
            avcodec_free_context(&encCtx);
            avformat_free_context(outFmtCtx);
            outError = "avio_open failed for " + tempPath;
            return false;
        }
    }
    if (avformat_write_header(outFmtCtx, nullptr) < 0) {
        if (!(outFmtCtx->oformat->flags & AVFMT_NOFILE)) avio_closep(&outFmtCtx->pb);
        avcodec_free_context(&encCtx);
        avformat_free_context(outFmtCtx);
        std::filesystem::remove(tempPath, ec);
        outError = "avformat_write_header failed";
        return false;
    }

    AVChannelLayout inLayout{};
    av_channel_layout_default(&inLayout, inFmt.channels > 0 ? inFmt.channels : outChannels);
    SwrContext* swr = nullptr;
    if (swr_alloc_set_opts2(&swr,
                            &encCtx->ch_layout, encCtx->sample_fmt, encCtx->sample_rate,
                            &inLayout, AV_SAMPLE_FMT_FLT, inFmt.sampleRate,
                            0, nullptr) < 0 || !swr || swr_init(swr) < 0) {
        av_channel_layout_uninit(&inLayout);
        if (swr) swr_free(&swr);
        if (!(outFmtCtx->oformat->flags & AVFMT_NOFILE)) avio_closep(&outFmtCtx->pb);
        avcodec_free_context(&encCtx);
        avformat_free_context(outFmtCtx);
        std::filesystem::remove(tempPath, ec);
        outError = "swr_init failed";
        return false;
    }
    av_channel_layout_uninit(&inLayout);

    DspChain dsp;
    if (!jobSpec.dspChainJson.empty()) {
        dsp.loadFromJson(jobSpec.dspChainJson);
        dsp.prepare(inFmt);
    }
    ReplayGainDsp rgDsp;
    if (jobSpec.applyReplayGain && item.hasRgGain) {
        rgDsp.setDirectGain(item.rgGainDb, item.rgPeak, true);
    } else {
        rgDsp.setEnabled(false);
    }

    const int frameSize = (encCtx->frame_size > 0) ? encCtx->frame_size : 1024;
    AVFrame* encFrame = av_frame_alloc();
    AVPacket* pkt = av_packet_alloc();
    encFrame->format = encCtx->sample_fmt;
    encFrame->sample_rate = encCtx->sample_rate;
    encFrame->nb_samples = frameSize;
    av_channel_layout_copy(&encFrame->ch_layout, &encCtx->ch_layout);
    av_frame_get_buffer(encFrame, 0);

    std::vector<float> readBuf(static_cast<size_t>(frameSize) * std::max(1, inFmt.channels));
    std::vector<float> procBuf;
    std::vector<float> fifoFloat;
    std::mt19937 rng(0xF001C0DEu);
    const float ditherLsb = (jobSpec.ditherEnabled && targetBitDepth == 16) ? (1.0f / 32768.0f)
                            : (jobSpec.ditherEnabled && targetBitDepth == 24) ? (1.0f / 8388608.0f) : 0.0f;

    int64_t nextPts = 0;
    int64_t totalDecodedFrames = 0;
    const int64_t expectedFrames = (inFmt.sampleRate > 0 && dec->durationMs() > 0)
                                       ? (dec->durationMs() * inFmt.sampleRate) / 1000LL : 0;

    auto drainPackets = [&]() {
        while (avcodec_receive_packet(encCtx, pkt) == 0) {
            av_packet_rescale_ts(pkt, encCtx->time_base, stream->time_base);
            pkt->stream_index = stream->index;
            av_interleaved_write_frame(outFmtCtx, pkt);
            av_packet_unref(pkt);
        }
    };

    auto encodeChunk = [&](const float* interleaved, int nbSamples) {
        av_frame_make_writable(encFrame);
        encFrame->nb_samples = nbSamples;
        encFrame->pts = nextPts;
        nextPts += nbSamples;
        const uint8_t* inPlanes[1] = {reinterpret_cast<const uint8_t*>(interleaved)};
        swr_convert(swr, encFrame->extended_data, nbSamples, inPlanes, nbSamples);
        if (avcodec_send_frame(encCtx, encFrame) >= 0) {
            drainPackets();
        }
    };

    const size_t inCh = static_cast<size_t>(std::max(1, inFmt.channels));
    while (!cancelFlag.load(std::memory_order_acquire)) {
        const size_t got = dec->readFrames(readBuf.data(), static_cast<size_t>(frameSize));
        if (got == 0) break;
        totalDecodedFrames += static_cast<int64_t>(got);

        AudioFormat curFmt = inFmt;
        dsp.process(readBuf.data(), got, curFmt, procBuf);
        if (rgDsp.isEnabled()) {
            const size_t pf = procBuf.size() / inCh;
            rgDsp.processInPlace(procBuf.data(), pf, curFmt);
        }
        if (ditherLsb > 0.0f) {
            for (float& s : procBuf) s = std::clamp(s + tpdfDither(rng, ditherLsb), -1.0f, 1.0f);
        }

        fifoFloat.insert(fifoFloat.end(), procBuf.begin(), procBuf.end());
        const size_t neededSamples = static_cast<size_t>(frameSize) * inCh;
        while (fifoFloat.size() >= neededSamples) {
            encodeChunk(fifoFloat.data(), frameSize);
            fifoFloat.erase(fifoFloat.begin(), fifoFloat.begin() + static_cast<ptrdiff_t>(neededSamples));
        }

        if (onProgress && expectedFrames > 0) {
            onProgress(std::clamp(static_cast<float>(totalDecodedFrames) / static_cast<float>(expectedFrames), 0.0f, 0.99f));
        }
    }

    if (!cancelFlag.load(std::memory_order_acquire)) {
        if (!fifoFloat.empty()) {
            const int remFrames = static_cast<int>(fifoFloat.size() / inCh);
            if (remFrames > 0) encodeChunk(fifoFloat.data(), remFrames);
        }
        avcodec_send_frame(encCtx, nullptr);
        drainPackets();
        av_write_trailer(outFmtCtx);
    }

    av_packet_free(&pkt);
    av_frame_free(&encFrame);
    swr_free(&swr);
    if (!(outFmtCtx->oformat->flags & AVFMT_NOFILE)) avio_closep(&outFmtCtx->pb);
    avcodec_free_context(&encCtx);
    avformat_free_context(outFmtCtx);

    if (cancelFlag.load(std::memory_order_acquire)) {
        std::filesystem::remove(tempPath, ec);
        outError = "Cancelled";
        return false;
    }

    if (jobSpec.preserveTags || jobSpec.preserveCoverArt) {
        TagLibBridge::copyTagsAndArt(item.inputPath, tempPath, jobSpec.preserveTags, jobSpec.preserveCoverArt);
    }

    // Atomic commit
    std::filesystem::rename(tempPath, finalPath, ec);
    if (ec) {
        std::filesystem::remove(finalPath, ec);
        ec.clear();
        std::filesystem::rename(tempPath, finalPath, ec);
        if (ec) {
            outError = "Failed to commit output file: " + ec.message();
            return false;
        }
    }
    if (onProgress) onProgress(1.0f);
    return true;
#else
    (void)item; (void)profile; (void)jobSpec; (void)cancelFlag; (void)onProgress;
    outError = "FFmpeg not compiled";
    return false;
#endif
}

bool AudioConverter::startJobFromJson(const std::string& jobJson) {
    json::Value root;
    if (!json::parse(jobJson, root) || !root.isObject()) return false;

    ConversionJobSpec spec;
    spec.jobId = root.getString("jobId", root.getString("id", "job_" + std::to_string(std::chrono::steady_clock::now().time_since_epoch().count())));
    spec.preserveTags = root.getBool("preserveTags", true);
    spec.preserveCoverArt = root.getBool("preserveCoverArt", true);
    spec.applyReplayGain = root.getBool("applyReplayGain", false);
    spec.dspChainJson = root.getString("dspChainJson", "");
    spec.targetSampleRateHz = root.getInt("targetSampleRateHz", 0);
    spec.targetBitDepth = root.getInt("targetBitDepth", 0);
    spec.ditherEnabled = root.getBool("ditherEnabled", false);
    spec.parallelWorkers = std::clamp(root.getInt("parallelWorkers", 2), 1, 8);
    spec.mergeToSingleFile = root.getBool("mergeToSingleFile", false);
    spec.mergedOutputPath = root.getString("mergedOutputPath", "");
    spec.cueOutputPath = root.getString("cueOutputPath", "");
    spec.previewDurationMs = root.getInt64("previewDurationMs", 0);

    if (const auto* prof = root.find("encoderProfile"); prof && prof->isObject()) {
        spec.profile.id = prof->getString("id");
        spec.profile.name = prof->getString("name");
        spec.profile.codec = prof->getString("codec", "flac");
        spec.profile.container = prof->getString("container", "flac");
        spec.profile.extension = prof->getString("extension", "flac");
        spec.profile.isLossless = prof->getBool("isLossless", false);
        spec.profile.bitrateKbps = prof->getInt("bitrateKbps", 0);
        spec.profile.qualityLevel = prof->getFloat("qualityLevel", 0.0f);
        spec.profile.sampleRateHz = prof->getInt("sampleRateHz", 0);
        spec.profile.bitDepth = prof->getInt("bitDepth", 0);
        spec.profile.channels = prof->getInt("channels", 0);
        spec.profile.vbr = prof->getBool("vbr", true);
        spec.profile.extraArgs = prof->getString("extraArgs", "");
    }

    if (const auto* items = root.find("items"); items && items->isArray()) {
        for (const auto& it : items->asArray()) {
            if (!it.isObject()) continue;
            ConversionTrackItem ti;
            ti.trackKey = it.getString("trackKey", it.getString("inputPath"));
            ti.inputPath = it.getString("inputPath");
            ti.outputPath = it.getString("outputPath");
            ti.subsong = it.getInt("subsong", -1);
            ti.offsetMs = it.getInt64("offsetMs", 0);
            ti.durationMs = it.getInt64("durationMs", 0);
            ti.hasRgGain = it.find("rgGainDb") != nullptr;
            ti.rgGainDb = it.getFloat("rgGainDb", 0.0f);
            ti.rgPeak = it.getFloat("rgPeak", 1.0f);
            if (!ti.inputPath.empty() && !ti.outputPath.empty()) {
                spec.items.push_back(std::move(ti));
            }
        }
    } else if (const auto* tracks = root.find("tracks"); tracks && tracks->isArray()) {
        const std::string outDir = root.getString("outputDirectory", ".");
        const std::string ext = spec.profile.extension.empty() ? "flac" : spec.profile.extension;
        for (const auto& t : tracks->asArray()) {
            if (!t.isObject()) continue;
            ConversionTrackItem ti;
            ti.inputPath = t.getString("path");
            ti.subsong = t.getInt("subsong", -1);
            ti.offsetMs = t.getInt64("offsetMs", 0);
            ti.durationMs = t.getInt64("durationMs", 0);
            ti.trackKey = (ti.subsong >= 0) ? (ti.inputPath + "#" + std::to_string(ti.subsong)) : ti.inputPath;
            const std::string title = sanitizeFilename(t.getString("title", "track"));
            ti.outputPath = (std::filesystem::path(outDir) / (title + "." + ext)).string();
            if (!ti.inputPath.empty()) spec.items.push_back(std::move(ti));
        }
    }

    return startJob(spec);
}

bool AudioConverter::startJob(const ConversionJobSpec& spec) {
    if (spec.jobId.empty() || spec.items.empty()) return false;

    auto state = std::make_shared<JobState>();
    state->spec = spec;
    state->progress.jobId = spec.jobId;
    state->progress.status = "RUNNING";
    state->progress.totalTracks = static_cast<int32_t>(spec.items.size());

    {
        std::lock_guard<std::mutex> lock(jobsMutex_);
        jobs_[spec.jobId] = state;
    }

    state->coordinatorThread = std::thread([state]() {
        const auto startTime = std::chrono::steady_clock::now();
        const int32_t total = static_cast<int32_t>(state->spec.items.size());
        const int32_t workerCount = std::clamp(state->spec.parallelWorkers, 1, std::max(1, total));
        std::atomic<size_t> nextIdx{0};

        auto workerFn = [&]() {
            while (!state->cancelled.load(std::memory_order_acquire)) {
                const size_t idx = nextIdx.fetch_add(1);
                if (idx >= state->spec.items.size()) break;
                const auto& item = state->spec.items[idx];
                {
                    std::lock_guard<std::mutex> lk(state->mutex);
                    state->progress.trackKey = item.trackKey;
                    state->progress.outputPath = item.outputPath;
                }
                std::string err;
                const bool ok = transcodeSingleTrack(
                    item, state->spec.profile, state->spec, state->cancelled,
                    [&](float p) {
                        std::lock_guard<std::mutex> lk(state->mutex);
                        state->progress.trackProgress = p;
                        const int32_t done = state->completed.load();
                        state->progress.overallProgress = (static_cast<float>(done) + p) / static_cast<float>(std::max(1, total));
                    },
                    err);
                if (ok) {
                    const int32_t done = state->completed.fetch_add(1) + 1;
                    std::lock_guard<std::mutex> lk(state->mutex);
                    state->progress.completedTracks = done;
                    state->progress.overallProgress = static_cast<float>(done) / static_cast<float>(std::max(1, total));
                } else {
                    state->failed.fetch_add(1);
                    std::lock_guard<std::mutex> lk(state->mutex);
                    state->progress.error = err;
                }
            }
        };

        std::vector<std::thread> workers;
        workers.reserve(static_cast<size_t>(workerCount));
        for (int32_t i = 0; i < workerCount; ++i) workers.emplace_back(workerFn);
        for (auto& t : workers) t.join();

        const double elapsedSec = std::max(0.001, std::chrono::duration<double>(std::chrono::steady_clock::now() - startTime).count());
        std::lock_guard<std::mutex> lk(state->mutex);
        state->progress.speedFactor = static_cast<float>(static_cast<double>(state->completed.load()) / elapsedSec);
        if (state->cancelled.load()) {
            state->progress.status = "CANCELLED";
        } else if (state->failed.load() > 0 && state->completed.load() == 0) {
            state->progress.status = "FAILED";
        } else {
            state->progress.status = "COMPLETED";
            state->progress.overallProgress = 1.0f;
            state->progress.trackProgress = 1.0f;
        }
    });

    return true;
}

void AudioConverter::cancelJob(const std::string& jobId) {
    std::lock_guard<std::mutex> lock(jobsMutex_);
    auto it = jobs_.find(jobId);
    if (it != jobs_.end()) {
        it->second->cancelled.store(true, std::memory_order_release);
    }
}

ConversionJobProgress AudioConverter::getProgress(const std::string& jobId) const {
    std::shared_ptr<JobState> st;
    {
        std::lock_guard<std::mutex> lock(jobsMutex_);
        auto it = jobs_.find(jobId);
        if (it == jobs_.end()) {
            ConversionJobProgress empty;
            empty.jobId = jobId;
            empty.status = "FAILED";
            empty.error = "Job not found";
            return empty;
        }
        st = it->second;
    }
    std::lock_guard<std::mutex> lk(st->mutex);
    return st->progress;
}

std::string AudioConverter::getProgressJson(const std::string& jobId) const {
    const auto p = getProgress(jobId);
    json::Value::Object o;
    o["jobId"] = json::Value(p.jobId);
    o["trackKey"] = json::Value(p.trackKey);
    o["outputPath"] = json::Value(p.outputPath);
    o["status"] = json::Value(p.status);
    o["trackProgress"] = json::Value(static_cast<double>(p.trackProgress));
    o["overallProgress"] = json::Value(static_cast<double>(p.overallProgress));
    o["completedTracks"] = json::Value(p.completedTracks);
    o["totalTracks"] = json::Value(p.totalTracks);
    o["speedFactor"] = json::Value(static_cast<double>(p.speedFactor));
    if (!p.error.empty()) o["error"] = json::Value(p.error);
    return json::stringify(json::Value(std::move(o)));
}

} // namespace foonix
