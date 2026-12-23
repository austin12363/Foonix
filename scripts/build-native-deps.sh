#!/usr/bin/env bash
# ----------------------------------------------------------------------------
# build-native-deps.sh — cross-compile Foonix's native C/C++ dependencies for
# Android (API 26, NDK r27) as static libraries.
#
#   Usage: scripts/build-native-deps.sh [--abi=arm64-v8a|x86_64|all]
#                                       [--jobs=N] [--only=lib1,lib2]
#                                       [--force] [--clean]
#
# Output (per ABI):  native/third_party/prebuilt/<abi>/{include,lib}
# Sources:           native/third_party/src/<lib>        (gitignored)
# Downloads:         native/third_party/downloads        (gitignored, SHA-256 pinned)
# Build trees:       native/third_party/build/<abi>/<lib> (gitignored)
# Patches (opt.):    native/third_party/patches/<lib>/*.patch  (committed)
#
# Idempotent: every <lib>/<abi> pair gets a `.built` marker under
# build/<abi>/.markers/. Re-running skips finished libs. --force rebuilds.
# ----------------------------------------------------------------------------
set -euo pipefail

# ------------------------------- configuration ------------------------------
ANDROID_API=26
NDK_VERSION=27.2.12479018
export ANDROID_HOME="${ANDROID_HOME:-/home/austin/Android/Sdk}"
export ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-$ANDROID_HOME}"
export ANDROID_NDK_HOME="${ANDROID_NDK_HOME:-$ANDROID_HOME/ndk/$NDK_VERSION}"
SDK_CMAKE_BIN="$ANDROID_HOME/cmake/3.22.1/bin"
[ -d "$SDK_CMAKE_BIN" ] && export PATH="$SDK_CMAKE_BIN:$PATH"

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
REAL_TP="$ROOT/native/third_party"

# Autotools, libtool, FFmpeg configure and pkg-config break on spaces in paths
# (e.g. "Fooyin mobile"). Expose native/third_party through a temporary
# space-free symlink for the duration of the run; .pc files are made relocatable
# via ${pcfiledir}/../.. and .cmake files are rewritten back to $REAL_TP on exit.
mkdir -p "$REAL_TP"
WS_LINK="/tmp/foonix-ndep-$$"
ln -sfn "$REAL_TP" "$WS_LINK"

finalize_and_cleanup() {
  local abi f
  for abi in arm64-v8a x86_64; do
    if [ -d "$REAL_TP/prebuilt/$abi/lib/cmake" ]; then
      while IFS= read -r -d '' f; do
        sed -i "s|$WS_LINK|$REAL_TP|g" "$f"
      done < <(find "$REAL_TP/prebuilt/$abi/lib/cmake" -name '*.cmake' -print0)
    fi
  done
  rm -f "$WS_LINK"
}
trap finalize_and_cleanup EXIT

TP="$WS_LINK"
DL="$TP/downloads"
SRC="$TP/src"
BUILD="$TP/build"
PREBUILT="$TP/prebuilt"
PATCHES="$TP/patches"

TOOLCHAIN="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64"
CMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake"

ABI_ARG=all
JOBS="$(nproc)"
FORCE=0
CLEAN=0
ONLY=""

