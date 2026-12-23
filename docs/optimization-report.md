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

The benchmark source lives in [verification/benchmarks](../verification/benchmarks/desktopTest/kotlin/arc/samples/vertexLayoutAllocationBenchmark.kt). It also runs directly with the compiled desktop classpath if Gradle is unavailable.

## Verification scope

Ordinary test entry points include `:arc-samples:desktopTest`, `:arc-common:desktopTest`, and the owning backends' desktop tests. EGL tests are opt-in as described in [the GL test README](../backend/render/gl-test/README.md). Vulkan integration tests require a functioning Vulkan ICD; the software driver check above does not establish physical-device performance. The standalone host checks use the repository's real source and pinned dependencies but are not a substitute for the complete Gradle, Detekt, Android, Wasm, native iOS or Windows graphics suites.

At this milestone the full Gradle verification is still in progress; the cloud environment initially lacked a JDK and Java network access to Gradle's repositories. This environment issue is separate from project tests. No remote publication was used for verification.

## Second integration milestone

- The combined standalone JVM suite now passes 68/68 selected tests, including lifetime-scoped input bindings, frame-local profiler trees, and framebuffer rollback/idempotence. The allocation benchmark still reports 832 B/op after warmup.
- Integrated complete OpenGL and OpenGL ES desktop backend compilation, using the real Kotlin 2.4.21 dependencies, succeeded. Mesa surfaceless EGL ran 10/10 GL and 9/9 GLES tests, including at the OpenGL 4.1 and GLES 3.0 profiles. Uniform-block names now map distinctly per program. For a 64 KiB UBO updated with a 16-byte direct source, the LWJGL allocation report shows retained staging memory **65,536 bytes → 0** on both drivers; a 16-byte writer allocates only 16 staging bytes and releases them on close.
- Direct3D now honors two input streams' vertex/instance rates and supported primitive topologies; D3D12 sampled descriptors are reused within one recorded batch. Five Kotlin recording-bridge tests and a portable C++20 descriptor-cache fixture passed. The two Windows x64 DLLs were cross-compiled and linked; Direct3D rendering on Windows hardware was not run.
- KSP independently saw and validated 22 real annotated immutable interfaces and 22 factories, with no deferred declarations or errors. The source-layout audit ran in strict mode over 854 tracked Kotlin files after correcting two names and found zero findings. That audit checks syntax and layout, not type resolution or Detekt.
- Five OpenAL tests passed against real LWJGL 3.4.3/OpenAL Soft with the Linux null output driver; PCM WAV conversion avoids a second full decoded heap array. MP3/FLAC remain explicitly unsupported.
- The scoped input DSL combines keyboard/mouse controls from the devices exposed by `InputEngine`; it does not claim persistent identity of multiple physical keyboards or mice. Model-building DSL uses existing model providers and supports per-face overrides without duplicating immutable face descriptions.

Full Gradle and further backend/voxel work remain in progress. Native and CPU results above are evidence for their exact test workloads, not a blanket performance claim.

## Third integration milestone

- Actual terrain generation on HotSpot/JDK 21, using the same eight chunks and 8,234 occupied cells: median thread allocation **22,607,832 → 1,942,016 bytes** (−91.4%), excluding mesh building, GPU uploads, rendering and counting. Five warmup runs and five measured runs. One local-space model template is shared until a block is edited; the boundary load/edit/unload/reload check rendered on SDL offscreen + Mesa GLES, with 1,622 visible faces and 994 triangles. Reproduce with `./gradlew :demos:terrain:runDemo -Parc.demo.frames=1 -Parc.demo.profileGeneration=true`.
- Initialized GPU-buffer byte ranges now use sorted primitive half-open spans. In an isolated JDK 21 test of 250,000 adjacent marks, warmed allocation fell from 40.000224 to 0.000128 bytes/mark; for 120,000 queries across 4,096 disjoint spans, warmed latency went from 1.55–2.14 µs to 0.087–0.264 µs/query across two runs per revision. Reproduce with `./gradlew :arc-samples:benchmarkInitializedRanges`. This is CPU bookkeeping, not a graphics API or FPS measurement.
- Actual integrated-core Vulkan desktop source and tests compile. All 23 Vulkan JUnit checks passed on SDL offscreen + Mesa lavapipe/Vulkan 1.4.305 + validation 1.4.309 with synchronization validation enabled. No validation output. Existing screenshot/pixel checks, staging/range readback, resize/input, surface rollback/recreation and device restart were exercised.
- Kotlin/Wasm 2.4.21 WebGPU plus its actual browser renderer compiled and linked. Five tests passed in Node v24 with a recording GPU API, testing canvas ownership transfer and external replacement, not GPU rasterization.
- Profiler replay of 10,000 frames with two nested scopes: the baseline's final tree grew to 20,001 entries and reused the original result, whereas the new final report contains exactly three entries and earlier snapshots remain distinct. OpenAL null-driver suite has nine passing tests, and scoped input has twelve passing tests.

No performance result is generalized to other devices, workloads or actual frame rate.

## Fourth integration milestone

