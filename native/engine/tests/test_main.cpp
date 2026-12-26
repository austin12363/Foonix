#include <cassert>
#include <cmath>
#include <cstdio>
#include <iostream>
#include <string>
#include <vector>

#include "conversion/AudioConverter.h"
#include "conversion/EncoderRegistry.h"
#include "core/AudioAnalysisBus.h"
#include "core/AudioClock.h"
#include "core/AudioFormat.h"
#include "core/Fft.h"
#include "core/RingBuffer.h"
#include "decoders/DecoderRegistry.h"
#include "dsp/ChannelMixDsp.h"
#include "dsp/DspChain.h"
#include "dsp/EqualiserDsp.h"
#include "dsp/JsonUtil.h"
#include "dsp/ReplayGainDsp.h"
#include "dsp/SkipSilenceDsp.h"

using namespace foonix;

namespace {

int gTestsRun = 0;
int gTestsFailed = 0;

#define CHECK(expr)                                                                 \
    do {                                                                            \
        if (!(expr)) {                                                              \
            std::cerr << "FAIL at " << __FILE__ << ":" << __LINE__ << ": " #expr "\n"; \
            ++gTestsFailed;                                                         \
            return;                                                                 \
        }                                                                           \
    } while (0)

void testRingBuffer() {
    ++gTestsRun;
    RingBuffer<float> rb(16);
    CHECK(rb.isEmpty());
    CHECK(rb.capacity() == 16);

    std::vector<float> in(10);
    for (size_t i = 0; i < in.size(); ++i) in[i] = static_cast<float>(i + 1);
    CHECK(rb.write(in.data(), in.size()) == 10);
    CHECK(rb.availableRead() == 10);

    std::vector<float> out(6, 0.0f);
    CHECK(rb.read(out.data(), 6) == 6);
    for (size_t i = 0; i < 6; ++i) CHECK(std::fabs(out[i] - static_cast<float>(i + 1)) < 1e-6f);

    // Wrap-around write
    std::vector<float> in2(10, 99.0f);
    CHECK(rb.write(in2.data(), 10) == 10);
    CHECK(rb.availableRead() == 14);
    std::vector<float> out2(14, 0.0f);
    CHECK(rb.read(out2.data(), 14) == 14);
    CHECK(std::fabs(out2[0] - 7.0f) < 1e-6f);
    CHECK(std::fabs(out2[3] - 10.0f) < 1e-6f);
    CHECK(std::fabs(out2[4] - 99.0f) < 1e-6f);
    CHECK(rb.isEmpty());
}

void testFft() {
    ++gTestsRun;
    constexpr size_t N = 1024;
    constexpr int32_t SR = 48000;
    constexpr float kFreq = 1000.0f;
    std::vector<float> sine(N);
    for (size_t i = 0; i < N; ++i) {
        sine[i] = std::sin(2.0f * static_cast<float>(Fft::kPi) * kFreq * static_cast<float>(i) / static_cast<float>(SR));
    }

    Fft fft(N);
    std::vector<float> mags;
    fft.computeMagnitudes(sine.data(), sine.size(), mags, true, false);
    CHECK(mags.size() == N / 2);

    size_t peakBin = 0;
    float peakVal = 0.0f;
    for (size_t i = 1; i < mags.size(); ++i) {
        if (mags[i] > peakVal) {
            peakVal = mags[i];
            peakBin = i;
        }
    }
    const float detectedFreq = (static_cast<float>(peakBin) * SR) / static_cast<float>(N);
    CHECK(std::fabs(detectedFreq - kFreq) < 60.0f);
    CHECK(peakVal > 0.7f);

    std::vector<float> bands;
    fft.computeLogBands(sine.data(), sine.size(), SR, 32, bands);
    CHECK(bands.size() == 32);
    float maxBand = 0.0f;
    for (float b : bands) maxBand = std::max(maxBand, b);
    CHECK(maxBand > 0.8f);
}

void testEqualiserDsp() {
    ++gTestsRun;
    EqualiserDsp eq;
    AudioFormat fmt{48000, 2, 32, SampleFormat::Float32};
    eq.setEnabled(true);
    eq.prepare(fmt);

    // Flat EQ preserves signal closely
    std::vector<float> sig(2048 * 2);
    for (size_t i = 0; i < 2048; ++i) {
        const float s = 0.25f * std::sin(2.0f * 3.14159265f * 1000.0f * i / 48000.0f);
        sig[i * 2] = s;
        sig[i * 2 + 1] = s;
    }
    std::vector<float> outFlat;
    eq.process(sig.data(), 2048, fmt, outFlat);
    CHECK(outFlat.size() == sig.size());
    float maxDiff = 0.0f;
    for (size_t i = 0; i < sig.size(); ++i) maxDiff = std::max(maxDiff, std::fabs(outFlat[i] - sig[i]));
    CHECK(maxDiff < 1e-4f);

    // +6 dB boost at 1 kHz increases RMS energy at 1 kHz
    auto bands = eq.bands();
    for (auto& b : bands) {
        if (std::fabs(b.frequencyHz - 1000.0f) < 50.0f) b.gainDb = 6.0f;
    }
    eq.setBands(bands);
    std::vector<float> outBoost;
    eq.process(sig.data(), 2048, fmt, outBoost);

    double inRms = 0.0, outRms = 0.0;
    for (size_t i = 512; i < 2048; ++i) {
        inRms += sig[i * 2] * sig[i * 2];
        outRms += outBoost[i * 2] * outBoost[i * 2];
    }
    CHECK(outRms > inRms * 2.5); // ~+6dB is ~4x power

    // JSON round-trip
    const std::string j = eq.toJson();
    EqualiserDsp eq2;
    CHECK(eq2.loadFromJson(j));
    CHECK(eq2.isEnabled());
    CHECK(eq2.bands().size() == eq.bands().size());
}

void testSkipSilenceDsp() {
    ++gTestsRun;
    SkipSilenceDsp dsp;
    AudioFormat fmt{48000, 2, 32, SampleFormat::Float32};
    dsp.setThresholdDb(-40.0f);
    dsp.setMinDurationMs(20); // 960 frames
    dsp.prepare(fmt);

    // 2000 silent frames + 500 loud frames
    std::vector<float> input(2500 * 2, 0.0f);
    for (size_t i = 2000; i < 2500; ++i) {
        input[i * 2] = 0.5f;
        input[i * 2 + 1] = -0.5f;
    }
    std::vector<float> out;
    dsp.process(input.data(), 2500, fmt, out);
    const size_t outFrames = out.size() / 2;
    CHECK(outFrames < 1700); // > 800 frames of silence skipped
    CHECK(outFrames >= 1400); // kept initial 960 + 500 loud
}

void testChannelMixDsp() {
    ++gTestsRun;
    ChannelMixDsp dsp;
    AudioFormat fmt{48000, 2, 32, SampleFormat::Float32};
    std::vector<float> in = {1.0f, 0.0f, 0.2f, 0.8f};
    std::vector<float> out;

    dsp.setMode(ChannelMixMode::ReverseStereo);
    dsp.process(in.data(), 2, fmt, out);
    CHECK(std::fabs(out[0] - 0.0f) < 1e-6f && std::fabs(out[1] - 1.0f) < 1e-6f);
    CHECK(std::fabs(out[2] - 0.8f) < 1e-6f && std::fabs(out[3] - 0.2f) < 1e-6f);

    dsp.setMode(ChannelMixMode::DownmixToMono);
    dsp.process(in.data(), 2, fmt, out);
    CHECK(std::fabs(out[0] - 0.5f) < 1e-6f && std::fabs(out[1] - 0.5f) < 1e-6f);
    CHECK(std::fabs(out[2] - 0.5f) < 1e-6f && std::fabs(out[3] - 0.5f) < 1e-6f);

    dsp.setMode(ChannelMixMode::MonoToStereo);
    dsp.process(in.data(), 2, fmt, out);
    CHECK(std::fabs(out[0] - 1.0f) < 1e-6f && std::fabs(out[1] - 1.0f) < 1e-6f);
}

void testDspChainJson() {
    ++gTestsRun;
    const std::string chainJson = R"({
        "id": "test-chain",
        "name": "Test Chain",
        "enabled": true,
        "nodes": [
            {"id": "n1", "type": "channelmix", "displayName": "Swap", "enabled": true, "params": {"mode": "ReverseStereo"}},
            {"id": "n2", "type": "replaygain", "displayName": "RG", "enabled": true, "params": {"gainDb": "-6.0", "peak": "1.0", "preventClipping": "true"}}
        ],
        "updatedAtMs": 12345
    })";

    DspChain chain;
    CHECK(chain.loadFromJson(chainJson));
    CHECK(chain.nodeCount() == 2);

    AudioFormat fmt{48000, 2, 32, SampleFormat::Float32};
    chain.prepare(fmt);
    std::vector<float> in = {1.0f, 0.0f};
    std::vector<float> out;
    chain.process(in.data(), 1, fmt, out);
    CHECK(out.size() == 2);
    // Swapped + attenuated by -6dB (~0.501)
    CHECK(std::fabs(out[0] - 0.0f) < 1e-3f);
    CHECK(std::fabs(out[1] - dbToLinear(-6.0f)) < 1e-3f);

    const std::string serialized = chain.toJson();
    DspChain chain2;
    CHECK(chain2.loadFromJson(serialized));
    CHECK(chain2.nodeCount() == 2);
}

