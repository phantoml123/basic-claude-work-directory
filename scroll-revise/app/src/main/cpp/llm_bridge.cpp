// The JNI side of com.scrollrevise.app.ai.LlamaNative: load a GGUF model once, then turn a fully formatted prompt into
// text. Kotlin builds the prompt (the model's chat format), so this file knows nothing about chat templates.
// With the model's vision part (its mmproj file, through llama.cpp's mtmd), a prompt can also have a picture in it.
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
#include "mtmd.h"
#include "mtmd-helper.h"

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
    // The vision part (loaded with loadVision), for prompts with a picture; null until then.
    mtmd_context * vision = nullptr;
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

/** Reads [n] tokens into the model's memory at positions [pos]..: true if it worked. Only the last one's output is kept. */
bool decode_at(llama_context * ctx, const llama_token * tokens, int n, llama_pos pos) {
    llama_batch b = llama_batch_init(n, 0, 1);
    for (int i = 0; i < n; i++) {
        b.token[i] = tokens[i];
        b.pos[i] = pos + i;
        b.n_seq_id[i] = 1;
        b.seq_id[i][0] = 0;
        b.logits[i] = i == n - 1;
    }
    b.n_tokens = n;
    const bool ok = llama_decode(ctx, b) == 0;
    llama_batch_free(b);
    return ok;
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
 * The reply, once the prompt is in the model's memory up to position [n_past]: sampled token by token (see generate),
 * each read back at the next position. Shared by prompts with and without a picture.
 */
static jbyteArray reply(JNIEnv * env, Session * s, llama_pos n_past, int budget, float temp, int topK, float topP, float minP,
                 float presence, int seed, int thinkBudget, jobject listener, jmethodID on_text) {
    const llama_vocab * vocab = llama_model_get_vocab(s->model);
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
            if (!tokenize(vocab, kStopThinking, stop) || !decode_at(s->ctx, stop.data(), static_cast<int>(stop.size()), n_past)) break;
            n_past += static_cast<llama_pos>(stop.size());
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
        if (!decode_at(s->ctx, &t, 1, n_past)) break;
        n_past++;
    }
    llama_sampler_free(smpl);
    return to_bytes(env, out, complete_utf8(out));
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

    return reply(env, s, n_prompt, budget, temp, topK, topP, minP, presence, seed, thinkBudget, listener, on_text);
}

/**
 * Loads the model's vision part ([jpath], its mmproj file) so prompts can have a picture in them. [maxImageTokens]
 * limits how many tokens a picture is read as (fewer is quicker; 0 for the model's own limit). Returns false if it
 * couldn't.
 */
extern "C" JNIEXPORT jboolean JNICALL
Java_com_scrollrevise_app_ai_LlamaNative_loadVision(JNIEnv * env, jobject, jlong handle, jstring jpath, jint nThreads,
                                                    jint maxImageTokens) {
    auto * s = reinterpret_cast<Session *>(handle);
    if (s == nullptr) return JNI_FALSE;
    if (s->vision != nullptr) return JNI_TRUE;
    mtmd_context_params p = mtmd_context_params_default();
    p.use_gpu = false;
    p.print_timings = false;
    p.warmup = false;
    p.n_threads = nThreads;
    if (maxImageTokens > 0) p.image_max_tokens = maxImageTokens;
    const char * path = env->GetStringUTFChars(jpath, nullptr);
    s->vision = mtmd_init_from_file(path, s->model, p);
    env->ReleaseStringUTFChars(jpath, path);
    LOGI("vision %s", s->vision != nullptr ? "loaded" : "failed to load");
    return s->vision != nullptr ? JNI_TRUE : JNI_FALSE;
}

/**
 * Like generate, for a prompt with a picture: [jprompt] has mtmd's marker (LlamaNative.IMAGE) where the picture goes,
 * and [rgb] is the picture, [width] × [height] pixels, three bytes (red, green, blue) each, row by row. No reasoning,
 * and no reading ahead (the picture is new each time).
 */
extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_scrollrevise_app_ai_LlamaNative_generateWithImage(JNIEnv * env, jobject, jlong handle, jbyteArray jprompt,
                                                           jbyteArray rgb, jint width, jint height, jint maxTokens,
                                                           jfloat temp, jint topK, jfloat topP, jfloat minP,
                                                           jfloat presence, jint seed, jobject listener) {
    auto * s = reinterpret_cast<Session *>(handle);
    if (s == nullptr) { throw_java(env, "The model isn't loaded."); return nullptr; }
    if (s->vision == nullptr) { throw_java(env, "The model can't see pictures (its vision part isn't loaded)."); return nullptr; }
    s->cancel = false;
    s->finish_thinking = false;
    const std::string prompt = bytes_to_string(env, jprompt);
    const std::string pixels = bytes_to_string(env, rgb);
    if (width <= 0 || height <= 0 || pixels.size() != static_cast<size_t>(width) * height * 3) {
        throw_java(env, "The picture isn't the size it says.");
        return nullptr;
    }
    mtmd_bitmap * bitmap = mtmd_bitmap_init(static_cast<uint32_t>(width), static_cast<uint32_t>(height),
                                            reinterpret_cast<const unsigned char *>(pixels.data()));
    mtmd_input_chunks * chunks = mtmd_input_chunks_init();
    mtmd_input_text text{prompt.c_str(), prompt.size(), false, true};
    const mtmd_bitmap * bitmaps[] = {bitmap};
    const int32_t tokenized = mtmd_tokenize(s->vision, chunks, &text, bitmaps, 1);
    mtmd_bitmap_free(bitmap);
    if (tokenized != 0) {
        mtmd_input_chunks_free(chunks);
        throw_java(env, "The prompt and picture couldn't be read.");
        return nullptr;
    }
    const size_t n_tokens = mtmd_helper_get_n_tokens(chunks);
    const int n_ctx = static_cast<int>(llama_n_ctx(s->ctx));
    if (static_cast<int>(n_tokens) + 8 >= n_ctx) {
        mtmd_input_chunks_free(chunks);
        throw_java(env, "The picture and question are too long for the model.");
        return nullptr;
    }

    jmethodID on_text = nullptr;
    if (listener != nullptr) {
        jclass cls = env->GetObjectClass(listener);
        on_text = env->GetMethodID(cls, "onText", "([B)V");
        if (env->ExceptionCheck()) { env->ExceptionClear(); on_text = nullptr; }
    }

    // The prefill's memory isn't used here (it's for text prompts), so read it all from nothing.
    llama_memory_clear(llama_get_memory(s->ctx), true);
    llama_pos n_past = 0;
    const int32_t read = mtmd_helper_eval_chunks(s->vision, s->ctx, chunks, 0, 0, 512, true, &n_past);
    mtmd_input_chunks_free(chunks);
    s->prefix.clear();
    s->prefix_state.clear();
    if (read != 0) {
        if (s->cancel) return to_bytes(env, "", 0);
        throw_java(env, "The model couldn't read the picture.");
        return nullptr;
    }
    const int budget = std::min<int>(maxTokens, n_ctx - static_cast<int>(n_tokens) - 4);
    return reply(env, s, n_past, budget, temp, topK, topP, minP, presence, seed, 0, listener, on_text);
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
    if (s->vision != nullptr) mtmd_free(s->vision);
    llama_free(s->ctx);
    llama_model_free(s->model);
    delete s;
}
