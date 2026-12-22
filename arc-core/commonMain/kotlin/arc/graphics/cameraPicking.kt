package arc.graphics

import arc.culling.ClipDepthRange
import arc.math.Ray

/**
 * Prepares picking against the camera's current combined matrix and viewport.
 * Call after [Camera.update] and rebuild when the camera or viewport changes.
 *
 * @param depthRange Clip-depth convention of the current combined matrix.
 * @param reversedDepth True when that matrix uses reversed depth.
 * @return Immutable projector or null if the current viewport/matrix is invalid.
 */
fun Camera.screenRays(
    depthRange: ClipDepthRange = ClipDepthRange.NEGATIVE_ONE_TO_ONE,
    reversedDepth: Boolean = false
): ScreenRayProjector? = ScreenRayProjector.create(combined, windowWidth, windowHeight, depthRange, reversedDepth)

/**
 * Creates one world picking ray from the current camera and viewport.
 * For many picks per camera state, reuse [screenRays] instead of repeatedly inverting the matrix.
 *
 * @param x Horizontal top-left-origin pixel position.
 * @param y Vertical top-left-origin pixel position.
 * @return Near-plane-origin unit ray, or null if the current viewport or unprojection is invalid.
 */
fun Camera.screenRay(x: Float, y: Float): Ray? = screenRays()?.rayAt(x, y)