# --------------------------- pinned source archives -------------------------
# name|archive filename|URL|SHA-256|source dir name (after extraction)
SOURCES=(
"libogg|libogg-1.3.5.tar.xz|https://downloads.xiph.org/releases/ogg/libogg-1.3.5.tar.xz|c4d91be36fc8e54deae7575241e03f4211eb102afb3fc0775fbbc1b740016705"
"libvorbis|libvorbis-1.3.7.tar.xz|https://downloads.xiph.org/releases/vorbis/libvorbis-1.3.7.tar.xz|b33cc4934322bcbf6efcbacf49e3ca01aadbea4114ec9589d1b1e9d20f72954b"
"flac|flac-1.4.3.tar.xz|https://downloads.xiph.org/releases/flac/flac-1.4.3.tar.xz|6c58e69cd22348f441b861092b825e591d0b822e106de6eb0ee4d05d27205b70"
"opus|opus-1.5.2.tar.gz|https://downloads.xiph.org/releases/opus/opus-1.5.2.tar.gz|65c1d2f78b9f2fb20082c38cbe47c951ad5839345876e46941612ee87f9a7ce1"
"lame|lame-3.100.tar.gz|https://downloads.sourceforge.net/project/lame/lame/3.100/lame-3.100.tar.gz|ddfe36cab873794038ae2c1210557ad34857a4b6bdc515785d1da9e175b1da1e"
"wavpack|wavpack-5.7.0.tar.xz|https://github.com/dbry/WavPack/releases/download/5.7.0/wavpack-5.7.0.tar.xz|e81510fd9ec5f309f58d5de83e9af6c95e267a13753d7e0bbfe7b91273a88bee"
"ffmpeg|ffmpeg-7.1.tar.xz|https://ffmpeg.org/releases/ffmpeg-7.1.tar.xz|40973d44970dbc83ef302b0609f2e74982be2d85916dd2ee7472d30678a7abe6"
"utfcpp|utfcpp-4.0.6.tar.gz|https://github.com/nemtrif/utfcpp/archive/refs/tags/v4.0.6.tar.gz|6920a6a5d6a04b9a89b2a89af7132f8acefd46e0c2a7b190350539e9213816c0"
"taglib|taglib-2.0.2.tar.gz|https://taglib.org/releases/taglib-2.0.2.tar.gz|0de288d7fe34ba133199fd8512f19cc1100196826eafcb67a33b224ec3a59737"
"libebur128|libebur128-1.2.6.tar.gz|https://github.com/jiixyj/libebur128/archive/refs/tags/v1.2.6.tar.gz|baa7fc293a3d4651e244d8022ad03ab797ca3c2ad8442c43199afe8059faa613"
"soundtouch|soundtouch-2.3.3.tar.gz|https://www.surina.net/soundtouch/soundtouch-2.3.3.tar.gz|43b23dfac2f64a3aff55d64be096ffc7b73842c3f5665caff44975633a975a99"
"libsoxr|soxr-0.1.3-Source.tar.xz|https://downloads.sourceforge.net/project/soxr/soxr-0.1.3-Source.tar.xz|b111c15fdc8c029989330ff559184198c161100a59312f5dc19ddeb9b5a15889"
"mpg123|mpg123-1.32.10.tar.bz2|https://downloads.sourceforge.net/project/mpg123/mpg123/1.32.10/mpg123-1.32.10.tar.bz2|87b2c17fe0c979d3ef38eeceff6362b35b28ac8589fbf1854b5be75c9ab6557c"
"libsndfile|libsndfile-1.2.2.tar.xz|https://github.com/libsndfile/libsndfile/releases/download/1.2.2/libsndfile-1.2.2.tar.xz|3799ca9924d3125038880367bf1468e53a1b7e3686a934f098b7e1d286cdb80e"
"libopenmpt|libopenmpt-0.7.13.tar.gz|https://lib.openmpt.org/files/libopenmpt/src/libopenmpt-0.7.13+release.autotools.tar.gz|dcd7cde4f9c498eb496c4556e1c1b81353e2a74747e8270a42565117ea42e1f1"
"libgme|libgme-0.6.3.tar.gz|https://github.com/libgme/game-music-emu/archive/refs/tags/0.6.3.tar.gz|4c5a7614acaea44e5cb1423817d2889deb82674ddbc4e3e1291614304b86fca0"
"libarchive|libarchive-3.7.7.tar.xz|https://github.com/libarchive/libarchive/releases/download/v3.7.7/libarchive-3.7.7.tar.xz|879acd83c3399c7caaee73fe5f7418e06087ab2aaf40af3e99b9e29beb29faee"
"oboe|oboe-1.9.3.tar.gz|https://github.com/google/oboe/archive/refs/tags/1.9.3.tar.gz|9d2486b74bd396d9d9112625077d5eb656fd6942392dc25ebf222b184ff4eb61"
)

