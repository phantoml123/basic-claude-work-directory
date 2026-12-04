# The on-device AI engine: PrismML's llama.cpp fork (llama.cpp/, see PRISM_COMMIT), which runs the Bonsai models'
# ternary weights, plus a small JNI bridge (llm_bridge.cpp) for com.scrollrevise.app.ai.LlamaNative.
cmake_minimum_required(VERSION 3.22)
project("scrollrevise_llm" LANGUAGES C CXX)

set(CMAKE_C_STANDARD 11)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Only the library: no tools, examples, tests, server or common helpers.
set(LLAMA_BUILD_COMMON   OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS    OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS    OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER   OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_APP      OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_UI       OFF CACHE BOOL "" FORCE)
set(LLAMA_OPENSSL        OFF CACHE BOOL "" FORCE)
# CPU only. Every ARM generation's kernels are built (dot product, int8 matrix multiply, SVE...) as separate
# libraries, and the best one the phone supports is loaded at run time. KleidiAI adds Arm's fast matrix kernels.
set(GGML_NATIVE           OFF CACHE BOOL "" FORCE)
set(GGML_BACKEND_DL       ON  CACHE BOOL "" FORCE)
set(GGML_CPU_ALL_VARIANTS ON  CACHE BOOL "" FORCE)
set(GGML_CPU_KLEIDIAI     ON  CACHE BOOL "" FORCE)
set(GGML_OPENMP           ON  CACHE BOOL "" FORCE)
set(GGML_LLAMAFILE        OFF CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS     ON  CACHE BOOL "" FORCE)
# The vision part (llama.cpp's mtmd, in llama.cpp/tools/mtmd): the quick model reads the scratch pad with it. Images
# only: no video (it would need ffmpeg) and no audio use.
set(LLAMA_BUILD_MTMD      ON  CACHE BOOL "" FORCE)
set(MTMD_VIDEO            OFF CACHE BOOL "" FORCE)

add_subdirectory(llama.cpp build-llama)

add_library(scrollrevise_llm SHARED llm_bridge.cpp)
target_include_directories(scrollrevise_llm PRIVATE llama.cpp/include llama.cpp/ggml/include llama.cpp/tools/mtmd)
target_link_libraries(scrollrevise_llm llama ggml mtmd android log)
