# Android (bionic) aarch64, e.g. a JDK running in Termux.
# Uses the NDK's clang directly instead of the NDK's android.toolchain.cmake, so CMAKE_SYSTEM_NAME
# stays Linux and the libraries are built like the other Linux targets (JDK jni_md.h).
set(CMAKE_SYSTEM_NAME Linux)
set(CMAKE_SYSTEM_PROCESSOR aarch64)
set(LAVADSP_ANDROID ON)

if(NOT DEFINED ENV{ANDROID_NDK_ROOT})
    message(FATAL_ERROR "ANDROID_NDK_ROOT must point to an Android NDK")
endif()

# Lowest API level Termux supports
set(ANDROID_API 24)
set(_NDK_BIN "$ENV{ANDROID_NDK_ROOT}/toolchains/llvm/prebuilt/linux-x86_64/bin")

set(CMAKE_C_COMPILER "${_NDK_BIN}/aarch64-linux-android${ANDROID_API}-clang")
set(CMAKE_CXX_COMPILER "${_NDK_BIN}/aarch64-linux-android${ANDROID_API}-clang++")
set(CMAKE_AR "${_NDK_BIN}/llvm-ar" CACHE FILEPATH "")
set(CMAKE_RANLIB "${_NDK_BIN}/llvm-ranlib" CACHE FILEPATH "")
set(CMAKE_STRIP "${_NDK_BIN}/llvm-strip" CACHE FILEPATH "")

# 16 KB pages are required from Android 15. --no-undefined fails the build instead of the load on a
# phone when a symbol is missing (the NDK's own toolchain file does the same).
set(CMAKE_SHARED_LINKER_FLAGS_INIT "-Wl,-z,max-page-size=16384 -Wl,--no-undefined")

set(CMAKE_FIND_ROOT_PATH_MODE_PROGRAM NEVER)
set(CMAKE_FIND_ROOT_PATH_MODE_LIBRARY ONLY)
set(CMAKE_FIND_ROOT_PATH_MODE_INCLUDE ONLY)
