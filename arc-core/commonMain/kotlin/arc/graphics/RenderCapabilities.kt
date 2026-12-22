package arc.graphics

/**
 * Operations implemented by a render-context instance. A missing operation throws, rather than drawing incorrectly.
 *
 * @property scopedPass Supports scoped capture and restoration of application state.
 * @property scissor Supports rectangular clipping in target pixels.
 * @property typedState Supports explicit blend, depth, culling and raster state.
 * @property renderTargets Supports owned offscreen color attachments.
 * @property stencilMasks Supports exact clipping through stencil operations.
 * @property maxTextureDimension Maximum texture side in pixels, or null when unknown.
 * @property nonSolidFill Supports line and point polygon modes.
 * @property logicOperations Supports color logic operations.
 * @property maxTextureUnits Number of individually addressable texture units.
 * @property sampleCoverage Supports toggling sample coverage.
 * @property sampleMask Supports toggling sample masks.
 * @property maxClipDistances Number of independently enabled shader clip distances.
 * @property geometry Enabled buffer and vertex input operations.
 * @property textures Supported image uses for the current device.
 * @property maxUniformBlockSize Maximum size of one uniform block in bytes.
 * @property compute Supports storage buffers and compute dispatch.
 * @property storageImages Supports RGBA8 image load and store.
 * @property accelerationStructures Acceleration structure construction is enabled.
 * @property rayQuery Inline ray queries are enabled.
 * @property rayPipeline Dedicated ray generation and hit stages are enabled.
 * @property maxStorageBuffers Maximum storage blocks shared by graphics and compute shaders.
 * @property maxStorageBufferRange Maximum size of a storage binding in bytes.
 * @property stages Optional procedural graphics paths.
 * @property timestamps GPU timestamps on the graphics queue.
 * @property linePolygonMode Supports polygon edge rasterization, even when point mode is unavailable.
 * @property pointPolygonMode Supports rasterizing polygons as points.
 */
data class RenderCapabilities(
    val scopedPass: Boolean = false,
    val scissor: Boolean = false,
    val typedState: Boolean = false,
    val renderTargets: Boolean = false,
    val stencilMasks: Boolean = false,
    val maxTextureDimension: Int? = null,
    val nonSolidFill: Boolean = false,
    val logicOperations: Boolean = false,
    val maxTextureUnits: Int = 1,
    val sampleCoverage: Boolean = false,
    val sampleMask: Boolean = false,
    val maxClipDistances: Int = 0,
    val geometry: GeometryCapabilities = GeometryCapabilities(),
    val textures: TextureCapabilities = TextureCapabilities(),
    val maxUniformBlockSize: Int = 0,
    val compute: Boolean = false,
    val storageImages: Boolean = false,
    val accelerationStructures: Boolean = false,
    val rayQuery: Boolean = false,
    val rayPipeline: Boolean = false,
    val maxStorageBuffers: Int = 0,
    val maxStorageBufferRange: Long = 0,
    val stages: StageCapabilities = StageCapabilities(),
    val timestamps: Boolean = false,
    val linePolygonMode: Boolean = nonSolidFill,
    val pointPolygonMode: Boolean = nonSolidFill,
)
