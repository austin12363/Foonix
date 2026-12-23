#pragma once

#include "DecoderInterface.h"
#include <functional>
#include <memory>
#include <string>
#include <vector>

namespace foonix {

class DecoderRegistry {
public:
    static DecoderRegistry& instance();

    using Factory = std::function<std::unique_ptr<DecoderInterface>()>;

    void registerDecoder(DecoderInfo info, Factory factory);
    [[nodiscard]] std::vector<DecoderInfo> listDecoders() const;
    [[nodiscard]] std::string listDecodersJson() const;

    [[nodiscard]] std::unique_ptr<DecoderInterface> createById(const std::string& id) const;
    [[nodiscard]] std::unique_ptr<DecoderInterface> createDecoder(
        const std::string& path,
        const std::string& archivePath = "",
        const std::string& archiveEntry = "",
        int32_t subsong = -1) const;

    static std::string extractExtension(const std::string& path);

private:
    DecoderRegistry();

    struct Entry {
        DecoderInfo info;
        Factory factory;
    };
    std::vector<Entry> entries_;
};

} // namespace foonix
