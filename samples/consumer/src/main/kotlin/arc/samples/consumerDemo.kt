@file:kotlin.jvm.JvmName("ConsumerKt")

package arc.samples

import arc.vk.Vulkan

fun main() {
    val application = createApplication { Vulkan.preload() }
    application.init()
    try {
        application.window.isHidden = true
        val context = application.renderContext
        val control = ControlFrame(0)
        control.withScene(context) { draw ->
            context.beginFrame()
            try {
                draw()
            } finally {
                context.endFrame()
            }
            val image = application.captureFrame()
            control.verify(image.width, image.height, image::argb)
        }
        verifyProfile(application, control)
        println("S42 passed on ${application.backend.name} ${application.backend.version}")
    } finally {
        application.close()
    }
}
