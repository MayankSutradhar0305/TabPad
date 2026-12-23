cmake_minimum_required(VERSION 3.22.1)
project(tabpad_midi LANGUAGES CXX)

add_library(
    tabpad_midi
    SHARED
    MidiEngine.cpp
    JniBridge.cpp
)

find_library(log-lib log)
find_library(amidi-lib amidi)

if(CMAKE_ANDROID_ARCH_ABI STREQUAL "arm64-v8a")
    # Tuned for Galaxy Tab S4 (Snapdragon 835 / Kryo 280, ARMv8.0-A compatible)
    target_compile_options(tabpad_midi PRIVATE
        -std=c++17
        -O3
        -march=armv8-a
        -mtune=cortex-a73
        -fomit-frame-pointer
        -ffunction-sections
        -fdata-sections
        -fvisibility=hidden
        -Wall
        -Wextra
    )
    target_link_options(tabpad_midi PRIVATE -Wl,--gc-sections)
else()
    target_compile_options(tabpad_midi PRIVATE -std=c++17 -O3 -fvisibility=hidden -Wall -Wextra)
endif()

target_link_libraries(
    tabpad_midi
    ${amidi-lib}
    ${log-lib}
)