# Build order matters: dependencies first.
LIBS=(libogg libvorbis flac opus lame wavpack ffmpeg taglib libebur128
      soundtouch libsoxr mpg123 libsndfile libopenmpt libgme libarchive oboe)

# --------------------------------- helpers ----------------------------------
log()  { printf '\n\033[1;34m==> %s\033[0m\n' "$*"; }
warn() { printf '\033[1;33mWARN: %s\033[0m\n' "$*" >&2; }
die()  { printf '\033[1;31mERROR: %s\033[0m\n' "$*" >&2; exit 1; }

usage() { sed -n '2,16p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'; exit "${1:-0}"; }

for arg in "$@"; do
  case "$arg" in
    --abi=*)  ABI_ARG="${arg#*=}" ;;
    --jobs=*) JOBS="${arg#*=}" ;;
    --only=*) ONLY="${arg#*=}" ;;
    --force)  FORCE=1 ;;
    --clean)  CLEAN=1 ;;
    -h|--help) usage 0 ;;
    *) echo "Unknown argument: $arg" >&2; usage 1 ;;
  esac
done

case "$ABI_ARG" in
  all) ABIS=(arm64-v8a x86_64) ;;
  arm64-v8a|x86_64) ABIS=("$ABI_ARG") ;;
  *) die "Unsupported --abi=$ABI_ARG (use arm64-v8a, x86_64 or all)" ;;
esac
[[ "$JOBS" =~ ^[0-9]+$ ]] && [ "$JOBS" -ge 1 ] || die "--jobs must be a positive integer"

[ -d "$TOOLCHAIN" ] || die "NDK toolchain not found at $TOOLCHAIN (set ANDROID_NDK_HOME)"
[ -f "$CMAKE_TOOLCHAIN_FILE" ] || die "NDK CMake toolchain file missing"
for t in curl tar xz bzip2 make perl patch pkg-config cmake ninja sha256sum; do
  command -v "$t" >/dev/null 2>&1 || die "Required host tool missing: $t"
done

want_lib() { # honour --only
  [ -z "$ONLY" ] && return 0
  [[ ",$ONLY," == *",$1,"* ]]
}

src_field() { # <name> <field-index 2..4>
  local e
  for e in "${SOURCES[@]}"; do
    if [ "${e%%|*}" = "$1" ]; then echo "$e" | cut -d'|' -f"$2"; return 0; fi
  done
  die "unknown source $1"
}

