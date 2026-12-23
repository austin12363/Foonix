#pragma once

#include "../core/AudioFormat.h"
#include <cstddef>
#include <cstdint>
#include <string>
#include <vector>

namespace foonix {

struct DecoderOpenOptions {
    int32_t subsong = -1;
    int64_t startMs = 0;
    int64_t endMs = 0;
    std::string archivePath;
    std::string archiveEntry;
};

struct DecoderInfo {
    std::string id;
    std::string displayName;
    std::vector<std::string> extensions;
    int32_t priority = 0; // higher = preferred
    bool available = true;
};

class DecoderInterface {
public:
    virtual ~DecoderInterface() = default;

    [[nodiscard]] virtual std::string id() const = 0;
    virtual bool open(const std::string& path, const DecoderOpenOptions& options = {}) = 0;
    virtual void close() = 0;

    // Reads up to `maxFrames` of interleaved float32 PCM samples into `outBuffer`.
    // Returns number of frames decoded (0 = EOF or error).
    virtual size_t readFrames(float* outBuffer, size_t maxFrames) = 0;

    virtual bool seekMs(int64_t positionMs) = 0;

    [[nodiscard]] virtual AudioFormat format() const = 0;
    [[nodiscard]] virtual int64_t durationMs() const = 0;
    [[nodiscard]] virtual int64_t positionMs() const = 0;
    [[nodiscard]] virtual int32_t bitrateKbps() const { return 0; }
    [[nodiscard]] virtual std::string codecName() const { return id(); }
    [[nodiscard]] virtual bool isSeekable() const { return true; }
    [[nodiscard]] virtual std::string lastError() const { return lastError_; }

protected:
    std::string lastError_;
};

} // namespace foonix
