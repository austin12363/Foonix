#include "CueSubtrackDecoder.h"
#include "DecoderRegistry.h"
#include <algorithm>

namespace foonix {

bool CueSubtrackDecoder::open(const std::string& path, const DecoderOpenOptions& options) {
    close();
    // Delegate to the underlying audio file decoder (subsong = -1)
    inner_ = DecoderRegistry::instance().createDecoder(path, options.archivePath, options.archiveEntry, -1);
    if (!inner_) {
        lastError_ = "No underlying decoder for CUE subtrack";
        return false;
    }
    DecoderOpenOptions innerOpts = options;
    innerOpts.subsong = -1;
    if (!inner_->open(path, innerOpts)) {
        lastError_ = inner_->lastError();
        inner_.reset();
        return false;
    }

    const auto fmt = inner_->format();
    const int64_t fullDur = inner_->durationMs();
    startMs_ = std::max<int64_t>(0, options.startMs);
    endMs_ = (options.endMs > startMs_) ? options.endMs : fullDur;
    durationMs_ = (endMs_ > startMs_) ? (endMs_ - startMs_) : fullDur;

    startFrame_ = (fmt.sampleRate > 0) ? (startMs_ * fmt.sampleRate) / 1000LL : 0;
    endFrame_ = (fmt.sampleRate > 0 && endMs_ > 0) ? (endMs_ * fmt.sampleRate) / 1000LL : 0;
    curFrame_ = startFrame_;

    if (startMs_ > 0) {
        inner_->seekMs(startMs_);
    }
    return true;
}

void CueSubtrackDecoder::close() {
    inner_.reset();
    curFrame_ = 0;
}

size_t CueSubtrackDecoder::readFrames(float* outBuffer, size_t maxFrames) {
    if (!inner_ || !outBuffer || maxFrames == 0) return 0;
    size_t toRead = maxFrames;
    if (endFrame_ > 0) {
        if (curFrame_ >= endFrame_) return 0;
        toRead = std::min(toRead, static_cast<size_t>(endFrame_ - curFrame_));
    }
    const size_t got = inner_->readFrames(outBuffer, toRead);
    curFrame_ += static_cast<int64_t>(got);
    return got;
}

bool CueSubtrackDecoder::seekMs(int64_t positionMs) {
    if (!inner_) return false;
    int64_t rel = std::max<int64_t>(0, positionMs);
    if (durationMs_ > 0) rel = std::min(rel, durationMs_);
    const int64_t absMs = startMs_ + rel;
    if (!inner_->seekMs(absMs)) return false;
    const auto fmt = inner_->format();
    curFrame_ = (fmt.sampleRate > 0) ? (absMs * fmt.sampleRate) / 1000LL : 0;
    return true;
}

AudioFormat CueSubtrackDecoder::format() const {
    return inner_ ? inner_->format() : AudioFormat{};
}

int64_t CueSubtrackDecoder::positionMs() const {
    if (!inner_) return 0;
    const auto fmt = inner_->format();
    if (fmt.sampleRate <= 0) return 0;
    return std::max<int64_t>(0, ((curFrame_ - startFrame_) * 1000LL) / fmt.sampleRate);
}

std::string CueSubtrackDecoder::codecName() const {
    return inner_ ? inner_->codecName() : "CDDA";
}

} // namespace foonix