void testRegistriesAndAnalysisBus() {
    ++gTestsRun;
    const auto decoders = DecoderRegistry::instance().listDecoders();
    CHECK(decoders.size() == 11);

    const auto profiles = EncoderRegistry::instance().builtInProfiles();
    CHECK(profiles.size() == 8);

    AudioAnalysisBus bus;
    std::vector<float> pcm(2048 * 2);
    for (size_t i = 0; i < 2048; ++i) {
        pcm[i * 2] = 0.5f * std::sin(2.0f * 3.14159265f * 440.0f * i / 48000.0f);
        pcm[i * 2 + 1] = pcm[i * 2];
    }
    bus.pushInterleaved(pcm.data(), 2048, 2, 48000);
    (void)bus.snapshot(64, 256);
    bus.pushInterleaved(pcm.data(), 2048, 2, 48000);
    const auto snap = bus.snapshot(64, 256);
    CHECK(snap.spectrumMagnitudes.size() == 64);
    CHECK(snap.waveformLeft.size() == 256);
    CHECK(snap.vuLeftDb > -20.0f);
    CHECK(snap.peakLeftDb > -10.0f);
}

void testDspAliasesAndConverterPayloadParsing() {
    ++gTestsRun;
    const std::string aliasChain = R"({
        "id": "alias-test",
        "name": "Alias Test",
        "enabled": true,
        "nodes": [
            {"id": "eq", "type": "equaliser", "displayName": "EQ", "enabled": false, "params": {}},
            {"id": "sox", "type": "sox_resampler", "displayName": "SoXR", "enabled": false, "params": {}},
            {"id": "st", "type": "soundtouch", "displayName": "ST", "enabled": false, "params": {}},
            {"id": "ss", "type": "skipsilence", "displayName": "Skip", "enabled": false, "params": {}},
            {"id": "dm", "type": "downmix_mono", "displayName": "Mono", "enabled": true, "params": {}},
            {"id": "rs", "type": "reverse_stereo", "displayName": "Swap", "enabled": false, "params": {}},
            {"id": "lim", "type": "limiter", "displayName": "Limiter", "enabled": true, "params": {}}
        ]
    })";
    DspChain chain;
    CHECK(chain.loadFromJson(aliasChain));
    CHECK(chain.nodeCount() == 7);

    // Verify Kotlin's exact flat NativeConversionPayload parses cleanly
    const std::string kotlinPayload = R"({
        "jobId": "job-42",
        "codec": "libopus",
        "container": "ogg",
        "extension": "opus",
        "isLossless": false,
        "bitrateKbps": 192,
        "qualityLevel": 0.0,
        "sampleRateHz": 48000,
        "bitDepth": 16,
        "channels": 2,
        "vbr": true,
        "extraArgs": "",
        "mode": "SINGLE_MERGED_FILE",
        "preserveTags": true,
        "preserveCoverArt": true,
        "applyReplayGain": true,
        "applyDspChain": true,
        "dspChainId": "default",
        "dspChainJson": "{\"id\":\"default\",\"nodes\":[]}",
        "ditherEnabled": true,
        "parallelWorkers": 4,
        "previewDurationMs": 0,
        "items": [
            {
                "trackKey": "/music/a.flac",
                "sourcePath": "/music/a.flac",
                "subsong": -1,
                "offsetMs": 0,
                "durationMs": 120000,
                "outputPath": "/out/album.opus",
                "skipped": false,
                "rgGainDb": -4.2,
                "rgPeak": 0.91
            }
        ]
    })";
    ConversionJobSpec spec;
    CHECK(AudioConverter::parseJobSpecFromJson(kotlinPayload, spec));
    CHECK(spec.jobId == "job-42");
    CHECK(spec.profile.codec == "libopus");
    CHECK(spec.profile.extension == "opus");
    CHECK(spec.profile.bitrateKbps == 192);
    CHECK(spec.mergeToSingleFile == true);
    CHECK(spec.applyReplayGain == true);
    CHECK(spec.ditherEnabled == true);
    CHECK(spec.dspChainJson.find("default") != std::string::npos);
    CHECK(spec.items.size() == 1);
    CHECK(spec.items[0].inputPath == "/music/a.flac");
    CHECK(spec.items[0].outputPath == "/out/album.opus");
    CHECK(spec.items[0].hasRgGain == true);
    CHECK(std::fabs(spec.items[0].rgGainDb - (-4.2f)) < 1e-3f);
}

} // namespace

int main() {
    testRingBuffer();
    testFft();
    testEqualiserDsp();
    testSkipSilenceDsp();
    testChannelMixDsp();
    testDspChainJson();
    testRegistriesAndAnalysisBus();
    testDspAliasesAndConverterPayloadParsing();

    std::cout << "foonix_engine_tests: " << (gTestsRun - gTestsFailed) << "/" << gTestsRun << " passed\n";
    return gTestsFailed == 0 ? 0 : 1;
}
