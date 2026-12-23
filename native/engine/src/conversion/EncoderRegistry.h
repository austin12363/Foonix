#pragma once

#include <cstdint>
#include <string>
#include <vector>

namespace foonix {

struct EncoderProfileSpec {
    std::string id;
    std::string name;
    std::string codec;      // flac, pcm_s16le/wav, alac, wavpack, libmp3lame, aac, libvorbis, libopus, or custom
    std::string container;  // flac, wav, ipod/m4a, wv, mp3, ogg, opus
    std::string extension;  // flac, wav, m4a, wv, mp3, ogg, opus
    bool isLossless = false;
    int32_t bitrateKbps = 0;
    float qualityLevel = 0.0f;
    int32_t sampleRateHz = 0;
    int32_t bitDepth = 0;
    int32_t channels = 0;
    bool vbr = true;
    std::string extraArgs;
};

class EncoderRegistry {
public:
    static EncoderRegistry& instance();

    [[nodiscard]] std::vector<EncoderProfileSpec> builtInProfiles() const;
    [[nodiscard]] std::string resolveFfmpegCodec(const EncoderProfileSpec& spec) const;
    [[nodiscard]] std::string resolveFfmpegMuxer(const EncoderProfileSpec& spec) const;

private:
    EncoderRegistry();
    std::vector<EncoderProfileSpec> builtIns_;
};

} // namespace foonix
