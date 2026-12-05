# SPDX-License-Identifier: GPL-2.0-or-later
cmake_minimum_required(VERSION 3.16)
project(par2jni LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 14)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

get_filename_component(REPO_ROOT "${CMAKE_CURRENT_SOURCE_DIR}/.." ABSOLUTE)

# Build upstream par2cmdline as a subproject without its CLI or tests.
set(PAR2_BUILD_TOOL OFF CACHE BOOL "" FORCE)
set(PAR2_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(PAR2_INSTALL OFF CACHE BOOL "" FORCE)

add_subdirectory("${REPO_ROOT}" "${CMAKE_BINARY_DIR}/par2-upstream")

add_library(par2jni SHARED
    bridge/par2_jni.cpp
    bridge/observer_bridge.cpp
)

if(TARGET libpar2)
    target_compile_options(libpar2 PRIVATE -fexceptions -frtti)
endif()

target_compile_options(par2jni PRIVATE -fexceptions -frtti)
target_link_options(par2jni PRIVATE -Wl,-z,max-page-size=16384)
target_link_libraries(par2jni PRIVATE libpar2)
