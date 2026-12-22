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
