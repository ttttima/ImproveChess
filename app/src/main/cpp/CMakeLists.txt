cmake_minimum_required(VERSION 3.22)
project(stockfish CXX)

# Stockfish 19, built as a standalone UCI executable. It is named libstockfish.so so that
# Android's package installer extracts it to nativeLibraryDir, the only place an app may exec from.
set(SF ${CMAKE_CURRENT_SOURCE_DIR}/stockfish/src)
file(GLOB SF_SOURCES
    ${SF}/*.cpp
    ${SF}/nnue/*.cpp
    ${SF}/nnue/features/*.cpp
    ${SF}/syzygy/*.cpp)

add_executable(stockfish ${SF_SOURCES})
set_target_properties(stockfish PROPERTIES
    OUTPUT_NAME "stockfish.so"
    PREFIX "lib"
    SUFFIX ""
    RUNTIME_OUTPUT_DIRECTORY ${CMAKE_LIBRARY_OUTPUT_DIRECTORY})

set(CMAKE_CXX_STANDARD 17)
target_compile_features(stockfish PRIVATE cxx_std_17)
target_compile_options(stockfish PRIVATE -O3 -fno-exceptions -funroll-loops -Wno-everything)
# The network ships as an app asset and is passed via the EvalFile UCI option.
target_compile_definitions(stockfish PRIVATE NDEBUG IS_64BIT USE_POPCNT NNUE_EMBEDDING_OFF ARCH=android)

if(ANDROID_ABI STREQUAL "arm64-v8a")
    target_compile_definitions(stockfish PRIVATE USE_NEON=8)
elseif(ANDROID_ABI STREQUAL "x86_64")
    # The Android x86_64 ABI guarantees SSE4.2 and POPCNT.
    target_compile_definitions(stockfish PRIVATE USE_SSE41 USE_SSSE3 USE_SSE2)
    target_compile_options(stockfish PRIVATE -msse4.1 -mssse3 -mpopcnt)
endif()

target_link_options(stockfish PRIVATE -static-libstdc++ -Wl,--gc-sections -s)
target_link_libraries(stockfish PRIVATE m)
