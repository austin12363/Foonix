#include "OpenMptDecoder.h"
#include <algorithm>
#include <cmath>
#include <fstream>
#include <vector>

#if defined(FOONIX_HAS_OPENMPT)
#include <libopenmpt/libopenmpt.h>
#endif

namespace foonix {

OpenMptDecoder::~OpenMptDecoder() {
    close();
}

bool OpenMptDecoder::open(const std::string& path, const DecoderOpenOptions& options) {
    (void)options;
    close();
#if defined(FOONIX_HAS_OPENMPT)
    std::ifstream ifs(path, std::ios::binary | std::ios::ate);
    if (!ifs.is_open()) {
        lastError_ = "Cannot open module file";
        return false;
    }
    const auto sz = ifs.tellg();
    if (sz <= 0) {
        lastError_ = "Empty module file";
        return false;
    }
    std::vector<char> data(static_cast<size_t>(sz));
    ifs.seekg(0, std::ios::beg);
    ifs.read(data.data(), sz);

    openmpt_module* mod = openmpt_module_create_from_memory2(
        data.data(), data.size(), nullptr, nullptr, nullptr, nullptr, nullptr, nullptr, nullptr);
    if (!mod) {
        lastError_ = "libopenmpt failed to load module";
        return false;
    }
    mod_ = mod;
    format_ = {48000, 2, 32, SampleFormat::Float32};
    const double dur = openmpt_module_get_duration_seconds(mod);
    durationMs_ = (dur > 0.0 && std::isfinite(dur)) ? static_cast<int64_t>(dur * 1000.0) : 0;
    positionMs_ = 0;
    return true;
#else
    (void)path;
    lastError_ = "libopenmpt not compiled";
    return false;
#endif
}

void OpenMptDecoder::close() {
#if defined(FOONIX_HAS_OPENMPT)
    if (mod_) {
        openmpt_module_destroy(static_cast<openmpt_module*>(mod_));
        mod_ = nullptr;
    }
#endif
}

size_t OpenMptDecoder::readFrames(float* outBuffer, size_t maxFrames) {
#if defined(FOONIX_HAS_OPENMPT)
    if (!mod_ || !outBuffer || maxFrames == 0) return 0;
    auto* mod = static_cast<openmpt_module*>(mod_);
    const size_t got = openmpt_module_read_interleaved_float_stereo(
        mod, format_.sampleRate, maxFrames, outBuffer);
    const double pos = openmpt_module_get_position_seconds(mod);
    if (pos >= 0.0 && std::isfinite(pos)) {
        positionMs_ = static_cast<int64_t>(pos * 1000.0);
    }
    return got;
#else
    (void)outBuffer;
    (void)maxFrames;
    return 0;
#endif
}

bool OpenMptDecoder::seekMs(int64_t positionMs) {
#if defined(FOONIX_HAS_OPENMPT)
    if (!mod_) return false;
    const double sec = static_cast<double>(std::max<int64_t>(0, positionMs)) / 1000.0;
    openmpt_module_set_position_seconds(static_cast<openmpt_module*>(mod_), sec);
    positionMs_ = std::max<int64_t>(0, positionMs);
    return true;
#else
    (void)positionMs;
    return false;
#endif
}

} // namespace foonix
