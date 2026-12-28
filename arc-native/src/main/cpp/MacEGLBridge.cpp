#include "ArcEglBridge.h"

#include <Cocoa/Cocoa.h>
#include <QuartzCore/CAMetalLayer.h>

ARC_EGL_API uintptr_t ARC_EGL_CALL arc_egl_get_native_layer_v1(uintptr_t window)
{
    if (window == 0 || ![NSThread isMainThread]) {
        return 0;
    }

    @autoreleasepool {
        @try {
            NSWindow* nativeWindow = reinterpret_cast<NSWindow*>(window);
            NSView* view = [nativeWindow contentView];
            if (view == nil) {
                return 0;
            }

            CAMetalLayer* metalLayer = [CAMetalLayer layer];
            if (metalLayer == nil) {
                return 0;
            }

            [view setWantsLayer:YES];
            [view setLayer:metalLayer];

            // The view retains the layer; the window owner controls its lifetime.
            return reinterpret_cast<uintptr_t>(metalLayer);
        } @catch (NSException* exception) {
            (void)exception;
            return 0;
        }
    }
}
