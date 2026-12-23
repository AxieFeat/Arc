# Arc verification

Run Gradle from the repository root with JDK 25. On Windows use `.\gradlew.bat` in place of `./gradlew`.
Run `./gradlew detekt` separately with `JAVA_HOME` set to JDK 21. Detekt 1.23.8 runs inside Gradle
and cannot parse the JDK 25 runtime version. Set `JAVA_HOME_25_X64` to the JDK 25 installation directory
if Gradle cannot locate it automatically. Switch `JAVA_HOME` back to JDK 25 before compilation so KSP
can load Arc's annotation processor.

The [interactive demos](../demos/README.md) have their own launchers and settings.

| Directory | Purpose | Entry point |
| --- | --- | --- |
| [integration](integration) | Kotlin Multiplatform scenarios, shared assets and regression tests | `:arc-samples` |
| [benchmarks](benchmarks/desktopTest/kotlin/arc/samples) | Standalone desktop measurements and their helpers | `:arc-samples:benchmark*` tasks |
| [consumer](consumer) | Independent JVM application resolving Arc through local Maven metadata | `stageConsumer` |
| [android](android) | Android application with OpenGL ES and optional Vulkan | `:arc-android-sample` |
| [ios](ios) | SwiftUI application with Metal and the static ArcSamples framework | [XcodeGen project](ios/project.yml) |
| [web](web) | Playwright checks of the Wasm application in Chromium and Firefox | [verify.cjs](web/verify.cjs) |

## Desktop

The Gradle project names, Kotlin packages and resource keys such as `arc/samples/control.png` are unchanged.
The [integration build](integration/build.gradle.kts) compiles the dedicated benchmark sources into `desktopTest` so they can share the same fixtures.
S24, S41 and S42 also run as integration scenarios. Their benchmark tasks enable longer measurement runs on the same scenes.

```sh
./gradlew :arc-samples:desktopTest :arc-samples:checkDriverIsolation :arc-samples:checkSampleDependencies :arc-samples:checkSdlDependencies
./gradlew :arc-samples:benchmarkVertexLayout :arc-samples:benchmarkInitializedRanges
./gradlew :arc-samples:benchmarkFrustumHierarchy :arc-samples:benchmarkScreenPicking
```

The following checks need the selected graphics drivers and a desktop session. The Direct3D and DXR comparisons require a compatible Windows host.

```sh
./gradlew :arc-samples:runDesktop -Parc.sample=S10 -Parc.window=sdl -Parc.application=vulkan
./gradlew :arc-samples:verifyGeometry :arc-samples:verifyRendering :arc-samples:verifyAdvanced
./gradlew :arc-samples:benchmarkShadowMaps :arc-samples:benchmarkS24 :arc-samples:benchmarkS41 :arc-samples:benchmarkS42
./gradlew :arc-samples:verifyDirect3D :arc-samples:verifyDxr
```

Desktop captures and reports go to `verification/integration/build/reports/samples`.
Use `./gradlew :arc-samples:tasks --all` for the complete task list.

## Standalone consumer

Use the same explicit version when staging and running. The staging task copies the required scenarios into
`build/consumer/application` and writes the local repository to `build/consumer/repository`.
The minimal profile checks the dependency set. The full profile also checks input replay and renderer integration.

```sh
./gradlew stageConsumer -Parc.consumer=true -PpublishingVersion=local-verification
./gradlew -p build/consumer/application run -ParcVersion=local-verification
./gradlew -p build/consumer/application run -ParcVersion=local-verification -Pfull=true
```

## Platform checks

- **Android** requires the Android SDK. Set `ANDROID_NDK_HOME` or `-Parc.ndk=...` for the Vulkan bridge, or use `-Parc.android.vulkan=false` for GLES only.
  Run `./gradlew :arc-android-sample:assembleDebug`. APKs are under `verification/android/build/outputs/apk`.
- **iOS** requires macOS and Xcode. Run `xcodegen generate` from `verification/ios` and open `ArcMobile.xcodeproj`.
  The pre-build script runs `:arc-samples:embedAndSignAppleFrameworkForXcode` from the repository root.
- **Web** uses the production bundle under `verification/integration/build/dist/wasmJs/productionExecutable`.
  Install Chrome and the Playwright Firefox browser, then run the checks below. Set `ARC_FIREFOX` to use an existing Playwright Firefox binary.

```sh
./gradlew :arc-samples:wasmJsBrowserDistribution :arc-samples:wasmJsBrowserTest
cd verification/web
npm install --no-package-lock
npx playwright install firefox
npm test
```
