# Shadow-map allocation probe

Run `./gradlew :arc-samples:benchmarkShadowMaps` on a desktop with SDL and an OpenGL context providing at least 11 texture units. The benchmark opens a hidden window. Keep the JDK, driver and JVM flags identical when comparing revisions.

One iteration updates four cascades, one spot view and six point-light faces without casters, reads all 11 borrowed depth textures, and draws the shadow resolve into a 16 × 16 viewport. Each map is 16 × 16. The probe counts bytes allocated on the render thread with the JDK's `ThreadMXBean`. Creating resources, opening/closing the frame and printing results are outside the measured sections. Native allocations, GPU memory and frame times are **not** measured.

The task uses a fixed 192 MiB heap, two active processors and synchronous JIT compilation. It warms up for 12 rounds of 128 frames, then reports three more 128-frame rounds. Each value is bytes per invocation of that operation, averaged over that round; the lookup column covers all 11 views together.

## Reference comparison

On Linux x86-64, Java 21.0.13.1 and software OpenGL 4.5 (Mesa 25.0.7), the median of the three reported rounds was:

| Render-thread heap bytes | Before | After | Saved |
| --- | ---: | ---: | ---: |
| Update 11 shadow views | 8,651 | 8,371 | 280 |
| Look up all 11 depth views | 264 | 0 | 264 |
| Resolve the shadow maps | 16,295 | 15,439 | 856 |

The deltas were the same in all three measured rounds. For an update followed by a resolve, that is 1,136 fewer bytes per frame in this workload. The standalone lookup is a separate measurement, not an additional saving for callers that only update and resolve. The checksum keeps the borrowed views observable and is not an image comparison. For rendering correctness, the S17 scene compares cached and invalidated shadows, cutouts, and moving casters.
