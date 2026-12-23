#include "TrackVerifier.h"
#include "../decoders/DecoderRegistry.h"
#include "../dsp/JsonUtil.h"

#include <algorithm>
#include <chrono>
#include <cmath>
#include <iomanip>
#include <sstream>
#include <vector>

namespace foonix {

namespace {
uint32_t crc32Update(uint32_t crc, const uint8_t* data, size_t len) {
    static uint32_t table[256];
    static bool init = false;
    if (!init) {
        for (uint32_t i = 0; i < 256; ++i) {
            uint32_t c = i;
            for (int j = 0; j < 8; ++j) c = (c & 1) ? (0xEDB88320U ^ (c >> 1)) : (c >> 1);
            table[i] = c;
        }
        init = true;
    }
    for (size_t i = 0; i < len; ++i) {
        crc = table[(crc ^ data[i]) & 0xFFU] ^ (crc >> 8);
    }
    return crc;
}
} // namespace

VerificationReport TrackVerifier::verify(
    const std::string& path,
    int32_t subsong,
    int64_t offsetMs,
    int64_t durationMs) {
    VerificationReport rep;
    rep.path = path;
    rep.trackKey = (subsong >= 0) ? (path + "#" + std::to_string(subsong)) : path;
    rep.checkedAtMs = std::chrono::duration_cast<std::chrono::milliseconds>(
        std::chrono::system_clock::now().time_since_epoch()).count();

    auto dec = DecoderRegistry::instance().createDecoder(path, "", "", subsong);
    if (!dec) {
        rep.errors.push_back("No decoder available");
        return rep;
    }

    DecoderOpenOptions opts;
    opts.subsong = subsong;
    opts.startMs = offsetMs;
    opts.endMs = (durationMs > 0) ? (offsetMs + durationMs) : 0;
    if (!dec->open(path, opts)) {
        rep.errors.push_back(dec->lastError().empty() ? "Failed to open file" : dec->lastError());
        return rep;
    }

    const auto fmt = dec->format();
    rep.expectedDurationMs = (durationMs > 0) ? durationMs : dec->durationMs();
    const int32_t ch = std::max(1, fmt.channels);
    std::vector<float> buf(4096 * static_cast<size_t>(ch));
    uint32_t crc = 0xFFFFFFFFU;
    size_t nonFiniteCount = 0;

    size_t got = 0;
    while ((got = dec->readFrames(buf.data(), 4096)) > 0) {
        rep.decodedFrames += static_cast<int64_t>(got);
        const size_t n = got * static_cast<size_t>(ch);
        for (size_t i = 0; i < n; ++i) {
            if (!std::isfinite(buf[i])) ++nonFiniteCount;
        }
        crc = crc32Update(crc, reinterpret_cast<const uint8_t*>(buf.data()), n * sizeof(float));
    }

    crc ^= 0xFFFFFFFFU;
    std::ostringstream hex;
    hex << std::uppercase << std::hex << std::setw(8) << std::setfill('0') << crc;
    rep.crc32Hex = hex.str();

    if (fmt.sampleRate > 0) {
        rep.decodedDurationMs = (rep.decodedFrames * 1000LL) / fmt.sampleRate;
    }

    if (rep.decodedFrames == 0) {
        rep.errors.push_back("Decoded zero audio frames");
    }
    if (nonFiniteCount > 0) {
        rep.warnings.push_back("Detected " + std::to_string(nonFiniteCount) + " NaN/Inf samples");
    }
    if (rep.expectedDurationMs > 0 && std::llabs(rep.decodedDurationMs - rep.expectedDurationMs) > 2000) {
        rep.warnings.push_back("Decoded duration differs from header by >2s");
    }
    rep.isValid = rep.errors.empty();
    return rep;
}

std::string TrackVerifier::verifyJson(
    const std::string& path,
    int32_t subsong,
    int64_t offsetMs,
    int64_t durationMs) {
    const auto r = verify(path, subsong, offsetMs, durationMs);
    json::Value::Array warns;
    for (const auto& w : r.warnings) warns.push_back(json::Value(w));
    json::Value::Array errs;
    for (const auto& e : r.errors) errs.push_back(json::Value(e));

    json::Value::Object o;
    o["trackKey"] = json::Value(r.trackKey);
    o["path"] = json::Value(r.path);
    o["isValid"] = json::Value(r.isValid);
    o["decodedFrames"] = json::Value(r.decodedFrames);
    o["expectedDurationMs"] = json::Value(r.expectedDurationMs);
    o["decodedDurationMs"] = json::Value(r.decodedDurationMs);
    o["md5Checksum"] = json::Value(r.crc32Hex); // CRC32 hex digest
    o["warnings"] = json::Value(std::move(warns));
    o["errors"] = json::Value(std::move(errs));
    o["checkedAtMs"] = json::Value(r.checkedAtMs);
    return json::stringify(json::Value(std::move(o)));
}

} // namespace foonix
