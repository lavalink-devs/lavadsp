cmake_minimum_required(VERSION 3.16)
project(lavadsp-natives C CXX)

# Built by .github/workflows/build-natives.yml, one build directory per target:
#   cmake -S natives -B build/<target> -DCMAKE_BUILD_TYPE=Release [-DCMAKE_TOOLCHAIN_FILE=cmake/toolchain-<target>.cmake]
#   cmake --build build/<target> --config Release
# The libraries end up in DIST_DIR (default: <build dir>/dist).
#
#   timescale       every target
#   timescale-avx2  x86 targets, loaded by lavadsp instead of timescale when the CPU supports AVX2
#   detector        native-loader's CPU feature detector, needed to pick timescale-avx2

set(DIST_DIR "${CMAKE_BINARY_DIR}/dist" CACHE PATH "Where the built libraries are put")

# C17: GCC 15 defaults to C23, where glibc >= 2.38 headers redirect scanf/strtol
# to __isoc23_* symbols, which raises the required glibc to 2.38
set(CMAKE_C_STANDARD 17)
set(CMAKE_C_STANDARD_REQUIRED ON)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

# The target's processor. Without a toolchain file CMAKE_SYSTEM_PROCESSOR is the host's, so on macOS
# CMAKE_OSX_ARCHITECTURES and with Visual Studio the generator platform (-A) name the target instead.
string(TOLOWER "${CMAKE_SYSTEM_PROCESSOR}" LAVADSP_PROCESSOR)
if(APPLE AND CMAKE_OSX_ARCHITECTURES)
    if(CMAKE_OSX_ARCHITECTURES MATCHES ";")
        message(FATAL_ERROR "Build one architecture at a time and merge them with lipo: timescale-avx2 & detector are x86_64 only")
    endif()
    set(LAVADSP_PROCESSOR "${CMAKE_OSX_ARCHITECTURES}")
elseif(MSVC AND CMAKE_GENERATOR_PLATFORM)
    string(TOLOWER "${CMAKE_GENERATOR_PLATFORM}" LAVADSP_PROCESSOR)
    if(LAVADSP_PROCESSOR STREQUAL "win32")
        set(LAVADSP_PROCESSOR x86)
    endif()
endif()
if(LAVADSP_PROCESSOR MATCHES "^(x86_64|amd64|x64|x86|i[3-6]86)$")
    set(LAVADSP_X86 ON)
else()
    set(LAVADSP_X86 OFF)
endif()
message(STATUS "Target processor: ${LAVADSP_PROCESSOR} (x86: ${LAVADSP_X86})")

# cpu_features 0.4 only supports x86 on Windows & macOS
if(LAVADSP_X86 OR CMAKE_SYSTEM_NAME STREQUAL "Linux")
    set(LAVADSP_DETECTOR_DEFAULT ON)
else()
    set(LAVADSP_DETECTOR_DEFAULT OFF)
endif()
option(LAVADSP_DETECTOR "Build native-loader's CPU feature detector" ${LAVADSP_DETECTOR_DEFAULT})
option(LAVADSP_AVX2 "Build timescale-avx2" ${LAVADSP_X86})

# JNI headers of the JDK in JAVA_HOME (find_package(JNI) does not work when cross compiling)
if(NOT DEFINED ENV{JAVA_HOME})
    message(FATAL_ERROR "JAVA_HOME must point to a JDK for the JNI headers")
endif()
file(TO_CMAKE_PATH "$ENV{JAVA_HOME}" JAVA_HOME)
if(CMAKE_SYSTEM_NAME STREQUAL "Windows")
    set(JNI_PLATFORM win32)
elseif(CMAKE_SYSTEM_NAME STREQUAL "Darwin")
    set(JNI_PLATFORM darwin)
else()
    set(JNI_PLATFORM linux)
endif()
set(JNI_INCLUDE_DIRS "${JAVA_HOME}/include" "${JAVA_HOME}/include/${JNI_PLATFORM}")

if(MSVC)
    # Link the C/C++ runtime statically so the dlls only depend on system dlls
    set(CMAKE_MSVC_RUNTIME_LIBRARY "MultiThreaded")
    set(LAVADSP_FLAGS /O2)
else()
    set(LAVADSP_FLAGS -O3 -fvisibility=hidden -ffunction-sections -fdata-sections)
endif()

if(APPLE)
    set(LAVADSP_LINK_FLAGS -Wl,-dead_strip)
elseif(WIN32 AND NOT MSVC)
    set(LAVADSP_LINK_FLAGS -static -Wl,--gc-sections -s)
elseif(NOT MSVC)
    set(LAVADSP_LINK_FLAGS -Wl,--gc-sections -Wl,--strip-all)
    # Link the C++ runtime statically, so the libraries only need libc (and libm). Zig always does.
    if(LAVADSP_ANDROID)
        list(APPEND LAVADSP_LINK_FLAGS -static-libstdc++)
    elseif(NOT CMAKE_CXX_COMPILER MATCHES "zig")
        list(APPEND LAVADSP_LINK_FLAGS -static-libstdc++ -static-libgcc)
    endif()
