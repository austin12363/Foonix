#include "RawAudioDecoder.h"
#include <algorithm>
#include <vector>

namespace foonix {

RawAudioDecoder::~RawAudioDecoder() {
    close();
}

bool RawAudioDecoder::open(const std::string& path, const DecoderOpenOptions& options) {
    (void)options;
    close();
    fp_ = std::fopen(path.c_str(), "rb");
    if (!fp_) {
        lastError_ = "Failed to open raw PCM file";
        return false;
    }
    std::fseek(fp_, 0, SEEK_END);
    fileBytes_ = std::ftell(fp_);
    std::fseek(fp_, 0, SEEK_SET);
    format_ = {44100, 2, 16, SampleFormat::Int16};
    const int64_t totalFrames = fileBytes_ / 4; // s16le stereo
    durationMs_ = (format_.sampleRate > 0) ? (totalFrames * 1000LL) / format_.sampleRate : 0;
    curFrame_ = 0;
    positionMs_ = 0;
    return true;
}

void RawAudioDecoder::close() {
    if (fp_) {
        std::fclose(fp_);
        fp_ = nullptr;
    }
}

size_t RawAudioDecoder::readFrames(float* outBuffer, size_t maxFrames) {
    if (!fp_ || !outBuffer || maxFrames == 0) return 0;
    const size_t ch = static_cast<size_t>(format_.channels);
    std::vector<int16_t> tmp(maxFrames * ch);
    const size_t readSamples = std::fread(tmp.data(), sizeof(int16_t), maxFrames * ch, fp_);
    const size_t readFramesCount = readSamples / ch;
    constexpr float kInv = 1.0f / 32768.0f;
    for (size_t i = 0; i < readFramesCount * ch; ++i) {
        outBuffer[i] = static_cast<float>(tmp[i]) * kInv;
    }
    curFrame_ += static_cast<int64_t>(readFramesCount);
    if (format_.sampleRate > 0) {
        positionMs_ = (curFrame_ * 1000LL) / format_.sampleRate;
    }
    return readFramesCount;
}

bool RawAudioDecoder::seekMs(int64_t positionMs) {
    if (!fp_ || format_.sampleRate <= 0) return false;
    const int64_t frame = (std::max<int64_t>(0, positionMs) * format_.sampleRate) / 1000LL;
    const long offset = static_cast<long>(frame * format_.channels * static_cast<int64_t>(sizeof(int16_t)));
    if (std::fseek(fp_, offset, SEEK_SET) != 0) return false;
    curFrame_ = frame;
    positionMs_ = std::max<int64_t>(0, positionMs);
    return true;
}

} // namespace foonix
