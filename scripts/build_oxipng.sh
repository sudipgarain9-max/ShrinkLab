#!/usr/bin/env bash
set -euo pipefail

# Reproducible build script for liboxipng_jni.so across Android ABIs:
#   - arm64-v8a    (aarch64-linux-android)
#   - armeabi-v7a  (armv7-linux-androideabi)
#   - x86_64       (x86_64-linux-android)

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CRATE_DIR="${ROOT_DIR}/native/oxipng_jni"
JNILIBS_DIR="${ROOT_DIR}/app/src/main/jniLibs"

NDK_VERSION="${NDK_VERSION:-27.3.13750724}"
ANDROID_API="${ANDROID_API:-24}"
ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-/opt/android/sdk}}"
NDK_HOME="${ANDROID_NDK_HOME:-${ANDROID_SDK_ROOT}/ndk/${NDK_VERSION}}"

if [ -f "${HOME}/.cargo/env" ]; then
  # shellcheck disable=SC1090
  source "${HOME}/.cargo/env"
fi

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
if [ ! -d "${TOOLCHAIN}" ]; then
  echo "ERROR: Android NDK toolchain not found at ${TOOLCHAIN}" >&2
  exit 1
fi

build_abi() {
  local abi="$1"
  local rust_target="$2"
  local clang_prefix="$3"

  echo "=== Building liboxipng_jni.so for ${abi} (${rust_target}) ==="

  local cc_bin="${TOOLCHAIN}/bin/${clang_prefix}${ANDROID_API}-clang"
  local ar_bin="${TOOLCHAIN}/bin/llvm-ar"
  local ranlib_bin="${TOOLCHAIN}/bin/llvm-ranlib"

  local target_upper
  target_upper="$(echo "${rust_target}" | tr '[:lower:]-' '[:upper:]_')"
  local target_under
  target_under="$(echo "${rust_target}" | tr '-' '_')"

  mkdir -p "${JNILIBS_DIR}/${abi}"

  (
    cd "${CRATE_DIR}"
    export "CARGO_TARGET_${target_upper}_LINKER=${cc_bin}"
    export "CC_${target_under}=${cc_bin}"
    export "AR_${target_under}=${ar_bin}"
    export "RANLIB_${target_under}=${ranlib_bin}"
    # 16 KB page-size alignment for Android 15+ compatibility
    export "CARGO_TARGET_${target_upper}_RUSTFLAGS=-C link-arg=-Wl,-z,max-page-size=16384"

    cargo build --release --target "${rust_target}"
  )

  cp "${CRATE_DIR}/target/${rust_target}/release/liboxipng_jni.so" "${JNILIBS_DIR}/${abi}/liboxipng_jni.so"
  "${TOOLCHAIN}/bin/llvm-strip" --strip-unneeded "${JNILIBS_DIR}/${abi}/liboxipng_jni.so" || true
  ls -lh "${JNILIBS_DIR}/${abi}/liboxipng_jni.so"
}

build_abi "arm64-v8a" "aarch64-linux-android" "aarch64-linux-android"
build_abi "armeabi-v7a" "armv7-linux-androideabi" "armv7a-linux-androideabi"
build_abi "x86_64" "x86_64-linux-android" "x86_64-linux-android"

echo "=== OxiPNG JNI build complete ==="
