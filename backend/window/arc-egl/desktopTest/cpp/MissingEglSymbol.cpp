#include "ArcEglBridge.h"

extern "C" ARC_EGL_API uintptr_t ARC_EGL_CALL arc_egl_incompatible_probe(uintptr_t word)
{
    return word;
}