- Actual Gradle 9.6.1 wrapper on JDK 21 executed all 39 tasks of `./gradlew detekt`, including all 30 module lint tasks, successfully at the first publication-preflight integration. A later source-only verification of the same pinned Detekt checked 729 configured input files with zero findings; strict source-layout audit checked 905 Kotlin files with zero findings. Style checks outside the configured modules removed all 33 introduced findings without changing the project's original lint configuration. Exact final KSP and audio/font/model/profiler/terrain suites: 35/35 passed.
- GitHub Actions now uses JDK 21, separately builds both Windows x64 Direct3D JNI libraries, verifies downloaded PE64 DLLs and stages Maven publications locally before external uploads. The staged-publication verifier has nine Node tests and checks declared variants, same-version project dependencies and both native DLLs in the JARs. Hosted Detekt passed; hosted native compilation and actual publication are not yet established as successful by this milestone.
- D3D12 uploads reserve slots with the alignment needed by the actual copy, retain mapped pages until the batch fence completes, and suballocate spill pages. In the portable fixture, 8,192 four-byte uploads required **4,097 → 1** upload allocations with identical data and placement constraints; no Windows GPU timing is inferred. Native ASan/UBSan fixture and full Windows DLL cross-compilation passed.
- WebGL resources no longer hold native JavaScript upload staging through cleanup closures. Forced garbage collection in Chromium retained **2,359,296 → 0** bytes reachable through the three image/geometry/instance staging arguments while the renderer remained live and continued drawing. 11 real browser regressions and two Node fault-injection tests passed.
- Vulkan compute dispatch accepts sampled and read-only storage descriptors for the same image in either order. The baseline produced validation errors for inconsistent descriptor layouts; the new path read exactly the expected 24 color bytes with zero validation diagnostics. The real software Vulkan suite passed 27/27.
- Ray tracing geometry resolves location zero across all mesh bindings and uses the same active vertex records on Vulkan and Direct3D. Three CPU regressions failed on the baseline and passed afterward. Scenes reject nonfinite/singular/projective instance transforms and no longer leak mutable membership. Eight combined CPU ray tests passed; the actual Vulkan RT and DXR desktop source compiled, but physical ray-tracing hardware was not tested.
- The typed `computeBindings { storageBuffer(...); sampledTexture(); storageImage(...) }` DSL freezes declaration order and prevents configuration failure from allocating resources. Four new tests and 21 existing graphics contract tests passed. Ten-frame SDL offscreen + software Vulkan demo captures using the previous explicit list and the new DSL were byte-identical (720×420).

