package arc.shader

/**
 * This interface represents provider for shader uniforms.
 *
 * @sample arc.sample.CameraUniformSample
 * @sample arc.sample.uniformProviderSample
 */
interface UniformProvider {

    /**
     * All uniforms in this provider.
     */
    val uniforms: Map<String, Uniform>

    /**
     * Add uniform to this provider.
     *
     * @param name Name of uniform.
     * @param uniform Uniform for providing.
     */
    fun addUniform(name: String, uniform: Uniform)

    /**
     * Provide required uniforms in this shader.
     *
     * For providing used information for [ShaderSettings.uniforms].
     *
     * @param shader Program that will receive the uniform values.
     */
    fun provide(shader: ShaderInstance)
}
