# Shadow-map allocation probe

Run `./gradlew :arc-samples:benchmarkShadowMaps` on a desktop with SDL and an OpenGL context providing at least 11 texture units. The benchmark opens a hidden window. Keep the JDK, driver and JVM flags identical when comparing revisions.

One iteration updates four cascades, one spot view and six point-light faces without casters, reads all 11 borrowed depth textures, and draws the shadow resolve into a 16 × 16 viewport. Each map is 16 × 16. The probe counts bytes allocated on the render thread with the JDK's `ThreadMXBean`. Creating resources, opening/closing the frame and printing results are outside the measured sections. Native allocations, GPU memory and frame times are **not** measured.

The task uses a fixed 192 MiB heap, two active processors and synchronous JIT compilation. It warms up for 12 rounds of 128 frames, then reports three more 128-frame rounds. Each value is bytes per invocation of that operation, averaged over that round; the lookup column covers all 11 views together.
