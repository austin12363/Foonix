#pragma once

#include <cstdint>
#include <string>
#include <vector>

namespace foonix {

class WaveBarGenerator {
public:
    // Generates `bucketCount * 3` floats interleaved as [min, max, rms] per bucket.
    static std::vector<float> generate(
        const std::string& path,
        int32_t subsong,
        int64_t offsetMs,
        int64_t durationMs,
        int32_t bucketCount);
};

} // namespace foonix
