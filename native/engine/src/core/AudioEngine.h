#pragma once

#include "AudioAnalysisBus.h"
#include "AudioClock.h"
#include "AudioFormat.h"
#include "RingBuffer.h"
#include "../decoders/DecoderInterface.h"
#include "../dsp/DspChain.h"
#include "../dsp/EqualiserDsp.h"
#include "../dsp/ReplayGainDsp.h"

#include <atomic>
#include <condition_variable>
#include <cstdint>
#include <functional>
#include <memory>
#include <mutex>
#include <string>
#include <thread>
#include <vector>

#if defined(__ANDROID__) && defined(FOONIX_HAS_OBOE)
#include <oboe/Oboe.h>
#endif

namespace foonix {

enum class EngineState : int32_t {
    Stopped = 0,
    Playing = 1,
    Paused = 2,
    Buffering = 3,
    Error = 4,
};

struct TrackOpenRequest {
    std::string path;
    int32_t subsong = -1;
    int64_t startMs = 0;
    int64_t endMs = 0;
    std::string archivePath;
    std::string archiveEntry;
    float rgTrackGainDb = 0.0f;
    float rgTrackPeak = 1.0f;
    float rgAlbumGainDb = 0.0f;
    float rgAlbumPeak = 1.0f;
    bool hasTrackRg = false;
    bool hasAlbumRg = false;
};

class AudioEngine
#if defined(__ANDROID__) && defined(FOONIX_HAS_OBOE)
    : public oboe::AudioStreamDataCallback,
      public oboe::AudioStreamErrorCallback
#endif
{
public:
    using TrackTransitionCallback = std::function<void(const std::string& nextPath)>;
    using TrackEndedCallback = std::function<void()>;

    AudioEngine();
    ~AudioEngine();

    AudioEngine(const AudioEngine&) = delete;
    AudioEngine& operator=(const AudioEngine&) = delete;

    bool init();
    void shutdown();

    bool openTrack(const TrackOpenRequest& req);
    bool preloadNextTrack(const TrackOpenRequest& req);
    void clearPreloadedTrack();

    void play();
    void pause();
    void stop();
    bool seekMs(int64_t positionMs);

    void setVolume(float volume);
    [[nodiscard]] float volume() const noexcept { return volume_.load(std::memory_order_relaxed); }

    void setOutputConfig(const OutputConfig& config);
    [[nodiscard]] OutputConfig outputConfig() const;

    void setFadingConfig(const FadingConfig& config);
    [[nodiscard]] FadingConfig fadingConfig() const;

    void setReplayGain(float gainDb, float peak, bool preventClipping);

    void setDspChainJson(const std::string& json);
    void setEqualiserJson(const std::string& json);

    [[nodiscard]] int64_t positionMs() const noexcept { return clock_.positionMs(); }
    [[nodiscard]] int64_t durationMs() const noexcept { return durationMs_.load(std::memory_order_acquire); }
    [[nodiscard]] EngineState state() const noexcept { return state_.load(std::memory_order_acquire); }
    [[nodiscard]] int32_t sampleRate() const noexcept { return outputFormat_.sampleRate; }
    [[nodiscard]] int32_t channels() const noexcept { return outputFormat_.channels; }

    AudioAnalysisSnapshot getAudioAnalysis();

    // Pull-PCM interface for Android AudioTrack fallback (and unit tests).
    // Writes interleaved float32 samples into `outBuffer`. Returns frames rendered.
    size_t pullPcm(float* outBuffer, size_t numFrames);

    void setTrackTransitionCallback(TrackTransitionCallback cb);
    void setTrackEndedCallback(TrackEndedCallback cb);

    [[nodiscard]] std::string lastError() const;

#if defined(__ANDROID__) && defined(FOONIX_HAS_OBOE)
    oboe::DataCallbackResult onAudioReady(oboe::AudioStream* stream, void* audioData, int32_t numFrames) override;
    void onErrorAfterClose(oboe::AudioStream* stream, oboe::Result error) override;
#endif

private:
    bool openAudioStream();
    void closeAudioStream();
    void startDecodeThread();
    void stopDecodeThread();
    void decodeLoop();
    void applyTrackReplayGain(const TrackOpenRequest& req);
    void renderFrames(float* out, size_t numFrames) noexcept;
    void setError(const std::string& msg);
    void configureFade(float targetGain, int32_t durationMs, bool pauseAfter, bool stopAfter) noexcept;

    std::atomic<EngineState> state_{EngineState::Stopped};
    std::atomic<bool> initialized_{false};
    std::atomic<bool> decodeRunning_{false};
    std::atomic<bool> decodeResetRequested_{false};
    std::atomic<bool> endOfStream_{false};
    std::atomic<bool> trackFinished_{false};
    std::atomic<float> volume_{1.0f};
    std::atomic<int64_t> durationMs_{0};
    std::atomic<int64_t> pendingSeekMs_{-1};

    // Smooth fade state (audio-thread owned except atomically triggered targets)
    std::atomic<float> fadeCurrent_{1.0f};
    std::atomic<float> fadeTarget_{1.0f};
    std::atomic<float> fadeStep_{0.0f};
    std::atomic<bool> pendingPauseAfterFade_{false};
    std::atomic<bool> pendingStopAfterFade_{false};

    mutable std::mutex stateMutex_;
    OutputConfig outputConfig_;
    FadingConfig fadingConfig_;
    AudioFormat outputFormat_{48000, 2, 32, SampleFormat::Float32};
    std::string lastError_;

    std::unique_ptr<DecoderInterface> activeDecoder_;
    std::unique_ptr<DecoderInterface> nextDecoder_;
    TrackOpenRequest activeTrackReq_;
    TrackOpenRequest nextTrackReq_;
    bool hasNextDecoder_ = false;
    std::mutex decoderMutex_;
    std::condition_variable decodeCv_;
    std::thread decodeThread_;

    // Lock-free PCM ring buffer (~1.5s stereo float @ 48kHz = 144000 floats -> 262144 power of 2)
    static constexpr size_t kRingCapacitySamples = 262144;
    RingBuffer<float> pcmRing_{kRingCapacitySamples};
    std::vector<float> decodeScratch_;
    std::vector<float> renderScratch_;
    std::vector<float> crossfadeTail_;
    size_t crossfadeTailPos_ = 0;

    AudioClock clock_;
    AudioAnalysisBus analysisBus_;

    std::mutex dspMutex_;
    DspChain dspChain_;
    std::shared_ptr<EqualiserDsp> equaliser_;
    std::shared_ptr<ReplayGainDsp> replayGain_;

    TrackTransitionCallback transitionCb_;
    TrackEndedCallback endedCb_;

#if defined(__ANDROID__) && defined(FOONIX_HAS_OBOE)
    std::shared_ptr<oboe::AudioStream> oboeStream_;
#endif
};

} // namespace foonix
