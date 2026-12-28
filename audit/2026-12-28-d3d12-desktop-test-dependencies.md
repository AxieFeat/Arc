# Add the D3D12 desktop test framework declared by the neighboring backend modules

Hosted D3D12 no-GPU workflow job 161566280609 at exact source
121cfdb003e9d7af8f1282f935f15e1707c70108 failed on
`:arc-d3d12:compileTestKotlinDesktop`. The actual job log has 30 unresolved references in
BridgeLifecycleTest.kt and RayFeatureBindingTest.kt, all to kotlin.test imports, Test and assertions.
The D3D12 module previously contained only C++ fixtures; its new desktopTest source set declared GLFW
test dependencies, but neither a Kotlin test dependency nor a JUnit runner. The common and D3D11 modules
already declare the required convention explicitly; the multiplatform convention does not inject it.

Add exactly the neighboring modules' desktopTest dependencies (kotlin("test"), JUnit Jupiter 5.13.4 and
runtime-only platform launcher 1.13.4) and useJUnitPlatform() on the D3D12 Test fork. Keep its existing
native-access flag, default no-GPU tests, actual hidden hardware opt-in and exact evidence requirements.
No production dependency, public API, hardware selection, existing test/receipt or remote workflow changes.
No JDK/Gradle/native build, GPU run or push was invoked locally. The actual hosted retry must execute all
expected tests before the candidate can be considered qualified.
