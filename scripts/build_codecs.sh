#!/usr/bin/env bash
set -euo pipefail

# Reproducible build script for libshrinklab_codecs.so (MozJPEG v4.1.5 + libwebp v1.6.0)
# across Android ABIs:
#   - arm64-v8a
#   - armeabi-v7a
#   - x86_64

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CPP_DIR="${ROOT_DIR}/app/src/main/cpp"
JNILIBS_DIR="${ROOT_DIR}/app/src/main/jniLibs"

NDK_VERSION="${NDK_VERSION:-27.3.13750724}"
CMAKE_VERSION="${CMAKE_VERSION:-3.31.6}"
ANDROID_API="${ANDROID_API:-24}"
ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-/opt/android/sdk}}"
NDK_HOME="${ANDROID_NDK_HOME:-${ANDROID_SDK_ROOT}/ndk/${NDK_VERSION}}"
CMAKE_HOME="${ANDROID_CMAKE_HOME:-${ANDROID_SDK_ROOT}/cmake/${CMAKE_VERSION}}"

CMAKE_BIN="${CMAKE_HOME}/bin/cmake"
NINJA_BIN="${CMAKE_HOME}/bin/ninja"

HOST_TAG="linux-x86_64"
case "$(uname -s)" in
  Darwin)
    HOST_TAG="darwin-x86_64"
    if [ ! -d "${NDK_HOME}/toolchains/llvm/prebuilt/${HOST_TAG}" ]; then
      HOST_TAG="darwin-arm64"
    fi
    ;;
esac

TOOLCHAIN="${NDK_HOME}/toolchains/llvm/prebuilt/${HOST_TAG}"
STRIP_BIN="${TOOLCHAIN}/bin/llvm-strip"
READELF_BIN="${TOOLCHAIN}/bin/llvm-readelf"

if [ ! -x "${CMAKE_BIN}" ] || [ ! -x "${NINJA_BIN}" ]; then
  echo "ERROR: CMake ${CMAKE_VERSION} / Ninja not found under ${CMAKE_HOME}" >&2
  exit 1
fi
if [ ! -d "${TOOLCHAIN}" ]; then
  echo "ERROR: Android NDK ${NDK_VERSION} toolchain not found at ${TOOLCHAIN}" >&2
  exit 1
fi

WORK_DIR="$(mktemp -d "${TMPDIR:-/tmp}/shrinklab-codecs-build.XXXXXX")"
trap 'rm -rf "${WORK_DIR}"' EXIT

JOBS="$(command -v nproc >/dev/null 2>&1 && nproc || sysctl -n hw.ncpu 2>/dev/null || echo 4)"

for ABI in arm64-v8a armeabi-v7a x86_64; do
  echo "=== Building libshrinklab_codecs.so for ${ABI} ==="
  BUILD_DIR="${WORK_DIR}/${ABI}"
  "${CMAKE_BIN}" -S "${CPP_DIR}" -B "${BUILD_DIR}" -G Ninja \
    -DCMAKE_MAKE_PROGRAM="${NINJA_BIN}" \
    -DCMAKE_TOOLCHAIN_FILE="${NDK_HOME}/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI="${ABI}" \
    -DANDROID_PLATFORM="android-${ANDROID_API}" \
    -DANDROID_STL=c++_static \
    -DCMAKE_BUILD_TYPE=Release

  "${CMAKE_BIN}" --build "${BUILD_DIR}" --target shrinklab_codecs -j "${JOBS}"

  mkdir -p "${JNILIBS_DIR}/${ABI}"
  OUT_SO="${JNILIBS_DIR}/${ABI}/libshrinklab_codecs.so"
  cp "${BUILD_DIR}/libshrinklab_codecs.so" "${OUT_SO}"
  "${STRIP_BIN}" --strip-unneeded "${OUT_SO}"

  echo "--- Verifying 16 KB ELF LOAD alignment (${ABI}) ---"
  "${READELF_BIN}" -l "${OUT_SO}" | grep "LOAD"
  JNI_COUNT="$("${READELF_BIN}" --dyn-syms "${OUT_SO}" | grep -c "Java_com_example" || true)"
  echo "Exported ShrinkLab JNI symbols (${ABI}): ${JNI_COUNT}"
  if [ "${JNI_COUNT}" -lt 7 ]; then
    echo "ERROR: Expected at least 7 exported JNI symbols in ${OUT_SO}, found ${JNI_COUNT}" >&2
    exit 1
  fi
  ls -lh "${OUT_SO}"
done

echo "=== MozJPEG + libwebp JNI build complete ==="
