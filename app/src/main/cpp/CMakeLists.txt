# CMake build for the Needle JNI bridge.
#
# The Needle engine ships as a static archive libneedle.a (arm64, C++, libc++).
# We link it into a single shared library "needlebridge" alongside the JNI
# wrapper (needle_jni.cpp). Kotlin loads "needlebridge" via System.loadLibrary.
#
# C++ runtime: app/build.gradle.kts passes -DANDROID_STL=c++_static to CMake,
# so the NDK toolchain links libc++_static automatically. No explicit runtime
# link needed here.

cmake_minimum_required(VERSION 3.22.1)
project(needlebridge LANGUAGES CXX)

# --- the engine's C API header (shipped next to libneedle.a) ---------------
set(NEEDLE_HEADER_DIR ${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/${ANDROID_ABI})
include_directories(${NEEDLE_HEADER_DIR})

# --- the engine static archive ---------------------------------------------
# Located in app/src/main/jniLibs/<abi>/ (checked into the repo).
add_library(needle_engine STATIC IMPORTED)
set_target_properties(needle_engine PROPERTIES
    IMPORTED_LOCATION ${NEEDLE_HEADER_DIR}/libneedle.a
)

# --- the JNI bridge ---------------------------------------------------------
add_library(needlebridge SHARED needle_jni.cpp)

# Order matters: needle_engine must come after needlebridge so the linker
# pulls the needle_* C symbols out of the static archive on demand.
target_link_libraries(needlebridge
    needle_engine
    log          # Android logging (android/log.h)
)

# The engine's internal ThreadPool uses pthreads/atomic; link both explicitly.
find_package(Threads REQUIRED)
target_link_libraries(needlebridge Threads::Threads)
