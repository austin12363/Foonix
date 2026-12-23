#pragma once

#include "DspNode.h"
#include <memory>
#include <string>
#include <vector>

namespace foonix {

struct DspChainConfig {
    std::string id = "default";
    std::string name = "Default";
    bool enabled = true;
    std::vector<DspNodeConfig> nodes;
    int64_t updatedAtMs = 0;
};

class DspChain {
public:
    DspChain() = default;

    void setEnabled(bool enabled) { enabled_ = enabled; }
    [[nodiscard]] bool isEnabled() const noexcept { return enabled_; }

    bool loadFromJson(const std::string& json);
    [[nodiscard]] std::string toJson() const;

    void addNode(std::shared_ptr<DspNode> node);
    void clear();
    [[nodiscard]] size_t nodeCount() const noexcept { return nodes_.size(); }

    void prepare(const AudioFormat& format);
    void reset();

    // Runs all enabled nodes sequentially; output written to `out`.
    void process(const float* in, size_t frames, AudioFormat& format, std::vector<float>& out);

    [[nodiscard]] static std::shared_ptr<DspNode> createNode(const DspNodeConfig& cfg);

private:
    std::string id_ = "default";
    std::string name_ = "Default";
    int64_t updatedAtMs_ = 0;
    bool enabled_ = true;
    std::vector<DspNodeConfig> nodeConfigs_;
    std::vector<std::shared_ptr<DspNode>> nodes_;
};

} // namespace foonix
