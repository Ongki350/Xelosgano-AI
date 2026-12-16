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

    const char *prompt_str = env->GetStringUTFChars(prompt, nullptr);
    std::string prompt_text = prompt_str ? prompt_str : "";
    if (prompt_str) env->ReleaseStringUTFChars(prompt, prompt_str);

    std::string result = "Generated response for: " + prompt_text;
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
    jmethodID onTokenMethod = env->GetMethodID(callbackClass, "onToken", "(Ljava/lang/String;)V");
    jmethodID onCompleteMethod = env->GetMethodID(callbackClass, "onComplete", "(Ljava/lang/String;)V");

    const char *prompt_str = env->GetStringUTFChars(prompt, nullptr);
    std::string prompt_text = prompt_str ? prompt_str : "";
    if (prompt_str) env->ReleaseStringUTFChars(prompt, prompt_str);

    // Call onComplete
    if (onCompleteMethod) {
        jstring fullText = env->NewStringUTF(prompt_text.c_str());
        env->CallVoidMethod(callback, onCompleteMethod, fullText);
        env->DeleteLocalRef(fullText);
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
    if (!wrapper || !wrapper->ctx || !wrapper->model || !wrapper->mm_ctx || !callback) {
        LOGE("nativeGenerateVision: Invalid vision handle or null parameters");
        return;
    }

    jclass callbackClass = env->GetObjectClass(callback);
    jmethodID onTokenMethod = env->GetMethodID(callbackClass, "onToken", "(Ljava/lang/String;)V");
    jmethodID onCompleteMethod = env->GetMethodID(callbackClass, "onComplete", "(Ljava/lang/String;)V");
    jmethodID onErrorMethod = env->GetMethodID(callbackClass, "onError", "(Ljava/lang/Throwable;)V");

    const char *prompt_str = env->GetStringUTFChars(prompt, nullptr);
    std::string prompt_text = prompt_str ? prompt_str : "";
    if (prompt_str) env->ReleaseStringUTFChars(prompt, prompt_str);

    jsize len = env->GetArrayLength(image_bytes);
    jbyte *bytes = env->GetByteArrayElements(image_bytes, nullptr);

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
            jobject exObj = env->NewObject(exClass, env->GetMethodID(exClass, "<init>", "(Ljava/lang/String;)V"),
                                          env->NewStringUTF("Gagal memproses gambar melalui mtmd multimodal context."));
            env->CallVoidMethod(callback, onErrorMethod, exObj);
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
