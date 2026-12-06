#include <jni.h>
#include <android/log.h>
#include <csetjmp>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <limits>
#include <string>
#include <vector>

extern "C" {
#include "jpeglib.h"
#include "jerror.h"
#include "webp/encode.h"
}

#define LOG_TAG "ShrinkLabCodecs"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

struct SafeJpegErrorMgr {
    jpeg_error_mgr pub;
    jmp_buf setjmp_buffer;
    char message[JMSG_LENGTH_MAX];
};

void safe_jpeg_error_exit(j_common_ptr cinfo) {
    auto* myerr = reinterpret_cast<SafeJpegErrorMgr*>(cinfo->err);
    (*cinfo->err->format_message)(cinfo, myerr->message);
    LOGE("MozJPEG error: %s", myerr->message);
    longjmp(myerr->setjmp_buffer, 1);
}

void throwJavaException(JNIEnv* env, const char* className, const std::string& msg) {
    jclass exClass = env->FindClass(className);
    if (exClass != nullptr) {
        env->ThrowNew(exClass, msg.c_str());
        env->DeleteLocalRef(exClass);
    }
}

bool computeCheckedRgbaSize(jint width, jint height, size_t* outRgbaBytes) {
    if (width <= 0 || height <= 0) return false;
    const uint64_t w = static_cast<uint64_t>(width);
    const uint64_t h = static_cast<uint64_t>(height);
    if (w > 65536ULL || h > 65536ULL) return false;
    const uint64_t bytes = w * h * 4ULL;
    if (bytes > static_cast<uint64_t>(std::numeric_limits<jsize>::max())) return false;
    *outRgbaBytes = static_cast<size_t>(bytes);
    return true;
}

jbyteArray toJavaByteArray(JNIEnv* env, const uint8_t* data, size_t size) {
    if (size > static_cast<size_t>(std::numeric_limits<jsize>::max())) {
        throwJavaException(env, "java/lang/OutOfMemoryError", "Encoded image exceeds JNI array size limit");
        return nullptr;
    }
    jbyteArray out = env->NewByteArray(static_cast<jsize>(size));
    if (out == nullptr || env->ExceptionCheck()) {
        return nullptr;
    }
    if (size > 0 && data != nullptr) {
        env->SetByteArrayRegion(out, 0, static_cast<jsize>(size), reinterpret_cast<const jbyte*>(data));
    }
    return out;
}

/**
 * Converts a single RGBA8888 scanline to RGB888, compositing alpha cleanly over white.
 * Processing scanline-by-scanline avoids allocating a full-frame W*H*3 RGB buffer (~36 MB for 12 MP).
 */
inline void convertRgbaRowToRgb(const uint8_t* srcRgba, uint8_t* dstRgb, int width) {
    for (int x = 0; x < width; ++x) {
        const size_t s = static_cast<size_t>(x) * 4u;
        const size_t d = static_cast<size_t>(x) * 3u;
        const uint8_t r = srcRgba[s + 0u];
        const uint8_t g = srcRgba[s + 1u];
        const uint8_t b = srcRgba[s + 2u];
        const uint8_t a = srcRgba[s + 3u];
        if (a == 255u) {
            dstRgb[d + 0u] = r;
            dstRgb[d + 1u] = g;
            dstRgb[d + 2u] = b;
        } else {
            const uint32_t invA = 255u - a;
            dstRgb[d + 0u] = static_cast<uint8_t>((r * a + 255u * invA + 127u) / 255u);
            dstRgb[d + 1u] = static_cast<uint8_t>((g * a + 255u * invA + 127u) / 255u);
            dstRgb[d + 2u] = static_cast<uint8_t>((b * a + 255u * invA + 127u) / 255u);
        }
    }
}

