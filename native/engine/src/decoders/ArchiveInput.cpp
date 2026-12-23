#include "ArchiveInput.h"
#include "DecoderRegistry.h"
#include "../dsp/JsonUtil.h"

#include <cstdio>
#include <filesystem>
#include <fstream>
#include <functional>

#if defined(FOONIX_HAS_LIBARCHIVE)
#include <archive.h>
#include <archive_entry.h>
#endif

namespace foonix {

bool ArchiveInput::isArchiveExtension(const std::string& ext) {
    return ext == "zip" || ext == "7z" || ext == "rar" || ext == "tar" ||
           ext == "gz" || ext == "bz2" || ext == "xz" || ext == "cbz";
}

std::vector<ArchiveEntryInfo> ArchiveInput::listEntries(const std::string& archivePath) {
    std::vector<ArchiveEntryInfo> result;
#if defined(FOONIX_HAS_LIBARCHIVE)
    struct archive* a = archive_read_new();
    archive_read_support_filter_all(a);
    archive_read_support_format_all(a);
    if (archive_read_open_filename(a, archivePath.c_str(), 16384) != ARCHIVE_OK) {
        archive_read_free(a);
        return result;
    }
    struct archive_entry* entry = nullptr;
    while (archive_read_next_header(a, &entry) == ARCHIVE_OK) {
        const char* name = archive_entry_pathname(entry);
        if (name) {
            ArchiveEntryInfo info;
            info.path = name;
            info.size = archive_entry_size(entry);
            info.isDirectory = (archive_entry_filetype(entry) == AE_IFDIR);
            result.push_back(std::move(info));
        }
        archive_read_data_skip(a);
    }
    archive_read_free(a);
#else
    (void)archivePath;
#endif
    return result;
}

std::string ArchiveInput::listEntriesJson(const std::string& archivePath) {
    const auto entries = listEntries(archivePath);
    json::Value::Array arr;
    for (const auto& e : entries) {
        json::Value::Object o;
        o["path"] = json::Value(e.path);
        o["size"] = json::Value(e.size);
        o["isDirectory"] = json::Value(e.isDirectory);
        arr.push_back(json::Value(std::move(o)));
    }
    return json::stringify(json::Value(std::move(arr)));
}

bool ArchiveInput::extractEntryToFile(const std::string& archivePath, const std::string& entryPath, const std::string& destPath) {
#if defined(FOONIX_HAS_LIBARCHIVE)
    struct archive* a = archive_read_new();
    archive_read_support_filter_all(a);
    archive_read_support_format_all(a);
    if (archive_read_open_filename(a, archivePath.c_str(), 16384) != ARCHIVE_OK) {
        archive_read_free(a);
        return false;
    }
    bool found = false;
    struct archive_entry* entry = nullptr;
    while (archive_read_next_header(a, &entry) == ARCHIVE_OK) {
        const char* name = archive_entry_pathname(entry);
        if (name && entryPath == name) {
            std::ofstream out(destPath, std::ios::binary | std::ios::trunc);
            if (!out.is_open()) {
                archive_read_free(a);
                return false;
            }
            char buf[16384];
            la_ssize_t len = 0;
            while ((len = archive_read_data(a, buf, sizeof(buf))) > 0) {
                out.write(buf, static_cast<std::streamsize>(len));
            }
            found = (len >= 0);
            break;
        }
        archive_read_data_skip(a);
    }
    archive_read_free(a);
    return found;
#else
    (void)archivePath;
    (void)entryPath;
    (void)destPath;
    return false;
#endif
}

ArchiveDecoder::~ArchiveDecoder() {
    close();
}

bool ArchiveDecoder::open(const std::string& path, const DecoderOpenOptions& options) {
    close();
    const std::string archPath = !options.archivePath.empty() ? options.archivePath : path;
    std::string entry = options.archiveEntry;

    if (entry.empty()) {
        // Pick first audio-looking entry inside archive
        const auto entries = ArchiveInput::listEntries(archPath);
        for (const auto& e : entries) {
            if (e.isDirectory) continue;
            const std::string ext = DecoderRegistry::extractExtension(e.path);
            if (ext == "flac" || ext == "mp3" || ext == "ogg" || ext == "opus" || ext == "wav" || ext == "m4a" || ext == "wv") {
                entry = e.path;
                break;
            }
        }
    }
    if (entry.empty()) {
        lastError_ = "No audio entry found in archive";
        return false;
    }

    const std::string ext = DecoderRegistry::extractExtension(entry);
    const auto hash = std::hash<std::string>{}(archPath + "::" + entry);
    std::filesystem::path tmpDir = std::filesystem::temp_directory_path() / "foonix_archive";
    std::error_code ec;
    std::filesystem::create_directories(tmpDir, ec);
    tempExtractedPath_ = (tmpDir / ("entry_" + std::to_string(hash) + "." + (ext.empty() ? "bin" : ext))).string();

    if (!ArchiveInput::extractEntryToFile(archPath, entry, tempExtractedPath_)) {
        lastError_ = "Failed to extract archive entry";
        tempExtractedPath_.clear();
        return false;
    }

    inner_ = DecoderRegistry::instance().createDecoder(tempExtractedPath_, "", "", -1);
    if (!inner_ || !inner_->open(tempExtractedPath_, {})) {
        lastError_ = inner_ ? inner_->lastError() : "No decoder for extracted archive entry";
        close();
        return false;
    }
    return true;
}

void ArchiveDecoder::close() {
    inner_.reset();
    if (!tempExtractedPath_.empty()) {
        std::error_code ec;
        std::filesystem::remove(tempExtractedPath_, ec);
        tempExtractedPath_.clear();
    }
}

size_t ArchiveDecoder::readFrames(float* outBuffer, size_t maxFrames) {
    return inner_ ? inner_->readFrames(outBuffer, maxFrames) : 0;
}

bool ArchiveDecoder::seekMs(int64_t positionMs) {
    return inner_ ? inner_->seekMs(positionMs) : false;
}

AudioFormat ArchiveDecoder::format() const {
    return inner_ ? inner_->format() : AudioFormat{};
}

int64_t ArchiveDecoder::durationMs() const {
    return inner_ ? inner_->durationMs() : 0;
}

int64_t ArchiveDecoder::positionMs() const {
    return inner_ ? inner_->positionMs() : 0;
}

std::string ArchiveDecoder::codecName() const {
    return inner_ ? inner_->codecName() : "Archive";
}

} // namespace foonix
