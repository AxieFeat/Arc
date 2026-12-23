package arc.graphics

import arc.culling.Frustum
import arc.culling.KorlibsFrustum
import arc.math.Ray
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Quaternion
import korlibs.math.geom.Vector3F
import korlibs.math.geom.degrees
import kotlin.math.sqrt

internal class KorlibsCamera(
    override var fov: Float,
    override var windowWidth: Float,
    override var windowHeight: Float,
) : Camera {

    override var view = Matrix4()
    override var projection = Matrix4()
    override var combined = Matrix4()
        private set
    override var position = ORIGIN
    override var zNear = 0.1f
    override var zFar = 1000f

    private var aspect = if (windowWidth > 0f && windowHeight > 0f) windowWidth / windowHeight else 1f
    private var rotationBase = Quaternion()
    private var pitch = 0f
    private var yaw = 0f
    private var roll = 0f
    private var orientation = rotationBase
    private var front = FORWARD
    private var up = UP
    private var right = RIGHT

    override var rotation: Quaternion
        get() = orientation
        set(value) {
            // An assigned rotation is the new local reference for subsequent relative controls.
            rotationBase = unitRotation(value)
            pitch = 0f
            yaw = 0f
            roll = 0f
            orient(rotationBase)
        }

    override var ray = Ray.of(position, front)
        private set
    override val frustum: Frustum = KorlibsFrustum()

    private var appliedPosition: Vector3F? = null
    private var appliedOrientation: Quaternion? = null
    private var appliedFov = Float.NaN
    private var appliedAspect = Float.NaN
    private var appliedNear = Float.NaN
    private var appliedFar = Float.NaN
    private var cameraView = view
    private var cameraProjection = projection
    private val matrixScratch = FloatArray(16)

    override fun rotate(pitch: Float, yaw: Float, roll: Float) {
        require(pitch.isFinite() && yaw.isFinite() && roll.isFinite()) { "Camera rotation angles must be finite" }
        if (pitch == 0f && yaw == 0f && roll == 0f) return
        this.pitch = (this.pitch + pitch).coerceIn(MIN_CAMERA_PITCH, MAX_CAMERA_PITCH)
        this.yaw = (this.yaw + yaw) % 360f
        this.roll = (this.roll + roll) % 360f
        val look = rotationBase * Quaternion.fromAxisAngle(UP, (-this.yaw).degrees) *
                Quaternion.fromAxisAngle(RIGHT, this.pitch.degrees)
        orient(if (this.roll == 0f) look else look * Quaternion.fromAxisAngle(LOCAL_Z, this.roll.degrees))
    }

    private fun orient(value: Quaternion) {
        orientation = value
        front = value.transform(FORWARD)
        right = value.transform(RIGHT)
        up = value.transform(UP)
    }

    override fun update() {
        val lensChanged = fov != appliedFov || aspect != appliedAspect || zNear != appliedNear || zFar != appliedFar
        val poseChanged = position != appliedPosition || orientation != appliedOrientation

        if (lensChanged || poseChanged) {
            val nextProjection = if (lensChanged) buildProjection() else cameraProjection
            val nextView = if (poseChanged) buildView() else cameraView
            val nextCombined = requireFinite(nextProjection * nextView)
            // Publish the complete snapshot only after the new matrices are valid.
            cameraProjection = nextProjection
            cameraView = nextView
            combined = nextCombined
            if (lensChanged) applyLens()
            if (poseChanged) applyPose()
        }

        // update() replaces manual view/projection overrides just as a full recomputation would.
        view = cameraView
        projection = cameraProjection
        frustum.update(combined)
    }

    private fun buildProjection(): Matrix4 {
        require(fov.isFinite() && fov > 0f && fov < 180f) { "Camera FOV must be between zero and 180 degrees" }
        require(aspect.isFinite() && aspect > 0f) { "Camera aspect must be finite and positive" }
        require(zNear.isFinite() && zNear > 0f) { "Camera near plane must be finite and positive" }
        require(zFar.isFinite() && zFar > zNear) { "Camera far plane must be finite and beyond the near plane" }
        return requireFinite(Matrix4.perspective(fov.degrees, aspect, zNear, zFar))
    }

    private fun buildView(): Matrix4 {
        require(position.x.isFinite() && position.y.isFinite() && position.z.isFinite()) { "Camera position must be finite" }
        // Rotation inputs have already been validated and bounded. Translation is
        // the only remaining view term that can overflow for a finite position.
        val translationX = -right.dot(position)
        val translationY = -up.dot(position)
        val translationZ = front.dot(position)
        require(translationX.isFinite() && translationY.isFinite() && translationZ.isFinite()) {
            "Camera translation exceeds the finite float range"
        }
        // Korlibs lookAt constructs orientation only, without the eye translation.
        return Matrix4.fromRows(
            right.x, right.y, right.z, translationX,
            up.x, up.y, up.z, translationY,
            -front.x, -front.y, -front.z, translationZ,
            0f, 0f, 0f, 1f
        )
    }

    private fun requireFinite(matrix: Matrix4): Matrix4 {
        matrix.copyToColumns(matrixScratch)
        require(matrixScratch.all { it.isFinite() }) { "Camera matrix exceeds the finite float range" }
        return matrix
    }

    private fun applyLens() {
        appliedFov = fov
        appliedAspect = aspect
        appliedNear = zNear
        appliedFar = zFar
    }

    private fun applyPose() {
        if (ray.origin != position || ray.direction != front) {
            ray = ray.withOriginAndDirection(position, front)
        }
        appliedPosition = position
        appliedOrientation = orientation
    }

    override fun updateAspect(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        if (windowHeight == height.toFloat() && windowWidth == width.toFloat()) return

        windowHeight = height.toFloat()
        windowWidth = width.toFloat()
        aspect = windowWidth / windowHeight
        update()
    }

    override fun reset() {
        view = Matrix4()
        projection = Matrix4()
        combined = Matrix4()
        rotation = Quaternion()
        position = ORIGIN
        ray = ray.withOriginAndDirection(position, front)
        appliedPosition = null
        appliedFov = Float.NaN
        frustum.update(combined)
    }

    object Factory : Camera.Factory {

        override fun create(fov: Float, width: Float, height: Float): Camera = KorlibsCamera(fov, width, height)
    }

    private companion object {

        const val MIN_CAMERA_PITCH = -89f
        const val MAX_CAMERA_PITCH = 89f
        val ORIGIN = Vector3F(0f, 0f, 0f)
        val FORWARD = Vector3F(0f, 0f, -1f)
        val LOCAL_Z = Vector3F(0f, 0f, 1f)
        val UP = Vector3F(0f, 1f, 0f)
        val RIGHT = Vector3F(1f, 0f, 0f)

        fun unitRotation(value: Quaternion): Quaternion {
            val x = value.x.toDouble()
            val y = value.y.toDouble()
            val z = value.z.toDouble()
            val w = value.w.toDouble()
            val norm = sqrt(x * x + y * y + z * z + w * w)
            require(norm.isFinite() && norm > 0.0) { "Camera rotation must be finite and nonzero" }

            return Quaternion(x / norm, y / norm, z / norm, w / norm)
        }
    }
}
