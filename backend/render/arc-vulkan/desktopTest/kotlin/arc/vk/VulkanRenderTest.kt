package arc.vk

import arc.Application
import arc.ArcObjectProvider
import arc.ArcRuntime
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.graphics.vertex.VertexUsage
import arc.window.defaultWindowDriver
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import org.junit.jupiter.api.io.TempDir
import java.io.File

/** Opt-in render and resource-lifecycle checks on a real Vulkan surface. */
@Suppress("MagicNumber") // Literal test vectors make the expected values explicit.
@EnabledIfSystemProperty(named = "arc.vulkan.test", matches = "true")
class VulkanRenderTest {

    /**
     * Renders, verifies GPU readback, and restarts the device and surface.
     *
     * @param directory Temporary directory for the screenshot assertions.
     */
    @Test
    fun renderAndReadBack(@TempDir directory: File) {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()

        val driver = defaultWindowDriver(System.getProperty("arc.vulkan.window", "glfw"))
        VulkanSurfaceChecks.verifySurfaceRollback(driver)
        ArcRuntime.configure {
            window(driver)
            graphics(Vulkan)
            // Exercise available raw interop and procedural stages without requiring either for ordinary rendering checks.
            feature("rayQuery") { it.rayQuery }
            feature("surfaceStages") { it.stages.procedural }
        }

        val application = Application.find()
        application.init()
        val instance = VkApplication.instance
        val context = application.renderContext
        val generation = context.resourceGeneration
        try {
            application.window.isHidden = true
            verifyRendering(application, directory)
        } finally {
            application.close()
        }
        assertNull(instance.validationError)

        application.init()
        val next = VkApplication.instance
        try {
            assertNotEquals(generation, application.renderContext.resourceGeneration)
            assertThrows(IllegalStateException::class.java) { context.beginFrame() }
            application.renderContext.beginFrame()
            application.renderContext.endFrame()
            application.renderContext.releaseSurface()
            application.window.close()
        } finally {
            application.close()
        }
        assertNull(next.validationError)
    }
    private fun verifyRendering(application: Application, directory: File) {
        val context = application.renderContext
        val format = VertexFormat.builder().add(VertexFormatElement.POSITION).add(VertexFormatElement.COLOR).build()
        assertEquals(0, format.getElementOffset(VertexUsage.POSITION))
        assertEquals(VertexFormatElement.POSITION.size, format.getElementOffset(VertexUsage.COLOR))
        assertThrows(IllegalArgumentException::class.java) { context.bindTexture(null, context.capabilities.maxTextureUnits) }

        VulkanCompilerChecks.verify(application)
        VulkanProceduralChecks.verify(application)
        VulkanBufferChecks.copyUpdatedRanges(context)
        VulkanReadIntoChecks.verify(context)
        VulkanUploadChecks.verify(context)
        VulkanImageChecks.verifyComputeImageAliases(context)
        VulkanComputeChecks.verifyComputeDescriptors(context)
        VulkanComputeSwitchChecks.verify(context)
        VulkanAttachmentChecks.verifyAttachmentTransitions(context)
        VulkanDescriptorChecks.verifyDynamicDraws(application)
        VulkanDescriptorShapeChecks.verify(application)
        VulkanNamedUniformChecks.verifyDynamic(application)
        VulkanPushChecks.verifyPush(application)
        VulkanGeometryChecks.verifyStreamBindings(application)
        VulkanUniformChecks.verifyWriterRollback(application)
        VulkanDrawChecks.renderFrames(application)
        VulkanStateChecks.verifyScreenshot(application, directory)
        VulkanStateChecks.testState(application, directory)
        VulkanSurfaceChecks.verifyWindowInput(application)
        VulkanSurfaceChecks.verifySurfaceRecovery(application)
    }


}