void configureMozJpegCompress(
    jpeg_compress_struct* cinfo,
    int width,
    int height,
    int quality,
    bool progressive,
    bool useMaxCompressionProfile
) {
    if (useMaxCompressionProfile) {
        jpeg_c_set_int_param(cinfo, JINT_COMPRESS_PROFILE, JCP_MAX_COMPRESSION);
    } else {
        jpeg_c_set_int_param(cinfo, JINT_COMPRESS_PROFILE, JCP_FASTEST);
    }

    cinfo->image_width = static_cast<JDIMENSION>(width);
    cinfo->image_height = static_cast<JDIMENSION>(height);
    cinfo->input_components = 3;
    cinfo->in_color_space = JCS_RGB;

    jpeg_set_defaults(cinfo);

    const int clampedQuality = quality < 1 ? 1 : (quality > 100 ? 100 : quality);
    jpeg_set_quality(cinfo, clampedQuality, TRUE);

    cinfo->optimize_coding = TRUE;
    jpeg_c_set_bool_param(cinfo, JBOOLEAN_TRELLIS_QUANT, TRUE);
    jpeg_c_set_bool_param(cinfo, JBOOLEAN_TRELLIS_QUANT_DC, TRUE);

    // CRITICAL: JBOOLEAN_OPTIMIZE_SCANS MUST be set BEFORE calling jpeg_simple_progression().
    if (progressive) {
        jpeg_c_set_bool_param(
            cinfo,
            JBOOLEAN_OPTIMIZE_SCANS,
            useMaxCompressionProfile ? TRUE : FALSE
        );
        jpeg_simple_progression(cinfo);
    } else {
        jpeg_c_set_bool_param(cinfo, JBOOLEAN_OPTIMIZE_SCANS, FALSE);
        cinfo->scan_info = nullptr;
        cinfo->num_scans = 0;
    }
}

struct FileWebPWriterCtx {
    FILE* fp;
    size_t bytesWritten;
    bool writeFailed;
};

int fileWebPWriter(const uint8_t* data, size_t dataSize, const WebPPicture* pic) {
    auto* ctx = reinterpret_cast<FileWebPWriterCtx*>(pic->custom_ptr);
    if (ctx == nullptr || ctx->fp == nullptr || ctx->writeFailed) {
        return 0;
    }
    if (dataSize == 0) {
        return 1;
    }
    const size_t written = std::fwrite(data, 1, dataSize, ctx->fp);
    if (written != dataSize) {
        ctx->writeFailed = true;
        return 0;
    }
    ctx->bytesWritten += written;
    return 1;
}

// POD-only setjmp helpers: no C++ objects with non-trivial destructors exist in
// any stack frame that calls setjmp(), avoiding C++17 [csetjmp.syn] undefined behavior
// and preserving caller-owned outBuffer/outSize pointers across longjmp.
bool runMozJpegRgbaToFile(
    JNIEnv* env,
    jbyteArray rgbaArray,
    jint width,
    jint height,
    jint quality,
    bool progressive,
    bool useMaxCompressionProfile,
    uint8_t* rowRgba,
    uint8_t* rowRgb,
    size_t rowRgbaBytes,
    FILE* outFp,
    SafeJpegErrorMgr* jerr,
    bool* outJniException
) {
    jpeg_compress_struct cinfo{};
    cinfo.err = jpeg_std_error(&jerr->pub);
    jerr->pub.error_exit = safe_jpeg_error_exit;
    jerr->message[0] = '\0';
    *outJniException = false;

    if (setjmp(jerr->setjmp_buffer)) {
        jpeg_destroy_compress(&cinfo);
        return false;
    }

    jpeg_create_compress(&cinfo);
    jpeg_stdio_dest(&cinfo, outFp);
    configureMozJpegCompress(&cinfo, width, height, quality, progressive, useMaxCompressionProfile);
    jpeg_start_compress(&cinfo, TRUE);

    while (cinfo.next_scanline < cinfo.image_height) {
        const jsize rowOffset = static_cast<jsize>(static_cast<size_t>(cinfo.next_scanline) * rowRgbaBytes);
        env->GetByteArrayRegion(
            rgbaArray,
            rowOffset,
            static_cast<jsize>(rowRgbaBytes),
            reinterpret_cast<jbyte*>(rowRgba)
        );
        if (env->ExceptionCheck()) {
            *outJniException = true;
            jpeg_destroy_compress(&cinfo);
            return false;
        }
        convertRgbaRowToRgb(rowRgba, rowRgb, width);
        JSAMPROW rowPointer[1] = { rowRgb };
        jpeg_write_scanlines(&cinfo, rowPointer, 1);
    }

    jpeg_finish_compress(&cinfo);
    jpeg_destroy_compress(&cinfo);
    return true;
}

