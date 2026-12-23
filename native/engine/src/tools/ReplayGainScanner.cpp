#include "ReplayGainScanner.h"
#include "TagLibBridge.h"
#include "../core/AudioFormat.h"
#include "../decoders/DecoderRegistry.h"
#include "../dsp/JsonUtil.h"

#include <algorithm>
#include <cmath>
#include <vector>

#if defined(FOONIX_HAS_EBUR128)
#include <ebur128.h>
#endif

namespace foonix {

std::vector<ReplayGainScanResult> ReplayGainScanner::scanFiles(
    const std::vector<std::string>& paths,
    bool computeAlbum,
    bool writeTags) {
    std::vector<ReplayGainScanResult> results;
    results.reserve(paths.size());

#if defined(FOONIX_HAS_EBUR128)
    std::vector<ebur128_state*> albumStates;
    std::vector<float> buf(4096 * 2);

    for (const auto& path : paths) {
        ReplayGainScanResult res;
        res.trackKey = path;

        auto dec = DecoderRegistry::instance().createDecoder(path);
        if (!dec || !dec->open(path)) {
            res.error = dec ? dec->lastError() : "No decoder available";
            results.push_back(std::move(res));
            continue;
        }

        const auto fmt = dec->format();
        const unsigned ch = static_cast<unsigned>(std::max(1, fmt.channels));
        const unsigned sr = static_cast<unsigned>(std::max(8000, fmt.sampleRate));
        ebur128_state* st = ebur128_init(ch, sr, EBUR128_MODE_I | EBUR128_MODE_TRUE_PEAK | EBUR128_MODE_SAMPLE_PEAK);
        if (!st) {
            res.error = "ebur128_init failed";
            results.push_back(std::move(res));
            continue;
        }

        if (buf.size() < 4096 * ch) buf.resize(4096 * ch);
        size_t frames = 0;
        while ((frames = dec->readFrames(buf.data(), 4096)) > 0) {
            ebur128_add_frames_float(st, buf.data(), frames);
        }

        double loudness = -18.0;
        if (ebur128_loudness_global(st, &loudness) == EBUR128_SUCCESS && std::isfinite(loudness)) {
            res.loudnessLufs = static_cast<float>(loudness);
            res.trackGainDb = static_cast<float>(kReferenceLufs - loudness);
        }

        double maxPeak = 0.0;
        for (unsigned c = 0; c < ch; ++c) {
            double p = 0.0;
            if (ebur128_true_peak(st, c, &p) == EBUR128_SUCCESS) {
                maxPeak = std::max(maxPeak, p);
            }
        }
        res.trackPeak = static_cast<float>(maxPeak);
        res.truePeakDb = linearToDb(static_cast<float>(maxPeak), -60.0f);

        results.push_back(res);
        if (computeAlbum) {
            albumStates.push_back(st);
        } else {
            ebur128_destroy(&st);
        }
    }

    if (computeAlbum && !albumStates.empty()) {
        double albumLoudness = -18.0;
        float albumGainDb = 0.0f;
        if (ebur128_loudness_global_multiple(albumStates.data(), albumStates.size(), &albumLoudness) == EBUR128_SUCCESS &&
            std::isfinite(albumLoudness)) {
            albumGainDb = static_cast<float>(kReferenceLufs - albumLoudness);
        }
        float albumPeak = 0.0f;
        for (const auto& r : results) {
            if (r.error.empty()) albumPeak = std::max(albumPeak, r.trackPeak);
        }
        for (auto& r : results) {
            if (r.error.empty()) {
                r.hasAlbum = true;
                r.albumGainDb = albumGainDb;
                r.albumPeak = albumPeak;
            }
        }
        for (auto* st : albumStates) {
            ebur128_destroy(&st);
        }
    }

    if (writeTags) {
        for (auto& r : results) {
            if (r.error.empty()) {
                r.writtenToTag = TagLibBridge::writeReplayGain(
                    r.trackKey, r.trackGainDb, r.trackPeak,
                    r.hasAlbum, r.albumGainDb, r.albumPeak);
            }
        }
    }
#else
    for (const auto& path : paths) {
        ReplayGainScanResult res;
        res.trackKey = path;
        res.error = "libebur128 not compiled";
        results.push_back(std::move(res));
    }
#endif

    return results;
}

std::string ReplayGainScanner::scanFilesJson(
    const std::vector<std::string>& paths,
    bool computeAlbum,
    bool writeTags) {
    const auto results = scanFiles(paths, computeAlbum, writeTags);
    json::Value::Array arr;
    for (const auto& r : results) {
        json::Value::Object o;
        o["trackKey"] = json::Value(r.trackKey);
        o["trackGainDb"] = json::Value(static_cast<double>(r.trackGainDb));
        o["trackPeak"] = json::Value(static_cast<double>(r.trackPeak));
        if (r.hasAlbum) {
            o["albumGainDb"] = json::Value(static_cast<double>(r.albumGainDb));
            o["albumPeak"] = json::Value(static_cast<double>(r.albumPeak));
        }
        o["loudnessLufs"] = json::Value(static_cast<double>(r.loudnessLufs));
        o["truePeakDb"] = json::Value(static_cast<double>(r.truePeakDb));
        o["writtenToTag"] = json::Value(r.writtenToTag);
        if (!r.error.empty()) o["error"] = json::Value(r.error);
        arr.push_back(json::Value(std::move(o)));
    }
    return json::stringify(json::Value(std::move(arr)));
}

} // namespace foonix
