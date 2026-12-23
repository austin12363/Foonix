#include "WaveBarGenerator.h"
#include "../decoders/DecoderRegistry.h"

#include <algorithm>
#include <cmath>

namespace foonix {

std::vector<float> WaveBarGenerator::generate(
    const std::string& path,
    int32_t subsong,
    int64_t offsetMs,
    int64_t durationMs,
    int32_t bucketCount) {
    if (bucketCount <= 0) return {};

    auto dec = DecoderRegistry::instance().createDecoder(path, "", "", subsong);
    if (!dec) return {};

    DecoderOpenOptions opts;
    opts.subsong = subsong;
    opts.startMs = offsetMs;
    opts.endMs = (durationMs > 0) ? (offsetMs + durationMs) : 0;
    if (!dec->open(path, opts)) return {};

    const auto fmt = dec->format();
    const int32_t ch = std::max(1, fmt.channels);
    const int64_t durMs = (durationMs > 0) ? durationMs : dec->durationMs();
    const int64_t estimatedFrames = (fmt.sampleRate > 0 && durMs > 0)
                                        ? (durMs * fmt.sampleRate) / 1000LL
                                        : static_cast<int64_t>(bucketCount) * 1024LL;
    const double framesPerBucket = std::max(1.0, static_cast<double>(estimatedFrames) / static_cast<double>(bucketCount));

    std::vector<float> result(static_cast<size_t>(bucketCount) * 3, 0.0f);
    std::vector<float> minVals(static_cast<size_t>(bucketCount), 1.0f);
    std::vector<float> maxVals(static_cast<size_t>(bucketCount), -1.0f);
    std::vector<double> rmsSums(static_cast<size_t>(bucketCount), 0.0);
    std::vector<int64_t> counts(static_cast<size_t>(bucketCount), 0);

    std::vector<float> buf(4096 * static_cast<size_t>(ch));
    int64_t totalFrames = 0;
    size_t got = 0;
    while ((got = dec->readFrames(buf.data(), 4096)) > 0) {
        for (size_t i = 0; i < got; ++i) {
            const size_t bucket = std::min(static_cast<size_t>(bucketCount - 1),
                                           static_cast<size_t>(static_cast<double>(totalFrames) / framesPerBucket));
            float mono = 0.0f;
            for (int32_t c = 0; c < ch; ++c) mono += buf[i * ch + c];
            mono /= static_cast<float>(ch);
            minVals[bucket] = std::min(minVals[bucket], mono);
            maxVals[bucket] = std::max(maxVals[bucket], mono);
            rmsSums[bucket] += static_cast<double>(mono) * static_cast<double>(mono);
            counts[bucket] += 1;
            ++totalFrames;
        }
    }

    for (int32_t b = 0; b < bucketCount; ++b) {
        const size_t idx = static_cast<size_t>(b);
        if (counts[idx] > 0) {
            result[idx * 3 + 0] = std::clamp(minVals[idx], -1.0f, 1.0f);
            result[idx * 3 + 1] = std::clamp(maxVals[idx], -1.0f, 1.0f);
            result[idx * 3 + 2] = std::clamp(static_cast<float>(std::sqrt(rmsSums[idx] / static_cast<double>(counts[idx]))), 0.0f, 1.0f);
        }
    }
    return result;
}

} // namespace foonix
