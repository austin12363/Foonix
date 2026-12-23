#include "ChannelMixDsp.h"
#include <algorithm>
#include <cctype>

namespace foonix {

namespace {
std::string toLower(std::string s) {
    for (char& c : s) c = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));
    return s;
}
}

void ChannelMixDsp::configure(const std::map<std::string, std::string>& params) {
    auto it = params.find("mode");
    if (it == params.end()) return;
    const std::string m = toLower(it->second);
    if (m == "downmixtomono" || m == "mono" || m == "downmix_mono") mode_ = ChannelMixMode::DownmixToMono;
    else if (m == "downmixtostereo" || m == "stereo" || m == "downmix_stereo") mode_ = ChannelMixMode::DownmixToStereo;
    else if (m == "monotostereo" || m == "mono_to_stereo") mode_ = ChannelMixMode::MonoToStereo;
    else if (m == "reversestereo" || m == "reverse_stereo" || m == "swap") mode_ = ChannelMixMode::ReverseStereo;
    else mode_ = ChannelMixMode::Passthrough;
}

void ChannelMixDsp::process(const float* in, size_t frames, const AudioFormat& format, std::vector<float>& out) {
    const int32_t ch = std::max(1, format.channels);
    if (!enabled_ || !in || frames == 0 || mode_ == ChannelMixMode::Passthrough) {
        out.assign(in, in + frames * static_cast<size_t>(ch));
        return;
    }

    out.resize(frames * static_cast<size_t>(ch));

    switch (mode_) {
        case ChannelMixMode::DownmixToMono:
            // Preserve channel count by placing identical mono sum on all channels
            for (size_t i = 0; i < frames; ++i) {
                float sum = 0.0f;
                for (int32_t c = 0; c < ch; ++c) sum += in[i * ch + c];
                const float mono = sum / static_cast<float>(ch);
                for (int32_t c = 0; c < ch; ++c) out[i * ch + c] = mono;
            }
            break;

        case ChannelMixMode::DownmixToStereo:
            for (size_t i = 0; i < frames; ++i) {
                if (ch <= 2) {
                    for (int32_t c = 0; c < ch; ++c) out[i * ch + c] = in[i * ch + c];
                } else {
                    const float l = in[i * ch + 0];
                    const float r = in[i * ch + 1];
                    const float center = (ch >= 3) ? in[i * ch + 2] * 0.7071f : 0.0f;
                    const float ls = (ch >= 5) ? in[i * ch + 4] * 0.7071f : 0.0f;
                    const float rs = (ch >= 6) ? in[i * ch + 5] * 0.7071f : 0.0f;
                    out[i * ch + 0] = std::clamp(l + center + ls, -1.0f, 1.0f);
                    out[i * ch + 1] = std::clamp(r + center + rs, -1.0f, 1.0f);
                    for (int32_t c = 2; c < ch; ++c) out[i * ch + c] = 0.0f;
                }
            }
            break;

        case ChannelMixMode::MonoToStereo:
            for (size_t i = 0; i < frames; ++i) {
                const float mono = in[i * ch + 0];
                out[i * ch + 0] = mono;
                if (ch >= 2) out[i * ch + 1] = mono;
                for (int32_t c = 2; c < ch; ++c) out[i * ch + c] = in[i * ch + c];
            }
            break;

        case ChannelMixMode::ReverseStereo:
            for (size_t i = 0; i < frames; ++i) {
                if (ch >= 2) {
                    out[i * ch + 0] = in[i * ch + 1];
                    out[i * ch + 1] = in[i * ch + 0];
                    for (int32_t c = 2; c < ch; ++c) out[i * ch + c] = in[i * ch + c];
                } else {
                    out[i] = in[i];
                }
            }
            break;

        case ChannelMixMode::Passthrough:
        default:
            out.assign(in, in + frames * static_cast<size_t>(ch));
            break;
    }
}

} // namespace foonix
