#pragma once

#include <atomic>
#include <cstddef>
#include <cstring>
#include <memory>
#include <algorithm>
#include <type_traits>

namespace foonix {

// Lock-free Single-Producer Single-Consumer (SPSC) ring buffer.
// Safe for real-time audio callbacks (no locks, no allocations after construction).
template <typename T>
class RingBuffer {
    static_assert(std::is_trivially_copyable_v<T>, "RingBuffer<T> requires trivially copyable T");

public:
    explicit RingBuffer(size_t requestedCapacity)
        : capacity_(nextPowerOfTwo(std::max<size_t>(2, requestedCapacity))),
          mask_(capacity_ - 1),
          buffer_(std::make_unique<T[]>(capacity_)) {}

    RingBuffer(const RingBuffer&) = delete;
    RingBuffer& operator=(const RingBuffer&) = delete;

    [[nodiscard]] size_t capacity() const noexcept { return capacity_; }

    [[nodiscard]] size_t availableRead() const noexcept {
        const size_t w = writeIndex_.load(std::memory_order_acquire);
        const size_t r = readIndex_.load(std::memory_order_relaxed);
        return w - r;
    }

    [[nodiscard]] size_t availableWrite() const noexcept {
        const size_t w = writeIndex_.load(std::memory_order_relaxed);
        const size_t r = readIndex_.load(std::memory_order_acquire);
        return capacity_ - (w - r);
    }

    [[nodiscard]] bool isEmpty() const noexcept { return availableRead() == 0; }
    [[nodiscard]] bool isFull() const noexcept { return availableWrite() == 0; }

    // Write up to `count` elements. Returns actual count written.
    size_t write(const T* src, size_t count) noexcept {
        if (!src || count == 0) return 0;
        const size_t w = writeIndex_.load(std::memory_order_relaxed);
        const size_t r = readIndex_.load(std::memory_order_acquire);
        const size_t freeSpace = capacity_ - (w - r);
        const size_t toWrite = std::min(count, freeSpace);
        if (toWrite == 0) return 0;

        const size_t start = w & mask_;
        const size_t firstPart = std::min(toWrite, capacity_ - start);
        std::memcpy(buffer_.get() + start, src, firstPart * sizeof(T));
        const size_t secondPart = toWrite - firstPart;
        if (secondPart > 0) {
            std::memcpy(buffer_.get(), src + firstPart, secondPart * sizeof(T));
        }

        writeIndex_.store(w + toWrite, std::memory_order_release);
        return toWrite;
    }

    // Read up to `count` elements. Returns actual count read.
    size_t read(T* dst, size_t count) noexcept {
        if (!dst || count == 0) return 0;
        const size_t r = readIndex_.load(std::memory_order_relaxed);
        const size_t w = writeIndex_.load(std::memory_order_acquire);
        const size_t avail = w - r;
        const size_t toRead = std::min(count, avail);
        if (toRead == 0) return 0;

        const size_t start = r & mask_;
        const size_t firstPart = std::min(toRead, capacity_ - start);
        std::memcpy(dst, buffer_.get() + start, firstPart * sizeof(T));
        const size_t secondPart = toRead - firstPart;
        if (secondPart > 0) {
            std::memcpy(dst + firstPart, buffer_.get(), secondPart * sizeof(T));
        }

        readIndex_.store(r + toRead, std::memory_order_release);
        return toRead;
    }

    // Peek up to `count` elements without advancing read pointer.
    size_t peek(T* dst, size_t count) const noexcept {
        if (!dst || count == 0) return 0;
        const size_t r = readIndex_.load(std::memory_order_relaxed);
        const size_t w = writeIndex_.load(std::memory_order_acquire);
        const size_t avail = w - r;
        const size_t toRead = std::min(count, avail);
        if (toRead == 0) return 0;

        const size_t start = r & mask_;
        const size_t firstPart = std::min(toRead, capacity_ - start);
        std::memcpy(dst, buffer_.get() + start, firstPart * sizeof(T));
        const size_t secondPart = toRead - firstPart;
        if (secondPart > 0) {
            std::memcpy(dst + firstPart, buffer_.get(), secondPart * sizeof(T));
        }
        return toRead;
    }

    // Discard up to `count` elements.
    size_t skip(size_t count) noexcept {
        const size_t r = readIndex_.load(std::memory_order_relaxed);
        const size_t w = writeIndex_.load(std::memory_order_acquire);
        const size_t toSkip = std::min(count, w - r);
        readIndex_.store(r + toSkip, std::memory_order_release);
        return toSkip;
    }

    // Reset (not thread-safe with concurrent reader/writer; call when stopped/paused).
    void clear() noexcept {
        readIndex_.store(0, std::memory_order_relaxed);
        writeIndex_.store(0, std::memory_order_relaxed);
    }

private:
    static size_t nextPowerOfTwo(size_t n) noexcept {
        size_t p = 1;
        while (p < n) p <<= 1;
        return p;
    }

    const size_t capacity_;
    const size_t mask_;
    std::unique_ptr<T[]> buffer_;

    alignas(64) std::atomic<size_t> writeIndex_{0};
    alignas(64) std::atomic<size_t> readIndex_{0};
};

} // namespace foonix
