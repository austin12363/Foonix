#pragma once

#include <cstdint>
#include <map>
#include <string>
#include <vector>

namespace foonix {

struct TagMetadata {
    std::string title;
    std::vector<std::string> artists;
    std::string albumArtist;
    std::string album;
    std::string trackNumber;
    std::string trackTotal;
    std::string discNumber;
    std::string discTotal;
    std::vector<std::string> genres;
    std::string composer;
    std::string performer;
    std::string comment;
    std::string date;
    int32_t year = 0;
    int64_t durationMs = 0;
    int32_t bitrate = 0;
    int32_t sampleRate = 0;
    int32_t bitDepth = 0;
    int32_t channels = 0;
    std::string codec;
    bool hasRgTrackGain = false;
    float rgTrackGain = 0.0f;
    bool hasRgTrackPeak = false;
    float rgTrackPeak = 1.0f;
    bool hasRgAlbumGain = false;
    float rgAlbumGain = 0.0f;
    bool hasRgAlbumPeak = false;
    float rgAlbumPeak = 1.0f;
    std::map<std::string, std::vector<std::string>> extraTags;
};

class TagLibBridge {
public:
    static bool readTags(const std::string& path, TagMetadata& out);
    static std::string readTagsJson(const std::string& path, int32_t subsong = -1);

    static bool writeTagsJson(const std::string& path, const std::string& tagsJson);
    static bool copyTagsAndArt(const std::string& srcPath, const std::string& dstPath,
                               bool copyTags, bool copyArt);

    static bool writeReplayGain(const std::string& path,
                                float trackGainDb, float trackPeak,
                                bool hasAlbum, float albumGainDb, float albumPeak);

    static std::vector<uint8_t> readEmbeddedArt(const std::string& path, std::string* outMime = nullptr);
    static bool writeEmbeddedArt(const std::string& path, const uint8_t* data, size_t size, const std::string& mimeType);
    static bool removeEmbeddedArt(const std::string& path);
};

} // namespace foonix
