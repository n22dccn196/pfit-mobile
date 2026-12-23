// Offline classifier probe. Reads one test string per line, no UI privileges.
#include "llama.h"
#include <algorithm>
#include <chrono>
#include <cmath>
#include <iostream>
#include <string>
#include <vector>

using namespace std;
using Clock = chrono::steady_clock;

int main(int argc, char** argv) {
    if (argc != 3) return 1;
    const bool embed = string(argv[2]) == "embed";
    llama_backend_init();
    auto *model = llama_model_load_from_file(argv[1], llama_model_default_params());
    if (!model) return 2;
    auto params = llama_context_default_params();
    params.n_ctx = params.n_batch = params.n_ubatch = 512;
    params.n_threads = params.n_threads_batch = 3;
    params.embeddings = embed;
    if (embed) params.pooling_type = LLAMA_POOLING_TYPE_LAST;
    auto *ctx = llama_init_from_model(model, params);
    if (!ctx) return 3;
    auto vocab = llama_model_get_vocab(model);
    string text;
    while (getline(cin, text)) {
        auto begin = Clock::now();
        llama_memory_clear(llama_get_memory(ctx), true);
        if (embed) text += "<|endoftext|>";
        else text = "<|im_start|>system\nClassify the Vietnamese request. A: open clock. B: show alarm list. C: multiply two numbers. D: other, ambiguous or negated. Reply only A, B, C or D.<|im_end|>\n<|im_start|>user\n" + text + "<|im_end|>\n<|im_start|>assistant\n";
        vector<llama_token> tokens(512);
        int n = llama_tokenize(vocab, text.data(), text.size(), tokens.data(), tokens.size(), false, true);
        if (n <= 0 || llama_decode(ctx, llama_batch_get_one(tokens.data(), n))) return 4;
        vector<float> scores;
        if (embed) {
            auto *v = llama_get_embeddings_seq(ctx, 0);
            if (!v) return 5;
            scores.assign(v, v + llama_model_n_embd(model));
        } else {
            auto *logits = llama_get_logits_ith(ctx, -1);
            if (!logits) return 6;
            for (char c : string("ABCD")) {
                llama_token id;
                if (llama_tokenize(vocab, &c, 1, &id, 1, false, false) != 1) return 7;
                scores.push_back(logits[id]);
            }
        }
        cout << chrono::duration<double, milli>(Clock::now()-begin).count();
        for (float score : scores) {
            if (!isfinite(score)) return 8;
            cout << " " << score;
        }
        cout << endl;
    }
    llama_free(ctx);
    llama_model_free(model);
    llama_backend_free();
}
