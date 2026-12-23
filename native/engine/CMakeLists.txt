cmake_minimum_required(VERSION 3.22.1)
project(foonix_engine LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

# Allow overriding prebuilt path via -DFOONIX_PREBUILT_DIR=...
if(DEFINED FOONIX_PREBUILT_DIR AND NOT FOONIX_PREBUILT_DIR STREQUAL "")
    set(PREBUILT_DIR "${FOONIX_PREBUILT_DIR}")
else()
    set(PREBUILT_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../third_party/prebuilt/${ANDROID_ABI}")
endif()

message(STATUS "foonix_engine: ABI=${ANDROID_ABI}, PREBUILT_DIR=${PREBUILT_DIR}")

set(FOONIX_SOURCES
    src/core/AudioAnalysisBus.cpp
    src/core/AudioEngine.cpp
    src/decoders/DecoderRegistry.cpp
    src/decoders/FfmpegDecoder.cpp
    src/decoders/FlacDecoder.cpp
    src/decoders/OpusDecoder.cpp
    src/decoders/VorbisDecoder.cpp
    src/decoders/Mpg123Decoder.cpp
    src/decoders/SndfileDecoder.cpp
    src/decoders/OpenMptDecoder.cpp
    src/decoders/GmeDecoder.cpp
    src/decoders/RawAudioDecoder.cpp
    src/decoders/ArchiveInput.cpp
    src/decoders/CueSubtrackDecoder.cpp
    src/dsp/DspChain.cpp
    src/dsp/EqualiserDsp.cpp
    src/dsp/SoxResamplerDsp.cpp
    src/dsp/SoundTouchDsp.cpp
    src/dsp/SkipSilenceDsp.cpp
    src/dsp/ChannelMixDsp.cpp
    src/dsp/ReplayGainDsp.cpp
    src/conversion/EncoderRegistry.cpp
    src/conversion/AudioConverter.cpp
    src/tools/TagLibBridge.cpp
    src/tools/ReplayGainScanner.cpp
    src/tools/WaveBarGenerator.cpp
    src/tools/TrackVerifier.cpp
    src/jni/FoonixJni.cpp
)

add_library(foonix_engine SHARED ${FOONIX_SOURCES})

target_include_directories(foonix_engine PRIVATE
    "${CMAKE_CURRENT_SOURCE_DIR}/src"
    "${PREBUILT_DIR}/include"
)

set(LIB_SEARCH_PATHS
    "${PREBUILT_DIR}/lib"
    "${PREBUILT_DIR}/lib/${ANDROID_ABI}"
)

# Helper to find a static library directly without Android toolchain find_root_path interference
function(foonix_find_static var name)
    set(_found "")
    foreach(_dir IN LISTS LIB_SEARCH_PATHS)
        if(EXISTS "${_dir}/lib${name}.a")
            set(_found "${_dir}/lib${name}.a")
            break()
        endif()
    endforeach()
    set(${var} "${_found}" PARENT_SCOPE)
    if(_found)
        message(STATUS "  [OK] lib${name}.a -> ${_found}")
    else()
        message(WARNING "  [MISSING] lib${name}.a in ${LIB_SEARCH_PATHS}")
    endif()
endfunction()

# FFmpeg 7.1
foonix_find_static(AVFORMAT_LIB avformat)
foonix_find_static(AVFILTER_LIB avfilter)
foonix_find_static(AVCODEC_LIB avcodec)
foonix_find_static(SWRESAMPLE_LIB swresample)
foonix_find_static(SWSCALE_LIB swscale)
foonix_find_static(AVUTIL_LIB avutil)

# Codecs & foundation libs
foonix_find_static(FLACPP_LIB FLAC++)
foonix_find_static(FLAC_LIB FLAC)
foonix_find_static(OPUS_LIB opus)
foonix_find_static(VORBISFILE_LIB vorbisfile)
foonix_find_static(VORBISENC_LIB vorbisenc)
foonix_find_static(VORBIS_LIB vorbis)
foonix_find_static(OGG_LIB ogg)
foonix_find_static(MP3LAME_LIB mp3lame)
foonix_find_static(WAVPACK_LIB wavpack)
foonix_find_static(MPG123_LIB mpg123)
foonix_find_static(SNDFILE_LIB sndfile)
foonix_find_static(OPENMPT_LIB openmpt)
foonix_find_static(GME_LIB gme)
foonix_find_static(ARCHIVE_LIB archive)

# Tagging / DSP / Analysis / Audio I/O
foonix_find_static(TAGLIB_LIB tag)
foonix_find_static(EBUR128_LIB ebur128)
foonix_find_static(SOUNDTOUCH_LIB SoundTouch)
foonix_find_static(SOXR_LIB soxr)
foonix_find_static(OBOE_LIB oboe)

set(FOONIX_LINK_LIBS "")

if(AVFORMAT_LIB AND AVCODEC_LIB AND AVUTIL_LIB AND SWRESAMPLE_LIB)
    target_compile_definitions(foonix_engine PRIVATE FOONIX_HAS_FFMPEG=1)
    list(APPEND FOONIX_LINK_LIBS "${AVFORMAT_LIB}")
    if(AVFILTER_LIB)
        list(APPEND FOONIX_LINK_LIBS "${AVFILTER_LIB}")
    endif()
    list(APPEND FOONIX_LINK_LIBS "${AVCODEC_LIB}" "${SWRESAMPLE_LIB}")
    if(SWSCALE_LIB)
        list(APPEND FOONIX_LINK_LIBS "${SWSCALE_LIB}")
    endif()
    list(APPEND FOONIX_LINK_LIBS "${AVUTIL_LIB}")
endif()

if(SNDFILE_LIB)
    target_compile_definitions(foonix_engine PRIVATE FOONIX_HAS_SNDFILE=1)
    list(APPEND FOONIX_LINK_LIBS "${SNDFILE_LIB}")
endif()

if(FLAC_LIB)
    target_compile_definitions(foonix_engine PRIVATE FOONIX_HAS_FLAC=1)
    if(FLACPP_LIB)
        list(APPEND FOONIX_LINK_LIBS "${FLACPP_LIB}")
    endif()
    list(APPEND FOONIX_LINK_LIBS "${FLAC_LIB}")
endif()

if(OPUS_LIB)
    target_compile_definitions(foonix_engine PRIVATE FOONIX_HAS_OPUS=1)
    list(APPEND FOONIX_LINK_LIBS "${OPUS_LIB}")
endif()

if(VORBISFILE_LIB AND VORBIS_LIB)
    target_compile_definitions(foonix_engine PRIVATE FOONIX_HAS_VORBIS=1)
    list(APPEND FOONIX_LINK_LIBS "${VORBISFILE_LIB}")
    if(VORBISENC_LIB)
        list(APPEND FOONIX_LINK_LIBS "${VORBISENC_LIB}")
    endif()
    list(APPEND FOONIX_LINK_LIBS "${VORBIS_LIB}")
endif()

if(OGG_LIB)
    target_compile_definitions(foonix_engine PRIVATE FOONIX_HAS_OGG=1)
    list(APPEND FOONIX_LINK_LIBS "${OGG_LIB}")
endif()

if(MP3LAME_LIB)
    list(APPEND FOONIX_LINK_LIBS "${MP3LAME_LIB}")
endif()

if(WAVPACK_LIB)
    list(APPEND FOONIX_LINK_LIBS "${WAVPACK_LIB}")
endif()

if(MPG123_LIB)
    target_compile_definitions(foonix_engine PRIVATE FOONIX_HAS_MPG123=1)
    list(APPEND FOONIX_LINK_LIBS "${MPG123_LIB}")
endif()

if(OPENMPT_LIB)
    target_compile_definitions(foonix_engine PRIVATE FOONIX_HAS_OPENMPT=1)
    list(APPEND FOONIX_LINK_LIBS "${OPENMPT_LIB}")
endif()

if(GME_LIB)
    target_compile_definitions(foonix_engine PRIVATE FOONIX_HAS_GME=1)
    list(APPEND FOONIX_LINK_LIBS "${GME_LIB}")
endif()

if(ARCHIVE_LIB)
    target_compile_definitions(foonix_engine PRIVATE FOONIX_HAS_LIBARCHIVE=1)
    list(APPEND FOONIX_LINK_LIBS "${ARCHIVE_LIB}")
endif()

if(TAGLIB_LIB)
    target_compile_definitions(foonix_engine PRIVATE FOONIX_HAS_TAGLIB=1)
    list(APPEND FOONIX_LINK_LIBS "${TAGLIB_LIB}")
endif()

if(EBUR128_LIB)
    target_compile_definitions(foonix_engine PRIVATE FOONIX_HAS_EBUR128=1)
    list(APPEND FOONIX_LINK_LIBS "${EBUR128_LIB}")
endif()

if(SOUNDTOUCH_LIB)
    target_compile_definitions(foonix_engine PRIVATE FOONIX_HAS_SOUNDTOUCH=1)
    list(APPEND FOONIX_LINK_LIBS "${SOUNDTOUCH_LIB}")
endif()

if(SOXR_LIB)
    target_compile_definitions(foonix_engine PRIVATE FOONIX_HAS_SOXR=1)
    list(APPEND FOONIX_LINK_LIBS "${SOXR_LIB}")
endif()

if(OBOE_LIB)
    target_compile_definitions(foonix_engine PRIVATE FOONIX_HAS_OBOE=1)
    list(APPEND FOONIX_LINK_LIBS "${OBOE_LIB}")
endif()

# Android platform & NDK system libraries
if(ANDROID)
    find_library(LOG_LIB log)
    find_library(AAUDIO_LIB aaudio)
    find_library(OPENSLES_LIB OpenSLES)
    find_library(ANDROID_LIB android)
    target_link_libraries(foonix_engine PRIVATE
        -Wl,--start-group
        ${FOONIX_LINK_LIBS}
        -Wl,--end-group
        ${LOG_LIB}
        ${AAUDIO_LIB}
        ${OPENSLES_LIB}
        ${ANDROID_LIB}
        z
        m
    )
    target_link_options(foonix_engine PRIVATE
        "-Wl,-z,max-page-size=16384"
        "-Wl,--gc-sections"
        "-Wl,-Bsymbolic"
        "-Wl,--exclude-libs,ALL"
    )
else()
    target_link_libraries(foonix_engine PRIVATE ${FOONIX_LINK_LIBS} z m)
endif()

target_compile_options(foonix_engine PRIVATE
    -O2
    -Wall
    -Wextra
    -Wno-unused-parameter
    -ffunction-sections
    -fdata-sections
)
