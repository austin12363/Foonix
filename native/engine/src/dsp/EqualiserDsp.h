#pragma once

#include "DspNode.h"
#include <string>
#include <vector>

namespace foonix {

struct EqBand {
    float frequencyHz = 1000.0f;
    float gainDb = 0.0f;
    float qFactor = 1.41f;
};

struct BiquadCoeffs {
    double b0 = 1.0, b1 = 0.0, b2 = 0.0;
    double a1 = 0.0, a2 = 0.0;
};

struct BiquadState {
    double z1 = 0.0, z2 = 0.0;
};

// Supports 10 / 18 / 31-band graphic EQ as well as arbitrary parametric peaking biquad filters.
class EqualiserDsp : public DspNode {
public:
    EqualiserDsp();

    [[nodiscard]] std::string id() const override { return "equaliser"; }
    [[nodiscard]] std::string type() const override { return "equaliser"; }
    [[nodiscard]] std::string displayName() const override { return "Equaliser"; }

    void prepare(const AudioFormat& format) override;
    void reset() override;
    void configure(const std::map<std::string, std::string>& params) override;

    void setPreampDb(float db);
    void setBands(const std::vector<EqBand>& bands);
    [[nodiscard]] const std::vector<EqBand>& bands() const noexcept { return bands_; }

    bool loadFromJson(const std::string& json);
    [[nodiscard]] std::string toJson() const;

    void process(const float* in, size_t frames, const AudioFormat& format, std::vector<float>& out) override;
    void processInPlace(float* data, size_t frames, const AudioFormat& format);

    static std::vector<float> default10BandFreqs();
    static std::vector<float> default18BandFreqs();
    static std::vector<float> default31BandFreqs();

private:
    void rebuildCoeffs();
    static BiquadCoeffs computePeakingEq(double sampleRate, double freqHz, double gainDb, double q);

    float preampDb_ = 0.0f;
    float preampLinear_ = 1.0f;
    std::vector<EqBand> bands_;
    std::vector<BiquadCoeffs> coeffs_;
    std::vector<std::vector<BiquadState>> states_; // [band][channel]
};

} // namespace foonix
