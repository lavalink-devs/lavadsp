# Linux targets are cross compiled with Zig (https://ziglang.org), set ZIG_TARGET before including this.
# Zig links against glibc stubs of the version in ZIG_TARGET (x86_64-linux-gnu.2.17) and brings its own
# static libc++, so the libraries run on any distro with that glibc (or musl) without further dependencies.
set(CMAKE_SYSTEM_NAME Linux)

find_program(ZIG zig PATHS "$ENV{HOME}/zig" REQUIRED)
set(CMAKE_C_COMPILER "${ZIG}" cc -target ${ZIG_TARGET})
set(CMAKE_CXX_COMPILER "${ZIG}" c++ -target ${ZIG_TARGET})

set(CMAKE_FIND_ROOT_PATH_MODE_PROGRAM NEVER)
set(CMAKE_FIND_ROOT_PATH_MODE_LIBRARY ONLY)
set(CMAKE_FIND_ROOT_PATH_MODE_INCLUDE ONLY)
