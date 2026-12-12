cmake_minimum_required(VERSION 3.22.1)
project("archiver_yv" LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(
    archiver_yv
    SHARED
    native-archiver.cpp
)

# Android 15+ 16KB ELF page-size alignment + size/speed optimizations
target_compile_options(
    archiver_yv
    PRIVATE
    -O3
    -ffunction-sections
    -fdata-sections
    -fvisibility=hidden
)

target_link_options(
    archiver_yv
    PRIVATE
    "-Wl,-z,max-page-size=16384"
    "-Wl,--gc-sections"
)

find_library(log-lib log)
find_library(z-lib z)

target_link_libraries(
    archiver_yv
    ${log-lib}
    ${z-lib}
)
