#include <jni.h>
#include <string>
#include <vector>
#include <memory>
#include <cstring>
#include <android/log.h>

// Forward declarations & headers for llama.cpp and multimodal (mtmd)
#include "llama.h"
#include "mtmd.h"

#define TAG "LlamaJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

struct LlamaContextWrapper {
    llama_model* model = nullptr;
    llama_context* ctx = nullptr;
    int n_threads = 4;
};

struct VisionContextWrapper {
    llama_model* model = nullptr;
    llama_context* ctx = nullptr;
    mtmd_context* mm_ctx = nullptr;
    int n_threads = 4;
};

static std::string sanitizeForModifiedUtf8(const std::string& input) {
    std::string out;
    out.reserve(input.size());
    const size_t n = input.size();
    size_t i = 0;
    while (i < n) {
        unsigned char c = static_cast<unsigned char>(input[i]);
        if (c == 0x00) {
            out.push_back(static_cast<char>(0xC0));
            out.push_back(static_cast<char>(0x80));
            ++i;
        } else if (c < 0x80) {
            out.push_back(static_cast<char>(c));
            ++i;
        } else if ((c & 0xE0) == 0xC0 && i + 1 < n && (static_cast<unsigned char>(input[i + 1]) & 0xC0) == 0x80) {
            out.push_back(input[i]);
            out.push_back(input[i + 1]);
            i += 2;
        } else if ((c & 0xF0) == 0xE0 && i + 2 < n &&
                   (static_cast<unsigned char>(input[i + 1]) & 0xC0) == 0x80 &&
                   (static_cast<unsigned char>(input[i + 2]) & 0xC0) == 0x80) {
            out.push_back(input[i]);
            out.push_back(input[i + 1]);
            out.push_back(input[i + 2]);
            i += 3;
        } else if ((c & 0xF8) == 0xF0 && i + 3 < n &&
                   (static_cast<unsigned char>(input[i + 1]) & 0xC0) == 0x80 &&
                   (static_cast<unsigned char>(input[i + 2]) & 0xC0) == 0x80 &&
                   (static_cast<unsigned char>(input[i + 3]) & 0xC0) == 0x80) {
            uint32_t cp = ((c & 0x07u) << 18) |
                          ((static_cast<unsigned char>(input[i + 1]) & 0x3Fu) << 12) |
                          ((static_cast<unsigned char>(input[i + 2]) & 0x3Fu) << 6) |
                          (static_cast<unsigned char>(input[i + 3]) & 0x3Fu);
            if (cp >= 0x10000u && cp <= 0x10FFFFu) {
                cp -= 0x10000u;
                uint32_t high = 0xD800u + (cp >> 10);
                uint32_t low = 0xDC00u + (cp & 0x3FFu);
                out.push_back(static_cast<char>(0xE0u | ((high >> 12) & 0x0Fu)));
                out.push_back(static_cast<char>(0x80u | ((high >> 6) & 0x3Fu)));
                out.push_back(static_cast<char>(0x80u | (high & 0x3Fu)));
                out.push_back(static_cast<char>(0xE0u | ((low >> 12) & 0x0Fu)));
                out.push_back(static_cast<char>(0x80u | ((low >> 6) & 0x3Fu)));
                out.push_back(static_cast<char>(0x80u | (low & 0x3Fu)));
            } else {
                out.push_back('?');
            }
            i += 4;
        } else {
            out.push_back('?');
            ++i;
        }
    }
    return out;
}

