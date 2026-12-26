cmake_minimum_required(VERSION 3.22.1)
project(foonix_engine_tests LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

set(ENGINE_SRC "${CMAKE_CURRENT_SOURCE_DIR}/../src")

add_executable(foonix_engine_tests
    test_main.cpp
    "${ENGINE_SRC}/core/AudioAnalysisBus.cpp"
    "${ENGINE_SRC}/dsp/DspChain.cpp"
    "${ENGINE_SRC}/dsp/EqualiserDsp.cpp"
    "${ENGINE_SRC}/dsp/SoxResamplerDsp.cpp"
    "${ENGINE_SRC}/dsp/SoundTouchDsp.cpp"
    "${ENGINE_SRC}/dsp/SkipSilenceDsp.cpp"
    "${ENGINE_SRC}/dsp/ChannelMixDsp.cpp"
    "${ENGINE_SRC}/dsp/ReplayGainDsp.cpp"
    "${ENGINE_SRC}/conversion/AudioConverter.cpp"
    "${ENGINE_SRC}/conversion/EncoderRegistry.cpp"
    "${ENGINE_SRC}/tools/TagLibBridge.cpp"
    "${ENGINE_SRC}/decoders/DecoderRegistry.cpp"
    "${ENGINE_SRC}/decoders/FfmpegDecoder.cpp"
    "${ENGINE_SRC}/decoders/FlacDecoder.cpp"
    "${ENGINE_SRC}/decoders/OpusDecoder.cpp"
    "${ENGINE_SRC}/decoders/VorbisDecoder.cpp"
    "${ENGINE_SRC}/decoders/Mpg123Decoder.cpp"
    "${ENGINE_SRC}/decoders/SndfileDecoder.cpp"
    "${ENGINE_SRC}/decoders/OpenMptDecoder.cpp"
    "${ENGINE_SRC}/decoders/GmeDecoder.cpp"
    "${ENGINE_SRC}/decoders/RawAudioDecoder.cpp"
    "${ENGINE_SRC}/decoders/ArchiveInput.cpp"
    "${ENGINE_SRC}/decoders/CueSubtrackDecoder.cpp"
)

target_include_directories(foonix_engine_tests PRIVATE "${ENGINE_SRC}")
target_compile_options(foonix_engine_tests PRIVATE -O2 -Wall -Wextra -Wno-unused-parameter)

enable_testing()
add_test(NAME foonix_engine_tests COMMAND foonix_engine_tests)
