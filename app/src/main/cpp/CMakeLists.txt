cmake_minimum_required(VERSION 3.18.1)

project(app CXX)

add_library(app SHARED opus_encoder.cpp opus_decoder.cpp)

add_subdirectory(opus)
target_include_directories(app PRIVATE opus/include)
target_link_libraries(app opus)
target_link_libraries(app log)