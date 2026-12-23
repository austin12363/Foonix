#include "AudioEngine.h"
#include "../decoders/DecoderRegistry.h"

#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstring>

#if defined(__ANDROID__)
#include <android/log.h>
#define FOONIX_LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "FoonixEngine", __VA_ARGS__)
#define FOONIX_LOGI(...) __android_log_print(ANDROID_LOG_INFO, "FoonixEngine", __VA_ARGS__)
#else
#define FOONIX_LOGE(...) ((void)0)
#define FOONIX_LOGI(...) ((void)0)
#endif

namespace foonix {

AudioEngine::AudioEngine()
    : decodeScratch_(16384, 0.0f),
      renderScratch_(8192, 0.0f),
      equaliser_(std::make_shared<EqualiserDsp>()),
      replayGain_(std::make_shared<ReplayGainDsp>()) {
    equaliser_->setEnabled(false);
    replayGain_->setEnabled(false);
}

AudioEngine::~AudioEngine() {
    shutdown();
}

bool AudioEngine::init() {
    if (initialized_.exchange(true)) return true;
    startDecodeThread();
    return true;
}

void AudioEngine::shutdown() {
    if (!initialized_.exchange(false)) return;
    stop();
    stopDecodeThread();
    closeAudioStream();
    std::lock_guard<std::mutex> lock(decoderMutex_);
    activeDecoder_.reset();
    nextDecoder_.reset();
    hasNextDecoder_ = false;
}

void AudioEngine::setError(const std::string& msg) {
    {
        std::lock_guard<std::mutex> lock(stateMutex_);
        lastError_ = msg;
    }
    FOONIX_LOGE("%s", msg.c_str());
}

std::string AudioEngine::lastError() const {
    std::lock_guard<std::mutex> lock(stateMutex_);
    return lastError_;
}

void AudioEngine::applyTrackReplayGain(const TrackOpenRequest& req) {
    OutputConfig cfg;
    {
        std::lock_guard<std::mutex> lock(stateMutex_);
        cfg = outputConfig_;
    }
    std::lock_guard<std::mutex> dlock(dspMutex_);
    replayGain_->setConfig(cfg.replayGainMode, cfg.replayGainPreampDb,
                           cfg.replayGainNoInfoPreampDb, cfg.replayGainPreventClipping);
    replayGain_->setTrackGain(req.hasTrackRg, req.rgTrackGainDb, req.rgTrackPeak,
                              req.hasAlbumRg, req.rgAlbumGainDb, req.rgAlbumPeak);
    replayGain_->setEnabled(cfg.replayGainMode != ReplayGainMode::Off);
}

bool AudioEngine::openTrack(const TrackOpenRequest& req) {
    if (!initialized_.load()) init();

    // Pause decoding while swapping active decoder
    stopDecodeThread();
    closeAudioStream();

    auto decoder = DecoderRegistry::instance().createDecoder(req.path, req.archivePath, req.archiveEntry, req.subsong);
    if (!decoder) {
        setError("No decoder available for: " + req.path);
        state_.store(EngineState::Error, std::memory_order_release);
        startDecodeThread();
        return false;
    }

    DecoderOpenOptions opts;
    opts.subsong = req.subsong;
    opts.startMs = req.startMs;
    opts.endMs = req.endMs;
    opts.archivePath = req.archivePath;
    opts.archiveEntry = req.archiveEntry;

    if (!decoder->open(req.path, opts)) {
        setError("Failed to open track: " + req.path + " (" + decoder->lastError() + ")");
        state_.store(EngineState::Error, std::memory_order_release);
        startDecodeThread();
        return false;
    }

    const auto decFmt = decoder->format();
    OutputConfig cfg;
    {
        std::lock_guard<std::mutex> lock(stateMutex_);
        cfg = outputConfig_;
    }

    outputFormat_.sampleRate = (cfg.sampleRateHz > 0) ? cfg.sampleRateHz : (decFmt.sampleRate > 0 ? decFmt.sampleRate : 48000);
    outputFormat_.channels = (decFmt.channels >= 1 && decFmt.channels <= 2) ? decFmt.channels : 2;
    outputFormat_.format = SampleFormat::Float32;
    outputFormat_.bitDepth = 32;

    durationMs_.store(decoder->durationMs(), std::memory_order_release);
    clock_.setSampleRate(outputFormat_.sampleRate);
    clock_.reset(0);
    pcmRing_.clear();
    analysisBus_.reset();
    endOfStream_.store(false, std::memory_order_release);
    trackFinished_.store(false, std::memory_order_release);
    pendingSeekMs_.store(-1, std::memory_order_release);
    pendingPauseAfterFade_.store(false, std::memory_order_release);
    pendingStopAfterFade_.store(false, std::memory_order_release);
    fadeCurrent_.store(1.0f, std::memory_order_relaxed);
    fadeTarget_.store(1.0f, std::memory_order_relaxed);
    fadeStep_.store(0.0f, std::memory_order_relaxed);

    {
        std::lock_guard<std::mutex> dlock(dspMutex_);
        dspChain_.prepare(outputFormat_);
        equaliser_->prepare(outputFormat_);
        replayGain_->prepare(outputFormat_);
    }
    applyTrackReplayGain(req);

    {
        std::lock_guard<std::mutex> lock(decoderMutex_);
        activeDecoder_ = std::move(decoder);
        activeTrackReq_ = req;
    }

    state_.store(EngineState::Paused, std::memory_order_release);
    startDecodeThread();
    decodeCv_.notify_all();
    return true;
}

bool AudioEngine::preloadNextTrack(const TrackOpenRequest& req) {
    auto decoder = DecoderRegistry::instance().createDecoder(req.path, req.archivePath, req.archiveEntry, req.subsong);
    if (!decoder) return false;

    DecoderOpenOptions opts;
    opts.subsong = req.subsong;
    opts.startMs = req.startMs;
    opts.endMs = req.endMs;
    opts.archivePath = req.archivePath;
    opts.archiveEntry = req.archiveEntry;

    if (!decoder->open(req.path, opts)) {
        return false;
    }

    std::lock_guard<std::mutex> lock(decoderMutex_);
    nextDecoder_ = std::move(decoder);
    nextTrackReq_ = req;
    hasNextDecoder_ = true;
    return true;
}

void AudioEngine::clearPreloadedTrack() {
    std::lock_guard<std::mutex> lock(decoderMutex_);
    nextDecoder_.reset();
    hasNextDecoder_ = false;
}

void AudioEngine::configureFade(float targetGain, int32_t durationMs, bool pauseAfter, bool stopAfter) noexcept {
    pendingPauseAfterFade_.store(pauseAfter, std::memory_order_release);
    pendingStopAfterFade_.store(stopAfter, std::memory_order_release);
    fadeTarget_.store(targetGain, std::memory_order_release);

    const float cur = fadeCurrent_.load(std::memory_order_relaxed);
    if (durationMs <= 0 || outputFormat_.sampleRate <= 0) {
        fadeCurrent_.store(targetGain, std::memory_order_release);
        fadeStep_.store(0.0f, std::memory_order_release);
        return;
    }
    const float frames = static_cast<float>((static_cast<int64_t>(durationMs) * outputFormat_.sampleRate) / 1000LL);
    fadeStep_.store((targetGain - cur) / std::max(1.0f, frames), std::memory_order_release);
}

void AudioEngine::play() {
    {
        std::lock_guard<std::mutex> lock(decoderMutex_);
        if (!activeDecoder_) return;
    }
    FadingConfig fc;
    {
        std::lock_guard<std::mutex> lock(stateMutex_);
        fc = fadingConfig_;
    }

    if (fc.enabled && fc.fadeOnPlayMs > 0 && state_.load() != EngineState::Playing) {
        fadeCurrent_.store(0.0f, std::memory_order_relaxed);
        configureFade(1.0f, fc.fadeOnPlayMs, false, false);
    } else {
        fadeCurrent_.store(1.0f, std::memory_order_relaxed);
        fadeTarget_.store(1.0f, std::memory_order_relaxed);
        fadeStep_.store(0.0f, std::memory_order_relaxed);
    }

    state_.store(EngineState::Playing, std::memory_order_release);
    openAudioStream();
    decodeCv_.notify_all();
}

void AudioEngine::pause() {
    if (state_.load() != EngineState::Playing) return;
    FadingConfig fc;
    OutputConfig oc;
    {
        std::lock_guard<std::mutex> lock(stateMutex_);
        fc = fadingConfig_;
        oc = outputConfig_;
    }
    const int32_t fadeMs = fc.enabled ? std::max(0, oc.fadeOnPauseMs > 0 ? oc.fadeOnPauseMs : fc.fadeOnPauseMs) : 0;
    if (fadeMs > 0) {
        configureFade(0.0f, fadeMs, true, false);
    } else {
        state_.store(EngineState::Paused, std::memory_order_release);
        closeAudioStream();
    }
}

void AudioEngine::stop() {
    pendingPauseAfterFade_.store(false, std::memory_order_release);
    pendingStopAfterFade_.store(false, std::memory_order_release);
    state_.store(EngineState::Stopped, std::memory_order_release);
    closeAudioStream();
    pcmRing_.clear();
    clock_.reset(0);
    analysisBus_.reset();
    endOfStream_.store(false, std::memory_order_release);
    trackFinished_.store(false, std::memory_order_release);
    pendingSeekMs_.store(0, std::memory_order_release);
    decodeCv_.notify_all();
}

bool AudioEngine::seekMs(int64_t positionMs) {
    const int64_t dur = durationMs_.load(std::memory_order_acquire);
    int64_t clamped = std::max<int64_t>(0, positionMs);
    if (dur > 0) clamped = std::min(clamped, dur);

    pendingSeekMs_.store(clamped, std::memory_order_release);
    endOfStream_.store(false, std::memory_order_release);
    trackFinished_.store(false, std::memory_order_release);
    pcmRing_.clear();
    clock_.reset(clamped);
    decodeCv_.notify_all();
    return true;
}

void AudioEngine::setVolume(float volume) {
    volume_.store(std::clamp(volume, 0.0f, 2.0f), std::memory_order_relaxed);
}

void AudioEngine::setOutputConfig(const OutputConfig& config) {
    bool needsReopen = false;
    {
        std::lock_guard<std::mutex> lock(stateMutex_);
        needsReopen = (outputConfig_.backend != config.backend) ||
                      (outputConfig_.sampleRateHz != config.sampleRateHz) ||
                      (outputConfig_.bufferSizeFrames != config.bufferSizeFrames) ||
                      (outputConfig_.exclusiveMode != config.exclusiveMode);
        outputConfig_ = config;
    }

    TrackOpenRequest cur;
    {
        std::lock_guard<std::mutex> lock(decoderMutex_);
        cur = activeTrackReq_;
    }
    applyTrackReplayGain(cur);

    if (needsReopen && state_.load() == EngineState::Playing) {
        closeAudioStream();
        openAudioStream();
    }
}

OutputConfig AudioEngine::outputConfig() const {
    std::lock_guard<std::mutex> lock(stateMutex_);
    return outputConfig_;
}

void AudioEngine::setFadingConfig(const FadingConfig& config) {
    std::lock_guard<std::mutex> lock(stateMutex_);
    fadingConfig_ = config;
}

FadingConfig AudioEngine::fadingConfig() const {
    std::lock_guard<std::mutex> lock(stateMutex_);
    return fadingConfig_;
}

void AudioEngine::setReplayGain(float gainDb, float peak, bool preventClipping) {
    std::lock_guard<std::mutex> dlock(dspMutex_);
    replayGain_->setDirectGain(gainDb, peak, preventClipping);
    replayGain_->setEnabled(true);
}

void AudioEngine::setDspChainJson(const std::string& json) {
    std::lock_guard<std::mutex> lock(dspMutex_);
    dspChain_.loadFromJson(json);
    dspChain_.prepare(outputFormat_);
}

void AudioEngine::setEqualiserJson(const std::string& json) {
    std::lock_guard<std::mutex> lock(dspMutex_);
    equaliser_->loadFromJson(json);
    equaliser_->prepare(outputFormat_);
}

AudioAnalysisSnapshot AudioEngine::getAudioAnalysis() {
    return analysisBus_.snapshot();
}

void AudioEngine::setTrackTransitionCallback(TrackTransitionCallback cb) {
    std::lock_guard<std::mutex> lock(stateMutex_);
    transitionCb_ = std::move(cb);
}

void AudioEngine::setTrackEndedCallback(TrackEndedCallback cb) {
    std::lock_guard<std::mutex> lock(stateMutex_);
    endedCb_ = std::move(cb);
}

void AudioEngine::startDecodeThread() {
    if (decodeRunning_.exchange(true)) return;
    decodeThread_ = std::thread(&AudioEngine::decodeLoop, this);
}

void AudioEngine::stopDecodeThread() {
    if (!decodeRunning_.exchange(false)) return;
    decodeCv_.notify_all();
    if (decodeThread_.joinable()) {
        decodeThread_.join();
    }
}

void AudioEngine::decodeLoop() {
    constexpr size_t kDecodeFrames = 2048;

    while (decodeRunning_.load(std::memory_order_acquire)) {
        // Handle pending seek
        const int64_t seekTarget = pendingSeekMs_.exchange(-1, std::memory_order_acq_rel);
        if (seekTarget >= 0) {
            std::lock_guard<std::mutex> lock(decoderMutex_);
            if (activeDecoder_) {
                activeDecoder_->seekMs(seekTarget);
                pcmRing_.clear();
                clock_.reset(seekTarget);
                endOfStream_.store(false, std::memory_order_release);
                std::lock_guard<std::mutex> dlock(dspMutex_);
                dspChain_.reset();
                equaliser_->reset();
            }
        }

        const auto st = state_.load(std::memory_order_acquire);
        if (st == EngineState::Stopped || endOfStream_.load(std::memory_order_acquire)) {
            std::unique_lock<std::mutex> lk(decoderMutex_);
            decodeCv_.wait_for(lk, std::chrono::milliseconds(15));
            continue;
        }

        const int32_t outCh = std::max(1, outputFormat_.channels);
        const size_t samplesNeeded = kDecodeFrames * static_cast<size_t>(outCh);
        if (pcmRing_.availableWrite() < samplesNeeded) {
            std::unique_lock<std::mutex> lk(decoderMutex_);
            decodeCv_.wait_for(lk, std::chrono::milliseconds(5));
            continue;
        }

        size_t decodedFrames = 0;
        AudioFormat decFmt;
        bool shouldTransition = false;
        TrackOpenRequest transitionedReq;
        bool gapless = true;
        {
            std::lock_guard<std::mutex> slk(stateMutex_);
            gapless = outputConfig_.gaplessEnabled;
        }

        {
            std::lock_guard<std::mutex> lock(decoderMutex_);
            if (!activeDecoder_) {
                std::this_thread::sleep_for(std::chrono::milliseconds(10));
                continue;
            }
            decFmt = activeDecoder_->format();
            const size_t decCh = static_cast<size_t>(std::max(1, decFmt.channels));
            if (decodeScratch_.size() < kDecodeFrames * decCh) {
                decodeScratch_.resize(kDecodeFrames * decCh);
            }
            decodedFrames = activeDecoder_->readFrames(decodeScratch_.data(), kDecodeFrames);

            if (decodedFrames == 0) {
                if (gapless && hasNextDecoder_ && nextDecoder_) {
                    activeDecoder_ = std::move(nextDecoder_);
                    activeTrackReq_ = nextTrackReq_;
                    transitionedReq = activeTrackReq_;
                    hasNextDecoder_ = false;
                    durationMs_.store(activeDecoder_->durationMs(), std::memory_order_release);
                    clock_.reset(0);
                    shouldTransition = true;
                } else {
                    endOfStream_.store(true, std::memory_order_release);
                }
            }
        }

        if (shouldTransition) {
            applyTrackReplayGain(transitionedReq);
            TrackTransitionCallback cb;
            {
                std::lock_guard<std::mutex> slk(stateMutex_);
                cb = transitionCb_;
            }
            if (cb) cb(transitionedReq.path);
            continue;
        }

        if (decodedFrames == 0) continue;

        // Channel adapt to outputFormat_.channels
        std::vector<float> buf;
        const float* procPtr = decodeScratch_.data();
        if (decFmt.channels != outCh) {
            buf.resize(decodedFrames * static_cast<size_t>(outCh));
            for (size_t i = 0; i < decodedFrames; ++i) {
                if (decFmt.channels == 1 && outCh == 2) {
                    const float s = decodeScratch_[i];
                    buf[i * 2] = s;
                    buf[i * 2 + 1] = s;
                } else if (decFmt.channels >= 2 && outCh == 1) {
                    buf[i] = 0.5f * (decodeScratch_[i * decFmt.channels] + decodeScratch_[i * decFmt.channels + 1]);
                } else {
                    buf[i * outCh] = decodeScratch_[i * decFmt.channels];
                    if (outCh >= 2) buf[i * outCh + 1] = decodeScratch_[i * decFmt.channels + (decFmt.channels >= 2 ? 1 : 0)];
                }
            }
            procPtr = buf.data();
        } else {
            buf.assign(procPtr, procPtr + decodedFrames * static_cast<size_t>(outCh));
        }

        // Run DSP chain -> Equaliser -> ReplayGain
        size_t outFrames = decodedFrames;
        {
            std::lock_guard<std::mutex> dlock(dspMutex_);
            AudioFormat chainFmt = outputFormat_;
            chainFmt.sampleRate = decFmt.sampleRate > 0 ? decFmt.sampleRate : outputFormat_.sampleRate;
            std::vector<float> dspOut;
            dspChain_.process(buf.data(), decodedFrames, chainFmt, dspOut);
            if (!dspOut.empty()) {
                buf.swap(dspOut);
                outFrames = buf.size() / static_cast<size_t>(std::max(1, chainFmt.channels));
            }
            if (equaliser_->isEnabled()) {
                equaliser_->processInPlace(buf.data(), outFrames, chainFmt);
            }
            if (replayGain_->isEnabled()) {
                replayGain_->processInPlace(buf.data(), outFrames, chainFmt);
            }
        }

        // Simple linear resample if decoder sample rate differs from outputFormat_.sampleRate
        if (decFmt.sampleRate > 0 && decFmt.sampleRate != outputFormat_.sampleRate && outFrames > 1) {
            const double ratio = static_cast<double>(decFmt.sampleRate) / static_cast<double>(outputFormat_.sampleRate);
            const size_t resampledFrames = static_cast<size_t>(std::max(1.0, std::floor(static_cast<double>(outFrames) / ratio)));
            std::vector<float> rs(resampledFrames * static_cast<size_t>(outCh));
            for (size_t i = 0; i < resampledFrames; ++i) {
                const double srcPos = static_cast<double>(i) * ratio;
                const size_t idx0 = std::min(outFrames - 1, static_cast<size_t>(srcPos));
                const size_t idx1 = std::min(outFrames - 1, idx0 + 1);
                const float frac = static_cast<float>(srcPos - static_cast<double>(idx0));
                for (int32_t c = 0; c < outCh; ++c) {
                    const float s0 = buf[idx0 * outCh + c];
                    const float s1 = buf[idx1 * outCh + c];
                    rs[i * outCh + c] = s0 + (s1 - s0) * frac;
                }
            }
            buf.swap(rs);
            outFrames = resampledFrames;
        }

        // Write processed samples to lock-free ring buffer
        size_t written = 0;
        const size_t totalSamples = outFrames * static_cast<size_t>(outCh);
        while (written < totalSamples && decodeRunning_.load(std::memory_order_acquire) &&
               pendingSeekMs_.load(std::memory_order_acquire) < 0 &&
               state_.load(std::memory_order_acquire) != EngineState::Stopped) {
            written += pcmRing_.write(buf.data() + written, totalSamples - written);
            if (written < totalSamples) {
                std::this_thread::sleep_for(std::chrono::milliseconds(2));
            }
        }
    }
}

void AudioEngine::renderFrames(float* out, size_t numFrames) noexcept {
    if (!out || numFrames == 0) return;

    const int32_t ch = std::max(1, outputFormat_.channels);
    const size_t totalSamples = numFrames * static_cast<size_t>(ch);

    if (state_.load(std::memory_order_acquire) != EngineState::Playing) {
        std::memset(out, 0, totalSamples * sizeof(float));
        return;
    }

    const size_t readSamples = pcmRing_.read(out, totalSamples);
    if (readSamples < totalSamples) {
        std::memset(out + readSamples, 0, (totalSamples - readSamples) * sizeof(float));
    }

    const size_t readFrames = readSamples / static_cast<size_t>(ch);
    const float vol = volume_.load(std::memory_order_relaxed);
    float fade = fadeCurrent_.load(std::memory_order_relaxed);
    const float fadeTarget = fadeTarget_.load(std::memory_order_relaxed);
    const float fadeStep = fadeStep_.load(std::memory_order_relaxed);

    bool reachedFadeTarget = false;
    for (size_t i = 0; i < numFrames; ++i) {
        if (fadeStep != 0.0f) {
            fade += fadeStep;
            if ((fadeStep > 0.0f && fade >= fadeTarget) || (fadeStep < 0.0f && fade <= fadeTarget)) {
                fade = fadeTarget;
                reachedFadeTarget = true;
            }
        }
        const float g = vol * fade;
        for (int32_t c = 0; c < ch; ++c) {
            out[i * ch + c] = softLimit(out[i * ch + c] * g);
        }
    }

    fadeCurrent_.store(fade, std::memory_order_relaxed);
    if (reachedFadeTarget) {
        fadeStep_.store(0.0f, std::memory_order_relaxed);
        if (pendingPauseAfterFade_.exchange(false, std::memory_order_acq_rel)) {
            state_.store(EngineState::Paused, std::memory_order_release);
        } else if (pendingStopAfterFade_.exchange(false, std::memory_order_acq_rel)) {
            state_.store(EngineState::Stopped, std::memory_order_release);
        }
    }

    if (readFrames > 0) {
        clock_.advanceFrames(static_cast<int64_t>(readFrames));
        analysisBus_.pushInterleaved(out, readFrames, ch, outputFormat_.sampleRate);
    }

    if (readFrames == 0 && endOfStream_.load(std::memory_order_acquire) && pcmRing_.isEmpty()) {
        if (!trackFinished_.exchange(true, std::memory_order_acq_rel)) {
            state_.store(EngineState::Stopped, std::memory_order_release);
            TrackEndedCallback cb;
            {
                std::lock_guard<std::mutex> slk(stateMutex_);
                cb = endedCb_;
            }
            if (cb) cb();
        }
    }
}

size_t AudioEngine::pullPcm(float* outBuffer, size_t numFrames) {
    renderFrames(outBuffer, numFrames);
    return numFrames;
}

bool AudioEngine::openAudioStream() {
#if defined(__ANDROID__) && defined(FOONIX_HAS_OBOE)
    closeAudioStream();
    OutputConfig cfg;
    {
        std::lock_guard<std::mutex> lock(stateMutex_);
        cfg = outputConfig_;
    }

    if (cfg.backend == OutputBackend::AudioTrack) {
        // AudioTrack pulls PCM via pullPcm() from Kotlin
        return true;
    }

    oboe::AudioStreamBuilder builder;
    builder.setDirection(oboe::Direction::Output);
    builder.setFormat(oboe::AudioFormat::Float);
    builder.setChannelCount(outputFormat_.channels);
    builder.setSampleRate(outputFormat_.sampleRate);
    builder.setDataCallback(this);
    builder.setErrorCallback(this);

    switch (cfg.backend) {
        case OutputBackend::AAudioLowLatency:
            builder.setAudioApi(oboe::AudioApi::AAudio);
            builder.setPerformanceMode(oboe::PerformanceMode::LowLatency);
            builder.setSharingMode(cfg.exclusiveMode ? oboe::SharingMode::Exclusive : oboe::SharingMode::Shared);
            break;
        case OutputBackend::AAudioBalanced:
            builder.setAudioApi(oboe::AudioApi::AAudio);
            builder.setPerformanceMode(oboe::PerformanceMode::None);
            builder.setSharingMode(oboe::SharingMode::Shared);
            break;
        case OutputBackend::UsbDacHighRes:
            builder.setAudioApi(oboe::AudioApi::AAudio);
            builder.setPerformanceMode(oboe::PerformanceMode::LowLatency);
            builder.setSharingMode(oboe::SharingMode::Exclusive);
            if (cfg.usbDeviceId > 0) builder.setDeviceId(cfg.usbDeviceId);
            if (cfg.sampleRateHz > 0) builder.setSampleRate(cfg.sampleRateHz);
            break;
        case OutputBackend::OpenSLES:
            builder.setAudioApi(oboe::AudioApi::OpenSLES);
            builder.setPerformanceMode(oboe::PerformanceMode::None);
            break;
        default:
            break;
    }

    if (cfg.bufferSizeFrames > 0) {
        builder.setFramesPerDataCallback(cfg.bufferSizeFrames);
    }

    oboe::Result result = builder.openStream(oboeStream_);
    if (result != oboe::Result::OK) {
        FOONIX_LOGE("Oboe openStream failed (%s), retrying with defaults", oboe::convertToText(result));
        oboe::AudioStreamBuilder fallback;
        fallback.setDirection(oboe::Direction::Output)
                ->setFormat(oboe::AudioFormat::Float)
                ->setChannelCount(outputFormat_.channels)
                ->setSampleRate(outputFormat_.sampleRate)
                ->setDataCallback(this)
                ->setErrorCallback(this);
        result = fallback.openStream(oboeStream_);
        if (result != oboe::Result::OK) {
            setError(std::string("Oboe openStream failed: ") + oboe::convertToText(result));
            return false;
        }
    }

    const int32_t actualSr = oboeStream_->getSampleRate();
    if (actualSr > 0 && actualSr != outputFormat_.sampleRate) {
        outputFormat_.sampleRate = actualSr;
        clock_.setSampleRate(actualSr);
    }

    result = oboeStream_->requestStart();
    if (result != oboe::Result::OK) {
        setError(std::string("Oboe requestStart failed: ") + oboe::convertToText(result));
        closeAudioStream();
        return false;
    }
    return true;
#else
    return true;
#endif
}

void AudioEngine::closeAudioStream() {
#if defined(__ANDROID__) && defined(FOONIX_HAS_OBOE)
    if (oboeStream_) {
        oboeStream_->requestStop();
        oboeStream_->close();
        oboeStream_.reset();
    }
#endif
}

#if defined(__ANDROID__) && defined(FOONIX_HAS_OBOE)
oboe::DataCallbackResult AudioEngine::onAudioReady(oboe::AudioStream* stream, void* audioData, int32_t numFrames) {
    (void)stream;
    renderFrames(static_cast<float*>(audioData), static_cast<size_t>(std::max(0, numFrames)));
    if (state_.load(std::memory_order_acquire) == EngineState::Stopped) {
        return oboe::DataCallbackResult::Stop;
    }
    return oboe::DataCallbackResult::Continue;
}

void AudioEngine::onErrorAfterClose(oboe::AudioStream* stream, oboe::Result error) {
    (void)stream;
    FOONIX_LOGE("Oboe error after close: %s", oboe::convertToText(error));
    if (state_.load(std::memory_order_acquire) == EngineState::Playing) {
        openAudioStream();
    }
}
#endif

} // namespace foonix
