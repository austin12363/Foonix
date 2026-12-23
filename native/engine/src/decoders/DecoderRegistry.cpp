#include "DecoderRegistry.h"
#include "ArchiveInput.h"
#include "CueSubtrackDecoder.h"
#include "FfmpegDecoder.h"
#include "FlacDecoder.h"
#include "GmeDecoder.h"
#include "Mpg123Decoder.h"
#include "OpenMptDecoder.h"
#include "OpusDecoder.h"
#include "RawAudioDecoder.h"
#include "SndfileDecoder.h"
#include "VorbisDecoder.h"
#include "../dsp/JsonUtil.h"

#include <algorithm>
#include <cctype>

namespace foonix {

DecoderRegistry& DecoderRegistry::instance() {
    static DecoderRegistry reg;
    return reg;
}

DecoderRegistry::DecoderRegistry() {
    // Dedicated native decoders (higher priority than FFmpeg fallback)
    registerDecoder(
        {"flac", "FLAC (libFLAC)", {"flac", "fla"}, 100, true},
        [] { return std::make_unique<FlacDecoder>(); });

    registerDecoder(
        {"opus", "Opus (libopus)", {"opus"}, 100, true},
        [] { return std::make_unique<OpusDecoder>(); });

    registerDecoder(
        {"vorbis", "Ogg Vorbis (libvorbis)", {"ogg", "oga"}, 95, true},
        [] { return std::make_unique<VorbisDecoder>(); });

    registerDecoder(
        {"mpg123", "MPEG Audio (libmpg123)", {"mp3", "mp2", "mp1", "mpa"}, 95, true},
        [] { return std::make_unique<Mpg123Decoder>(); });

    registerDecoder(
        {"sndfile", "PCM / AIFF / WAV (libsndfile)", {"wav", "wave", "aiff", "aif", "aifc", "au", "snd", "caf", "rf64", "w64"}, 90, true},
        [] { return std::make_unique<SndfileDecoder>(); });

    registerDecoder(
        {"openmpt", "Tracker Modules (libopenmpt)",
         {"mod", "s3m", "xm", "it", "mptm", "stm", "nst", "m15", "stk", "wow", "ult", "669", "mtm", "med", "far", "mdl", "ams", "dsm", "amf", "okt", "dmf", "ptm", "psm", "mt2", "dbm", "digi", "imf", "j2b", "gdm", "umx", "plm", "mo3", "oxm"},
         100, true},
        [] { return std::make_unique<OpenMptDecoder>(); });

    registerDecoder(
        {"gme", "Game Music Emu (libgme)",
         {"ay", "gbs", "gym", "hes", "kss", "nsf", "nsfe", "sap", "spc", "vgm", "vgz"},
         100, true},
        [] { return std::make_unique<GmeDecoder>(); });

    registerDecoder(
        {"rawaudio", "Raw PCM Audio", {"pcm", "raw"}, 85, true},
        [] { return std::make_unique<RawAudioDecoder>(); });

    registerDecoder(
        {"libarchive", "Archive Reader (libarchive)", {"zip", "7z", "rar", "tar", "gz", "bz2", "xz", "cbz"}, 100, true},
        [] { return std::make_unique<ArchiveDecoder>(); });

    registerDecoder(
        {"cdda", "CUE Subtrack / Virtual CDDA", {"cue", "cda"}, 110, true},
        [] { return std::make_unique<CueSubtrackDecoder>(); });

    registerDecoder(
        {"ffmpeg", "FFmpeg 7.1 (Universal)",
         {"m4a", "aac", "alac", "mp4", "mka", "mkv", "webm", "wma", "asf", "wv", "ape", "tak", "tta", "mpc", "mpp", "dsf", "dff", "ac3", "eac3", "dts", "amr", "flac", "ogg", "opus", "mp3", "wav", "aiff"},
         50, true},
        [] { return std::make_unique<FfmpegDecoder>(); });
}

void DecoderRegistry::registerDecoder(DecoderInfo info, Factory factory) {
    entries_.push_back({std::move(info), std::move(factory)});
    std::sort(entries_.begin(), entries_.end(), [](const Entry& a, const Entry& b) {
        return a.info.priority > b.info.priority;
    });
}

std::vector<DecoderInfo> DecoderRegistry::listDecoders() const {
    std::vector<DecoderInfo> out;
    out.reserve(entries_.size());
    for (const auto& e : entries_) out.push_back(e.info);
    return out;
}

std::string DecoderRegistry::listDecodersJson() const {
    json::Value::Array arr;
    for (const auto& e : entries_) {
        json::Value::Array exts;
        for (const auto& x : e.info.extensions) exts.push_back(json::Value(x));
        json::Value::Object obj;
        obj["id"] = json::Value(e.info.id);
        obj["displayName"] = json::Value(e.info.displayName);
        obj["priority"] = json::Value(e.info.priority);
        obj["available"] = json::Value(e.info.available);
        obj["extensions"] = json::Value(std::move(exts));
        arr.push_back(json::Value(std::move(obj)));
    }
    return json::stringify(json::Value(std::move(arr)));
}

std::string DecoderRegistry::extractExtension(const std::string& path) {
    const auto slash = path.find_last_of("/\\");
    const auto dot = path.find_last_of('.');
    if (dot == std::string::npos || (slash != std::string::npos && dot < slash)) return "";
    std::string ext = path.substr(dot + 1);
    for (char& c : ext) c = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));
    return ext;
}

std::unique_ptr<DecoderInterface> DecoderRegistry::createById(const std::string& id) const {
    for (const auto& e : entries_) {
        if (e.info.id == id && e.factory) {
            return e.factory();
        }
    }
    return nullptr;
}

std::unique_ptr<DecoderInterface> DecoderRegistry::createDecoder(
    const std::string& path,
    const std::string& archivePath,
    const std::string& archiveEntry,
    int32_t subsong) const {
    if (!archivePath.empty() && !archiveEntry.empty()) {
        return std::make_unique<ArchiveDecoder>();
    }
    if (subsong >= 0) {
        return std::make_unique<CueSubtrackDecoder>();
    }
    const std::string ext = extractExtension(path);
    if (!ext.empty()) {
        for (const auto& e : entries_) {
            if (!e.info.available || !e.factory) continue;
            if (e.info.id == "cdda" || e.info.id == "libarchive") {
                if (ext == "cue" || ext == "cda" || ext == "zip" || ext == "7z" || ext == "rar" || ext == "tar") {
                    return e.factory();
                }
                continue;
            }
            for (const auto& cand : e.info.extensions) {
                if (cand == ext) {
                    return e.factory();
                }
            }
        }
    }
    // Universal fallback to FFmpeg
    return createById("ffmpeg");
}

} // namespace foonix
