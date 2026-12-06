cmake_minimum_required(VERSION 3.22.1)
project(shrinklab_codecs LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_C_STANDARD 11)

include(ExternalProject)

set(SHRINKLAB_SIZE_C_FLAGS "-Os -ffunction-sections -fdata-sections -fvisibility=hidden")
set(SHRINKLAB_SIZE_CXX_FLAGS "-Os -ffunction-sections -fdata-sections -fvisibility=hidden -fvisibility-inlines-hidden")

set(CMAKE_C_FLAGS "${CMAKE_C_FLAGS} ${SHRINKLAB_SIZE_C_FLAGS}")
set(CMAKE_CXX_FLAGS "${CMAKE_CXX_FLAGS} ${SHRINKLAB_SIZE_CXX_FLAGS}")

# ---------------------------------------------------------------------------
# 1. MozJPEG v4.1.5 (static library only, built via ExternalProject_Add as
#    required by libjpeg-turbo/MozJPEG CMakeLists.txt)
# ---------------------------------------------------------------------------
if(ANDROID_ABI STREQUAL "x86_64" OR ANDROID_ABI STREQUAL "x86")
    find_program(SHRINKLAB_NASM NAMES nasm yasm)
    if(SHRINKLAB_NASM)
        set(MOZJPEG_WITH_SIMD ON)
    else()
        message(STATUS "ShrinkLab: NASM/YASM not found; building MozJPEG for ${ANDROID_ABI} with scalar C fallback")
        set(MOZJPEG_WITH_SIMD OFF)
    endif()
else()
    set(MOZJPEG_WITH_SIMD ON)
endif()

set(MOZJPEG_SOURCE_DIR "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mozjpeg")
set(MOZJPEG_BINARY_DIR "${CMAKE_CURRENT_BINARY_DIR}/mozjpeg-build")
set(MOZJPEG_STATIC_LIB "${MOZJPEG_BINARY_DIR}/libjpeg.a")
file(MAKE_DIRECTORY "${MOZJPEG_BINARY_DIR}")

set(MOZJPEG_CMAKE_ARGS
    "-DCMAKE_TOOLCHAIN_FILE=${CMAKE_TOOLCHAIN_FILE}"
    "-DANDROID_ABI=${ANDROID_ABI}"
    "-DANDROID_PLATFORM=${ANDROID_PLATFORM}"
    "-DANDROID_STL=${ANDROID_STL}"
    "-DCMAKE_BUILD_TYPE=Release"
    "-DCMAKE_MAKE_PROGRAM=${CMAKE_MAKE_PROGRAM}"
    "-DCMAKE_POSITION_INDEPENDENT_CODE=ON"
    "-DCMAKE_C_FLAGS=${SHRINKLAB_SIZE_C_FLAGS}"
    "-DENABLE_SHARED=OFF"
    "-DENABLE_STATIC=ON"
    "-DWITH_TURBOJPEG=OFF"
    "-DPNG_SUPPORTED=OFF"
    "-DWITH_JAVA=OFF"
    "-DWITH_ARITH_ENC=OFF"
    "-DWITH_ARITH_DEC=OFF"
    "-DWITH_SIMD=${MOZJPEG_WITH_SIMD}"
)

if(SHRINKLAB_NASM)
    list(APPEND MOZJPEG_CMAKE_ARGS "-DCMAKE_ASM_NASM_COMPILER=${SHRINKLAB_NASM}")
endif()

ExternalProject_Add(
    mozjpeg_ext
    SOURCE_DIR "${MOZJPEG_SOURCE_DIR}"
    BINARY_DIR "${MOZJPEG_BINARY_DIR}"
    CMAKE_GENERATOR "${CMAKE_GENERATOR}"
    CMAKE_ARGS ${MOZJPEG_CMAKE_ARGS}
    BUILD_COMMAND "${CMAKE_COMMAND}" --build "${MOZJPEG_BINARY_DIR}" --target jpeg-static
    INSTALL_COMMAND ""
    BUILD_BYPRODUCTS "${MOZJPEG_STATIC_LIB}"
    USES_TERMINAL_BUILD TRUE
)

add_library(mozjpeg_static STATIC IMPORTED)
set_target_properties(
    mozjpeg_static
    PROPERTIES
    IMPORTED_LOCATION "${MOZJPEG_STATIC_LIB}"
)
add_dependencies(mozjpeg_static mozjpeg_ext)

# ---------------------------------------------------------------------------
# 2. libwebp v1.6.0 (static encoder only; demux/mux & CLI tools disabled to
#    keep native library footprint minimal — animated WebP is rejected cleanly
#    at the binary header inspection stage)
# ---------------------------------------------------------------------------
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(WEBP_BUILD_ANIM_UTILS OFF CACHE BOOL "" FORCE)
set(WEBP_BUILD_CWEBP OFF CACHE BOOL "" FORCE)
set(WEBP_BUILD_DWEBP OFF CACHE BOOL "" FORCE)
set(WEBP_BUILD_GIF2WEBP OFF CACHE BOOL "" FORCE)
set(WEBP_BUILD_IMG2WEBP OFF CACHE BOOL "" FORCE)
set(WEBP_BUILD_VWEBP OFF CACHE BOOL "" FORCE)
set(WEBP_BUILD_WEBPINFO OFF CACHE BOOL "" FORCE)
set(WEBP_BUILD_WEBPMUX OFF CACHE BOOL "" FORCE)
set(WEBP_BUILD_EXTRAS OFF CACHE BOOL "" FORCE)
set(WEBP_BUILD_LIBWEBPMUX OFF CACHE BOOL "" FORCE)
set(WEBP_BUILD_LIBWEBPDEMUX OFF CACHE BOOL "" FORCE)
set(WEBP_ENABLE_SIMD ON CACHE BOOL "" FORCE)

add_subdirectory(third_party/libwebp EXCLUDE_FROM_ALL)

# ---------------------------------------------------------------------------
# 3. ShrinkLab JNI Bridge Shared Library (libshrinklab_codecs.so)
# ---------------------------------------------------------------------------
add_library(
    shrinklab_codecs
    SHARED
    shrinklab_codecs.cpp
)
add_dependencies(shrinklab_codecs mozjpeg_ext)

target_include_directories(
    shrinklab_codecs
    PRIVATE
    ${MOZJPEG_SOURCE_DIR}
    ${MOZJPEG_BINARY_DIR}
    ${CMAKE_CURRENT_SOURCE_DIR}/third_party/libwebp/src
)

# Dead-code elimination + 16 KB ELF page alignment for Android 15+ devices
target_link_options(
    shrinklab_codecs
    PRIVATE
    "-Wl,--gc-sections"
    "-Wl,--exclude-libs,ALL"
    "-Wl,-z,max-page-size=16384"
)

find_library(log-lib log)

target_link_libraries(
    shrinklab_codecs
    PRIVATE
    mozjpeg_static
    webp
    ${log-lib}
)
