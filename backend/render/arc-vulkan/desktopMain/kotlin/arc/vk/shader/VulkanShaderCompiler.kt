package arc.vk.shader

import arc.util.pattern.Cleanable
import java.nio.ByteBuffer
import org.lwjgl.util.shaderc.Shaderc

/** Device-owned shaderc context. Precompiled programs never initialize the native compiler or its options. */
internal class VulkanShaderCompiler : Cleanable {

    enum class Profile {

        GRAPHICS,
        COMPUTE,
        SURFACE
    }

    private var handle = 0L
    private var graphicsOptions = 0L
    private var surfaceOptions = 0L
    private var closed = false

    /** The result bytes are borrowed by [consume] only; every native result is released, including on failure. */
    fun <T> compile(source: String, kind: Int, stage: String, profile: Profile, consume: (ByteBuffer) -> T): T {
        check(!closed) { "Shader compiler is closed" }
        if (handle == 0L) {
            handle = Shaderc.shaderc_compiler_initialize()
            check(handle != 0L) { "Could not initialize shaderc" }
        }
        val result = Shaderc.shaderc_compile_into_spv(handle, source, kind, stage, "main", options(profile))
        check(result != 0L) { "Failed to compile $stage shader" }
        try {
            val success = Shaderc.shaderc_result_get_compilation_status(result) == Shaderc.shaderc_compilation_status_success
            if (profile == Profile.GRAPHICS) {
                check(success) { "Failed to compile $stage shader: ${Shaderc.shaderc_result_get_error_message(result)}" }
            } else {
                require(success) { Shaderc.shaderc_result_get_error_message(result).orEmpty() }
            }
            return consume(checkNotNull(Shaderc.shaderc_result_get_bytes(result)))
        } finally {
            Shaderc.shaderc_result_release(result)
        }
    }

    private fun options(profile: Profile): Long = when (profile) {
        Profile.GRAPHICS -> {
            if (graphicsOptions == 0L) graphicsOptions = createOptions(Shaderc.shaderc_env_version_vulkan_1_1, autoLocations = true)
            graphicsOptions
        }
        Profile.SURFACE -> {
            if (surfaceOptions == 0L) surfaceOptions = createOptions(Shaderc.shaderc_env_version_vulkan_1_2, autoLocations = false)
            surfaceOptions
        }
        Profile.COMPUTE -> {
            0L // Preserve the generic compute kernel's shaderc defaults.
        }
    }

    private fun createOptions(version: Int, autoLocations: Boolean): Long {
        val fresh = Shaderc.shaderc_compile_options_initialize()
        check(fresh != 0L) { "Could not initialize shaderc options" }
        try {
            Shaderc.shaderc_compile_options_set_auto_map_locations(fresh, autoLocations)
            Shaderc.shaderc_compile_options_set_optimization_level(fresh, Shaderc.shaderc_optimization_level_performance)
            Shaderc.shaderc_compile_options_set_target_env(fresh, Shaderc.shaderc_target_env_vulkan, version)
            return fresh
        } catch (failure: Throwable) {
            Shaderc.shaderc_compile_options_release(fresh)
            throw failure
        }
    }

    override fun cleanup() {
        if (closed) return
        if (graphicsOptions != 0L) Shaderc.shaderc_compile_options_release(graphicsOptions)
        if (surfaceOptions != 0L) Shaderc.shaderc_compile_options_release(surfaceOptions)
        if (handle != 0L) Shaderc.shaderc_compiler_release(handle)
        closed = true
    }
}