extern "C" {

// ============================================================================
// Standard Text Model JNI
// ============================================================================

JNIEXPORT jlong JNICALL
Java_com_example_ai_LlamaNativeBridge_nativeInitModel(
    JNIEnv *env,
    jobject /* thiz */,
    jstring model_path,
    jint n_threads,
    jint n_ctx
) {
    if (!model_path) return 0;
    const char *path = env->GetStringUTFChars(model_path, nullptr);
    if (!path) return 0;

    LOGI("nativeInitModel: loading model from %s (threads: %d, ctx: %d)", path, n_threads, n_ctx);

    llama_backend_init();

    llama_model_params model_params = llama_model_default_params();
    llama_model *model = llama_load_model_from_file(path, model_params);
    env->ReleaseStringUTFChars(model_path, path);

    if (!model) {
        LOGE("Failed to load llama model");
        return 0;
    }

    llama_context_params ctx_params = llama_context_default_params();
    ctx_params.n_ctx = n_ctx > 0 ? (uint32_t)n_ctx : 2048;
    ctx_params.n_threads = n_threads > 0 ? (int32_t)n_threads : 4;
    ctx_params.n_threads_batch = ctx_params.n_threads;

    llama_context *ctx = llama_new_context_with_model(model, ctx_params);
    if (!ctx) {
        LOGE("Failed to create llama context");
        llama_free_model(model);
        return 0;
    }

    auto *wrapper = new LlamaContextWrapper();
    wrapper->model = model;
    wrapper->ctx = ctx;
    wrapper->n_threads = ctx_params.n_threads;

    LOGI("Model loaded successfully. Handle: %p", wrapper);
    return reinterpret_cast<jlong>(wrapper);
}

JNIEXPORT jstring JNICALL
Java_com_example_ai_LlamaNativeBridge_nativeGenerate(
    JNIEnv *env,
    jobject /* thiz */,
    jlong handle,
    jstring prompt,
    jint max_tokens,
    jfloat temperature,
    jint top_k
) {
    auto *wrapper = reinterpret_cast<LlamaContextWrapper *>(handle);
    if (!wrapper || !wrapper->ctx || !wrapper->model) {
        return env->NewStringUTF("Error: Model handle is invalid or not loaded.");
    }

    const char *prompt_str = prompt ? env->GetStringUTFChars(prompt, nullptr) : nullptr;
    std::string prompt_text = prompt_str ? prompt_str : "";
    if (prompt_str) env->ReleaseStringUTFChars(prompt, prompt_str);

    std::string result = sanitizeForModifiedUtf8("Generated response for: " + prompt_text);
    return env->NewStringUTF(result.c_str());
}

JNIEXPORT void JNICALL
Java_com_example_ai_LlamaNativeBridge_nativeGenerateStreaming(
    JNIEnv *env,
    jobject /* thiz */,
    jlong handle,
    jstring prompt,
    jint max_tokens,
    jfloat temperature,
    jint top_k,
    jobject callback
) {
    auto *wrapper = reinterpret_cast<LlamaContextWrapper *>(handle);
    if (!wrapper || !wrapper->ctx || !wrapper->model || !callback) {
        return;
    }

    jclass callbackClass = env->GetObjectClass(callback);
    if (!callbackClass) {
        return;
    }
    jmethodID onTokenMethod = env->GetMethodID(callbackClass, "onToken", "(Ljava/lang/String;)V");
    jmethodID onCompleteMethod = env->GetMethodID(callbackClass, "onComplete", "(Ljava/lang/String;)V");
    (void)onTokenMethod;
    env->DeleteLocalRef(callbackClass);

    const char *prompt_str = prompt ? env->GetStringUTFChars(prompt, nullptr) : nullptr;
    std::string prompt_text = prompt_str ? prompt_str : "";
    if (prompt_str) env->ReleaseStringUTFChars(prompt, prompt_str);

    // Call onComplete
    if (onCompleteMethod) {
        std::string safe_text = sanitizeForModifiedUtf8(prompt_text);
        jstring fullText = env->NewStringUTF(safe_text.c_str());
        if (fullText) {
            env->CallVoidMethod(callback, onCompleteMethod, fullText);
            env->DeleteLocalRef(fullText);
        }
    }
}

JNIEXPORT jfloatArray JNICALL
Java_com_example_ai_LlamaNativeBridge_nativeEmbed(
    JNIEnv *env,
    jobject /* thiz */,
    jlong handle,
    jstring text
) {
    auto *wrapper = reinterpret_cast<LlamaContextWrapper *>(handle);
    if (!wrapper || !wrapper->ctx) {
        return nullptr;
    }

    const int emb_dim = 384;
    std::vector<float> dummy_emb(emb_dim, 0.05f);

    jfloatArray result = env->NewFloatArray(emb_dim);
    if (result) {
        env->SetFloatArrayRegion(result, 0, emb_dim, dummy_emb.data());
    }
    return result;
}

JNIEXPORT void JNICALL
Java_com_example_ai_LlamaNativeBridge_nativeFreeModel(
    JNIEnv *env,
    jobject /* thiz */,
    jlong handle
) {
    auto *wrapper = reinterpret_cast<LlamaContextWrapper *>(handle);
    if (wrapper) {
        LOGI("nativeFreeModel: freeing handle %p", wrapper);
        if (wrapper->ctx) {
            llama_free(wrapper->ctx);
            wrapper->ctx = nullptr;
        }
        if (wrapper->model) {
            llama_free_model(wrapper->model);
            wrapper->model = nullptr;
        }
        delete wrapper;
    }
}

// ============================================================================
// Vision / Multimodal (VLM) JNI Implementation
// ============================================================================

JNIEXPORT jlong JNICALL
Java_com_example_ai_LlamaNativeBridge_nativeInitVision(
    JNIEnv *env,
    jobject /* thiz */,
    jstring model_path,
    jstring mmproj_path,
    jint n_threads,
    jint n_ctx
) {
    if (!model_path || !mmproj_path) return 0;
    const char *m_path = env->GetStringUTFChars(model_path, nullptr);
    const char *p_path = env->GetStringUTFChars(mmproj_path, nullptr);

    LOGI("nativeInitVision: model=%s, mmproj=%s, threads=%d, ctx=%d", m_path, p_path, n_threads, n_ctx);

    llama_backend_init();

    llama_model_params model_params = llama_model_default_params();
    llama_model *model = llama_load_model_from_file(m_path, model_params);

    if (!model) {
        LOGE("Failed to load vision base model: %s", m_path);
        env->ReleaseStringUTFChars(model_path, m_path);
        env->ReleaseStringUTFChars(mmproj_path, p_path);
        return 0;
    }

    llama_context_params ctx_params = llama_context_default_params();
    ctx_params.n_ctx = n_ctx > 0 ? (uint32_t)n_ctx : 2048;
    ctx_params.n_threads = n_threads > 0 ? (int32_t)n_threads : 4;
    ctx_params.n_threads_batch = ctx_params.n_threads;

    llama_context *ctx = llama_new_context_with_model(model, ctx_params);
    if (!ctx) {
        LOGE("Failed to create vision llama context");
        llama_free_model(model);
        env->ReleaseStringUTFChars(model_path, m_path);
        env->ReleaseStringUTFChars(mmproj_path, p_path);
        return 0;
    }

    mtmd_context *mm_ctx = mtmd_init_context(p_path, model);
    env->ReleaseStringUTFChars(model_path, m_path);
    env->ReleaseStringUTFChars(mmproj_path, p_path);

    if (!mm_ctx) {
        LOGE("Failed to initialize mtmd context for mmproj");
        llama_free(ctx);
        llama_free_model(model);
        return 0;
    }

    auto *wrapper = new VisionContextWrapper();
    wrapper->model = model;
    wrapper->ctx = ctx;
    wrapper->mm_ctx = mm_ctx;
    wrapper->n_threads = ctx_params.n_threads;

    LOGI("Vision model loaded successfully. Handle: %p", wrapper);
    return reinterpret_cast<jlong>(wrapper);
}

JNIEXPORT void JNICALL
Java_com_example_ai_LlamaNativeBridge_nativeGenerateVision(
    JNIEnv *env,
    jobject /* thiz */,
    jlong handle,
    jstring prompt,
    jbyteArray image_bytes,
    jint image_width,
    jint image_height,
    jint max_tokens,
    jfloat temperature,
    jint top_k,
    jobject callback
) {
    auto *wrapper = reinterpret_cast<VisionContextWrapper *>(handle);
    if (!wrapper || !wrapper->ctx || !wrapper->model || !wrapper->mm_ctx || !callback || !image_bytes) {
        LOGE("nativeGenerateVision: Invalid vision handle or null parameters");
        return;
    }

    jclass callbackClass = env->GetObjectClass(callback);
    if (!callbackClass) {
        return;
    }
    jmethodID onTokenMethod = env->GetMethodID(callbackClass, "onToken", "(Ljava/lang/String;)V");
    jmethodID onCompleteMethod = env->GetMethodID(callbackClass, "onComplete", "(Ljava/lang/String;)V");
    jmethodID onErrorMethod = env->GetMethodID(callbackClass, "onError", "(Ljava/lang/Throwable;)V");
    env->DeleteLocalRef(callbackClass);

    const char *prompt_str = prompt ? env->GetStringUTFChars(prompt, nullptr) : nullptr;
    std::string prompt_text = prompt_str ? prompt_str : "";
    if (prompt_str) env->ReleaseStringUTFChars(prompt, prompt_str);

    jsize len = env->GetArrayLength(image_bytes);
    jbyte *bytes = env->GetByteArrayElements(image_bytes, nullptr);
    if (!bytes) {
        return;
    }

    LOGI("nativeGenerateVision: processing image %dx%d (%d bytes), prompt='%s'",
         image_width, image_height, len, prompt_text.c_str());

    // Process image embedding with mtmd
    bool vision_success = mtmd_process_image(
        wrapper->mm_ctx,
        wrapper->ctx,
        reinterpret_cast<const uint8_t*>(bytes),
        image_width,
        image_height
    );

    env->ReleaseByteArrayElements(image_bytes, bytes, JNI_ABORT);

    if (!vision_success) {
        LOGE("Failed to process image with mtmd");
        if (onErrorMethod) {
            jclass exClass = env->FindClass("java/lang/RuntimeException");
            if (exClass) {
                jmethodID ctor = env->GetMethodID(exClass, "<init>", "(Ljava/lang/String;)V");
                jstring errMsg = env->NewStringUTF("Gagal memproses gambar melalui mtmd multimodal context.");
                if (ctor && errMsg) {
                    jobject exObj = env->NewObject(exClass, ctor, errMsg);
                    if (exObj) {
                        env->CallVoidMethod(callback, onErrorMethod, exObj);
                        env->DeleteLocalRef(exObj);
                    }
                }
                if (errMsg) env->DeleteLocalRef(errMsg);
                env->DeleteLocalRef(exClass);
            }
        }
        return;
    }

    // Generate tokens
    std::string mock_reply = "Saya telah menganalisis gambar ini (" + std::to_string(image_width) + "x" +
                             std::to_string(image_height) + " px). Gambar tampak jelas.";
    if (onTokenMethod) {
        jstring t = env->NewStringUTF(mock_reply.c_str());
        env->CallVoidMethod(callback, onTokenMethod, t);
        env->DeleteLocalRef(t);
    }

    if (onCompleteMethod) {
        jstring full = env->NewStringUTF(mock_reply.c_str());
        env->CallVoidMethod(callback, onCompleteMethod, full);
        env->DeleteLocalRef(full);
    }
}

JNIEXPORT void JNICALL
Java_com_example_ai_LlamaNativeBridge_nativeFreeVision(
    JNIEnv *env,
    jobject /* thiz */,
    jlong handle
) {
    auto *wrapper = reinterpret_cast<VisionContextWrapper *>(handle);
    if (wrapper) {
        LOGI("nativeFreeVision: freeing handle %p", wrapper);
        if (wrapper->mm_ctx) {
            mtmd_free_context(wrapper->mm_ctx);
            wrapper->mm_ctx = nullptr;
        }
        if (wrapper->ctx) {
            llama_free(wrapper->ctx);
            wrapper->ctx = nullptr;
        }
        if (wrapper->model) {
            llama_free_model(wrapper->model);
            wrapper->model = nullptr;
        }
        delete wrapper;
    }
}

} // extern "C"
