cmake_minimum_required(VERSION 3.22.1)
project(aegis_fs)
add_library(aegis_fs SHARED native-scan.cpp)
target_link_options(aegis_fs PRIVATE "-Wl,-z,max-page-size=16384")
