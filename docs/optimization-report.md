# Arc optimization: verification notes

Base: `feat/vulkan` at `318e63dc4e5da449da2b999ff3b8434660f3db4d`. Work is collected in `feat/optimization`. The engineering constraints are in [AGENTS.md](../AGENTS.md). Measurements and test outputs below describe the specific tested paths, not a whole-engine FPS claim.

## First integration milestone

| Area | Verified result |
| --- | --- |
| Common graphics, camera, geometry, render graph, lighting and window input | 48/48 JUnit tests passed in a standalone Kotlin 2.4.21/JVM 21 compilation of the real relevant engine sources and test fixtures, including injected resource-creation failures. |
| Frustum culling | 9,600 deterministic transformed AABBs matched an independent homogeneous-clip test against all eight corners. Also checked camera roll, reset, external rotation, cache invalidation and ray/AABB bounds. |
| Render graph scheduling | The same reverse-declared 12,000-pass dependency graph overflowed the baseline's 1 MiB JVM stack and passed the iterative implementation. Transient targets are recycled only after the last reader. |
| Vulkan | Nine focused CPU/JUnit checks passed. Mesa lavapipe Vulkan 1.4.305 with Khronos validation 1.4.309 and synchronization validation enabled executed five GPU buffer copies, including fresh staging writes, nonoverlapping in-place copy and readback. All 12 expected bytes arrived; zero synchronization-validation errors. This was an isolated software Vulkan run, not the complete windowed suite. |
| OpenGL and OpenGL ES | Mesa EGL surfaceless contexts ran pixel-readback regressions for upload state and multisample resolve: 5/5 GL core and 4/4 GLES3 at the resolve milestone. No physical GPU throughput claim. |
| GLFW and SDL | 12/12 common ordered input checks and 5/5 headless native GLFW Null/SDL Dummy checks. Five regression cases reproduced on baseline. Actual macOS and real display-system rendering remain to be tested. |
| KSP annotation processor | Five real KSP 2.3.10 engine/JUnit tests passed, versus one on baseline; see processor tests. |

## Allocation benchmark

The test measures allocated **JVM heap bytes per instance-layout append**, not GPU memory or frame rate. A mesh with POSITION, UV and COLOR is extended by TRANSFORM_COLOR. The result is retained in a volatile field to prevent trivial dead-code elimination. Four rounds of 100,000 appends run per JVM; first round is warmup. Two fresh JVMs per revision alternate baseline/new/baseline/new. A ThreadMXBean reports per-thread allocated bytes.

| Revision | Steady allocated bytes/append |
| --- | ---: |
| Baseline layout | 1,336 |
| New layout | 832 |
| Difference | −504 (−37.7%) |

The integrated benchmark repeated 832 B/op in each of the last three rounds. Use the same JDK and JVM flags on both revisions.

```sh
./gradlew :arc-samples:benchmarkVertexLayout
```

The benchmark source lives in `arc-samples/desktopTest/kotlin/arc/samples/vertexLayoutAllocationBenchmark.kt`. It also runs directly with the compiled desktop classpath if Gradle is unavailable.

## Verification scope

Ordinary test entry points include `:arc-samples:desktopTest`, `:arc-common:desktopTest`, and the owning backends' desktop tests. EGL tests are opt-in as described in [the GL test README](../backend/render/gl-test/README.md). Vulkan integration tests require a functioning Vulkan ICD; the software driver check above does not establish physical-device performance. The standalone host checks use the repository's real source and pinned dependencies but are not a substitute for the complete Gradle, Detekt, Android, Wasm, native iOS or Windows graphics suites.

At this milestone the full Gradle verification is still in progress; the cloud environment initially lacked a JDK and Java network access to Gradle's repositories. This environment issue is separate from project tests. No remote publication was used for verification.
