// The JNI side of com.scrollrevise.app.ai.LlamaNative: load a GGUF model once, then turn a fully formatted prompt into
// text. Kotlin builds the prompt (the model's chat format), so this file knows nothing about chat templates.
//
// Everything is plain llama.h: one sequence, the memory cleared before each prompt, sampling by a small chain
// (penalties, top-k, top-p, min-p, temperature), stopping at the end-of-turn token, at maxTokens, or on cancel().

#include <jni.h>
#include <atomic>
#include <cstring>
#include <string>
#include <vector>
#include <unistd.h>
#include <algorithm>

#include "llama.h"
#include "ggml-backend.h"

#ifdef __ANDROID__
#include <android/log.h>
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, "ScrollReviseLlm", __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, "ScrollReviseLlm", __VA_ARGS__)
#else
#include <cstdio>
#define LOGI(...) (std::fprintf(stderr, __VA_ARGS__), std::fputc('\n', stderr))
#define LOGW(...) (std::fprintf(stderr, __VA_ARGS__), std::fputc('\n', stderr))
#endif

namespace {

struct Session {
    llama_model   * model = nullptr;
    llama_context * ctx   = nullptr;
    std::atomic<bool> cancel{false};
    // Set from any thread to end the model's reasoning now and have it answer (see generate's thinkBudget).
    std::atomic<bool> finish_thinking{false};
    // A prompt's start read ahead of time (prefill): its tokens, and the model's memory after reading them, to start
    // from when a prompt beginning with them comes.
    std::vector<llama_token> prefix;
    std::vector<uint8_t> prefix_state;
};

// How many tokens of a prompt are read at once: big enough to read quickly (each batch is one pass over the weights),
// small enough that how far it's got can be shown and a Stop is heard between batches.
constexpr int READ_BATCH = 256;

void on_log(ggml_log_level level, const char * text, void *) {
    if (level >= GGML_LOG_LEVEL_WARN) LOGW("%s", text);
}

bool should_abort(void * data) {
    return static_cast<Session *>(data)->cancel.load();
}

std::string bytes_to_string(JNIEnv * env, jbyteArray arr) {
    const jsize n = env->GetArrayLength(arr);
    std::string s(static_cast<size_t>(n), '\0');
    env->GetByteArrayRegion(arr, 0, n, reinterpret_cast<jbyte *>(s.data()));
    return s;
}

jbyteArray to_bytes(JNIEnv * env, const std::string & s, size_t n) {
    jbyteArray out = env->NewByteArray(static_cast<jsize>(n));
    env->SetByteArrayRegion(out, 0, static_cast<jsize>(n), reinterpret_cast<const jbyte *>(s.data()));
    return out;
}

/** The length of the longest prefix of [s] that doesn't end part-way through a UTF-8 character. */
size_t complete_utf8(const std::string & s) {
    size_t n = s.size();
    // Look back over at most three continuation bytes for the start of the last character.
    for (size_t back = 1; back <= 4 && back <= n; back++) {
        const auto c = static_cast<unsigned char>(s[n - back]);
        if ((c & 0xC0) == 0x80) continue;           // a continuation byte: keep looking
        size_t need = 1;
        if      ((c & 0xE0) == 0xC0) need = 2;
        else if ((c & 0xF0) == 0xE0) need = 3;
        else if ((c & 0xF8) == 0xF0) need = 4;
        return back >= need ? n : n - back;         // the last character is complete, or cut it off
    }
    return n;
}

void throw_java(JNIEnv * env, const char * message) {
    jclass cls = env->FindClass("java/lang/IllegalStateException");
    if (cls != nullptr) env->ThrowNew(cls, message);
}

bool tokenize(const llama_vocab * vocab, const std::string & text, std::vector<llama_token> & out) {
    const int n = -llama_tokenize(vocab, text.data(), static_cast<int32_t>(text.size()), nullptr, 0, false, true);
    out.assign(static_cast<size_t>(std::max(n, 0)), 0);
    return n > 0 && llama_tokenize(vocab, text.data(), static_cast<int32_t>(text.size()), out.data(), n, false, true) >= 0;
}

} // namespace

