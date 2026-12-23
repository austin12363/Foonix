#include "EqualiserDsp.h"
#include "JsonUtil.h"
#include "../core/AudioFormat.h"

#include <algorithm>
#include <cmath>
#include <cstring>

namespace foonix {

namespace {
constexpr double kPi = 3.14159265358979323846;
}

EqualiserDsp::EqualiserDsp() {
    for (float f : default10BandFreqs()) {
        bands_.push_back({f, 0.0f, 1.41f});
    }
    rebuildCoeffs();
}

std::vector<float> EqualiserDsp::default10BandFreqs() {
    return {31.5f, 63.0f, 125.0f, 250.0f, 500.0f, 1000.0f, 2000.0f, 4000.0f, 8000.0f, 16000.0f};
}

std::vector<float> EqualiserDsp::default18BandFreqs() {
    return {31.5f, 50.0f, 80.0f, 125.0f, 200.0f, 315.0f, 500.0f, 800.0f, 1250.0f,
            2000.0f, 3150.0f, 5000.0f, 6300.0f, 8000.0f, 10000.0f, 12500.0f, 16000.0f, 20000.0f};
}

std::vector<float> EqualiserDsp::default31BandFreqs() {
    return {20.0f, 25.0f, 31.5f, 40.0f, 50.0f, 63.0f, 80.0f, 100.0f, 125.0f, 160.0f,
            200.0f, 250.0f, 315.0f, 400.0f, 500.0f, 630.0f, 800.0f, 1000.0f, 1250.0f, 1600.0f,
            2000.0f, 2500.0f, 3150.0f, 4000.0f, 5000.0f, 6300.0f, 8000.0f, 10000.0f, 12500.0f, 16000.0f, 20000.0f};
}

void EqualiserDsp::prepare(const AudioFormat& format) {
    format_ = format;
    rebuildCoeffs();
    reset();
}

void EqualiserDsp::reset() {
    const size_t ch = static_cast<size_t>(std::max(1, format_.channels));
    states_.assign(bands_.size(), std::vector<BiquadState>(ch));
}

void EqualiserDsp::setPreampDb(float db) {
    preampDb_ = std::clamp(db, -24.0f, 24.0f);
    preampLinear_ = dbToLinear(preampDb_);
}

void EqualiserDsp::setBands(const std::vector<EqBand>& bands) {
    bands_ = bands;
    rebuildCoeffs();
    reset();
}

BiquadCoeffs EqualiserDsp::computePeakingEq(double sampleRate, double freqHz, double gainDb, double q) {
    BiquadCoeffs c;
    if (sampleRate <= 0.0 || std::fabs(gainDb) < 1e-4) return c;

    const double clampedFreq = std::clamp(freqHz, 10.0, sampleRate * 0.48);
    const double clampedQ = std::max(0.1, q);
    const double A = std::pow(10.0, gainDb / 40.0);
    const double omega = (2.0 * kPi * clampedFreq) / sampleRate;
    const double sn = std::sin(omega);
    const double cs = std::cos(omega);
    const double alpha = sn / (2.0 * clampedQ);

    const double b0 = 1.0 + alpha * A;
    const double b1 = -2.0 * cs;
    const double b2 = 1.0 - alpha * A;
    const double a0 = 1.0 + alpha / A;
    const double a1 = -2.0 * cs;
    const double a2 = 1.0 - alpha / A;

    c.b0 = b0 / a0;
    c.b1 = b1 / a0;
    c.b2 = b2 / a0;
    c.a1 = a1 / a0;
    c.a2 = a2 / a0;
    return c;
}

void EqualiserDsp::rebuildCoeffs() {
    coeffs_.resize(bands_.size());
    const double sr = static_cast<double>(std::max(8000, format_.sampleRate));
    for (size_t i = 0; i < bands_.size(); ++i) {
        coeffs_[i] = computePeakingEq(sr, bands_[i].frequencyHz, bands_[i].gainDb, bands_[i].qFactor);
    }
    preampLinear_ = dbToLinear(preampDb_);
}

void EqualiserDsp::configure(const std::map<std::string, std::string>& params) {
    auto it = params.find("json");
    if (it != params.end()) {
        loadFromJson(it->second);
        return;
    }
    if (auto p = params.find("preampDb"); p != params.end()) {
        setPreampDb(static_cast<float>(std::strtod(p->second.c_str(), nullptr)));
    }
    if (auto b = params.find("bands"); b != params.end()) {
        json::Value v;
        if (json::parse(b->second, v) && v.isArray()) {
            std::vector<EqBand> parsed;
            for (const auto& item : v.asArray()) {
                parsed.push_back({
                    item.getFloat("frequencyHz", 1000.0f),
                    item.getFloat("gainDb", 0.0f),
                    item.getFloat("qFactor", 1.41f)
                });
            }
            if (!parsed.empty()) setBands(parsed);
        }
    }
}

bool EqualiserDsp::loadFromJson(const std::string& jsonStr) {
    json::Value root;
    if (!json::parse(jsonStr, root) || !root.isObject()) return false;
    setEnabled(root.getBool("enabled", enabled_));
    setPreampDb(root.getFloat("preampDb", preampDb_));
    if (const auto* bandsVal = root.find("bands"); bandsVal && bandsVal->isArray()) {
        std::vector<EqBand> newBands;
        for (const auto& item : bandsVal->asArray()) {
            if (!item.isObject()) continue;
            newBands.push_back({
                item.getFloat("frequencyHz", 1000.0f),
                item.getFloat("gainDb", 0.0f),
                item.getFloat("qFactor", 1.41f)
            });
        }
        if (!newBands.empty()) {
            setBands(newBands);
        }
    }
    return true;
}

std::string EqualiserDsp::toJson() const {
    json::Value::Array arr;
    for (const auto& b : bands_) {
        json::Value::Object bo;
        bo["frequencyHz"] = json::Value(static_cast<double>(b.frequencyHz));
        bo["gainDb"] = json::Value(static_cast<double>(b.gainDb));
        bo["qFactor"] = json::Value(static_cast<double>(b.qFactor));
        arr.push_back(json::Value(std::move(bo)));
    }
    json::Value::Object root;
    root["enabled"] = json::Value(enabled_);
    root["preampDb"] = json::Value(static_cast<double>(preampDb_));
    root["bands"] = json::Value(std::move(arr));
    return json::stringify(json::Value(std::move(root)));
}

void EqualiserDsp::processInPlace(float* data, size_t frames, const AudioFormat& format) {
    if (!enabled_ || !data || frames == 0) return;
    if (format.sampleRate != format_.sampleRate || format.channels != format_.channels) {
        prepare(format);
    }

    const int32_t ch = std::max(1, format.channels);
    if (states_.size() != bands_.size() || (!states_.empty() && states_[0].size() < static_cast<size_t>(ch))) {
        reset();
    }

    const size_t numBands = coeffs_.size();
    for (size_t i = 0; i < frames; ++i) {
        for (int32_t c = 0; c < ch; ++c) {
            double x = static_cast<double>(data[i * ch + c]) * preampLinear_;
            for (size_t b = 0; b < numBands; ++b) {
                const auto& co = coeffs_[b];
                auto& st = states_[b][c];
                // Direct Form II Transposed
                const double y = co.b0 * x + st.z1;
                st.z1 = co.b1 * x - co.a1 * y + st.z2;
                st.z2 = co.b2 * x - co.a2 * y;
                x = y;
            }
            data[i * ch + c] = static_cast<float>(x);
        }
    }
}

void EqualiserDsp::process(const float* in, size_t frames, const AudioFormat& format, std::vector<float>& out) {
    const size_t total = frames * static_cast<size_t>(std::max(1, format.channels));
    out.assign(in, in + total);
    processInPlace(out.data(), frames, format);
}

} // namespace foonix
