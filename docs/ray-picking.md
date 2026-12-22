# CPU ray picking and hierarchical culling

Arc's `Ray.intersectionParameter(box)` tests closed axis-aligned bounds; use the
`intersectTriangle` extension for precise hits against mesh triangles.
The ray, bounds and triangle vertices must share a coordinate system.

```kotlin
import arc.math.intersectTriangle
import arc.math.intersectionParameter

val entry = ray.intersectionParameter(bounds, maxParameter = 100.0)
if (entry != null) {
    val hit = ray.intersectTriangle(first, second, third, maxParameter = 100.0)
    if (hit != null) {
        // Interpolate per-vertex attributes with hit.firstWeight,
        // hit.secondWeight and hit.thirdWeight.
    }
}
```

The parameter multiplies the direction in `origin + direction * parameter`, not
necessarily world distance. Both helpers include boundaries and accept
unnormalized rays. Triangle picking rejects stationary rays, degenerate
triangles and parallel/coplanar rays, whereas a stationary ray inside a box
returns zero. Set `cullBackFaces = true` to accept only triangles whose ordered
normal points against the ray. Both sides are accepted by default.

Triangle projection uses double precision without an arbitrary tolerance in
world units. Adjacent triangles can both report a shared-edge hit; callers
select the nearest result, with a deterministic tie-breaker if needed. CPU
picking does not require the ray-tracing GPU capability.

## Hierarchies

The camera's existing `frustum.isBoxInFrustum(bounds)` remains the inexpensive
binary visibility test. A tree or chunk hierarchy can instead classify a parent
and skip all descendant box tests if that parent is entirely inside.

```kotlin
import arc.culling.FrustumIntersection

when (camera.frustum.classifyBox(parent.bounds)) {
    FrustumIntersection.OUTSIDE -> Unit
    FrustumIntersection.INSIDE -> drawAllDescendants(parent)
    FrustumIntersection.INTERSECTING -> testDescendants(parent)
}
```

The INSIDE shortcut is valid only when descendants are wholly contained within
the parent bounds in the same coordinate system. INTERSECTING means potentially
visible, not necessarily a geometric intersection. The built-in implementation
works with the existing camera clip-volume convention and treats nonfinite or
inverted box coordinates conservatively. Legacy custom Frustum implementations
can continue implementing only binary visibility; potentially visible boxes
then classify as INTERSECTING.

Run `./gradlew :arc-samples:benchmarkFrustumHierarchy` for the CPU-only
hierarchical fixture. It covers a 49×49 grid with eight occupied sections per
column (19,208 sections). Both paths selected exactly 5,884 sections. The
hierarchical path performed 2,401 parent classifications and 1,104 fallback
section tests instead of 19,208 section tests. On Linux/JDK 21, the median
of five warmed 100-iteration rounds was 197,311 ns for binary tests and
79,970 ns for the hierarchy (2.47× in this fixture). Parent classifications
cost more than binary tests individually; sparsely populated or heavily
intersecting hierarchies may not benefit. These CPU results do not measure
terrain generation, mesh drawing or FPS.

For custom projection/view matrices use the explicit clip-depth overload.
The original Camera path still uses the default OpenGL-style -w..+w interval.

```kotlin
import arc.culling.ClipDepthRange

camera.frustum.update(customCombined, ClipDepthRange.ZERO_TO_ONE)
```

ZERO_TO_ONE is appropriate for matrices already expressed in Vulkan/Direct3D
clip coordinates (or OpenGL with zero-to-one clip control). Do not select a
depth range merely from the backend name: use the convention actually encoded
in the matrix. Forward and reversed depth both use the same clipping interval.
Legacy custom frustums explicitly reject unsupported conventions rather than
silently using the wrong near plane.

## Picking from screen coordinates

Use the current camera to convert logical top-left-origin viewport pixels into a
world-space ray. The ray starts on the near plane and points into the visible
volume with unit length, so its intersection parameter is world distance from
that near-plane point.

```kotlin
import arc.graphics.screenRays
import arc.math.intersectTriangle

val projector = camera.screenRays() ?: return
val cursorRay = projector.rayAt(mouseX, mouseY) ?: return
val hit = cursorRay.intersectTriangle(first, second, third)
```

A projector snapshots and inverts the current combined matrix once; rebuild it
after a camera or viewport change. For a single pick `camera.screenRay(x, y)`
is a convenient shorthand. The input pixel units must match the camera's
configured viewport. Coordinates outside the viewport intentionally work
for captured drags. A singular matrix or zero-size viewport yields null.
When using a custom zero-to-one or reversed-depth projection, pass the
corresponding `depthRange` and `reversedDepth` to `screenRays`.

Run `./gradlew :arc-samples:benchmarkScreenPicking` to compare 100,000
picks per warmed round with a new inverse projection for every call versus
one retained projector. The exact ray-direction checksums matched; measured
HotSpot thread heap allocation was 280→72 bytes per pick, and the five-round
median CPU time 169.05→39.79 ns on the reference Linux/JDK21 host. This
only measures CPU ray construction, not GPU rendering or full mesh picking.