extern "C" JNIEXPORT void JNICALL
Java_com_scrollrevise_app_ai_LlamaNative_init(JNIEnv * env, jobject, jstring jlibDir) {
    static std::atomic<bool> done{false};
    if (done.exchange(true)) return;
    llama_log_set(on_log, nullptr);
    // The CPU backend comes as one library per ARM generation, in the app's native library folder: load them all,
    // and ggml uses the best one this phone supports.
    const char * dir = env->GetStringUTFChars(jlibDir, nullptr);
    ggml_backend_load_all_from_path(dir);
    env->ReleaseStringUTFChars(jlibDir, dir);
    llama_backend_init();
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_scrollrevise_app_ai_LlamaNative_load(JNIEnv * env, jobject, jstring jpath, jint nCtx, jint nThreads) {
    llama_model_params mp = llama_model_default_params();   // memory-mapped: the file stays on storage, paged in
    const char * path = env->GetStringUTFChars(jpath, nullptr);
    llama_model * model = llama_model_load_from_file(path, mp);
    env->ReleaseStringUTFChars(jpath, path);
    if (model == nullptr) return 0;

    auto * s = new Session();
    s->model = model;
    llama_context_params cp = llama_context_default_params();
    cp.n_ctx = static_cast<uint32_t>(nCtx);
    cp.n_batch = 512;
    cp.n_ubatch = 512;
    cp.n_threads = nThreads;
    cp.n_threads_batch = nThreads;
    s->ctx = llama_init_from_model(model, cp);
    if (s->ctx == nullptr) {
        llama_model_free(model);
        delete s;
        return 0;
    }
    llama_set_abort_callback(s->ctx, should_abort, s);
    LOGI("loaded model, context %d tokens, %d threads", nCtx, nThreads);
    return reinterpret_cast<jlong>(s);
}

/**
 * Reads [jprompt] (the start of a prompt to come: the instructions and the card) now, while the student is still
 * reading or typing, and keeps the model's memory of it, so when the whole prompt comes only the rest needs reading.
 * Returns false if it couldn't (or was stopped).
 */
extern "C" JNIEXPORT jboolean JNICALL
Java_com_scrollrevise_app_ai_LlamaNative_prefill(JNIEnv * env, jobject, jlong handle, jbyteArray jprompt) {
    auto * s = reinterpret_cast<Session *>(handle);
    if (s == nullptr) return JNI_FALSE;
    s->cancel = false;
    std::vector<llama_token> tokens;
    if (!tokenize(llama_model_get_vocab(s->model), bytes_to_string(env, jprompt), tokens)) return JNI_FALSE;
    if (tokens == s->prefix) return JNI_TRUE;
    s->prefix.clear();
    s->prefix_state.clear();
    if (static_cast<int>(tokens.size()) + 64 >= static_cast<int>(llama_n_ctx(s->ctx))) return JNI_FALSE;
    llama_memory_clear(llama_get_memory(s->ctx), true);
    const int n_tokens = static_cast<int>(tokens.size());
    for (int i = 0; i < n_tokens; i += READ_BATCH) {
        const int n = std::min(READ_BATCH, n_tokens - i);
        if (s->cancel || llama_decode(s->ctx, llama_batch_get_one(tokens.data() + i, n)) != 0) {
            llama_memory_clear(llama_get_memory(s->ctx), true);
            return JNI_FALSE;
        }
    }
    const size_t size = llama_state_seq_get_size(s->ctx, 0);
    s->prefix_state.resize(size);
    if (size == 0 || llama_state_seq_get_data(s->ctx, s->prefix_state.data(), size, 0) != size) {
        s->prefix_state.clear();
        return JNI_FALSE;
    }
    s->prefix = tokens;
    LOGI("read ahead %d tokens (%zu bytes of state)", n_tokens, size);
    return JNI_TRUE;
}

/**
 * Generates a reply to [jprompt] (UTF-8 bytes of the fully formatted prompt). [listener], if not null, gets
 * onText(ByteArray) with all the text so far each time it grows. Returns the whole reply as UTF-8 bytes.
 *
 * [thinkBudget] > 0 means the prompt ends inside the model's reasoning (an open <think>): it may reason for that many
 * tokens, and if it hasn't closed its reasoning by then it's closed for it (with a word to say so), so it always gets
 * on to the answer. The reply then has the reasoning, </think>, and the answer; [maxTokens] covers both.
 */
extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_scrollrevise_app_ai_LlamaNative_generate(JNIEnv * env, jobject, jlong handle, jbyteArray jprompt, jint maxTokens,
                                                  jfloat temp, jint topK, jfloat topP, jfloat minP, jfloat presence,
                                                  jint seed, jint thinkBudget, jobject listener) {
    auto * s = reinterpret_cast<Session *>(handle);
    if (s == nullptr) { throw_java(env, "The model isn't loaded."); return nullptr; }
    s->cancel = false;
    s->finish_thinking = false;
    const llama_vocab * vocab = llama_model_get_vocab(s->model);
    const std::string prompt = bytes_to_string(env, jprompt);

    // Tokenize (special tokens such as <|im_start|> are read as tokens, not text).
    std::vector<llama_token> tokens;
    if (!tokenize(vocab, prompt, tokens)) {
        throw_java(env, "The prompt couldn't be read.");
        return nullptr;
    }
    const int n_prompt = static_cast<int>(tokens.size());
    const int n_ctx = static_cast<int>(llama_n_ctx(s->ctx));
    if (n_prompt + 8 >= n_ctx) { throw_java(env, "The question is too long for the model."); return nullptr; }
    const int budget = std::min<int>(maxTokens, n_ctx - n_prompt - 4);

    jmethodID on_text = nullptr;
    jmethodID on_progress = nullptr;
    if (listener != nullptr) {
        jclass cls = env->GetObjectClass(listener);
        on_text = env->GetMethodID(cls, "onText", "([B)V");
        on_progress = env->GetMethodID(cls, "onProgress", "(II)V");
        if (env->ExceptionCheck()) { env->ExceptionClear(); on_progress = nullptr; }
    }

    // Start from the part read ahead (prefill) if the prompt begins with it; otherwise from nothing.
    llama_memory_clear(llama_get_memory(s->ctx), true);
    int start = 0;
    const size_t np = s->prefix.size();
    if (np > 0 && np < tokens.size() && std::equal(s->prefix.begin(), s->prefix.end(), tokens.begin())) {
        if (llama_state_seq_set_data(s->ctx, s->prefix_state.data(), s->prefix_state.size(), 0) > 0) {
            start = static_cast<int>(np);
        } else {
            llama_memory_clear(llama_get_memory(s->ctx), true);
        }
    }
    if (on_progress != nullptr && start > 0) {
        env->CallVoidMethod(listener, on_progress, static_cast<jint>(start), static_cast<jint>(n_prompt));
        if (env->ExceptionCheck()) { env->ExceptionClear(); on_progress = nullptr; }
    }

    // Read the rest of the prompt, in batches so that how far it's got can be shown and a Stop is heard between them
    // as well as inside them.
    for (int i = start; i < n_prompt; i += READ_BATCH) {
        const int n = std::min(READ_BATCH, n_prompt - i);
        if (s->cancel || llama_decode(s->ctx, llama_batch_get_one(tokens.data() + i, n)) != 0) {
            if (s->cancel) return to_bytes(env, "", 0);
            throw_java(env, "The model couldn't read the question.");
            return nullptr;
        }
        if (on_progress != nullptr) {
            env->CallVoidMethod(listener, on_progress, static_cast<jint>(i + n), static_cast<jint>(n_prompt));
            if (env->ExceptionCheck()) { env->ExceptionClear(); on_progress = nullptr; }
        }
    }

    // The sampler: the recommended settings come from Kotlin. temp <= 0 means always the likeliest token.
    llama_sampler * smpl = llama_sampler_chain_init(llama_sampler_chain_default_params());
    if (presence != 0.0f) {
        llama_sampler_chain_add(smpl, llama_sampler_init_penalties(llama_vocab_n_tokens(vocab), 64, 1.0f, 0.0f, presence));
    }
    if (temp <= 0.0f) {
        llama_sampler_chain_add(smpl, llama_sampler_init_greedy());
    } else {
        if (topK > 0)    llama_sampler_chain_add(smpl, llama_sampler_init_top_k(topK));
        if (topP < 1.0f) llama_sampler_chain_add(smpl, llama_sampler_init_top_p(topP, 1));
        if (minP > 0.0f) llama_sampler_chain_add(smpl, llama_sampler_init_min_p(minP, 1));
        llama_sampler_chain_add(smpl, llama_sampler_init_temp(temp));
        llama_sampler_chain_add(smpl, llama_sampler_init_dist(static_cast<uint32_t>(seed)));
    }

    // Reasoning first, if asked for: the token that ends it, and what's said to end it if it runs over its budget.
    bool thinking = thinkBudget > 0;
    int thought = 0;
    llama_token think_end = LLAMA_TOKEN_NULL;
    if (thinking) {
        std::vector<llama_token> end;
        if (tokenize(vocab, "</think>", end) && end.size() == 1) think_end = end[0];
    }
    static const char * const kStopThinking = "\n\nI have enough to answer now.\n</think>\n\n";

    std::string out;
    size_t sent = 0;
    char piece[256];
    auto send = [&]() -> bool {
        if (on_text == nullptr) return true;
        const size_t ok = complete_utf8(out);
        if (ok > sent) {
            jbyteArray so_far = to_bytes(env, out, ok);
            env->CallVoidMethod(listener, on_text, so_far);
            env->DeleteLocalRef(so_far);
            sent = ok;
            if (env->ExceptionCheck()) return false;
        }
        return true;
    };
    for (int i = 0; i < budget && !s->cancel; i++) {
        if (thinking && (thought >= thinkBudget || s->finish_thinking)) {
            // Out of time to think (or told to answer now): close the reasoning for it and carry on to the answer.
            thinking = false;
            std::vector<llama_token> stop;
            if (!tokenize(vocab, kStopThinking, stop) ||
                llama_decode(s->ctx, llama_batch_get_one(stop.data(), static_cast<int32_t>(stop.size()))) != 0) break;
            out += kStopThinking;
            if (!send()) break;
            continue;
        }
        llama_token t = llama_sampler_sample(smpl, s->ctx, -1);
        if (llama_vocab_is_eog(vocab, t)) break;
        if (thinking) {
            thought++;
            if (t == think_end) thinking = false;
        }
        if (t != LLAMA_TOKEN_NULL && t == think_end) {
            out += "</think>";      // (written out whether or not the vocabulary counts it as a control token)
        } else {
            const int n = llama_token_to_piece(vocab, t, piece, sizeof(piece), 0, false);
            if (n > 0) out.append(piece, static_cast<size_t>(n));
        }
        if (!send()) break;
        if (llama_decode(s->ctx, llama_batch_get_one(&t, 1)) != 0) break;
    }
    llama_sampler_free(smpl);
    return to_bytes(env, out, complete_utf8(out));
}

extern "C" JNIEXPORT void JNICALL
Java_com_scrollrevise_app_ai_LlamaNative_cancel(JNIEnv *, jobject, jlong handle) {
    auto * s = reinterpret_cast<Session *>(handle);
    if (s != nullptr) s->cancel = true;
}

extern "C" JNIEXPORT void JNICALL
Java_com_scrollrevise_app_ai_LlamaNative_setThreads(JNIEnv *, jobject, jlong handle, jint n) {
    auto * s = reinterpret_cast<Session *>(handle);
    if (s != nullptr && n > 0) llama_set_n_threads(s->ctx, n, n);
}

extern "C" JNIEXPORT void JNICALL
Java_com_scrollrevise_app_ai_LlamaNative_finishThinking(JNIEnv *, jobject, jlong handle) {
    auto * s = reinterpret_cast<Session *>(handle);
    if (s != nullptr) s->finish_thinking = true;
}

extern "C" JNIEXPORT void JNICALL
Java_com_scrollrevise_app_ai_LlamaNative_free(JNIEnv *, jobject, jlong handle) {
    auto * s = reinterpret_cast<Session *>(handle);
    if (s == nullptr) return;
    llama_free(s->ctx);
    llama_model_free(s->model);
    delete s;
}
