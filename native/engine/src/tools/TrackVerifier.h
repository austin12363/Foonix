#pragma once

#include <cstdint>
#include <string>
#include <vector>

namespace foonix {

struct VerificationReport {
    std::string trackKey;
    std::string path;
    bool isValid = false;
    int64_t decodedFrames = 0;
    int64_t expectedDurationMs = 0;
    int64_t decodedDurationMs = 0;
    std::string crc32Hex;
    std::vector<std::string> warnings;
    std::vector<std::string> errors;
    int64_t checkedAtMs = 0;
};

class TrackVerifier {
public:
    static VerificationReport verify(
        const std::string& path,
        int32_t subsong = -1,
        int64_t offsetMs = 0,
        int64_t durationMs = 0);

    static std::string verifyJson(
        const std::string& path,
        int32_t subsong = -1,
        int64_t offsetMs = 0,
        int64_t durationMs = 0);
};

} // namespace foonix
