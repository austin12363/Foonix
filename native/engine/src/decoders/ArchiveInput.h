#pragma once

#include "DecoderInterface.h"
#include <memory>
#include <string>
#include <vector>

namespace foonix {

struct ArchiveEntryInfo {
    std::string path;
    int64_t size = 0;
    bool isDirectory = false;
};

class ArchiveInput {
public:
    static std::vector<ArchiveEntryInfo> listEntries(const std::string& archivePath);
    static std::string listEntriesJson(const std::string& archivePath);
    static bool extractEntryToFile(const std::string& archivePath, const std::string& entryPath, const std::string& destPath);
    static bool isArchiveExtension(const std::string& ext);
};

// Virtual decoder wrapping libarchive extraction to a temp cache file + delegating to native decoder.
class ArchiveDecoder : public DecoderInterface {
public:
    ArchiveDecoder() = default;
    ~ArchiveDecoder() override;

    [[nodiscard]] std::string id() const override { return "libarchive"; }
    bool open(const std::string& path, const DecoderOpenOptions& options = {}) override;
    void close() override;
    size_t readFrames(float* outBuffer, size_t maxFrames) override;
    bool seekMs(int64_t positionMs) override;

    [[nodiscard]] AudioFormat format() const override;
    [[nodiscard]] int64_t durationMs() const override;
    [[nodiscard]] int64_t positionMs() const override;
    [[nodiscard]] std::string codecName() const override;

private:
    std::unique_ptr<DecoderInterface> inner_;
    std::string tempExtractedPath_;
};

} // namespace foonix
