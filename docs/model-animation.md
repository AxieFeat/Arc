# Sampling and playing model animation

`ModelHandler.tick(deltaSeconds)` advances the animation, never `render`. You can render the same pose several times, for example in a shadow pass and a color pass. Install the simple model provider before using the DSL. The vertex shader must apply the `modelMatrix` uniform supplied by `Drawer.draw(matrix, buffer)`, for example `gl_Position = viewProjection * modelMatrix * vec4(position, 1.0);`.

```kotlin
import arc.model.*
import arc.model.animation.*
import arc.util.InterpolationMode
import korlibs.math.geom.Vector3F

val figure = model(texture) {
    group("arm", pivot = Vector3F(0f, 1f, 0f)) {
        cube {
            setFrom(0f, 0f, 0f)
            setTo(0.25f, 1f, 0.25f)
            faces { setUvMax(16, 16) }
        }
    }
    animation("wave", duration = 1f) {
        setLoopDelay(0.1f)
        track("arm") {
            key(AnimationChannel.ROTATION, 0.5f, Vector3F(0f, 0f, 45f), InterpolationMode.SMOOTH)
            key(AnimationChannel.ROTATION, 1f, Vector3F.ZERO, InterpolationMode.SMOOTH)
        }
    }
}

handler.playAnimation("wave")
handler.tick(deltaSeconds)
handler.render(shader)

// An optional ForwardRenderer uses the same pose without resampling the animation.
renderer.render(camera) { draw(handler, material) }
```

- Groups are flat, not a parented skeleton. The handler composes `root × group pose × cube rest transform`. Group rotation and scaling use the group pivot; cube rotation uses its own pivot. Ungrouped cubes stay visible even when the model also has named groups. Meshes are borrowed rest geometry, not freshly skinned vertices. `Renderer.draw(handler, material, parent)` applies `parent × root × group pose` to each mesh. For a custom pass, `handler.forEachPosedMesh { mesh, transform -> … }` exposes the same matrix and existing mesh. Import `arc.graphics.vertex.forEachPosedMesh`. Static providers still draw at the caller's transform and need not implement a new interface. `handler.aabb` bounds posed cube volumes, including cubes with culled faces. Release the handler to close its section buffers and its atlas. Models with no drawable faces still provide posed bounds and can tick clips without decoding or uploading their (possibly unused) texture; rendering them does not bind a shader. If at least one face remains, the atlas must be valid.
- Clips are compiled on first play; the frame loop never sorts or walks all keys. For independent CPU sampling use `val clip = AnimationClip(figure.animations.single()); val arm = clip.sample("arm", 0.25f)`. Sampling clamps finite times to the clip duration; it does not apply start or loop delays. Unknown targets return null. Missing channels use translation/rotation zero and scale one. A zero declared duration is inferred from the last key.
- Interpolation belongs to the **destination** key. STEP holds the previous value until that exact key; LINEAR interpolates component values; SMOOTH uses cubic smoothstep; BEZIER uses cubic Bernstein interpolation with optional absolute `AnimationBezier(first, second)` control values. Without handles the endpoints are used as controls. Rotation uses Euler degrees, so explicit turns such as `0 → 360` remain possible.
- `PLAY_ONCE` restores rest at the end; `HOLD_ON_LAST_FRAME` keeps the final pose; `LOOP` holds the end pose during `loopDelay` and wraps at the cycle boundary. `startDelay` runs only once. Starting another clip replaces only overlapping target groups. Stopping an older clip cannot stop the replacement. Unknown names do nothing. Nonfinite/negative deltas and malformed clips are rejected before changing the current playback.

## Culling model sections

When the uploaded vertex positions will not be rewritten, submit `renderer.draw(handler.cullableGeometry, material, parent)`. Each section uses a tight local bounding box captured from the packed position triples once, before the upload writer closes. There is no GPU readback or per-frame rescan; cuboid faces that were not uploaded do not inflate it. Animation, mirrored parent transforms and moving back into view still work. Empty sections emit no mesh. A section with nonfinite positions or an unavailable position layout is submitted without a bound.

The ordinary `renderer.draw(handler, material, parent)` is deliberately unbounded: it remains correct after rewriting a borrowed vertex buffer. If you have changed or might change vertex positions, or a custom shader displaces them beyond the uploaded bounds, use that ordinary path and do not keep using the opt-in bounds. The view and its GPU buffers belong to the handler and must not be used after it closes. `handler.aabb` is separate and still measures posed authored cube volumes, including faceless ones.

## Face texture orientation

Use `faces(Face.NORTH) { setUvMin(2, 2); setUvMax(8, 6); rotation(FaceUvRotation.CLOCKWISE_90) }` (import `arc.model.cube.FaceUvRotation`). Positive degrees turn the **image** clockwise relative to its authored UV orientation; e.g., its original top-left corner moves to the top-right. The stored UV corners are permuted, never the positions, winding or rectangle extents. A non-square tile rotates to fit the same face without reaching into adjoining atlas tiles. Negative angles and extra full turns are normalized; fractional quarter turns, NaN and infinity are rejected, not rounded or silently ignored. Zero retains the original UV bytes.

The optional `:arc-extensions:arc-model:arc-model-simple:benchmarkAnimationSampling` task compares 32,768 random-access samples of a 4,096-key LINEAR position track with a sorted linear-scan reference, checks their checksums, and prints JVM thread CPU time. It does not measure rendering throughput.