bool runMozJpegRgbaToMemory(
    JNIEnv* env,
    jbyteArray rgbaArray,
    jint width,
    jint height,
    jint quality,
    bool progressive,
    bool useMaxCompressionProfile,
    uint8_t* rowRgba,
    uint8_t* rowRgb,
    size_t rowRgbaBytes,
    unsigned char** outBuffer,
    unsigned long* outSize,
    SafeJpegErrorMgr* jerr,
    bool* outJniException
) {
    jpeg_compress_struct cinfo{};
    cinfo.err = jpeg_std_error(&jerr->pub);
    jerr->pub.error_exit = safe_jpeg_error_exit;
    jerr->message[0] = '\0';
    *outJniException = false;

    if (setjmp(jerr->setjmp_buffer)) {
        jpeg_destroy_compress(&cinfo);
        return false;
    }

    jpeg_create_compress(&cinfo);
    jpeg_mem_dest(&cinfo, outBuffer, outSize);
    configureMozJpegCompress(&cinfo, width, height, quality, progressive, useMaxCompressionProfile);
    jpeg_start_compress(&cinfo, TRUE);

    while (cinfo.next_scanline < cinfo.image_height) {
        const jsize rowOffset = static_cast<jsize>(static_cast<size_t>(cinfo.next_scanline) * rowRgbaBytes);
        env->GetByteArrayRegion(
            rgbaArray,
            rowOffset,
            static_cast<jsize>(rowRgbaBytes),
            reinterpret_cast<jbyte*>(rowRgba)
        );
        if (env->ExceptionCheck()) {
            *outJniException = true;
            jpeg_destroy_compress(&cinfo);
            return false;
        }
        convertRgbaRowToRgb(rowRgba, rowRgb, width);
        JSAMPROW rowPointer[1] = { rowRgb };
        jpeg_write_scanlines(&cinfo, rowPointer, 1);
    }

    jpeg_finish_compress(&cinfo);
    jpeg_destroy_compress(&cinfo);
    return true;
}

bool runMozJpegLosslessMemTranscode(
    const uint8_t* inputData,
    size_t inputSize,
    bool progressive,
    bool stripMarkers,
    unsigned char** outBuffer,
    unsigned long* outSize,
    SafeJpegErrorMgr* jerr
) {
    jpeg_decompress_struct srcinfo{};
    jpeg_compress_struct dstinfo{};

    srcinfo.err = jpeg_std_error(&jerr->pub);
    dstinfo.err = jpeg_std_error(&jerr->pub);
    jerr->pub.error_exit = safe_jpeg_error_exit;
    jerr->message[0] = '\0';

    if (setjmp(jerr->setjmp_buffer)) {
        jpeg_destroy_compress(&dstinfo);
        jpeg_destroy_decompress(&srcinfo);
        return false;
    }

    jpeg_create_decompress(&srcinfo);
    jpeg_create_compress(&dstinfo);

    jpeg_mem_src(&srcinfo, inputData, static_cast<unsigned long>(inputSize));

    if (!stripMarkers) {
        jpeg_save_markers(&srcinfo, JPEG_COM, 0xFFFF);
        for (int m = 0; m < 16; ++m) {
            jpeg_save_markers(&srcinfo, JPEG_APP0 + m, 0xFFFF);
        }
    }

    jpeg_read_header(&srcinfo, TRUE);
    jvirt_barray_ptr* coefArrays = jpeg_read_coefficients(&srcinfo);

    jpeg_copy_critical_parameters(&srcinfo, &dstinfo);
    dstinfo.optimize_coding = TRUE;
    jpeg_c_set_bool_param(&dstinfo, JBOOLEAN_OPTIMIZE_SCANS, FALSE);

    if (progressive) {
        jpeg_simple_progression(&dstinfo);
    } else {
        dstinfo.scan_info = nullptr;
        dstinfo.num_scans = 0;
    }

    jpeg_mem_dest(&dstinfo, outBuffer, outSize);
    jpeg_write_coefficients(&dstinfo, coefArrays);

    if (!stripMarkers) {
        for (jpeg_saved_marker_ptr marker = srcinfo.marker_list; marker != nullptr; marker = marker->next) {
            if (dstinfo.write_JFIF_header && marker->marker == JPEG_APP0 &&
                marker->data_length >= 5 &&
                marker->data[0] == 0x4A && marker->data[1] == 0x46 &&
                marker->data[2] == 0x49 && marker->data[3] == 0x46 &&
                marker->data[4] == 0) {
                continue;
            }
            if (dstinfo.write_Adobe_marker && marker->marker == JPEG_APP0 + 14 &&
                marker->data_length >= 5 &&
                marker->data[0] == 0x41 && marker->data[1] == 0x64 &&
                marker->data[2] == 0x6F && marker->data[3] == 0x62 &&
                marker->data[4] == 0x65) {
                continue;
            }
            jpeg_write_marker(&dstinfo, marker->marker, marker->data, marker->data_length);
        }
    }

    jpeg_finish_compress(&dstinfo);
    jpeg_destroy_compress(&dstinfo);
    jpeg_finish_decompress(&srcinfo);
    jpeg_destroy_decompress(&srcinfo);
    return true;
}

} // namespace

