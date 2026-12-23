# Vulkan ray tracing verification

The acceleration-plan tests run on the JVM independently of a graphics device. To exercise indexed geometry builds, instance refits, changed vertex limits, image and buffer descriptors, readback and empty scenes with a Vulkan ray-query driver:

```sh
./gradlew :arc-extensions:arc-raytracing:arc-raytracing-vulkan:desktopTest \
  -Parc.vulkan.rays.test=true -Parc.vulkan.validation=true -Parc.vulkan.window=sdl
```

SDL offscreen requires an ICD supporting ray queries and the appropriate window-driver extensions. Use `glfw` on a desktop with a display. For Khronos synchronization validation, enable `VK_VALIDATION_FEATURE_ENABLE_SYNCHRONIZATION_VALIDATION_EXT` using the validation layer's `VK_LAYER_ENABLES` setting.

The regression checks four hit IDs from actual GPU readback, not a recording implementation. If the device supports dedicated ray pipelines, it also verifies shader-table alignment and two additional hit IDs. Add `-Parc.vulkan.pipeline.test=true` to require dedicated pipeline support rather than selecting it automatically. Software Vulkan runs verify correctness, not physical GPU throughput.

Across the real ray-query/pipeline fixture's 12 dispatches, including three subsequent frames reusing the transient pools, native-call tracing measured 12 descriptor allocations and updates before caching versus 5 after. The same six initial hit IDs and six subsequent misses were read back, with no synchronization-validation diagnostics. The cache compares the live acceleration structure, image, buffer and byte range within the unique submission serial.
