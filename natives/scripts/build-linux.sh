#!/usr/bin/env bash
# Builds the natives of one Linux target with its toolchain file and checks what they depend on.
#   natives/scripts/build-linux.sh <target> <dist dir>
# The toolchain (Zig or the Android NDK) must be set up already, see cmake/toolchain-<target>.cmake.
set -euo pipefail

TARGET="$1"
DIST_DIR="$(mkdir -p "$2" && cd "$2" && pwd)"
NATIVES_DIR="$(cd "$(dirname "$0")/.." && pwd)"
# Keep the natives loadable on older distros (CentOS 7 / Ubuntu 14.04 era)
MAX_GLIBC="${MAX_GLIBC:-GLIBC_2.17}"

# From inside the build directory: CMake's C++ standard library probe makes Zig write a file named "-"
# into the working directory
BUILD_DIR="${RUNNER_TEMP:-$NATIVES_DIR/build}/build-$TARGET"
mkdir -p "$BUILD_DIR"
cd "$BUILD_DIR"
cmake "$NATIVES_DIR" \
    -DCMAKE_BUILD_TYPE=Release \
    -DCMAKE_TOOLCHAIN_FILE="$NATIVES_DIR/cmake/toolchain-$TARGET.cmake" \
    -DDIST_DIR="$DIST_DIR"
cmake --build . -j"$(nproc)"

for LIB in "$DIST_DIR"/*.so; do
    NEEDED=$(readelf -d "$LIB" | grep -o 'Shared library: \[[^]]*\]' | sed 's/.*\[\(.*\)\]/\1/' | tr '\n' ' ' | sed 's/ $//')
    REQUIRED=$(objdump -T "$LIB" | grep -o 'GLIBC_[0-9][0-9.]*' | sort -uV | tail -1 || true)
    echo "$TARGET $(basename "$LIB"): needs $NEEDED${REQUIRED:+, $REQUIRED}" | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}"

    # Only libc & co, the C++ runtime is linked statically
    if echo "$NEEDED" | tr ' ' '\n' | grep -qvE '^(|libc\.so(\.6)?|libm\.so(\.6)?|libdl\.so(\.2)?|libpthread\.so\.0|ld-linux[a-z0-9_.-]*)$'; then
        echo "::error::$LIB depends on a library that is not part of libc"
        exit 1
    fi
    if [ -n "$REQUIRED" ] && [ "$(printf '%s\n%s\n' "$REQUIRED" "$MAX_GLIBC" | sort -V | tail -1)" != "$MAX_GLIBC" ]; then
        echo "::error::$LIB requires $REQUIRED, newer than $MAX_GLIBC. Symbols:"
        objdump -T "$LIB" | grep -E "\(?$REQUIRED\)?" || true
        exit 1
    fi
done
