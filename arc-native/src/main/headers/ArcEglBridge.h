#pragma once

#include <stdint.h>

#if defined(_WIN32)
#define ARC_EGL_API __declspec(dllexport)
#define ARC_EGL_CALL __cdecl
#else
#define ARC_EGL_API __attribute__((visibility("default")))
#define ARC_EGL_CALL
#endif

#ifdef __cplusplus
extern "C" {
#endif

// Native-width unsigned window/layer word, never an address to JVM-owned memory.
// Returns zero if macOS cannot attach a CAMetalLayer; other hosts preserve the word.
ARC_EGL_API uintptr_t ARC_EGL_CALL arc_egl_get_native_layer_v1(uintptr_t window);

#ifdef __cplusplus
}
#endif