endif()

function(lavadsp_library name)
    add_library(${name} SHARED ${ARGN})
    target_include_directories(${name} SYSTEM PRIVATE ${JNI_INCLUDE_DIRS})
    target_compile_options(${name} PRIVATE ${LAVADSP_FLAGS})
    target_link_options(${name} PRIVATE ${LAVADSP_LINK_FLAGS})
    if(NOT MSVC AND NOT APPLE)
        target_link_libraries(${name} PRIVATE m)
    endif()
    if(WIN32)
        # timescale.dll, not libtimescale.dll with MinGW
        set_target_properties(${name} PROPERTIES PREFIX "")
    endif()
    # Same output directory for every config & generator (MSVC adds Release/ otherwise)
    set_target_properties(${name} PROPERTIES
        LIBRARY_OUTPUT_DIRECTORY "${DIST_DIR}"
        LIBRARY_OUTPUT_DIRECTORY_RELEASE "${DIST_DIR}"
        RUNTIME_OUTPUT_DIRECTORY "${DIST_DIR}"
        RUNTIME_OUTPUT_DIRECTORY_RELEASE "${DIST_DIR}")
endfunction()

# -----------------------------------------------------------------------------
# timescale: SoundTouch with a JNI interface
# -----------------------------------------------------------------------------
file(GLOB TIMESCALE_SOURCES CONFIGURE_DEPENDS
    "${CMAKE_CURRENT_SOURCE_DIR}/timescale/*.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/timescale/soundtouch/*.cpp")

function(lavadsp_timescale name)
    lavadsp_library(${name} ${TIMESCALE_SOURCES})
    target_compile_definitions(${name} PRIVATE ST_NO_EXCEPTION_HANDLING)
    if(NOT MSVC)
        target_compile_options(${name} PRIVATE -fno-exceptions -fno-rtti)
    endif()
    # 32-bit Linux builds keep SoundTouch's x86 optimizations off, as the previous builds did
    if(LAVADSP_PROCESSOR MATCHES "^(x86|i[3-6]86)$" AND CMAKE_SYSTEM_NAME STREQUAL "Linux")
        target_compile_definitions(${name} PRIVATE SOUNDTOUCH_DISABLE_X86_OPTIMIZATIONS)
    endif()
endfunction()

lavadsp_timescale(timescale)

if(LAVADSP_AVX2)
    lavadsp_timescale(timescale-avx2)
    if(MSVC)
        target_compile_options(timescale-avx2 PRIVATE /arch:AVX2)
    else()
        target_compile_options(timescale-avx2 PRIVATE -mavx2)
    endif()
endif()

# -----------------------------------------------------------------------------
# detector: native-loader's CPU feature detector, using Google's cpu_features
# -----------------------------------------------------------------------------
if(LAVADSP_DETECTOR)
    set(CPU_FEATURES_DIR "${CMAKE_CURRENT_SOURCE_DIR}/detector/cpu_features")
    if(NOT EXISTS "${CPU_FEATURES_DIR}/src")
        message(FATAL_ERROR "${CPU_FEATURES_DIR} is empty, run: git submodule update --init")
    endif()

    if(LAVADSP_X86)
        set(CPU_FEATURES_ARCH x86)
    elseif(LAVADSP_PROCESSOR MATCHES "^(aarch64|arm64)")
        set(CPU_FEATURES_ARCH aarch64)
    elseif(LAVADSP_PROCESSOR MATCHES "^arm")
        set(CPU_FEATURES_ARCH arm)
    else()
        message(FATAL_ERROR "No CPU feature detection for ${CMAKE_SYSTEM_PROCESSOR}")
    endif()

    set(DETECTOR_SOURCES
        "${CMAKE_CURRENT_SOURCE_DIR}/detector/detector.cpp"
        "${CPU_FEATURES_DIR}/src/cpuinfo_${CPU_FEATURES_ARCH}.c"
        "${CPU_FEATURES_DIR}/src/filesystem.c"
        "${CPU_FEATURES_DIR}/src/stack_line_reader.c"
        "${CPU_FEATURES_DIR}/src/string_view.c")
    if(NOT LAVADSP_X86)
        list(APPEND DETECTOR_SOURCES
            "${CPU_FEATURES_DIR}/src/hwcaps.c"
            "${CPU_FEATURES_DIR}/src/unix_features_aggregator.c")
    endif()

    lavadsp_library(detector ${DETECTOR_SOURCES})
    target_include_directories(detector PRIVATE "${CPU_FEATURES_DIR}/include")
    target_compile_definitions(detector PRIVATE STACK_LINE_READER_BUFFER_SIZE=1024)
    if(NOT WIN32 AND NOT APPLE)
        target_compile_definitions(detector PRIVATE HAVE_STRONG_GETAUXVAL)
    endif()
endif()