extern "C" {

/**
 * Encodes an RGBA8888 pixel array directly to a JPEG file on disk via MozJPEG,
 * streaming scanlines row-by-row with ~28 KB of native scratch memory instead of
 * allocating full-frame RGB or full-output memory buffers.
 * Returns the exact number of bytes written to disk.
 */
JNIEXPORT jlong JNICALL
Java_com_example_domain_engine_nativecodec_NativeCodecBridge_nativeEncodeMozJpegRgbaToFile(
    JNIEnv* env,
    jclass /* clazz */,
    jbyteArray rgbaArray,
    jint width,
    jint height,
    jint quality,
    jboolean progressive,
    jboolean useMaxCompressionProfile,
    jstring outputPathJStr
) {
    size_t expectedRgbaBytes = 0;
    if (rgbaArray == nullptr || outputPathJStr == nullptr ||
        !computeCheckedRgbaSize(width, height, &expectedRgbaBytes)) {
        throwJavaException(env, "java/lang/IllegalArgumentException", "Invalid RGBA input, dimensions, or output path");
        return -1;
    }
    if (static_cast<size_t>(env->GetArrayLength(rgbaArray)) < expectedRgbaBytes) {
        throwJavaException(env, "java/lang/IllegalArgumentException", "RGBA buffer smaller than width*height*4");
        return -1;
    }

    const char* outPath = env->GetStringUTFChars(outputPathJStr, nullptr);
    if (outPath == nullptr) {
        throwJavaException(env, "java/lang/OutOfMemoryError", "Failed to read output path string");
        return -1;
    }
    FILE* outFp = std::fopen(outPath, "wb");
    env->ReleaseStringUTFChars(outputPathJStr, outPath);
    if (outFp == nullptr) {
        throwJavaException(env, "java/io/IOException", "Unable to open output JPEG file for writing");
        return -1;
    }

    const size_t rowRgbaBytes = static_cast<size_t>(width) * 4u;
    std::vector<uint8_t> rowRgba(rowRgbaBytes);
    std::vector<uint8_t> rowRgb(static_cast<size_t>(width) * 3u);
    SafeJpegErrorMgr jerr{};
    bool jniException = false;

    const bool ok = runMozJpegRgbaToFile(
        env,
        rgbaArray,
        width,
        height,
        quality,
        progressive == JNI_TRUE,
        useMaxCompressionProfile == JNI_TRUE,
        rowRgba.data(),
        rowRgb.data(),
        rowRgbaBytes,
        outFp,
        &jerr,
        &jniException
    );

    if (!ok) {
        std::fclose(outFp);
        if (!jniException) {
            throwJavaException(env, "java/lang/IllegalStateException", std::string("MozJPEG file encode failed: ") + jerr.message);
        }
        return -1;
    }

    const bool flushFailed = (std::fflush(outFp) != 0) || (std::ferror(outFp) != 0);
    const long writtenBytes = std::ftell(outFp);
    std::fclose(outFp);

    if (flushFailed || writtenBytes <= 0) {
        throwJavaException(env, "java/io/IOException", "Failed to flush MozJPEG output to disk");
        return -1;
    }
    return static_cast<jlong>(writtenBytes);
}

/**
 * Encodes an RGBA8888 pixel buffer into a MozJPEG byte array using row-by-row
 * scanline conversion (no full-frame native RGB allocation).
 */
JNIEXPORT jbyteArray JNICALL
Java_com_example_domain_engine_nativecodec_NativeCodecBridge_nativeEncodeMozJpegRgba(
    JNIEnv* env,
    jclass /* clazz */,
    jbyteArray rgbaArray,
    jint width,
    jint height,
    jint quality,
    jboolean progressive,
    jboolean useMaxCompressionProfile
) {
    size_t expectedRgbaBytes = 0;
    if (rgbaArray == nullptr || !computeCheckedRgbaSize(width, height, &expectedRgbaBytes)) {
        throwJavaException(env, "java/lang/IllegalArgumentException", "Invalid RGBA input or dimensions");
        return nullptr;
    }
    if (static_cast<size_t>(env->GetArrayLength(rgbaArray)) < expectedRgbaBytes) {
        throwJavaException(env, "java/lang/IllegalArgumentException", "RGBA buffer smaller than width*height*4");
        return nullptr;
    }

    const size_t rowRgbaBytes = static_cast<size_t>(width) * 4u;
    std::vector<uint8_t> rowRgba(rowRgbaBytes);
    std::vector<uint8_t> rowRgb(static_cast<size_t>(width) * 3u);
    SafeJpegErrorMgr jerr{};
    unsigned char* outBuffer = nullptr;
    unsigned long outSize = 0;
    bool jniException = false;

    const bool ok = runMozJpegRgbaToMemory(
        env,
        rgbaArray,
        width,
        height,
        quality,
        progressive == JNI_TRUE,
        useMaxCompressionProfile == JNI_TRUE,
        rowRgba.data(),
        rowRgb.data(),
        rowRgbaBytes,
        &outBuffer,
        &outSize,
        &jerr,
        &jniException
    );

    if (!ok) {
        if (outBuffer != nullptr) {
            free(outBuffer);
        }
        if (!jniException) {
            throwJavaException(env, "java/lang/IllegalStateException", std::string("MozJPEG encode failed: ") + jerr.message);
        }
        return nullptr;
    }

    jbyteArray result = toJavaByteArray(env, outBuffer, static_cast<size_t>(outSize));
    if (outBuffer != nullptr) {
        free(outBuffer);
    }
    return result;
}

/**
 * Direct-to-disk lossless MozJPEG DCT coefficient transcoding: reads from inputPath
 * and writes directly to outputPath without holding compressed JPEG byte arrays in JVM heap.
 */
JNIEXPORT jlong JNICALL
Java_com_example_domain_engine_nativecodec_NativeCodecBridge_nativeLosslessTranscodeMozJpegFile(
    JNIEnv* env,
    jclass /* clazz */,
    jstring inputPathJStr,
    jstring outputPathJStr,
    jboolean progressive,
    jboolean stripMarkers
) {
    if (inputPathJStr == nullptr || outputPathJStr == nullptr) {
        throwJavaException(env, "java/lang/IllegalArgumentException", "JPEG input or output path is null");
        return -1;
    }

    const char* inPath = env->GetStringUTFChars(inputPathJStr, nullptr);
    const char* outPath = env->GetStringUTFChars(outputPathJStr, nullptr);
    if (inPath == nullptr || outPath == nullptr) {
        if (inPath != nullptr) env->ReleaseStringUTFChars(inputPathJStr, inPath);
        if (outPath != nullptr) env->ReleaseStringUTFChars(outputPathJStr, outPath);
        throwJavaException(env, "java/lang/OutOfMemoryError", "Failed to read file path strings");
        return -1;
    }

    FILE* inFp = std::fopen(inPath, "rb");
    FILE* outFp = (inFp != nullptr) ? std::fopen(outPath, "wb") : nullptr;
    env->ReleaseStringUTFChars(inputPathJStr, inPath);
    env->ReleaseStringUTFChars(outputPathJStr, outPath);

    if (inFp == nullptr || outFp == nullptr) {
        if (inFp != nullptr) std::fclose(inFp);
        if (outFp != nullptr) std::fclose(outFp);
        throwJavaException(env, "java/io/IOException", "Unable to open source or destination JPEG file");
        return -1;
    }

    jpeg_decompress_struct srcinfo{};
    jpeg_compress_struct dstinfo{};
    SafeJpegErrorMgr jerr{};

    srcinfo.err = jpeg_std_error(&jerr.pub);
    dstinfo.err = jpeg_std_error(&jerr.pub);
    jerr.pub.error_exit = safe_jpeg_error_exit;
    jerr.message[0] = '\0';

    if (setjmp(jerr.setjmp_buffer)) {
        jpeg_destroy_compress(&dstinfo);
        jpeg_destroy_decompress(&srcinfo);
        std::fclose(inFp);
        std::fclose(outFp);
        throwJavaException(env, "java/lang/IllegalStateException", std::string("MozJPEG lossless file transcode failed: ") + jerr.message);
        return -1;
    }

    jpeg_create_decompress(&srcinfo);
    jpeg_create_compress(&dstinfo);

    jpeg_stdio_src(&srcinfo, inFp);

    if (stripMarkers != JNI_TRUE) {
        jpeg_save_markers(&srcinfo, JPEG_COM, 0xFFFF);
        for (int m = 0; m < 16; ++m) {
            jpeg_save_markers(&srcinfo, JPEG_APP0 + m, 0xFFFF);
        }
    }

    jpeg_read_header(&srcinfo, TRUE);
    jvirt_barray_ptr* coefArrays = jpeg_read_coefficients(&srcinfo);

    jpeg_copy_critical_parameters(&srcinfo, &dstinfo);
    dstinfo.optimize_coding = TRUE;
    jpeg_c_set_bool_param(&dstinfo, JBOOLEAN_OPTIMIZE_SCANS, FALSE);

    if (progressive == JNI_TRUE) {
        jpeg_simple_progression(&dstinfo);
    } else {
        dstinfo.scan_info = nullptr;
        dstinfo.num_scans = 0;
    }

    jpeg_stdio_dest(&dstinfo, outFp);
    jpeg_write_coefficients(&dstinfo, coefArrays);

    if (stripMarkers != JNI_TRUE) {
        for (jpeg_saved_marker_ptr marker = srcinfo.marker_list; marker != nullptr; marker = marker->next) {
            if (dstinfo.write_JFIF_header && marker->marker == JPEG_APP0 &&
                marker->data_length >= 5 &&
                marker->data[0] == 0x4A && marker->data[1] == 0x46 &&
                marker->data[2] == 0x49 && marker->data[3] == 0x46 &&
                marker->data[4] == 0) {
                continue;
            }
            if (dstinfo.write_Adobe_marker && marker->marker == JPEG_APP0 + 14 &&
                marker->data_length >= 5 &&
                marker->data[0] == 0x41 && marker->data[1] == 0x64 &&
                marker->data[2] == 0x6F && marker->data[3] == 0x62 &&
                marker->data[4] == 0x65) {
                continue;
            }
            jpeg_write_marker(&dstinfo, marker->marker, marker->data, marker->data_length);
        }
    }

    jpeg_finish_compress(&dstinfo);
    jpeg_destroy_compress(&dstinfo);
    jpeg_finish_decompress(&srcinfo);
    jpeg_destroy_decompress(&srcinfo);

    std::fclose(inFp);
    const bool flushFailed = (std::fflush(outFp) != 0) || (std::ferror(outFp) != 0);
    const long writtenBytes = std::ftell(outFp);
    std::fclose(outFp);

    if (flushFailed || writtenBytes <= 0) {
        throwJavaException(env, "java/io/IOException", "Failed to flush lossless MozJPEG output to disk");
        return -1;
    }
    return static_cast<jlong>(writtenBytes);
}

/**
 * In-memory lossless MozJPEG DCT coefficient transcoding (preserved for compatibility).
 */
JNIEXPORT jbyteArray JNICALL
Java_com_example_domain_engine_nativecodec_NativeCodecBridge_nativeLosslessTranscodeMozJpeg(
    JNIEnv* env,
    jclass /* clazz */,
    jbyteArray inputJpegArray,
    jboolean progressive,
    jboolean stripMarkers
) {
    if (inputJpegArray == nullptr) {
        throwJavaException(env, "java/lang/IllegalArgumentException", "JPEG input is null");
        return nullptr;
    }

    const jsize inputLen = env->GetArrayLength(inputJpegArray);
    constexpr jsize kMaxJpegInputBytes = 100 * 1024 * 1024;
    if (inputLen <= 0 || inputLen > kMaxJpegInputBytes) {
        throwJavaException(env, "java/lang/IllegalArgumentException", "JPEG input is empty or exceeds 100 MB limit");
        return nullptr;
    }

    std::vector<uint8_t> inputCopy(static_cast<size_t>(inputLen));
    env->GetByteArrayRegion(inputJpegArray, 0, inputLen, reinterpret_cast<jbyte*>(inputCopy.data()));
    if (env->ExceptionCheck()) {
        return nullptr;
    }

    SafeJpegErrorMgr jerr{};
    unsigned char* outBuffer = nullptr;
    unsigned long outSize = 0;

    const bool ok = runMozJpegLosslessMemTranscode(
        inputCopy.data(),
        inputCopy.size(),
        progressive == JNI_TRUE,
        stripMarkers == JNI_TRUE,
        &outBuffer,
        &outSize,
        &jerr
    );

    if (!ok) {
        if (outBuffer != nullptr) {
            free(outBuffer);
        }
        throwJavaException(env, "java/lang/IllegalStateException", std::string("MozJPEG lossless transcode failed: ") + jerr.message);
        return nullptr;
    }

    jbyteArray result = toJavaByteArray(env, outBuffer, static_cast<size_t>(outSize));
    if (outBuffer != nullptr) {
        free(outBuffer);
    }
    return result;
}

/**
 * Encodes an RGBA8888 pixel buffer directly to a static WebP file on disk via libwebp,
 * streaming encoded output directly to FILE* without allocating a full output ByteArray in RAM.
 */
JNIEXPORT jlong JNICALL
Java_com_example_domain_engine_nativecodec_NativeCodecBridge_nativeEncodeWebPRgbaToFile(
    JNIEnv* env,
    jclass /* clazz */,
    jbyteArray rgbaArray,
    jint width,
    jint height,
    jfloat quality,
    jboolean lossless,
    jint effort,
    jstring outputPathJStr
) {
    size_t expectedRgbaBytes = 0;
    if (rgbaArray == nullptr || outputPathJStr == nullptr ||
        width > WEBP_MAX_DIMENSION || height > WEBP_MAX_DIMENSION ||
        !computeCheckedRgbaSize(width, height, &expectedRgbaBytes)) {
        throwJavaException(env, "java/lang/IllegalArgumentException", "Invalid RGBA input, dimensions, or output path for WebP");
        return -1;
    }
    if (static_cast<size_t>(env->GetArrayLength(rgbaArray)) < expectedRgbaBytes) {
        throwJavaException(env, "java/lang/IllegalArgumentException", "RGBA buffer too small for WebP");
        return -1;
    }

    const char* outPath = env->GetStringUTFChars(outputPathJStr, nullptr);
    if (outPath == nullptr) {
        throwJavaException(env, "java/lang/OutOfMemoryError", "Failed to read WebP output path");
        return -1;
    }
    FILE* outFp = std::fopen(outPath, "wb");
    env->ReleaseStringUTFChars(outputPathJStr, outPath);
    if (outFp == nullptr) {
        throwJavaException(env, "java/io/IOException", "Unable to open WebP output file for writing");
        return -1;
    }

    WebPConfig config;
    if (!WebPConfigInit(&config)) {
        std::fclose(outFp);
        throwJavaException(env, "java/lang/IllegalStateException", "Failed to initialize WebPConfig");
        return -1;
    }

    const int clampedEffort = effort < 0 ? 0 : (effort > 6 ? 6 : effort);
    const float clampedQuality = quality < 0.0f ? 0.0f : (quality > 100.0f ? 100.0f : quality);

    config.lossless = (lossless == JNI_TRUE) ? 1 : 0;
    config.quality = clampedQuality;
    config.method = clampedEffort;
    config.alpha_compression = 1;
    config.alpha_quality = (lossless == JNI_TRUE) ? 100 : static_cast<int>(clampedQuality);
    config.exact = (lossless == JNI_TRUE) ? 1 : 0;
    config.thread_level = 1;

    if (!WebPValidateConfig(&config)) {
        std::fclose(outFp);
        throwJavaException(env, "java/lang/IllegalArgumentException", "Invalid WebPConfig parameters");
        return -1;
    }

    WebPPicture picture;
    if (!WebPPictureInit(&picture)) {
        std::fclose(outFp);
        throwJavaException(env, "java/lang/IllegalStateException", "Failed to initialize WebPPicture");
        return -1;
    }

    picture.use_argb = 1;
    picture.width = width;
    picture.height = height;

    jbyte* rgbaRaw = env->GetByteArrayElements(rgbaArray, nullptr);
    if (rgbaRaw == nullptr) {
        WebPPictureFree(&picture);
        std::fclose(outFp);
        throwJavaException(env, "java/lang/OutOfMemoryError", "Unable to lock RGBA array");
        return -1;
    }

    const int importOk = WebPPictureImportRGBA(
        &picture,
        reinterpret_cast<const uint8_t*>(rgbaRaw),
        width * 4
    );
    env->ReleaseByteArrayElements(rgbaArray, rgbaRaw, JNI_ABORT);

    if (!importOk) {
        WebPPictureFree(&picture);
        std::fclose(outFp);
        throwJavaException(env, "java/lang/IllegalStateException", "WebPPictureImportRGBA failed");
        return -1;
    }

    FileWebPWriterCtx writerCtx{ outFp, 0u, false };
    picture.writer = fileWebPWriter;
    picture.custom_ptr = &writerCtx;

    const int encodeOk = WebPEncode(&config, &picture);
    const WebPEncodingError errorCode = picture.error_code;
    WebPPictureFree(&picture);

    const bool flushFailed = (std::fflush(outFp) != 0) || (std::ferror(outFp) != 0);
    std::fclose(outFp);

    if (!encodeOk || writerCtx.writeFailed || flushFailed || writerCtx.bytesWritten == 0u) {
        throwJavaException(
            env,
            "java/lang/IllegalStateException",
            "libwebp file encoding failed with error code " + std::to_string(static_cast<int>(errorCode))
        );
        return -1;
    }

    return static_cast<jlong>(writerCtx.bytesWritten);
}

/**
 * Encodes an RGBA8888 pixel buffer into a static WebP byte array using libwebp.
 */
JNIEXPORT jbyteArray JNICALL
Java_com_example_domain_engine_nativecodec_NativeCodecBridge_nativeEncodeWebPRgba(
    JNIEnv* env,
    jclass /* clazz */,
    jbyteArray rgbaArray,
    jint width,
    jint height,
    jfloat quality,
    jboolean lossless,
    jint effort
) {
    size_t expectedRgbaBytes = 0;
    if (rgbaArray == nullptr ||
        width > WEBP_MAX_DIMENSION || height > WEBP_MAX_DIMENSION ||
        !computeCheckedRgbaSize(width, height, &expectedRgbaBytes)) {
        throwJavaException(env, "java/lang/IllegalArgumentException", "Invalid RGBA input or dimensions for WebP");
        return nullptr;
    }
    if (static_cast<size_t>(env->GetArrayLength(rgbaArray)) < expectedRgbaBytes) {
        throwJavaException(env, "java/lang/IllegalArgumentException", "RGBA buffer too small for WebP");
        return nullptr;
    }

    WebPConfig config;
    if (!WebPConfigInit(&config)) {
        throwJavaException(env, "java/lang/IllegalStateException", "Failed to initialize WebPConfig");
        return nullptr;
    }

    const int clampedEffort = effort < 0 ? 0 : (effort > 6 ? 6 : effort);
    const float clampedQuality = quality < 0.0f ? 0.0f : (quality > 100.0f ? 100.0f : quality);

    config.lossless = (lossless == JNI_TRUE) ? 1 : 0;
    config.quality = clampedQuality;
    config.method = clampedEffort;
    config.alpha_compression = 1;
    config.alpha_quality = (lossless == JNI_TRUE) ? 100 : static_cast<int>(clampedQuality);
    config.exact = (lossless == JNI_TRUE) ? 1 : 0;
    config.thread_level = 1;

    if (!WebPValidateConfig(&config)) {
        throwJavaException(env, "java/lang/IllegalArgumentException", "Invalid WebPConfig parameters");
        return nullptr;
    }

    WebPPicture picture;
    if (!WebPPictureInit(&picture)) {
        throwJavaException(env, "java/lang/IllegalStateException", "Failed to initialize WebPPicture");
        return nullptr;
    }

    picture.use_argb = 1;
    picture.width = width;
    picture.height = height;

    jbyte* rgbaRaw = env->GetByteArrayElements(rgbaArray, nullptr);
    if (rgbaRaw == nullptr) {
        WebPPictureFree(&picture);
        throwJavaException(env, "java/lang/OutOfMemoryError", "Unable to lock RGBA array");
        return nullptr;
    }

    const int importOk = WebPPictureImportRGBA(
        &picture,
        reinterpret_cast<const uint8_t*>(rgbaRaw),
        width * 4
    );
    env->ReleaseByteArrayElements(rgbaArray, rgbaRaw, JNI_ABORT);

    if (!importOk) {
        WebPPictureFree(&picture);
        throwJavaException(env, "java/lang/IllegalStateException", "WebPPictureImportRGBA failed");
        return nullptr;
    }

    WebPMemoryWriter writer;
    WebPMemoryWriterInit(&writer);
    picture.writer = WebPMemoryWrite;
    picture.custom_ptr = &writer;

    const int encodeOk = WebPEncode(&config, &picture);
    const WebPEncodingError errorCode = picture.error_code;
    WebPPictureFree(&picture);

    if (!encodeOk) {
        WebPMemoryWriterClear(&writer);
        throwJavaException(
            env,
            "java/lang/IllegalStateException",
            "libwebp encoding failed with error code " + std::to_string(static_cast<int>(errorCode))
        );
        return nullptr;
    }

    jbyteArray out = toJavaByteArray(env, writer.mem, writer.size);
    WebPMemoryWriterClear(&writer);
    return out;
}

JNIEXPORT jstring JNICALL
Java_com_example_domain_engine_nativecodec_NativeCodecBridge_nativeCodecVersions(
    JNIEnv* env,
    jclass /* clazz */
) {
    const int webpVer = WebPGetEncoderVersion();
    const int major = (webpVer >> 16) & 0xFF;
    const int minor = (webpVer >> 8) & 0xFF;
    const int rev = webpVer & 0xFF;

    char buf[128];
    std::snprintf(
        buf,
        sizeof(buf),
        "MozJPEG 4.1.5 (libjpeg %d), libwebp %d.%d.%d",
        JPEG_LIB_VERSION,
        major,
        minor,
        rev
    );
    return env->NewStringUTF(buf);
}

} // extern "C"
