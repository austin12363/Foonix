#include "DspChain.h"
#include "ChannelMixDsp.h"
#include "EqualiserDsp.h"
#include "JsonUtil.h"
#include "ReplayGainDsp.h"
#include "SkipSilenceDsp.h"
#include "SoundTouchDsp.h"
#include "SoxResamplerDsp.h"

#include <algorithm>
#include <cctype>

namespace foonix {

namespace {
std::string toLower(std::string s) {
    for (char& c : s) c = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));
    return s;
}
}

std::shared_ptr<DspNode> DspChain::createNode(const DspNodeConfig& cfg) {
    const std::string t = toLower(cfg.type);
    std::shared_ptr<DspNode> node;

    std::map<std::string, std::string> effectiveParams = cfg.params;

    if (t == "equaliser" || t == "equalizer" || t == "eq") {
        node = std::make_shared<EqualiserDsp>();
    } else if (t == "soxresampler" || t == "sox_resampler" || t == "resampler" || t == "soxr") {
        node = std::make_shared<SoxResamplerDsp>();
    } else if (t == "soundtouch" || t == "tempo" || t == "pitch") {
        node = std::make_shared<SoundTouchDsp>();
    } else if (t == "skipsilence" || t == "skip_silence") {
        node = std::make_shared<SkipSilenceDsp>();
    } else if (t == "downmix_mono" || t == "downmixtomono") {
        node = std::make_shared<ChannelMixDsp>();
        effectiveParams.try_emplace("mode", "downmix_mono");
    } else if (t == "downmix_stereo" || t == "downmixtostereo" || t == "crossfeed") {
        node = std::make_shared<ChannelMixDsp>();
        effectiveParams.try_emplace("mode", "downmix_stereo");
    } else if (t == "mono_to_stereo" || t == "monotostereo") {
        node = std::make_shared<ChannelMixDsp>();
        effectiveParams.try_emplace("mode", "mono_to_stereo");
    } else if (t == "reverse_stereo" || t == "reversestereo") {
        node = std::make_shared<ChannelMixDsp>();
        effectiveParams.try_emplace("mode", "reverse_stereo");
    } else if (t == "channelmix" || t == "channel_mix" || t == "downmix") {
        node = std::make_shared<ChannelMixDsp>();
    } else if (t == "limiter") {
        node = std::make_shared<ReplayGainDsp>();
        effectiveParams.try_emplace("preventClipping", "true");
        effectiveParams.try_emplace("gainDb", "0.0");
    } else if (t == "replaygain" || t == "replay_gain" || t == "rg") {
        node = std::make_shared<ReplayGainDsp>();
    } else {
        return nullptr;
    }

    node->setEnabled(cfg.enabled);
    node->configure(effectiveParams);
    return node;
}

bool DspChain::loadFromJson(const std::string& jsonStr) {
    json::Value root;
    if (!json::parse(jsonStr, root) || !root.isObject()) return false;

    id_ = root.getString("id", "default");
    name_ = root.getString("name", "Default");
    enabled_ = root.getBool("enabled", true);
    updatedAtMs_ = root.getInt64("updatedAtMs", 0);

    nodeConfigs_.clear();
    nodes_.clear();

    if (const auto* nodesVal = root.find("nodes"); nodesVal && nodesVal->isArray()) {
        for (const auto& item : nodesVal->asArray()) {
            if (!item.isObject()) continue;
            DspNodeConfig cfg;
            cfg.id = item.getString("id");
            cfg.type = item.getString("type");
            cfg.displayName = item.getString("displayName", cfg.type);
            cfg.enabled = item.getBool("enabled", true);
            if (const auto* p = item.find("params"); p && p->isObject()) {
                for (const auto& [k, v] : p->asObject()) {
                    if (v.isString()) cfg.params[k] = v.asString();
                    else cfg.params[k] = json::stringify(v);
                }
            }
            nodeConfigs_.push_back(cfg);
            if (auto node = createNode(cfg)) {
                nodes_.push_back(std::move(node));
            }
        }
    }
    return true;
}

std::string DspChain::toJson() const {
    json::Value::Array arr;
    for (const auto& cfg : nodeConfigs_) {
        json::Value::Object po;
        for (const auto& [k, v] : cfg.params) {
            po[k] = json::Value(v);
        }
        json::Value::Object no;
        no["id"] = json::Value(cfg.id);
        no["type"] = json::Value(cfg.type);
        no["displayName"] = json::Value(cfg.displayName);
        no["enabled"] = json::Value(cfg.enabled);
        no["params"] = json::Value(std::move(po));
        arr.push_back(json::Value(std::move(no)));
    }
    json::Value::Object root;
    root["id"] = json::Value(id_);
    root["name"] = json::Value(name_);
    root["enabled"] = json::Value(enabled_);
    root["nodes"] = json::Value(std::move(arr));
    root["updatedAtMs"] = json::Value(updatedAtMs_);
    return json::stringify(json::Value(std::move(root)));
}

void DspChain::addNode(std::shared_ptr<DspNode> node) {
    if (!node) return;
    DspNodeConfig cfg;
    cfg.id = node->id();
    cfg.type = node->type();
    cfg.displayName = node->displayName();
    cfg.enabled = node->isEnabled();
    nodeConfigs_.push_back(std::move(cfg));
    nodes_.push_back(std::move(node));
}

void DspChain::clear() {
    nodeConfigs_.clear();
    nodes_.clear();
}

void DspChain::prepare(const AudioFormat& format) {
    for (auto& node : nodes_) {
        if (node) node->prepare(format);
    }
}

void DspChain::reset() {
    for (auto& node : nodes_) {
        if (node) node->reset();
    }
}

void DspChain::process(const float* in, size_t frames, AudioFormat& format, std::vector<float>& out) {
    const int32_t ch = std::max(1, format.channels);
    out.assign(in, in + frames * static_cast<size_t>(ch));
    if (!enabled_ || nodes_.empty() || frames == 0) return;

    std::vector<float> tmp;
    for (auto& node : nodes_) {
        if (!node || !node->isEnabled()) continue;
        const size_t curFrames = out.size() / static_cast<size_t>(std::max(1, format.channels));
        if (curFrames == 0) break;
        node->process(out.data(), curFrames, format, tmp);
        out.swap(tmp);
    }
}

} // namespace foonix
