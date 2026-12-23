#include "TagLibBridge.h"
#include "../dsp/JsonUtil.h"

#include <algorithm>
#include <cctype>
#include <cstdlib>
#include <iomanip>
#include <sstream>

#if defined(FOONIX_HAS_TAGLIB)
#include <taglib/apetag.h>
#include <taglib/attachedpictureframe.h>
#include <taglib/audioproperties.h>
#include <taglib/fileref.h>
#include <taglib/flacfile.h>
#include <taglib/flacpicture.h>
#include <taglib/id3v2tag.h>
#include <taglib/mp4coverart.h>
#include <taglib/mp4file.h>
#include <taglib/mp4tag.h>
#include <taglib/mpegfile.h>
#include <taglib/oggfile.h>
#include <taglib/opusfile.h>
#include <taglib/tpropertymap.h>
#include <taglib/vorbisfile.h>
#include <taglib/wavpackfile.h>
#include <taglib/xiphcomment.h>
#endif

namespace foonix {

namespace {
std::string toUpper(std::string s) {
    for (char& c : s) c = static_cast<char>(std::toupper(static_cast<unsigned char>(c)));
    return s;
}

float parseDb(const std::string& s, bool& ok) {
    char* end = nullptr;
    const float v = static_cast<float>(std::strtod(s.c_str(), &end));
    ok = (end != s.c_str());
    return v;
}

std::string formatDb(float db) {
    std::ostringstream oss;
    oss << std::fixed << std::setprecision(2) << db << " dB";
    return oss.str();
}

std::string formatPeak(float peak) {
    std::ostringstream oss;
    oss << std::fixed << std::setprecision(6) << peak;
    return oss.str();
}

#if defined(FOONIX_HAS_TAGLIB)
std::vector<std::string> slToVec(const TagLib::StringList& list) {
    std::vector<std::string> out;
    out.reserve(list.size());
    for (const auto& s : list) {
        if (!s.isEmpty()) out.push_back(s.to8Bit(true));
    }
    return out;
}

std::string firstOrEmpty(const TagLib::PropertyMap& props, const char* key) {
    const auto it = props.find(key);
    if (it == props.end() || it->second.isEmpty()) return "";
    return it->second.front().to8Bit(true);
}

std::string detectCodecFromPath(const std::string& path) {
    const auto dot = path.find_last_of('.');
    if (dot == std::string::npos) return "";
    return toUpper(path.substr(dot + 1));
}
#endif
} // namespace

bool TagLibBridge::readTags(const std::string& path, TagMetadata& out) {
#if defined(FOONIX_HAS_TAGLIB)
    TagLib::FileRef f(path.c_str(), true, TagLib::AudioProperties::Average);
    if (f.isNull() || !f.file()) return false;

    const TagLib::PropertyMap props = f.file()->properties();
    if (const auto* tag = f.tag()) {
        out.title = tag->title().to8Bit(true);
        if (!tag->artist().isEmpty()) out.artists.push_back(tag->artist().to8Bit(true));
        out.album = tag->album().to8Bit(true);
        out.comment = tag->comment().to8Bit(true);
        if (!tag->genre().isEmpty()) out.genres.push_back(tag->genre().to8Bit(true));
        if (tag->year() > 0) {
            out.year = static_cast<int32_t>(tag->year());
            out.date = std::to_string(tag->year());
        }
        if (tag->track() > 0) out.trackNumber = std::to_string(tag->track());
    }

    if (auto it = props.find("ARTIST"); it != props.end() && !it->second.isEmpty()) {
        out.artists = slToVec(it->second);
    }
    if (auto it = props.find("GENRE"); it != props.end() && !it->second.isEmpty()) {
        out.genres = slToVec(it->second);
    }
    if (auto v = firstOrEmpty(props, "ALBUMARTIST"); !v.empty()) out.albumArtist = v;
    if (auto v = firstOrEmpty(props, "COMPOSER"); !v.empty()) out.composer = v;
    if (auto v = firstOrEmpty(props, "PERFORMER"); !v.empty()) out.performer = v;
    if (auto v = firstOrEmpty(props, "DATE"); !v.empty()) {
        out.date = v;
        if (out.year == 0 && v.size() >= 4) out.year = static_cast<int32_t>(std::strtol(v.c_str(), nullptr, 10));
    }
    if (auto v = firstOrEmpty(props, "TRACKNUMBER"); !v.empty()) {
        const auto slash = v.find('/');
        if (slash != std::string::npos) {
            out.trackNumber = v.substr(0, slash);
            out.trackTotal = v.substr(slash + 1);
        } else {
            out.trackNumber = v;
        }
    }
    if (auto v = firstOrEmpty(props, "TRACKTOTAL"); !v.empty()) out.trackTotal = v;
    if (auto v = firstOrEmpty(props, "DISCNUMBER"); !v.empty()) {
        const auto slash = v.find('/');
        if (slash != std::string::npos) {
            out.discNumber = v.substr(0, slash);
            out.discTotal = v.substr(slash + 1);
        } else {
            out.discNumber = v;
        }
    }
    if (auto v = firstOrEmpty(props, "DISCTOTAL"); !v.empty()) out.discTotal = v;

    if (auto v = firstOrEmpty(props, "REPLAYGAIN_TRACK_GAIN"); !v.empty()) {
        out.rgTrackGain = parseDb(v, out.hasRgTrackGain);
    }
    if (auto v = firstOrEmpty(props, "REPLAYGAIN_TRACK_PEAK"); !v.empty()) {
        out.rgTrackPeak = parseDb(v, out.hasRgTrackPeak);
    }
    if (auto v = firstOrEmpty(props, "REPLAYGAIN_ALBUM_GAIN"); !v.empty()) {
        out.rgAlbumGain = parseDb(v, out.hasRgAlbumGain);
    }
    if (auto v = firstOrEmpty(props, "REPLAYGAIN_ALBUM_PEAK"); !v.empty()) {
        out.rgAlbumPeak = parseDb(v, out.hasRgAlbumPeak);
    }

    for (const auto& [k, vals] : props) {
        const std::string key = toUpper(k.to8Bit(true));
        if (key == "TITLE" || key == "ARTIST" || key == "ALBUM" || key == "ALBUMARTIST" ||
            key == "GENRE" || key == "COMPOSER" || key == "PERFORMER" || key == "COMMENT" ||
            key == "DATE" || key == "TRACKNUMBER" || key == "TRACKTOTAL" ||
            key == "DISCNUMBER" || key == "DISCTOTAL") {
            continue;
        }
        out.extraTags[key] = slToVec(vals);
    }

    if (const auto* ap = f.audioProperties()) {
        out.durationMs = static_cast<int64_t>(ap->lengthInMilliseconds());
        out.bitrate = ap->bitrate();
        out.sampleRate = ap->sampleRate();
        out.channels = ap->channels();
    }
    out.codec = detectCodecFromPath(path);
    return true;
#else
    (void)path;
    (void)out;
    return false;
#endif
}

std::string TagLibBridge::readTagsJson(const std::string& path, int32_t subsong) {
    TagMetadata m;
    if (!readTags(path, m)) return "{}";

    json::Value::Object o;
    o["path"] = json::Value(path);
    o["subsong"] = json::Value(subsong);
    o["title"] = json::Value(m.title);
    o["albumArtist"] = json::Value(m.albumArtist);
    o["album"] = json::Value(m.album);
    o["trackNumber"] = json::Value(m.trackNumber);
    o["trackTotal"] = json::Value(m.trackTotal);
    o["discNumber"] = json::Value(m.discNumber);
    o["discTotal"] = json::Value(m.discTotal);
    o["composer"] = json::Value(m.composer);
    o["performer"] = json::Value(m.performer);
    o["comment"] = json::Value(m.comment);
    o["date"] = json::Value(m.date);
    o["year"] = json::Value(m.year);
    o["durationMs"] = json::Value(m.durationMs);
    o["bitrate"] = json::Value(m.bitrate);
    o["sampleRate"] = json::Value(m.sampleRate);
    o["bitDepth"] = json::Value(m.bitDepth);
    o["channels"] = json::Value(m.channels);
    o["codec"] = json::Value(m.codec);

    json::Value::Array artists;
    for (const auto& a : m.artists) artists.push_back(json::Value(a));
    o["artists"] = json::Value(std::move(artists));

    json::Value::Array genres;
    for (const auto& g : m.genres) genres.push_back(json::Value(g));
    o["genres"] = json::Value(std::move(genres));

    if (m.hasRgTrackGain) o["replayGainTrackGain"] = json::Value(static_cast<double>(m.rgTrackGain));
    if (m.hasRgTrackPeak) o["replayGainTrackPeak"] = json::Value(static_cast<double>(m.rgTrackPeak));
    if (m.hasRgAlbumGain) o["replayGainAlbumGain"] = json::Value(static_cast<double>(m.rgAlbumGain));
    if (m.hasRgAlbumPeak) o["replayGainAlbumPeak"] = json::Value(static_cast<double>(m.rgAlbumPeak));

    json::Value::Object extras;
    for (const auto& [k, vals] : m.extraTags) {
        json::Value::Array va;
        for (const auto& v : vals) va.push_back(json::Value(v));
        extras[k] = json::Value(std::move(va));
    }
    o["extraTags"] = json::Value(std::move(extras));
    return json::stringify(json::Value(std::move(o)));
}

bool TagLibBridge::writeTagsJson(const std::string& path, const std::string& tagsJson) {
#if defined(FOONIX_HAS_TAGLIB)
    json::Value root;
    if (!json::parse(tagsJson, root) || !root.isObject()) return false;

    TagLib::FileRef f(path.c_str(), false);
    if (f.isNull() || !f.file()) return false;

    TagLib::PropertyMap props = f.file()->properties();
    auto setSingle = [&](const char* propKey, const char* jsonKey) {
        const auto* v = root.find(jsonKey);
        if (!v) return;
        const std::string s = v->asString();
        if (s.empty()) props.erase(propKey);
        else props.replace(propKey, TagLib::StringList(TagLib::String(s, TagLib::String::UTF8)));
    };
    auto setList = [&](const char* propKey, const char* jsonKey) {
        const auto* v = root.find(jsonKey);
        if (!v) return;
        if (v->isArray()) {
            TagLib::StringList sl;
            for (const auto& item : v->asArray()) {
                const std::string s = item.asString();
                if (!s.empty()) sl.append(TagLib::String(s, TagLib::String::UTF8));
            }
            if (sl.isEmpty()) props.erase(propKey);
            else props.replace(propKey, sl);
        } else if (v->isString()) {
            const std::string s = v->asString();
            if (s.empty()) props.erase(propKey);
            else props.replace(propKey, TagLib::StringList(TagLib::String(s, TagLib::String::UTF8)));
        }
    };

    setSingle("TITLE", "title");
    setList("ARTIST", "artists");
    if (root.find("artist")) setSingle("ARTIST", "artist");
    setSingle("ALBUMARTIST", "albumArtist");
    setSingle("ALBUM", "album");
    setSingle("TRACKNUMBER", "trackNumber");
    setSingle("TRACKTOTAL", "trackTotal");
    setSingle("DISCNUMBER", "discNumber");
    setSingle("DISCTOTAL", "discTotal");
    setList("GENRE", "genres");
    if (root.find("genre")) setSingle("GENRE", "genre");
    setSingle("COMPOSER", "composer");
    setSingle("PERFORMER", "performer");
    setSingle("COMMENT", "comment");
    setSingle("DATE", "date");

    if (const auto* extras = root.find("extraTags"); extras && extras->isObject()) {
        for (const auto& [k, v] : extras->asObject()) {
            const TagLib::String tk(k, TagLib::String::UTF8);
            if (v.isArray()) {
                TagLib::StringList sl;
                for (const auto& item : v.asArray()) {
                    sl.append(TagLib::String(item.asString(), TagLib::String::UTF8));
                }
                if (sl.isEmpty()) props.erase(tk);
                else props.replace(tk, sl);
            } else if (v.isString()) {
                const std::string s = v.asString();
                if (s.empty()) props.erase(tk);
                else props.replace(tk, TagLib::StringList(TagLib::String(s, TagLib::String::UTF8)));
            }
        }
    }

    f.file()->setProperties(props);
    return f.save();
#else
    (void)path;
    (void)tagsJson;
    return false;
#endif
}

bool TagLibBridge::writeReplayGain(const std::string& path,
                                   float trackGainDb, float trackPeak,
                                   bool hasAlbum, float albumGainDb, float albumPeak) {
#if defined(FOONIX_HAS_TAGLIB)
    TagLib::FileRef f(path.c_str(), false);
    if (f.isNull() || !f.file()) return false;
    TagLib::PropertyMap props = f.file()->properties();
    props.replace("REPLAYGAIN_TRACK_GAIN", TagLib::StringList(TagLib::String(formatDb(trackGainDb), TagLib::String::UTF8)));
    props.replace("REPLAYGAIN_TRACK_PEAK", TagLib::StringList(TagLib::String(formatPeak(trackPeak), TagLib::String::UTF8)));
    if (hasAlbum) {
        props.replace("REPLAYGAIN_ALBUM_GAIN", TagLib::StringList(TagLib::String(formatDb(albumGainDb), TagLib::String::UTF8)));
        props.replace("REPLAYGAIN_ALBUM_PEAK", TagLib::StringList(TagLib::String(formatPeak(albumPeak), TagLib::String::UTF8)));
    }
    f.file()->setProperties(props);
    return f.save();
#else
    (void)path; (void)trackGainDb; (void)trackPeak; (void)hasAlbum; (void)albumGainDb; (void)albumPeak;
    return false;
#endif
}

bool TagLibBridge::copyTagsAndArt(const std::string& srcPath, const std::string& dstPath,
                                  bool copyTags, bool copyArt) {
#if defined(FOONIX_HAS_TAGLIB)
    bool ok = true;
    if (copyTags) {
        TagLib::FileRef src(srcPath.c_str(), false);
        TagLib::FileRef dst(dstPath.c_str(), false);
        if (!src.isNull() && src.file() && !dst.isNull() && dst.file()) {
            dst.file()->setProperties(src.file()->properties());
            ok = dst.save();
        }
    }
    if (copyArt) {
        std::string mime;
        const auto art = readEmbeddedArt(srcPath, &mime);
        if (!art.empty()) {
            writeEmbeddedArt(dstPath, art.data(), art.size(), mime.empty() ? "image/jpeg" : mime);
        }
    }
    return ok;
#else
    (void)srcPath; (void)dstPath; (void)copyTags; (void)copyArt;
    return false;
#endif
}

std::vector<uint8_t> TagLibBridge::readEmbeddedArt(const std::string& path, std::string* outMime) {
    std::vector<uint8_t> bytes;
#if defined(FOONIX_HAS_TAGLIB)
    TagLib::FileRef f(path.c_str(), false);
    if (f.isNull() || !f.file()) return bytes;

    if (auto* flac = dynamic_cast<TagLib::FLAC::File*>(f.file())) {
        const auto pics = flac->pictureList();
        if (!pics.isEmpty()) {
            const auto* p = pics.front();
            if (outMime) *outMime = p->mimeType().to8Bit(true);
            const auto& d = p->data();
            bytes.assign(reinterpret_cast<const uint8_t*>(d.data()), reinterpret_cast<const uint8_t*>(d.data()) + d.size());
            return bytes;
        }
    }
    if (auto* mpeg = dynamic_cast<TagLib::MPEG::File*>(f.file())) {
        if (auto* id3 = mpeg->ID3v2Tag()) {
            const auto frames = id3->frameListMap()["APIC"];
            if (!frames.isEmpty()) {
                if (auto* pic = dynamic_cast<TagLib::ID3v2::AttachedPictureFrame*>(frames.front())) {
                    if (outMime) *outMime = pic->mimeType().to8Bit(true);
                    const auto& d = pic->picture();
                    bytes.assign(reinterpret_cast<const uint8_t*>(d.data()), reinterpret_cast<const uint8_t*>(d.data()) + d.size());
                    return bytes;
                }
            }
        }
    }
    if (auto* mp4 = dynamic_cast<TagLib::MP4::File*>(f.file())) {
        if (auto* tag = mp4->tag()) {
            const auto covr = tag->item("covr");
            if (covr.isValid()) {
                const auto list = covr.toCoverArtList();
                if (!list.isEmpty()) {
                    const auto& art = list.front();
                    if (outMime) {
                        *outMime = (art.format() == TagLib::MP4::CoverArt::PNG) ? "image/png" : "image/jpeg";
                    }
                    const auto& d = art.data();
                    bytes.assign(reinterpret_cast<const uint8_t*>(d.data()), reinterpret_cast<const uint8_t*>(d.data()) + d.size());
                    return bytes;
                }
            }
        }
    }
    if (auto* vorbis = dynamic_cast<TagLib::Ogg::Vorbis::File*>(f.file())) {
        if (auto* xc = vorbis->tag()) {
            const auto pics = xc->pictureList();
            if (!pics.isEmpty()) {
                const auto* p = pics.front();
                if (outMime) *outMime = p->mimeType().to8Bit(true);
                const auto& d = p->data();
                bytes.assign(reinterpret_cast<const uint8_t*>(d.data()), reinterpret_cast<const uint8_t*>(d.data()) + d.size());
                return bytes;
            }
        }
    }
    if (auto* opus = dynamic_cast<TagLib::Ogg::Opus::File*>(f.file())) {
        if (auto* xc = opus->tag()) {
            const auto pics = xc->pictureList();
            if (!pics.isEmpty()) {
                const auto* p = pics.front();
                if (outMime) *outMime = p->mimeType().to8Bit(true);
                const auto& d = p->data();
                bytes.assign(reinterpret_cast<const uint8_t*>(d.data()), reinterpret_cast<const uint8_t*>(d.data()) + d.size());
                return bytes;
            }
        }
    }
#else
    (void)path;
    (void)outMime;
#endif
    return bytes;
}

bool TagLibBridge::writeEmbeddedArt(const std::string& path, const uint8_t* data, size_t size, const std::string& mimeType) {
#if defined(FOONIX_HAS_TAGLIB)
    if (!data || size == 0) return false;
    TagLib::ByteVector bv(reinterpret_cast<const char*>(data), static_cast<unsigned int>(size));
    const TagLib::String mime(mimeType.empty() ? "image/jpeg" : mimeType, TagLib::String::UTF8);

    TagLib::FileRef f(path.c_str(), false);
    if (f.isNull() || !f.file()) return false;

    if (auto* flac = dynamic_cast<TagLib::FLAC::File*>(f.file())) {
        flac->removePictures();
        auto* pic = new TagLib::FLAC::Picture();
        pic->setType(TagLib::FLAC::Picture::FrontCover);
        pic->setMimeType(mime);
        pic->setData(bv);
        flac->addPicture(pic);
        return flac->save();
    }
    if (auto* mpeg = dynamic_cast<TagLib::MPEG::File*>(f.file())) {
        auto* id3 = mpeg->ID3v2Tag(true);
        id3->removeFrames("APIC");
        auto* frame = new TagLib::ID3v2::AttachedPictureFrame();
        frame->setType(TagLib::ID3v2::AttachedPictureFrame::FrontCover);
        frame->setMimeType(mime);
        frame->setPicture(bv);
        id3->addFrame(frame);
        return mpeg->save();
    }
    if (auto* mp4 = dynamic_cast<TagLib::MP4::File*>(f.file())) {
        auto* tag = mp4->tag();
        const auto fmt = (mimeType.find("png") != std::string::npos)
                             ? TagLib::MP4::CoverArt::PNG
                             : TagLib::MP4::CoverArt::JPEG;
        TagLib::MP4::CoverArtList list;
        list.append(TagLib::MP4::CoverArt(fmt, bv));
        tag->setItem("covr", list);
        return mp4->save();
    }
    if (auto* vorbis = dynamic_cast<TagLib::Ogg::Vorbis::File*>(f.file())) {
        auto* xc = vorbis->tag();
        xc->removeAllPictures();
        auto* pic = new TagLib::FLAC::Picture();
        pic->setType(TagLib::FLAC::Picture::FrontCover);
        pic->setMimeType(mime);
        pic->setData(bv);
        xc->addPicture(pic);
        return vorbis->save();
    }
    if (auto* opus = dynamic_cast<TagLib::Ogg::Opus::File*>(f.file())) {
        auto* xc = opus->tag();
        xc->removeAllPictures();
        auto* pic = new TagLib::FLAC::Picture();
        pic->setType(TagLib::FLAC::Picture::FrontCover);
        pic->setMimeType(mime);
        pic->setData(bv);
        xc->addPicture(pic);
        return opus->save();
    }
    return false;
#else
    (void)path; (void)data; (void)size; (void)mimeType;
    return false;
#endif
}

bool TagLibBridge::removeEmbeddedArt(const std::string& path) {
#if defined(FOONIX_HAS_TAGLIB)
    TagLib::FileRef f(path.c_str(), false);
    if (f.isNull() || !f.file()) return false;
    if (auto* flac = dynamic_cast<TagLib::FLAC::File*>(f.file())) {
        flac->removePictures();
        return flac->save();
    }
    if (auto* mpeg = dynamic_cast<TagLib::MPEG::File*>(f.file())) {
        if (auto* id3 = mpeg->ID3v2Tag()) {
            id3->removeFrames("APIC");
            return mpeg->save();
        }
    }
    if (auto* mp4 = dynamic_cast<TagLib::MP4::File*>(f.file())) {
        mp4->tag()->removeItem("covr");
        return mp4->save();
    }
    if (auto* vorbis = dynamic_cast<TagLib::Ogg::Vorbis::File*>(f.file())) {
        vorbis->tag()->removeAllPictures();
        return vorbis->save();
    }
    if (auto* opus = dynamic_cast<TagLib::Ogg::Opus::File*>(f.file())) {
        opus->tag()->removeAllPictures();
        return opus->save();
    }
    return false;
#else
    (void)path;
    return false;
#endif
}

} // namespace foonix