# ------------------------------ fetch + extract -----------------------------
fetch_and_extract() {
  local name="$1" file url sha
  file="$(src_field "$name" 2)"; url="$(src_field "$name" 3)"; sha="$(src_field "$name" 4)"
  mkdir -p "$DL" "$SRC"
  if [ ! -s "$DL/$file" ]; then
    log "Downloading $file"
    curl -fL --retry 3 --retry-delay 3 -sS -o "$DL/$file.part" "$url"
    mv "$DL/$file.part" "$DL/$file"
  fi
  echo "$sha  $DL/$file" | sha256sum -c --quiet - \
    || die "SHA-256 mismatch for $file (expected $sha). Delete it and re-run, or review the pin."
  if [ ! -f "$SRC/$name/.extracted" ]; then
    log "Extracting $name"
    rm -rf "$SRC/$name"; mkdir -p "$SRC/$name"
    tar -xf "$DL/$file" -C "$SRC/$name" --strip-components=1
    if [ -d "$PATCHES/$name" ]; then
      local p
      for p in "$PATCHES/$name"/*.patch; do
        [ -e "$p" ] || continue
        log "Applying patch $(basename "$p") to $name"
        patch -p1 -d "$SRC/$name" < "$p"
      done
    fi
    touch "$SRC/$name/.extracted"
  fi
}

# ------------------------------ per-ABI environment -------------------------
setup_abi_env() {
  ABI="$1"
  case "$ABI" in
    arm64-v8a) TRIPLE=aarch64-linux-android; FFARCH=aarch64; MPG_CPU=neon64 ;;
    x86_64)    TRIPLE=x86_64-linux-android;  FFARCH=x86_64;  MPG_CPU=x86-64 ;;
  esac
  PREFIX="$PREBUILT/$ABI"
  BDIR="$BUILD/$ABI"
  MARKERS="$BDIR/.markers"
  mkdir -p "$PREFIX/include" "$PREFIX/lib/pkgconfig" "$BDIR" "$MARKERS"

  export CC="$TOOLCHAIN/bin/${TRIPLE}${ANDROID_API}-clang"
  export CXX="$TOOLCHAIN/bin/${TRIPLE}${ANDROID_API}-clang++"
  export AR="$TOOLCHAIN/bin/llvm-ar"
  export RANLIB="$TOOLCHAIN/bin/llvm-ranlib"
  export NM="$TOOLCHAIN/bin/llvm-nm"
  export STRIP="$TOOLCHAIN/bin/llvm-strip"
  export READELF="$TOOLCHAIN/bin/llvm-readelf"
  export OBJDUMP="$TOOLCHAIN/bin/llvm-objdump"
  export CFLAGS="-O2 -fPIC -ffunction-sections -fdata-sections -DANDROID"
  export CXXFLAGS="$CFLAGS"
  export CPPFLAGS="-I$PREFIX/include"
  export LDFLAGS="-L$PREFIX/lib"
  # Only look at our own cross-built .pc files, never the host's.
  export PKG_CONFIG_LIBDIR="$PREFIX/lib/pkgconfig"
  unset PKG_CONFIG_PATH || true
  export PKG_CONFIG_SYSROOT_DIR=""
}

CMAKE_COMMON=()
cmake_common_args() {
  CMAKE_COMMON=(
    -G Ninja
    -DCMAKE_TOOLCHAIN_FILE="$CMAKE_TOOLCHAIN_FILE"
    -DANDROID_ABI="$ABI"
    -DANDROID_PLATFORM="android-$ANDROID_API"
    -DANDROID_STL=c++_static
    -DCMAKE_BUILD_TYPE=Release
    -DCMAKE_INSTALL_PREFIX="$PREFIX"
    -DCMAKE_PREFIX_PATH="$PREFIX"
    -DCMAKE_FIND_ROOT_PATH="$PREFIX"
    -DCMAKE_FIND_ROOT_PATH_MODE_PACKAGE=BOTH
    -DCMAKE_FIND_ROOT_PATH_MODE_LIBRARY=BOTH
    -DCMAKE_FIND_ROOT_PATH_MODE_INCLUDE=BOTH
    -DCMAKE_POSITION_INDEPENDENT_CODE=ON
    -DBUILD_SHARED_LIBS=OFF
    -DPKG_CONFIG_EXECUTABLE="$(command -v pkg-config)"
    -DCMAKE_POLICY_DEFAULT_CMP0077=NEW
    -DCMAKE_POLICY_VERSION_MINIMUM=3.5
  )
}

# cmake_build <name> [extra cmake args...]   (source dir = $SRC/<name>[/$SUBDIR])
relocate_metadata() {
  # Make every .pc file relocatable (${pcfiledir}/../..) so pkg-config never
  # emits space-containing or stale /tmp symlink paths, and drop .la files.
  local pc
  if [ -d "$PREFIX/lib/pkgconfig" ]; then
    for pc in "$PREFIX/lib/pkgconfig"/*.pc; do
      [ -f "$pc" ] || continue
      sed -i \
        -e "s|^prefix=.*|prefix=\${pcfiledir}/../..|" \
        -e "s|^exec_prefix=.*|exec_prefix=\${prefix}|" \
        -e "s|^libdir=.*|libdir=\${prefix}/lib|" \
        -e "s|^includedir=.*|includedir=\${prefix}/include|" \
        -e "s|-L/tmp/foonix-ndep-[0-9]*/prebuilt/$ABI/lib\(/pkgconfig/\.\./\.\./lib\)\?|-L\${libdir}|g" \
        -e "s|-I/tmp/foonix-ndep-[0-9]*/prebuilt/$ABI/include|-I\${includedir}|g" \
        "$pc"
    done
  fi
  rm -f "$PREFIX/lib"/*.la
}

cmake_build() {
  local name="$1"; shift
  local sdir="$SRC/$name${SUBDIR:+/$SUBDIR}" bdir="$BDIR/$name"
  rm -rf "$bdir"; mkdir -p "$bdir"
  cmake_common_args
  cmake -S "$sdir" -B "$bdir" "${CMAKE_COMMON[@]}" "$@"
  cmake --build "$bdir" -j "$JOBS"
  cmake --install "$bdir"
  relocate_metadata
}

# autotools_build <name> [extra configure args...]  (out-of-tree)
autotools_build() {
  local name="$1"; shift
  local bdir="$BDIR/$name"
  rm -rf "$bdir"; mkdir -p "$bdir"
  ( cd "$bdir"
    "$SRC/$name/configure" --host="$TRIPLE" --prefix="$PREFIX" \
      --enable-static --disable-shared --with-pic "$@"
    make -j"$JOBS"
    make install )
  relocate_metadata
}

# ----------------------------- library recipes ------------------------------
build_libogg() { SUBDIR= cmake_build libogg -DINSTALL_DOCS=OFF -DBUILD_TESTING=OFF; }

build_libvorbis() {
  SUBDIR= cmake_build libvorbis -DOGG_ROOT="$PREFIX" -DBUILD_TESTING=OFF
  # libvorbis 1.3.7 CMake omits -lm from Libs.private in vorbis.pc.
  if [ -f "$PREFIX/lib/pkgconfig/vorbis.pc" ]; then
    sed -i 's|^Libs.private:[[:space:]]*$|Libs.private: -lm|' "$PREFIX/lib/pkgconfig/vorbis.pc"
  fi
}

build_flac() {
  SUBDIR= cmake_build flac -DBUILD_CXXLIBS=ON -DBUILD_PROGRAMS=OFF -DBUILD_EXAMPLES=OFF \
    -DBUILD_TESTING=OFF -DBUILD_DOCS=OFF -DINSTALL_MANPAGES=OFF -DWITH_OGG=ON \
    -DWITH_FORTIFY_SOURCE=OFF -DWITH_STACK_PROTECTOR=OFF
}

build_opus() {
  autotools_build opus --disable-doc --disable-extra-programs --enable-rtcd
}

build_lame() {
  autotools_build lame --disable-frontend --disable-gtktest --disable-nasm --disable-dependency-tracking
}

build_wavpack() {
  SUBDIR= cmake_build wavpack -DWAVPACK_BUILD_PROGRAMS=OFF -DWAVPACK_BUILD_DOCS=OFF \
    -DWAVPACK_INSTALL_DOCS=OFF -DWAVPACK_ENABLE_ASM=OFF -DWAVPACK_ENABLE_LEGACY=ON \
    -DWAVPACK_INSTALL_CMAKE_MODULE=OFF -DWAVPACK_INSTALL_PKGCONFIG_MODULE=ON \
    -DBUILD_TESTING=OFF
}

build_ffmpeg() {
  local bdir="$BDIR/ffmpeg" arch_args=()
  rm -rf "$bdir"; mkdir -p "$bdir"
  case "$ABI" in
    arm64-v8a) arch_args=(--enable-neon --enable-asm) ;;
    x86_64)    arch_args=(--disable-x86asm) ;;  # no nasm/yasm on the host
  esac
  ( cd "$bdir"
    "$SRC/ffmpeg/configure" \
      --prefix="$PREFIX" \
      --target-os=android --arch="$FFARCH" --enable-cross-compile \
      --cc="$CC" --cxx="$CXX" --ar="$AR" --ranlib="$RANLIB" --nm="$NM" --strip="$STRIP" \
      --pkg-config="$(command -v pkg-config)" --pkg-config-flags=--static \
      --sysroot="$TOOLCHAIN/sysroot" \
      --extra-cflags="-O2 -fPIC -DANDROID -I$PREFIX/include" \
      --extra-ldflags="-L$PREFIX/lib" \
      --extra-libs="-lm" \
      --enable-pic --enable-static --disable-shared \
      --disable-programs --disable-doc --disable-debug --disable-avdevice \
      --disable-autodetect --enable-zlib \
      --enable-swresample --enable-avfilter --enable-avformat --enable-avcodec \
      --enable-libmp3lame --enable-libopus --enable-libvorbis \
      "${arch_args[@]}"
    make -j"$JOBS"
    make install )
  relocate_metadata
}

build_taglib() {
  SUBDIR= cmake_build taglib -DBUILD_TESTING=OFF -DBUILD_EXAMPLES=OFF -DBUILD_BINDINGS=OFF \
    -DWITH_ZLIB=ON -DVISIBILITY_HIDDEN=ON -Dutf8cpp_INCLUDE_DIR="$SRC/utfcpp/source"
}

build_libebur128() {
  SUBDIR= cmake_build libebur128 -DENABLE_INTERNAL_QUEUE_H=ON -DENABLE_TESTS=OFF
}

build_soundtouch() {
  SUBDIR= cmake_build soundtouch -DSOUNDSTRETCH=OFF -DSOUNDTOUCH_DLL=OFF -DOPENMP=OFF
}

build_libsoxr() {
  SUBDIR= cmake_build libsoxr -DBUILD_TESTS=OFF -DBUILD_EXAMPLES=OFF -DWITH_OPENMP=OFF \
    -DWITH_LSR_BINDINGS=OFF -DWITH_DEV_TRACE=OFF
  if [ -f "$PREFIX/lib/pkgconfig/soxr.pc" ] && ! grep -q '^libdir=' "$PREFIX/lib/pkgconfig/soxr.pc"; then
    local tmp="$PREFIX/lib/pkgconfig/soxr.pc.tmp"
    { printf 'prefix=${pcfiledir}/../..\nlibdir=${prefix}/lib\nincludedir=${prefix}/include\n\n'
      cat "$PREFIX/lib/pkgconfig/soxr.pc"; } > "$tmp" && mv "$tmp" "$PREFIX/lib/pkgconfig/soxr.pc"
  fi
}

build_mpg123() {
  autotools_build mpg123 --disable-components --enable-libmpg123 --with-cpu="$MPG_CPU" \
    --disable-dependency-tracking
}

build_libsndfile() {
  SUBDIR= cmake_build libsndfile -DBUILD_PROGRAMS=OFF -DBUILD_EXAMPLES=OFF -DBUILD_TESTING=OFF \
    -DBUILD_REGTEST=OFF -DENABLE_CPACK=OFF -DENABLE_PACKAGE_CONFIG=OFF \
    -DINSTALL_PKGCONFIG_MODULE=ON -DENABLE_EXTERNAL_LIBS=ON -DENABLE_MPEG=ON \
    -DBUILD_SHARED_LIBS=OFF
}

build_libopenmpt() {
  autotools_build libopenmpt --disable-openmpt123 --disable-examples --disable-tests \
    --disable-doxygen-doc --disable-doxygen-html \
    --without-mpg123 --without-ogg --without-vorbis --without-vorbisfile \
    --without-portaudio --without-portaudiocpp \
    --without-sndfile --without-flac --without-zlib --disable-dependency-tracking
}

build_libgme() {
  SUBDIR= cmake_build libgme -DENABLE_UBSAN=OFF -DBUILD_SHARED_LIBS=OFF
}

build_libarchive() {
  SUBDIR= cmake_build libarchive \
    -DENABLE_ZLIB=ON -DENABLE_BZip2=OFF -DENABLE_LZMA=OFF -DENABLE_ZSTD=OFF -DENABLE_LZ4=OFF \
    -DENABLE_LZO=OFF -DENABLE_LIBB2=OFF -DENABLE_OPENSSL=OFF -DENABLE_MBEDTLS=OFF \
    -DENABLE_NETTLE=OFF -DENABLE_LIBXML2=OFF -DENABLE_EXPAT=OFF -DENABLE_ICONV=OFF \
    -DENABLE_PCREPOSIX=OFF -DENABLE_PCRE2POSIX=OFF -DENABLE_CNG=OFF \
    -DENABLE_ACL=OFF -DENABLE_XATTR=OFF -DENABLE_TAR=OFF -DENABLE_CPIO=OFF \
    -DENABLE_CAT=OFF -DENABLE_UNZIP=OFF -DENABLE_TEST=OFF -DENABLE_COVERAGE=OFF \
    -DENABLE_INSTALL=ON
}

# oboe 1.9.3: static liboboe.a + include/oboe (no Prefab needed; the upstream
# CMake `install()` puts the archive in lib/<abi>/liboboe.a, so link it at
# lib/liboboe.a for uniform discovery).
build_oboe() {
  SUBDIR= cmake_build oboe -DBUILD_SHARED_LIBS=OFF
  if [ -f "$PREFIX/lib/$ABI/liboboe.a" ]; then
    ln -sf "$ABI/liboboe.a" "$PREFIX/lib/liboboe.a"
  fi
}

# --------------------------------- driver -----------------------------------
build_one() {
  local lib="$1" marker="$MARKERS/$1.built"
  if [ "$FORCE" = 0 ] && [ -f "$marker" ]; then
    echo "[skip] $lib ($ABI) already built"; return 0
  fi
  log "Building $lib for $ABI"
  rm -f "$marker"
  local logfile="$BDIR/$lib.log"
  # Tee the full output to a per-lib log; fail the whole script on error.
  set +eo pipefail
  ( set -euo pipefail; "build_$lib" ) 2>&1 | tee "$logfile" | tail -n 25
  local rc="${PIPESTATUS[0]}"
  set -eo pipefail
  [ "$rc" -eq 0 ] || die "$lib ($ABI) failed — see $logfile"
  touch "$marker"
}

main() {
  if [ "$CLEAN" = 1 ]; then
    log "Cleaning build trees and prebuilt output"
    rm -rf "$BUILD" "$PREBUILT"
  fi
  local lib abi
  for lib in "${LIBS[@]}"; do want_lib "$lib" && fetch_and_extract "$lib"; done
  if want_lib taglib; then fetch_and_extract utfcpp; fi
  for abi in "${ABIS[@]}"; do
    setup_abi_env "$abi"
    relocate_metadata
    if [ -f "$PREFIX/lib/pkgconfig/vorbis.pc" ]; then
      sed -i 's|^Libs.private:[[:space:]]*$|Libs.private: -lm|' "$PREFIX/lib/pkgconfig/vorbis.pc"
    fi
    log "ABI $abi  (triple $TRIPLE, API $ANDROID_API, jobs $JOBS)"
    for lib in "${LIBS[@]}"; do
      want_lib "$lib" && build_one "$lib"
    done
  done
  log "Done. Prebuilt output in $REAL_TP/prebuilt"
}

main