The integrated GitHub branch is [feat/optimization](https://github.com/AxieFeat/Arc/tree/feat/optimization). Separate logical branches contain the individual subsystem changes. Performance numbers above describe the named fixture, not whole-engine frame rate.

## Fifth integration milestone

- Actual Gradle desktop verification at the ray-geometry integration executed 123 tasks successfully. JUnit XML contained 121 tests, all passing: 100 samples, two core, five KSP, five profiler and nine OpenAL null-driver tests. Later the complete pinned Detekt gate over 760 configured source/test files and strict syntax/layout audit over 936 Kotlin files found no issues. Logical subsystem branches received the narrowly missing shared graphics-check commit, and their full individual lint gates were rerun.
- Vulkan ray query and dedicated pipeline ran on the real Mesa software device (KHR validation, synchronization validation enabled). The baseline produced VUID 03764 when the indexed vertex limit changed with a fixed primitive count. Rebuilding rather than updating an incompatible structure passes the same hit-readback regression; actual dedicated shader-table alignment, six initial hit/miss values and frame recycling are checked. Ray instance descriptors are written directly into mapped memory instead of an extra native CPU allocation and copy. A measured 12-dispatch fixture uses **5 descriptor allocations and updates instead of 12** after the per-frame immutable-set cache.
- Graphics Vulkan descriptor binds **96→12**, vertex binds **96→3**, and uniform copies **96→9** (32,256→3,024 bytes) in a 96-draw real driver workload. A separate 16-indexed-draw fixture with offset changes, index-type changes and in-flight buffer renames emitted four vertex-binding calls and five index-binding calls (before: 16 each), preserving all eight pixel bands. Compute descriptor allocations/updates **96→21** in 96 dispatches across alternating resources, aliases, range changes, in-flight renames and frame recycling; all 24 output pixels matched. 29/29 backend tests passed with synchronization validation.
- D3D12 compute/ray descriptor fixture allocates 18 immutable table slots instead of 200,000 for 20,000 pairs of repeated dispatches. Native state-transition batching reduces eight ordered compute-buffer barriers to one API call without discarding any required transition or UAV barrier. The checked-in portable C++ test task `./gradlew checkNative` covers the native fixtures; Windows DLLs cross-linked, but real Direct3D GPU execution was not performed.
- The optional `BloomFilter.SEPARABLE` reduces shader texture calls from 50 to 15 per pixel (actual instrumented 19×13 Mesa workload) at the cost of one RGBA16F temporary, eight additional bytes per pixel. The existing direct filter is the default. Linear HDR max absolute difference in that fixture was 0.0078125; one of 741 display RGB channels differed by one code. Cleared-depth fragments now skip SSR/SSAO/GTAO work: 73→6 texture calls each in the instrumented fully clear fixture, and all 5,304 float channels in six comparison images matched.
- Native font shaping on actual FreeType/HarfBuzz uses monotone cluster walks and a bounded reusable native buffer. Two baseline JVM runs had 19,984–24,496 heap bytes per warmed shape; two optimized runs both had 4,824 bytes, with exactly 384,000 glyphs per round. Glyph/metrics/raster SHA-256 parity for DejaVu Sans across six mixed LTR/RTL/Unicode cases and a large input matched. The native provider now supports fixed bitmap strikes and alpha masks from packed/gray/BGRA bitmaps: real Noto Color Emoji previously failed at font-load size selection, but now shapes and rasterizes 1×/2× coverage. Six native and bitmap fixtures passed, including signed/padded row handling. Full-color glyph rendering is not implied by the alpha-only raster API.
- Typed cube faces, `cube.cubeFace(CubeMapFace.NEGATIVE_Y, mip = 1, layer = 1)`, and typed compute bindings preserve the numeric/list APIs and actual demo pixels. The shadow benchmark saves 1,136 JVM bytes per eleven-map update+resolve frame, with 24 before/after real software GL/GLES/Vulkan PNGs identical.

The CI sequence has successfully executed Detekt, the real Windows native DLL build and local validation of all declared Maven publications. External publication remains a separately verified step; the presence of a GitHub branch is not proof of package publication.

## Sixth integration milestone

- Reusing prepared instance layouts for immutable stock formats reduces JVM allocation from 896 to 40 bytes per prepared geometry command in 100,000 alternating-mesh draws, across three repeats on the pinned Kotlin/JDK toolchain. Nineteen CPU checks passed on the recovered implementation; mutable/custom formats and explicit bindings continue through full resolution. Reproduce with the [command probe](graphics-passes.md#preparing-instanced-geometry).
- Completed GL/GLES readback fences retire at the first successful wait. An instrumented Mesa fixture with three copies and two already-complete regions reduced native client waits from 4,099 to two, with all three fences deleted and exact readback bytes. Named buffer transfers on core OpenGL 4.5 and extension-only 4.1 reduced 4,096 binding queries and 8,192 temporary binds to zero in 4,096 full streaming uploads; the driver received exactly 4,096 named uploads. An independently filtered 4.1 context and GLES exercise the binding-preserving fallback. Thirty-five GL checks passed on each of three profiles, 34 GLES checks and seven CPU ownership/transfer checks passed.
- D3D12 warmed 10,000 identical draws reduced root/PSO binding calls from 40,000 to four, preserving compute/graphics independence. A separate indexed, two-stream fixture with interleaved copies and compute records seven fixed-function setters instead of 70,000, while all 40,000 resource preparations still execute. A final cache fixture performs 20,000 warmed alternating PSO lookups with zero native heap allocations for keys.
- A bounded raw UAV range cache for D3D11 reduces 40,000 view creations to three in a 20,000-dispatch/two-slot fixture. An unchanged constants replay of 10,000 draws and 10,000 dispatches maps/writes/unmaps only once instead of 20,000 times and retains stage binds. The shared JNI packet decoder no longer allocates heap vectors for bounded draw/compute packets: the actual OpenJDK 21 checked-JNI recorder measured 20,000→0 native packet allocations, preserved all 20,002 invocation fields and rejected 11 malformed packets. Sixteen portable C++20 fixtures, address/undefined sanitizer on new helpers, and full Windows DLL cross-links passed. No physical Windows GPU benchmark.
- Vulkan named uniform updates compare raw component bits before invalidating frame-local immutable uniform slices. In 132 real draws, descriptor binds and dynamic uniform uploads both fell from 132 to 33, copying 16,368 instead of 65,472 bytes; all 33 readback samples matched. The entire 31-test backend suite passed against Mesa lavapipe with Khronos synchronization validation.
- [CPU picking and culling](ray-picking.md) now supports ray/triangle barycentric interpolation and hierarchical frustum containment. Eleven JVM checks include shared edges, full representable direction scales, camera translation, compatibility fallbacks and repeated driver cleanup failures. The hierarchy fixture selected the same 5,884 sections, switching 19,208 binary section tests to 2,401 parent classifications plus 1,104 fallback tests. Median warmed CPU time on this exact fixture fell from 197,311 to 79,970 ns.
- Virtual display resources now use transactional acquisition and exactly-once cleanup; six vertices occupy 120 bytes instead of 1,024 allocated bytes. Scalar double ray/intersection calculations preserve finite tiny/large scale and affine shear. Eleven CPU checks and two real Mesa GL/GLES render-and-sample checks passed; all 64 RGBA pixels per backend matched, prior framebuffer/program restored, closed operations reject.

Hosted Detekt, the actual Windows native bridge build and Maven staging succeeded at the earlier integration tip 6da12c2. Both arc-core-desktop and arc-common-desktop from the exact published snapshot were independently downloaded and checked for archive integrity. This does not yet prove the entire external publication has finished. The full wrapper recovered a missing JSpecify test compiler dependency in both GL suites; the explicit pinned dependency fixes the actual compile error without changing test code.

Terrain neighbor refresh now inspects only the relevant face or edge of each
section, checks top and bottom levels independently, and skips middle levels
once same-section occupancy is established. For a section with eight loaded
neighbors, the maximum candidate positions visited fall from 32,768 to 1,088;
the set of dirty sections is represented as a primitive bitmask and rebuilt
in ascending order. Two regression tests compared 960 direction/occupancy
cases against an exhaustive scan and explicitly checked diagonal corners.
Run `./gradlew :demos:terrain:benchmarkBoundaries` for the CPU-only fixture:
128 synthetic 4,096-cell sections, eight directions, identical mask sum 2,398.
The warmed five-round medians were 5,145,180 ns for an exhaustive index-based
scan and 102,874 ns for the restricted scan. This fixture uses occupancy
markers rather than real block models, and excludes neighbor meshing, uploads,
GPU rendering and frame rate.

A rebuild-local packed occupancy halo was evaluated but not retained. The
synthetic 16³ occupancy/AO fixture reduced source-map queries from 21,888 to
3,513 with matching checksum, yet the warmed elapsed time increased from
about 120 µs to 184 µs per scan. Avoided map calls alone are not sufficient
reason to add a cache; the actual CPU loop must improve.

## Seventh integration milestone

- Gamepad connections are exposed independently via `InputEngine.gamepads` for
  GLFW and SDL3. Sixteen pinned-runtime tests cover two real virtual SDL
  controllers with the same name, separate button/axis state, detach/reconnect,
  neutral disconnect, subsystem ownership and GLFW callback chaining. The
  warmed GLFW no-controller fixture made zero presence/mapping/state queries
  across 1,024 idle polls (before: 16,384 mapping queries). Changed slots
  queried exactly once. No physical input device or separate keyboard/mouse
  identity is implied by these tests.
- The recovered instancing change was additionally checked in twelve real
  software GL/GLES/Vulkan scene runs (forest and forward lighting). All 30
  corresponding 720×420 images matched byte-for-byte; the forest rendered
  10,000 instances in one draw and changed one 68-byte record without a
  geometry-cache rebuild.
- Vulkan small graphics push constants now reuse command-buffer-local values.
  In 96 actual draws, native Arc graphics pushes fell to 21, while deliberate
  raw graphics overwrites and compute pushes still execute. Compute pipeline
  binds 96→3 and descriptor binds 96→24 in 96 actual dispatches, preserving
  all 192 memory barriers and 96 compute pushes. Thirty-one driver tests
  passed with sync validation; the fixtures check interleaved programs,
  changed resources, raw API invalidation and exact samples.
- D3D11 shares the allocation-free input layout lookup with D3D12 (20,000
  warmed lookups, zero heap keys). Ten thousand identical textured draws
  need two attachment setter recordings instead of 40,000; feedback
  transitions still explicitly clear the offending sampled attachment.
  Actual JNI capture and readback tests allocate no 4 MiB intermediate
  buffer (previously 4,194,304 bytes); padded 1023×1024 capture uses at most
  65,472 bytes rather than 4,190,208. Forced Java OOM unmaps once and a
  subsequent read succeeds. A separate forced JVM profile-string OOM now
  leaves zero native devices alive instead of one, allowing a reopen.
  Twenty portable fixtures, sanitizers on new helpers and full Win64 bridge
  cross-compilation passed; this is not physical D3D GPU performance.
- Scoped `DrawBuffer.buildAndClose { ... }` and `buildArrayAndClose { ... }`
  transfer ownership only after writer close succeeds, and release an
  uploaded result on close failure. Seven CPU tests include actual failures
  of the old cleanup path. Fullscreen triangle scratch reduced from 256 to
  nine words; reusable texture-unit sets and sampler names lowered warmed
  GLES allocations from about 8,976 to 8,520 bytes/draw on 10,000 actual
  draws, preserving all pixels. Scoped GL and GLES indexed UBO snapshots
  now query ranges only for bound buffers: native 64-bit queries 180→4
  per nested pass with two of 90 slots bound, with correct restoration.
- Frusta accept typed zero-to-one clip depth for matrices that encode
  Vulkan/Direct3D conventions while preserving the original default.
  Five classification tests pass with near plane boundary and legacy
  implementation compatibility.

Hosted publication preflight now retries only transient dependency download
errors from known repositories, using at most three isolated local staging
attempts and preserving deterministic or mixed failures. Actual Maven Central
HTTP 429 previously prevented terrain staging before external publishing.
The external Publish step is not automatically repeated. All fourteen
publication-coordinate/staging tests passed.

## Eighth integration milestone

- Desktop OpenGL GPU timings use asynchronous timestamp pairs. Real Mesa
  ran 39/39 GL tests on 4.5, 4.1 with ARB DSA and 4.1 without DSA, plus
  34 GLES tests (GLES timer capability remains unadvertised). Independent
  overlapping timers leave the host TIME_ELAPSED query and query-buffer
  binding intact. A paced 12-interval capture reduces native availability
  checks 24→12, keeping all 24 timestamps and exact result reads. The
  profiler continues rendering when its FIFO is full and reports completed,
  pending and untimed frames rather than asserting. A scoped
  `timer.measure { ... }` DSL preserves rendering exceptions and always
  executes work, including a full timer; five CPU checks pass.
- Immutable vertex layouts precompute the structural hash. Actual Vulkan
  forest instrumentation at 10,005 layout hash lookups reduced nested
  stream hashes 10,009→17 and attribute hashes 10,025→37, with all five
  images identical. Warmed retained-key hash lookup median 45.56→2.92 ns
  in the two-million-lookup CPU benchmark. Cold explicit append grows
  eight bytes; the cached command remains 40 bytes. Twenty CPU tests
  pass, including structurally equal keys and distinct colliding keys.
- Vulkan busy partial writes reuse staging pages and coalesce touching
  edits: a 38-write software driver burst allocates three rather than
  38 staging buffers, emits eight rather than 38 copy commands and 16
  rather than 76 staging barriers. Measured capacity grows from 185 to
  196 bytes. 82,590 readback bytes matched across ten snapshots and
  31/31 driver tests passed with synchronization validation.
- Direct3D compute dispatch reuses per-pipeline workgroup dimensions:
  100,000 warmed typed recording dispatches allocate zero JVM bytes
  instead of 3,200,000. Heap-backed 4 KiB upload slices reuse a bounded
  render-thread staging buffer: real JNI recorder validated all bytes in
  10,000 copies, reducing direct allocations 10,000→1 and cumulative
  allocated memory 40,960,000→4,096 bytes. Direct inputs remain zero-copy;
  oversized copies do not retain extra memory.
- SDL controller enumeration does not lose a temporarily unavailable
  gamepad handle: SDL retries only failed native IDs, without disturbing
  healthy identities. Seventeen real input checks pass, including two
  simulated open failures on a real virtual pad with no revision change.
- Real scoped pass tests also confirm primitive texture and raster state
  snapshots preserve native GL 4.1 and GLES 3.0 restoration. With 90
  UBO slots and 192 texture units, warmed GLES full-state capture
  allocation fell from 68,776 to 5,784 bytes/pass; three declared units
  from 8,312 to 1,288, and active-unit-only from 7,552 to 1,208.
  These figures cover CPU snapshot work, not GPU rendering throughput.

The first repaired hosted workflow completed successfully:
[run 50949618893](https://github.com/AxieFeat/Arc/actions/runs/50949618893)
passed Detekt and its complete external Publish step. Subsequent integration
runs with the Windows native bridges and complete local staging are tracked
separately. Source verification now also retries only identified transient
dependency GET/HEAD failures, with the same bounded policy; deterministic
compiler or lint failures are never retried. Sixteen publication and
source-verification script tests passed.

## Ninth integration milestone

- Actual JNI recorder for D3D11 pipeline state: 10,000 identical indexed
  two-stream draws preserve every draw while reducing pipeline/IA setters
  140,000→14. Ten thousand following compute dispatches reduce those
  state/IA setters 40,000→4; all 20,000 mandatory UAV installs/removals
  are preserved. Twenty-one portable native fixtures and full Win64
  D3D11/12 cross-links pass.
- Vulkan alternating one/two-sampler programs across 96 real draws now
  reuse per-program descriptor lookup storage: mutable key+array allocations
  during recording 96→0, removing 3,072 bytes of long-array payload while
  retaining all twelve immutable snapshots and descriptor allocations,
  plus 96 exact color samples. Value-based compute push-constant reuse
  also reduces Arc pushes from 120 to 27, preserving all 120 dispatches,
  all 240 memory barriers and deliberate raw/graphics clobbers.
- Desktop GL timestamp polling uses stack-backed scalar outputs instead
  of temporary direct NIO views. In 1,024 ready polls a warmed mixed-path
  HotSpot fixture allocated 114,808→24 heap bytes (only any uncached boxed
  nullable result remains); with escape analysis disabled 229,424→24.
  An isolated all-ready JVM run may scalar-replace even the older getters.
- Desktop GL state capture reuses stack scalar query views: warmed full
  192-unit capture 113,848→10,513 bytes/pass in the same fixture; three
  units 15,104→1,688, active-only 16,736→1,560. A GLES trial increased
  allocations and was not retained. Real scopes now preserve GLES
  polygon offset parameters, and all desktop GL indexed viewport, scissor
  and depth ranges, including fractional coordinates and enable bits.
  Before the fix, even an empty GL 4.1 scope overwrote independent indexed
  state; focused native regressions pass after.
- Immutable vertex binding extrema remove repeated traversal of attributes
  while retaining current live device limits and range/liveness checks.
  Actual Vulkan S10 recording with 10,004 stream-validation entries
  eliminated 10,024 traversals each for location, offset and type;
  all 30 GL/GLES/Vulkan before/after images matched, 22 CPU tests passed.
  Median measured eight-attribute retained-layout validation
  67.50→37.78 ns in counterbalanced JVM runs, one-attribute
  33.33→27.37 ns. Cold explicit append grows 16 B; hot prepared
  geometry remains 40 B/command.
- The built-in camera rejects invalid lens values, nonfinite rotation
  increments/positions and overflowing matrices before exposing a new
  matrix snapshot. Two actual baseline regression cases failed; all five
  camera and five frustum checks now pass. Precise double clip planes are
  refreshed lazily only if classified containment is used, so ordinary
  binary culling avoids the extra work. Camera validation is correctness
  work; its cost is not presented as a speedup.

## Tenth integration milestone

- Runtime Vulkan shader compilation retains a lazy per-device shaderc
  compiler and scoped options. Sixteen genuinely distinct graphics programs
  built in a median 1,884→187 ms on this Linux software-driver host, across
  three fresh JVMs per version. All 32 compiled SPIR-V modules (18,400 B)
  were byte-identical; all 16 colors matched. For the complete tested
  application lifetime compiler init/free 38→1 and options 30→2; all
  69 compiler results freed. Thirty-three actual Vulkan checks cover compute
  and procedural modules, failure retry, and teardown. No physical GPU
  throughput or runtime rendering FPS is inferred.
- Caller-owned `GraphicsBuffer.readInto` is implemented directly on GL,
  GLES, Vulkan and Direct3D. In 1,024 completed 4 KiB reads on GL, JVM
  bytes allocated 4,276,224→65,536 on DSA, and 4,333,568→122,880 on
  legacy/ES (4,112 bytes saved per read); invalid and zero requests emit
  no GL calls and finished fences are not waited again. On Vulkan, 128
  native 1 KiB reads eliminate all 128 temporary arrays (131,072 B payload),
  preserving buffers and guard bytes. On Direct3D, 10,000 real checked-JNI
  recorder reads into reused 4 KiB output reduced JVM allocations
  41,120,128→128 bytes, zero native heap bytes and exactly one unmap per
  successful read. Both real Windows bridges cross-linked. Portable
  native range tests and real-module Kotlin tests cover bounds, zero
  requests, submit order, guard bytes and the void cleanup path.
- WebGPU retains uniforms and bind groups only while they are valid
  for the frame. Real Chromium/SwiftShader rendered 2,000 visible draws
  per frame for three frames. The first frame used two GPU uniform buffers,
  groups, writes and binds instead of 2,002 of each; subsequent frames
  needed zero queue writes and two binds. All 128 actual mapped image
  pixels per frame matched. The device/abort/error listeners no longer
  retain upload source arrays and canvas data: forced GC with the live
  renderer collected 262,340 previously retained input bytes. External
  images and videos now use their intrinsic source dimensions; all three
  real 4×2 texture readbacks matched, including a formerly cropped
  2×1 HTML layout and previously rejected larger layout and VideoFrame.
  Twenty-one actual Kotlin/Wasm browser tests passed.
- Embedded draw-buffer state now restores independent blend values on
  ES3.2 core, EXT and OES routes, preserving the global fallback, and
  viewport arrays restore fractional coordinates and depth/scissor values
  where supported. GL/ES default element-buffer binding is restored even
  when initially zero without mutating unrelated named VAOs. Real native
  focused tests previously failed and passed after the fixes.
- Four typed gamepad analog checks passed: optional continuous rescaled
  dead zones, radial unit-circle movement, nonnegative triggers and
  neutral nonfinite input. Per-device identity and raw samples remain
  unchanged.

The actual Gradle wrapper verified the JSpecify compiler fix for both GL
suites: all 65 opted-in real Mesa tests passed after compiling each suite,
zero skips. The newer integrated runtime matrix is in progress. Native
fixtures are now an explicit Linux source-verification requirement on
revisions that include the portable runner, and GL/GLES test compilation
guards catch earlier missing test dependencies. Seventeen publication
and source-verification script fixtures passed.

Further measured readback work removes GL/GLES mapped NIO wrappers and the
temporary binding getter view. Across 1,024 completed 4 KiB reads on each
of four real Mesa profiles, the final caller-owned readback path allocated
zero JVM heap bytes (4,210,688 bytes with fresh output arrays). Forty-nine
GL checks passed on each desktop profile, forty GLES checks and fifteen
CPU shared checks passed. Borrowed host maps are not unmapped when our map
fails; owned maps release exactly once even when delivery throws.

For genuinely distinct WebGPU uniforms, aligned dynamic pages reduce
128 native buffers and bind groups to eight. At the observed 256-byte
alignment the requested buffer capacity grows from 2,048 to 30,848 bytes,
while uploaded payload remains 2,048 bytes. Three real 16×8 grid images
matched every pixel. A 300-frame stress test encoded 38,400 never-repeated
colors without application waits, then mapped the complete 153,600 RGBA
bytes once: all matched their frame-specific colors. Native buffer/group
counts stayed eight and requested capacity stayed 30,848 bytes throughout,
with no live resource destruction before close. Closing the Kotlin/Wasm
renderer releases references to native command wrappers even if the
facade itself remains alive; forced-GC tests confirm wrapper reachability,
not an additional GPU-memory measurement.

The per-connection controller DSL can dispatch button edges, held buttons
and analog axes/sticks in declaration order. It never globally registers a
device or transfers control to a replacement connection. Seven combined
analog and callback scope tests passed, including neutral analog callbacks
after disconnect and receiver closure after configuration failure.

## Eleventh integration milestone

- The model animation extension now compiles group tracks and actually
  advances, samples and applies group transforms, instead of erasing
  animated matrices during rendering. Tests cover invalid clips, delays,
  loop/hold behavior, overlapping clip replacement and resource cleanup.
  A half-complete translation in the previous model handler changed
  zero pixels. On each real software GL, GLES and Vulkan backend the
  corrected code changed exactly 34,020 pixels in the animated half and
  zero in the untouched half; all rest-pose screenshots matched the old
  implementation. Sixteen CPU/ownership tests passed. See the typed
  [animation and group DSL](model-animation.md).
- Explicit Vulkan uniform block updates now retain in-flight allocation
  snapshots if the bytes are unchanged. Real 96 draws reduced uniform
  allocations/mapped writes 96→16, copied bytes 1,536→256, descriptor
  allocations/writes/binds 96→18, with all 25 GPU color samples exact.
  An idle one-byte edit writes only that byte, no allocation. Completed
  Vulkan submissions are credited even when rendering stops: a timer
  final result no longer depends on unrelated rendering/readback; poll
  uses nonblocking fence checks. Screenshot retirement avoids needless
  busy-buffer renames (8→0 staging allocations, 16→8 native copies, same
  64 readback bytes). Thirty-five native driver checks passed.
- The [camera picking helper](ray-picking.md#picking-from-screen-coordinates)
  prepares an inverse view-projection once for multiple top-left-origin
  pixel picks, with normalized near-plane world rays. It accepts explicit
  clip depth and reversed depth, rejects singular/nonfinite projections
  and invalid viewports. Three CPU tests validate translated/rotated
  camera center/corner rays, snapshot reuse and clip-depth conventions.
- Actual full Gradle runtime at the preceding large integration discovered
  422 tests: 409 passed, five optional allocation probes skipped, and
  eight graphics startup failures all arose from eager OSHI hardware
  discovery on a Linux host without sysfs, before any GPU operation.
  Desktop device diagnostics now query optional hardware lazily and do
  not fabricate values when OSHI cannot read a provider. The targeted
  actual Gradle rerun of six modules used the same unmodified host and
  opted into all five GL allocation probes: 205/205 passed, zero skipped
  or failed and zero Vulkan validation diagnostics. A new complete
  integration verification is in progress.

## Twelfth integration milestone

- Articulated models also render correctly through the generic
  `Renderer.draw(model, material, transform)` path. It visits posed meshes
  and composes caller, model-root and group transforms, retaining static
  provider compatibility. Real GL/GLES/Vulkan comparisons with independent
  manual transforms matched every pixel, whereas the old unposed path
  differed in 20,452 pixels on each backend. Seventeen CPU/integration
  checks passed; Java bytecode confirmed the static random-access path
  creates no visitor callback, iterator or matrix.
- Ordinary legacy GL/GLES VAO construction now captures only affected raw
  bindings instead of a whole renderer snapshot. In a real triangle
  fixture, desktop GL LWJGL calls 476→15 (state queries 302→3), and GLES
  441→15 (284→3). Warm JVM bytes per construct+close 3,448→728 GL and
  2,864→728 GLES. Exact pixels, host VAO/array/EBO, native failure rollback,
  resource ownership and immutable user formats checked in real drivers
  and eight CPU regressions.
- Vulkan render scopes restore only changed textures/samplers via an
  O(1) first-touch undo journal rather than cloning complete sparse
  maps. Across 24 nested/empty/narrow scopes, 64 draws and 16 populated
  units per repeat, 48 full map copies became zero, 744 entry copies
  and 744 restorations became 24 actual unit changes. Warm JVM thread
  allocation 103,136→28,384 bytes; all 192 sampled colors matched.
  A 2,048-operation snapshot oracle plus actual driver checks cover
  nesting and unbound values (38/38 Vulkan tests).
- OpenAL idle sounds reserve decoded buffers but no scarce mixer source.
  On actual OpenAL Soft null output, the baseline could load only 256
  of 1,024 tiny idle cues before AL_OUT_OF_MEMORY; the updated engine
  loaded all 1,024 and played the final cue. Paused playback retains a
  source; stopping and natural completion release it. Eleven actual
  tests passed, including original saturation regressions. This tests
  native lifetime/capacity, not audible playback quality.
- A reusable camera picking snapshot avoids repeatedly inverting the
  same view-projection. In the 100,000-ray fixture, allocated heap
  per pick 280→72 bytes, median measured CPU time 169.05→39.79 ns,
  with the exact same direction checksums. Reproduction command
  `./gradlew :arc-samples:benchmarkScreenPicking`.

The fixed full real Gradle source gate at b281f10 succeeded: all Detekt
modules, strict audit over 1,073 Kotlin files with zero findings, and the
portable native fixture task. Its immutable 22-suite desktop runtime
matrix is still in progress at the time of this record.

## Thirteenth integration milestone

Complete, actual Gradle 9.6.1 / JDK 21 verification of immutable
integration snapshot `b281f102f0caebfb160b8da60bbb03526fcb7e29`:
**453/453 JVM tests passed**, no skips, failures or errors, and no Vulkan
validation diagnostics. The 22 test-bearing modules included 55 GL,
44 GLES, 35 Vulkan, 112 sample tests and 16 model tests. All optional
GPU allocation probes were enabled. The complete Detekt and strict
1,073-file style audit passed, together with all 21 portable C++ fixtures.
The runtime execution took 2m13s and included 206 Gradle tasks. This
snapshot incorporates lazy desktop hardware diagnostics, and used the
unaltered OSHI environment. Later features have independent native and
CPU tests and are being verified against a separate integrated snapshot.

OpenAL's new optional `Sound.createVoice()` API provides independent
playback from one immutable sample buffer. A real OpenAL Soft recording
of 64 simultaneously active voices retained 64 independent native
source IDs, but required one upload (65,536 bytes reported) rather than
64 uploads (4,194,304 bytes). Per-source gain, pitch, position, loop
state and buffer attachment were checked; release order and failed upload
rollback are covered. Fifteen real OpenAL tests passed. A Java provider
compiled against the previous interface links unchanged through the
default-false capability and default fallback. This measures native
resource use, not audible quality or hardware throughput.

## Fourteenth integration milestone

- Vulkan pipeline cache keys now use the reflected active vertex interface
  rather than including shader-unused attributes. Actual nine-layout /
  three-shader workload reduced native pipeline creations from 20 to seven,
  and pipeline binds from 20 to seven per submission, preserving 20 draws
  per frame and all 60 sampled colors across three frames. Active buffer
  strides, rates, formats, offsets and sparse binding indices remain
  significant; unknown SPIR-V uses the full layout. Forty native Vulkan
  tests passed with synchronization validation.
- Bulk [cube face culling](model-face-culling.md) preserves faces between
  independently moving model groups. A real animated seam baseline lost
  30,240 pixels on each of GL/GLES/Vulkan; after the fix all three matched
  the unculled reference exactly. Indexing opposite planes also improves
  the CPU rest-culling pass without changing face masks. On the recorded
  benchmark, dense 1,728 cubes 58.21→7.67 ms, sparse 1,536 cubes
  91.86→6.24 ms, irregular 577 cubes 6.26→1.55 ms. All face masks matched
  every round; 13 CPU tests include 3,672 indexed vs scalar face queries,
  epsilon/rotated/degenerate and invalid geometry fallback. The worst
  coplanar case can still be quadratic.
- WebGPU compute-generated instance colors no longer require a dummy
  CPU color array. For 262,144 generated instances, the actual Chromium
  fixture eliminates a 1,048,576-byte JS Uint32Array and 262,144
  Wasm-to-JS element setters. The necessary 1,048,576 bytes of GPU
  storage and 4,096 dispatch groups remain; ordinary CPU colors still
  upload. All 130 independently checked pixel outputs match CPU,
  legacy compute and count-only paths. Thirty-one actual browser
  tests passed, including validation and resource cleanup.
- Legacy GL/GLES vertex buffers now freeze mutable/custom layouts before
  native changes, and use one full-store upload instead of orphan plus
  subdata. Real native calls for the construction fixture 15→14 and
  warmed allocation 728→664 B/create on four software-driver profiles;
  spare capacity, initialized ranges, cursors and native pixels preserved.
- OpenAL natural completion survives a pause racing with the already
  stopped native source (the old state could suppress the callback and
  retain a source indefinitely). Real source-state polling reuses a
  stack scalar: 65,536 queries allocate 0 JVM bytes instead of 3,670,016
  when JIT escape analysis is disabled, with the same native query and
  results. Eighteen actual OpenAL Soft tests passed including allocation
  opt-in.

Model VBO uploads also use the existing exception-safe owned upload scope.
In an injected staging-close failure on real GL, GLES and Vulkan, the
previous handler created two native vertex buffers and released only one.
The fixed path created and released both, with zero outstanding resources
on every backend; later real render images remained byte-identical.
Twenty-three model/ownership checks passed, including primary rendering
errors with a suppressed staging-close failure.

## Fifteenth integration milestone

The complete hosted three-job workflow succeeded twice, including real Windows
bridge compilation, local Maven validation and external publication:
[run 50951617351](https://github.com/AxieFeat/Arc/actions/runs/50951617351)
and [run 50955315962](https://github.com/AxieFeat/Arc/actions/runs/50955315962).
Later feature-branch runs are separately tracked; this does not assert that
all subsequently queued revisions have already been published.

The immutable integration `5f14781aeaa396aa949e6ca38fca03a88778b63c`
ran **474/474 JVM tests** across 12 changed and consumer modules via the
actual Gradle wrapper, with zero skipped, failed or errored tests and no
Vulkan diagnostics. Detekt, strict style over 1,129 files and `checkNative`
were all green. OpenAL's 65,536 real playing-source query probe allocated
zero heap bytes; the opted-in GL and GLES vertex creation fixture measured
496 B/create on both. The model culling benchmark's 18 checksum comparisons
were exact, with dense/sparse/large-over-tile medians respectively
99.1→13.7 ms, 66.8→4.55 ms, 3.83→0.90 ms on this CPU.

- Vulkan descriptor cache reuses a program's immutable recent signature
  within the correct pool generation; native named-uniform workload CPU
  table probes 132→3, with unchanged native creates/writes/binds and
  pixels. Unused shader vertex streams no longer consume buffers: the
  20-draw test reduced native vertex binds 20→7 and submitted binding
  entries 23→7, with exact output and deferred ignored uploads resolved
  only by their real readers.
- WebGPU's bounded frame-local color palette reduced 2,048 writes to 16
  in a 2,048-draw / 16-color fixture (38→5 GPU buffers/groups; all pixels
  exact). On real Chromium, bounded Wasm packing of 262,144 words
  took 3.04→0.56 ms for vertices and 2.74→1.60 ms for CPU colors;
  GL2 and WebGPU each matched 4,096 pixels on a 98,304-float mesh. The
  bounded temporary uses 16 KiB, and the no-growth Wasm fallback retains
  exact words. These are preparation costs, not GPU frame times.
- Repeated framebuffer and virtual-display compositing use an owned,
  preconfigured quad (10→2 native calls), identical pixels and host state.
  Named VAO population avoids binding on capable GL (14→6 LWJGL calls,
  three queries→zero). Live GL/ES A→B→A context switches now recover A's
  existing device, buffer, shader and pass state even with colliding
  native object IDs. Actual GL 58/58, ES 54/54 and four registry checks
  passed; hosted applications can explicitly release the current context.
- Model UV rotations honor authored quarter turns, with all six face
  mappings and 21 native reference images exact across GL/GLES/Vulkan.
  Bounds-only models make no atlas request, shader binding or vertex
  allocation while retaining animated bounds; 45 ordinary images were
  unchanged. Opt-in `renderer.draw(handler.cullableGeometry, material)`
  uses exact rest-position bounds and pose transforms: 33→1 draw with one
  visible section, 33→2 after animated reentry and 33→0 when all are
  offscreen. The legacy mutable geometry path stays unbounded, including
  actual VBO rewrites; the opt-in geometry must remain unedited.
- Stable binary `RuntimeAsset` snapshots now decode UTF-8 only on demand
  and cache their hash. For the reproducible 64 KiB binary fixture, median
  creation allocation 316,512→65,656 B and time 183,133→8,303 ns across
  three paired fresh JVMs. Hashing the same asset 3,510→49 ns; all
  checksums match. Asset-stack iteration now provides a genuinely
  read-only view. Run `./gradlew :arc-common:benchmarkRuntimeAssets`.

## Sixteenth integration milestone

The exact immutable `e32fcdbf02001dee3868c85f2cd3b15ec9ab39ea` revision
passed **143/143 actual Chromium browser tests** via the stock Gradle
wrapper and Karma: 3 common, 104 portable samples, 11 WebGL and 25
WebGPU, no skipped, failed or errored cases. Two prior runs consistently
failed actual WebGPU `mapAsync` because Karma's built-in `ChromeHeadless`
launcher forcibly adds `--disable-gpu`. Arc now runs true headless Chrome
without disabling its GPU service; a driverless Linux test host can opt
into the software driver via `ARC_WEBGPU_SOFTWARE=1`. The previously
failing compute-to-raster readback was exercised and passed, rather than
skipped. A separate exact source gate passed 30 Detekt modules and the
strict audit over 1,144 Kotlin files with zero findings.

- WebGPU uploads native sRGB RGBA8 ImageData as exactly one original
  byte view, dropping unnecessary render-attachment usage. Real transparent
  RGB, odd extent/offset, cross-realm view, P3 and float16 inputs are
  covered; color-converting paths remain native external-image operations.
- Vulkan queries and enables portability-subset triangle fan and point
  polygon features, validates active vertex stride against the selected
  device's mandatory alignment, and exposes independent line/point raster
  capabilities. Synthetic checks verify preexisting device-feature chain
  retention and all supported/unsupported combinations. Linux Mesa
  lavapipe rendered the fan, odd byte stride, and filled, wireframe and
  point triangles under sync validation (45/45 native tests). Actual
  MoltenVK/macOS hardware is not available in this environment.
- GL/ES MSAA resolve now selects the source color attachment and preserves
  all host state even with `READ_BUFFER=NONE` and indexed scissor. Real
  color/depth/stencil pixels passed five Mesa profiles; 60 GL and 57 ES
  runtime cases passed on the full capable profiles.
- Bitmap `GlyphFont.measure` and `prepare` share CR/LF/CRLF layout and
  preserve trailing and blank lines. Unicode atlas lookup no longer
  boxes every codepoint: 1,048,576 hits to 4,096 sparse glyphs allocated
  16,777,216→0 JVM bytes in the warmed probe. Independent 500-string
  layout comparisons and directly prepared 3,720 glyph quads matched.

## Seventeenth integration milestone

- Transparent meshes now sort by conservative projected bounds centers,
  rather than arbitrary transforms/pivots. Tests on GL, GLES and Vulkan
  corrected 127,764 differing pixels in two overlapping planes; 30/30
  real comparisons matched explicit far/near passes, with 18 earlier
  scene PNGs byte-identical. This heuristic does not solve general
  intersecting transparent surfaces.
- Native base-instance drawing reuses VAOs across different instance
  origins on capable desktop GL and GLES. The measured 1,028 alternating
  submissions across 257 origins built 1,028→2 VAOs and changed warm
  prevalidated allocation 352→0 B/draw; binding calls 3,084→6. GL 4.1
  and ES profiles without the extension retain the existing fallback.
  GLES now also supports signed indexed vertex bias when GLES 3.2, EXT
  or OES support it; actual native selected entry points, U16/U32 indices,
  signed offsets and combined instance bases produced exact pixels.
- WebGL2 uses direct typed RGBA8 uploads for sufficiently large native
  sRGB ImageData (512 KiB threshold). P3 source/destination and float16
  retain native conversion; prior pixel-store state and PBO bindings are
  restored. Same-context SwiftShader software upload completion for
  513×257, 1025×513, and 2049×1025 respectively 0.288→0.188 ms,
  1.10→0.667 ms, and 5.93→2.13 ms. Tiny images remain on the faster
  native path. All 43 direct browser contracts passed, including every
  byte of the odd-pitched 527,364-byte image and the exact P3 reference.
- Vulkan per-physical-device immutable vertex-format query caching
  reduced native `vkGetPhysicalDeviceFormatProperties` calls 52→4 with
  the same 49 actual pipeline creations and 838 submitted draws. Negative
  answers remain cached independently per device; thrown failures may
  retry. 48 native checks passed with synchronization validation.
- Transparent bitmap atlas gutters prevent neighboring glyphs bleeding
  under linear filtering. On the bundled font at 5× scale, 9,696 of
  85,000 readback pixels were previously more than one 8-bit alpha step
  off; zero now differ by more than that rounding step on real GL 4.1,
  GL 4.5, GLES 3.0 and GLES 3.2. Space is fully transparent and layout
  metrics unchanged; the occupied atlas increases from 4,096 to 5,022
  texels instead of rounding to 128². Sixteen pinned JVM tests passed.

All software-driver measurements above describe these explicit workloads;
physical desktop/mobile/Apple GPU performance and remaining platform-specific
compatibility must be tested on their own hardware.

The allocation-free pixel clipping path returns an existing immutable
rectangle only when all four result coordinates/extents match. In a real
Vulkan fixture with 840 draws and 31 clears, temporary intersection
objects fell from 817 to three, without changing any of the 503 native
scissor commands. A separate 64-draw/24-pass probe saved 2,048 heap bytes;
4 common intersection tests and 48 native Vulkan tests passed, including
extreme coordinates, clipping, emptiness and exact pixel readbacks.

WebGPU device loss is tracked when the real `GPUDevice.lost` promise
settles, even when the canvas configuration still returns the dead
GPUDevice. In browser regressions both idle and mid-frame loss now prevent
post-loss attempts to draw, allocate uniforms, end a pass or submit.
Replacing a renderer neither reports the old error nor affects the live
replacement's red readback. The 45-test real Chromium suite passed with
unchanged live-device call counts and pixel hashes.

ForwardRenderer chooses automatic instance shader locations from the
mesh's immutable vertex layout, not a mutable source buffer format. A
valid explicit-location collision falls back to two scalar draws; a
nonoverlapping explicit location and trailing-padding snapshot still
batch into one draw. On GL, GLES and Vulkan this removed 27,216 divergent
pixels and a Vulkan missing-input diagnostic; 12 native comparisons
matched scalar draws exactly. All 18 original S14 PNGs remained identical.
The automatic stream must fit available bindings, attribute locations,
stride alignment and byte limits before batching is attempted.
