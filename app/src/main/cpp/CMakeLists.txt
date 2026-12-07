cmake_minimum_required(VERSION 3.22.1)

project("rublend_native" LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

add_library(
    rublend_native
    SHARED
    rublend_native.cpp
)

target_compile_options(
    rublend_native
    PRIVATE
    -Wall
    -Wextra
    -Wno-unused-parameter
    $<$<CONFIG:Release>:-O3>
    $<$<CONFIG:Release>:-ffast-math>
)

find_library(
    log-lib
    log
)

find_library(
    android-lib
    android
)

target_link_libraries(
    rublend_native
    ${log-lib}
    ${android-lib}
)
