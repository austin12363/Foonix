#pragma once

#include "EncoderRegistry.h"
#include <atomic>
#include <cstdint>
#include <functional>
#include <map>
#include <memory>
#include <mutex>
#include <string>
#include <thread>
#include <vector>

namespace foonix {

struct ConversionTrackItem {
    std::string trackKey;
    std::string inputPath;
    std::string outputPath;
    int32_t subsong = -1;
    int64_t offsetMs = 0;
    int64_t durationMs = 0;
    bool hasRgGain = false;
    float rgGainDb = 0.0f;
    float rgPeak = 1.0f;
};

struct ConversionJobSpec {
    std::string jobId;
    EncoderProfileSpec profile;
    std::vector<ConversionTrackItem> items;
    bool preserveTags = true;
    bool preserveCoverArt = true;
    bool applyReplayGain = false;
    std::string dspChainJson;
    int32_t targetSampleRateHz = 0;
    int32_t targetBitDepth = 0;
    bool ditherEnabled = false;
    int32_t parallelWorkers = 2;
    bool mergeToSingleFile = false;
    std::string mergedOutputPath;
    std::string cueOutputPath;
    int64_t previewDurationMs = 0;
};

struct ConversionJobProgress {
    std::string jobId;
    std::string trackKey;
    std::string outputPath;
    std::string status = "QUEUED"; // QUEUED, RUNNING, COMPLETED, FAILED, CANCELLED
    float trackProgress = 0.0f;
    float overallProgress = 0.0f;
    int32_t completedTracks = 0;
    int32_t totalTracks = 0;
    float speedFactor = 0.0f;
    std::string error;
};

class AudioConverter {
public:
    static AudioConverter& instance();

    // Parse ConversionJobSpec from JSON (supports both Kotlin NativeConversionPayload and nested profile payload).
    static bool parseJobSpecFromJson(const std::string& jobJson, ConversionJobSpec& outSpec);
    bool startJobFromJson(const std::string& jobJson);
    bool startJob(const ConversionJobSpec& spec);
    void cancelJob(const std::string& jobId);
    [[nodiscard]] ConversionJobProgress getProgress(const std::string& jobId) const;
    [[nodiscard]] std::string getProgressJson(const std::string& jobId) const;

    // Synchronous helper for unit tests / direct C++ callers.
    static bool transcodeSingleTrack(
        const ConversionTrackItem& item,
        const EncoderProfileSpec& profile,
        const ConversionJobSpec& jobSpec,
        std::atomic<bool>& cancelFlag,
        std::function<void(float progress)> onProgress,
        std::string& outError);

private:
    AudioConverter() = default;
    ~AudioConverter();

    struct JobState {
        ConversionJobSpec spec;
        ConversionJobProgress progress;
        std::atomic<bool> cancelled{false};
        std::atomic<int32_t> completed{0};
        std::atomic<int32_t> failed{0};
        std::mutex mutex;
        std::thread coordinatorThread;
    };

    mutable std::mutex jobsMutex_;
    std::map<std::string, std::shared_ptr<JobState>> jobs_;
};

} // namespace foonix
