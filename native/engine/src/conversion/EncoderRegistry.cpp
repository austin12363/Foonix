#include "EncoderRegistry.h"
#include <algorithm>
#include <cctype>

namespace foonix {

namespace {
std::string lower(std::string s) {
    for (char& c : s) c = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));
    return s;
}
}

EncoderRegistry& EncoderRegistry::instance() {
    static EncoderRegistry reg;
    return reg;
}

EncoderRegistry::EncoderRegistry() {
    builtIns_ = {
        {"flac", "FLAC", "flac", "flac", "flac", true, 0, 5.0f, 0, 16, 0, false, ""},
        {"wav", "WAV (PCM)", "pcm_s16le", "wav", "wav", true, 0, 0.0f, 0, 16, 0, false, ""},
        {"alac", "ALAC (M4A)", "alac", "ipod", "m4a", true, 0, 0.0f, 0, 16, 0, false, ""},
        {"wavpack", "WavPack", "wavpack", "wv", "wv", true, 0, 0.0f, 0, 16, 0, false, ""},
        {"mp3", "MP3 (LAME)", "libmp3lame", "mp3", "mp3", false, 320, 2.0f, 0, 0, 0, true, ""},
        {"aac", "AAC (M4A)", "aac", "ipod", "m4a", false, 256, 0.0f, 0, 0, 0, false, ""},
        {"vorbis", "Ogg Vorbis", "libvorbis", "ogg", "ogg", false, 192, 6.0f, 0, 0, 0, true, ""},
        {"opus", "Opus", "libopus", "opus", "opus", false, 128, 0.0f, 48000, 0, 0, true, ""},
    };
}

std::vector<EncoderProfileSpec> EncoderRegistry::builtInProfiles() const {
    return builtIns_;
}

std::string EncoderRegistry::resolveFfmpegCodec(const EncoderProfileSpec& spec) const {
    const std::string c = lower(spec.codec);
    if (c == "flac") return "flac";
    if (c == "wav" || c == "pcm") {
        if (spec.bitDepth == 24) return "pcm_s24le";
        if (spec.bitDepth == 32) return "pcm_f32le";
        return "pcm_s16le";
    }
    if (c == "alac") return "alac";
    if (c == "wavpack" || c == "wv") return "wavpack";
    if (c == "mp3" || c == "lame" || c == "libmp3lame") return "libmp3lame";
    if (c == "aac") return "aac";
    if (c == "vorbis" || c == "ogg" || c == "libvorbis") return "libvorbis";
    if (c == "opus" || c == "libopus") return "libopus";
    return spec.codec.empty() ? "flac" : spec.codec;
}

std::string EncoderRegistry::resolveFfmpegMuxer(const EncoderProfileSpec& spec) const {
    const std::string ext = lower(spec.extension);
    const std::string cont = lower(spec.container);
    if (ext == "m4a" || ext == "mp4" || cont == "m4a" || cont == "ipod" || cont == "mp4") return "ipod";
    if (ext == "flac" || cont == "flac") return "flac";
    if (ext == "wav" || cont == "wav") return "wav";
    if (ext == "wv" || cont == "wv" || cont == "wavpack") return "wv";
    if (ext == "mp3" || cont == "mp3") return "mp3";
    if (ext == "opus" || cont == "opus") return "opus";
    if (ext == "ogg" || ext == "oga" || cont == "ogg") return "ogg";
    return "";
}

} // namespace foonix
