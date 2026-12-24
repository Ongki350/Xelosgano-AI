cmake_minimum_required(VERSION 3.22.1)
project("llama-jni" LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)
set(CMAKE_C_STANDARD 11)

# Nama target HARUS "llama-jni" agar menghasilkan libllama-jni.so
# sesuai System.loadLibrary("llama-jni") di LlamaNativeBridge.kt
add_library(
    llama-jni
    SHARED
    llama_jni.cpp
)

# Lokasi header opsional & source llama.cpp
set(LLAMA_CPP_DIR "${CMAKE_CURRENT_SOURCE_DIR}/llama.cpp")
set(PREBUILT_JNILIBS_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}")
set(LOCAL_INCLUDE_DIR "${CMAKE_CURRENT_SOURCE_DIR}/include")

target_include_directories(
    llama-jni
    PRIVATE
    "${CMAKE_CURRENT_SOURCE_DIR}"
    "${LOCAL_INCLUDE_DIR}"
)

# Flag kompilasi optimal untuk Android (termasuk dukungan 16KB page size untuk targetSdk 36)
target_compile_options(
    llama-jni
    PRIVATE
    -O3
    -ffast-math
    -Wno-unused-parameter
    -Wno-sign-compare
)

target_link_options(
    llama-jni
    PRIVATE
    -Wl,-z,max-page-size=16384
)

find_library(log-lib log)
find_library(android-lib android)

# ==============================================================================
# Mode 1: Build langsung dari source llama.cpp (jika folder cpp/llama.cpp/ ada)
# ==============================================================================
if(EXISTS "${LLAMA_CPP_DIR}/CMakeLists.txt")
    message(STATUS "[llama-jni] Building llama.cpp from source: ${LLAMA_CPP_DIR}")

    set(BUILD_SHARED_LIBS ON CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_TOOLS ON CACHE BOOL "" FORCE)
    set(LLAMA_CURL OFF CACHE BOOL "" FORCE)
    set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
    set(GGML_OPENMP OFF CACHE BOOL "" FORCE)

    add_subdirectory("${LLAMA_CPP_DIR}" "${CMAKE_CURRENT_BINARY_DIR}/llama_cpp_build")

    target_include_directories(
        llama-jni
        PRIVATE
        "${LLAMA_CPP_DIR}/include"
        "${LLAMA_CPP_DIR}/ggml/include"
        "${LLAMA_CPP_DIR}/common"
        "${LLAMA_CPP_DIR}/tools/mtmd"
    )

    target_link_libraries(llama-jni PRIVATE llama ggml)

    if(TARGET ggml-base)
        target_link_libraries(llama-jni PRIVATE ggml-base)
    endif()
    if(TARGET ggml-cpu)
        target_link_libraries(llama-jni PRIVATE ggml-cpu)
    endif()
    if(TARGET common)
        target_link_libraries(llama-jni PRIVATE common)
    endif()
    if(TARGET mtmd)
        target_link_libraries(llama-jni PRIVATE mtmd)
    endif()

# ==============================================================================
# Mode 2: Link terhadap prebuilt .so di app/src/main/jniLibs/<ABI>/
# (Daftar .so mengikuti LlamaNativeBridge.kt:
#  llama, ggml, ggml-base, ggml-cpu, dan opsional llama-common, mtmd)
# ==============================================================================
elseif(EXISTS "${PREBUILT_JNILIBS_DIR}/libllama.so")
    message(STATUS "[llama-jni] Linking prebuilt libraries from: ${PREBUILT_JNILIBS_DIR}")

    set(_CORE_PREBUILT_LIBS llama ggml ggml-base ggml-cpu)
    foreach(_lib IN LISTS _CORE_PREBUILT_LIBS)
        set(_so_path "${PREBUILT_JNILIBS_DIR}/lib${_lib}.so")
        if(EXISTS "${_so_path}")
            add_library(${_lib} SHARED IMPORTED)
            set_target_properties(${_lib} PROPERTIES IMPORTED_LOCATION "${_so_path}")
            target_link_libraries(llama-jni PRIVATE ${_lib})
        else()
            message(WARNING "[llama-jni] Prebuilt library tidak ditemukan: ${_so_path}")
        endif()
    endforeach()

    # Library opsional untuk mode Vision (ARM64)
    set(_VISION_PREBUILT_LIBS llama-common mtmd)
    foreach(_lib IN LISTS _VISION_PREBUILT_LIBS)
        set(_so_path "${PREBUILT_JNILIBS_DIR}/lib${_lib}.so")
        if(EXISTS "${_so_path}")
            add_library(${_lib} SHARED IMPORTED)
            set_target_properties(${_lib} PROPERTIES IMPORTED_LOCATION "${_so_path}")
            target_link_libraries(llama-jni PRIVATE ${_lib})
        endif()
    endforeach()

else()
    message(FATAL_ERROR
        "[llama-jni] Sumber atau library llama.cpp belum ditemukan!\n"
        "Pilih salah satu:\n"
        "  1) Taruh source llama.cpp di: ${LLAMA_CPP_DIR}\n"
        "  2) Atau taruh file .so (libllama.so, libggml.so, libggml-base.so, libggml-cpu.so, libmtmd.so) "
        "di: ${PREBUILT_JNILIBS_DIR} serta header (llama.h, ggml.h, mtmd.h) di: ${LOCAL_INCLUDE_DIR}"
    )
endif()

target_link_libraries(
    llama-jni
    PRIVATE
    ${log-lib}
    ${android-lib}
)
