#pragma once

#include <string>
#include <vector>

namespace foonix {

struct ReplayGainScanResult {
    std::string trackKey;
    float trackGainDb = 0.0f;
    float trackPeak = 0.0f;
    bool hasAlbum = false;
    float albumGainDb = 0.0f;
    float albumPeak = 0.0f;
    float loudnessLufs = -18.0f;
    float truePeakDb = -60.0f;
    bool writtenToTag = false;
    std::string error;
};

class ReplayGainScanner {
public:
    static constexpr double kReferenceLufs = -18.0; // ReplayGain 2.0 standard (-18 LUFS)

    static std::vector<ReplayGainScanResult> scanFiles(
        const std::vector<std::string>& paths,
        bool computeAlbum,
        bool writeTags);

    static std::string scanFilesJson(
        const std::vector<std::string>& paths,
        bool computeAlbum,
        bool writeTags);
};

} // namespace foonix
