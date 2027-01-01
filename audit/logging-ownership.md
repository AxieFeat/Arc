# Desktop logging ownership

## Scope and compatibility

Base: [AxieFeat/Arc dev at cbf37e09](https://github.com/AxieFeat/Arc/commit/cbf37e09442a5db2150897af2386fe8f975fd0da).
The change is confined to desktop dependency declarations and isolated consumer verification.
The existing convention plugins still create the targets, source sets, test tasks and publications.
No Kotlin source, driver selection, native packaging, CI or repository configuration changed.

Desktop applications that relied on Arc to install a provider must now select one.
For the previous behavior add `runtimeOnly("ch.qos.logback:logback-classic:1.6.6")` in the
application's JVM dependencies. Applications already supplying an SLF4J 2 provider should keep
their existing choice. With no provider SLF4J warns once on initialization and defaults to NOP.
Code importing concrete Logback classes must declare its own compile dependency.

## Source and upstream metadata

* At the base, `arc-core/build.gradle.kts` used `desktopMain.api(libs.bundles.logging)`.
  The only use of this bundle expanded to Kotlin Logging JVM and Logback Classic.
  `arc-common` exports core and the Vulkan, OpenGL, GLES and GLFW modules export common.
  A consumer can therefore receive the provider even through a renderer API.
* Core's buffer conversion helper uses a private Kotlin logger. Downstream
  `AbstractApplication.logger` and `AbstractGlfwWindow.logger` are protected abstract
  `KLogger` properties with overrides in desktop implementations. A repository search found
  no Kotlin or Java import of a concrete Logback type or a direct SLF4J signature.
  The SLF4J API was nevertheless available to clients on the compile classpath.
* The [Kotlin Logging 8.0.6 POM](https://repo.maven.apache.org/maven2/io/github/oshai/kotlin-logging-jvm/8.0.6/kotlin-logging-jvm-8.0.6.pom)
  and its [Gradle metadata](https://repo.maven.apache.org/maven2/io/github/oshai/kotlin-logging-jvm/8.0.6/kotlin-logging-jvm-8.0.6.module)
  list only Kotlin stdlib 2.1.21 for compile and runtime.
  [Classic 1.6.6](https://repo.maven.apache.org/maven2/ch/qos/logback/logback-classic/1.6.6/logback-classic-1.6.6.pom)
  declares Logback Core and SLF4J API with Maven's default compile scope.
  Its [parent](https://repo.maven.apache.org/maven2/ch/qos/logback/logback-parent/1.6.6/logback-parent-1.6.6.pom)
  manages SLF4J at 2.0.19. Core now explicitly exports the two facade dependencies.
  The unused bundle was removed. Neither implementation nor runtimeOnly in core would
  prevent a downstream runtime from inheriting the provider.

## Runtime decisions

| Owner | Scope and evidence |
| --- | --- |
| Twelve executable demo projects | The existing entries map gates runtimeOnly inside the Java plugin callback. runDemo uses main.runtimeClasspath and the scene and controls checks reuse the launcher. Shared controls and runtime modules have no provider dependency. Terrain reaches VoxelGame and the existing logback.xml through voxel-runtime. |
| Integration application | desktopMain.runtimeOnly supplies the desktop launcher, filtered input and driver classpaths, and SDL via extendsFrom. Direct3D adds its driver to the selected runtime. The local desktop profile omits this project. |
| Isolated consumer | Both profiles run ConsumerKt. The standalone build has its own settings and no parent catalog, so it pins the same provider version independently. Keep this pin aligned when upgrading. |
| OpenGL and GLFW tests | desktopTest.runtimeOnly preserves framebuffer diagnostic logging and the GLFW test window logger. These declarations do not enter main variants. |

The shader compiler uses Shaderc and file operations without a logging contract. The voxel runtime
unit test exercises frame timing. Core tests do not require a logging backend. No blanket test
dependency was added. Android, Wasm, Apple targets and external projects are outside this migration.

The independent consumer's existing checkRuntime checks both facade artifacts on compile, rejects
any compile-time Logback artifact and requires a direct Classic runtime dependency whose only
requester is the application. This catches a library runtime leak even when Gradle deduplicates
two requests into the same JAR.

## Generated publications and resolved graphs

Gradle 9.9.4 on Temurin 25.0.5.1 generated both desktop publications in separate clean
worktrees, first at `cbf37e0` and then at `cdda32d` (the last code commit).
The following table covers logging dependencies only. The POM and module files came from
`arc-core/build/publications/desktop`. The POM runtime row describes explicit runtime scope.
A Maven runtime consumer also inherits compile dependencies.

| Metadata role | Base direct requests | Updated direct requests |
| --- | --- | --- |
| Maven compile | Kotlin Logging 8.0.6, Classic 1.6.6 | Kotlin Logging 8.0.6, SLF4J API 2.0.19 |
| Maven runtime | none | none |
| GMM desktopApiElements-published (java-api) | Kotlin Logging, Classic | Kotlin Logging, SLF4J API |
| GMM desktopRuntimeElements-published (java-runtime) | Kotlin Logging, Classic | Kotlin Logging, SLF4J API |

The base dependency reports confirmed Classic on core compile, common runtime and Vulkan
compile. OSHI 7.7.3 also requests slf4j-api 2.0.20. Common runtime selects that version
both before and after the migration. Core compile and runtime select 2.0.19. Vulkan compile
selects 2.0.19 and its runtime selects 2.0.20. No force or exclusion was needed.

The accompanying evidence includes the original metadata pairs and a Python comparison,
plus a Gradle init script that walks resolution results and fails on unresolved dependencies
or misplaced Classic/Core modules. With `-Parc.localDesktop=true`, all 114 inspected
configurations resolved. Exactly 14 contained both Logback artifacts, all at runtime
(the 12 demo entry points and two backend test configurations). No inspected compile
configuration or library main runtime contained either artifact. Core desktop test compile
and runtime were provider-free. The scan covers desktop main configurations, JVM demo
compile/runtime, and core, OpenGL and GLFW desktop tests.

The full profile resolved five additional arc-samples configurations. Desktop and desktop
test compile had both facades and no Logback. Desktop, SDL and desktop test runtimes
had Classic and Core 1.6.6, Kotlin Logging 8.0.6 and SLF4J 2.0.20. No component was unresolved.

A separate JDK probe compiled against just the two facades and Kotlin stdlib.
ServiceLoader found zero SLF4J providers without Logback and the expected NOP fallback.
With the two Logback JARs and voxel configuration it found one LogbackServiceProvider,
obtained LoggerContext and emitted an INFO message.

## Local repository and regression tests

The existing stageConsumer task wrote only to the disposable repository under build/consumer.
All 15 modules had a root and a desktop publication. Inspection of all 30 POM/GMM pairs
found no ch.qos.logback dependency. For example, arc-vulkan-desktop still requests
arc-common-desktop at Maven compile and arc-glfw-desktop at runtime. Its Gradle API
variant requests common and the runtime variant adds GLFW. Both the minimal and full
independent consumers passed checkRuntime against these publications with the usual
Gradle metadata selection. These checks resolve classpaths without opening a Vulkan window.

| Task | Passed | Skipped | Failures or errors |
| --- | ---: | ---: | ---: |
| :arc-core:desktopTest | 20 | 0 | 0 |
| :arc-glfw:desktopTest | 5 | 0 | 0 |
| :arc-opengl:desktopTest with Mesa, EGL and offscreen SDL | 71 | 6 | 0 |
| :demos:terrain:test | 7 | 0 | 0 |
| :demos:voxel-runtime:test | 3 | 0 | 0 |

The final XML reports contain 106 passes and six skips. The first OpenGL run had three
passes and 70 skips. The table counts only the rerun, which also discovered additional
cases. The remaining six allocation and memory tests require opt-in system properties.
FramebufferChecks emitted INFO records through the desktop test provider and SDL reported
OpenGL 4.5 on Mesa 25.0.7. This is software rendering. No physical GPU, interactive scene
matrix, Android, Apple or Wasm execution was attempted. Strict auditStyle reported zero
findings across 1,225 Kotlin files. Detekt passed on Temurin 21.0.13.1 for arc-core,
arc-opengl and arc-glfw. Gradle also reported existing deprecations, including
the OpenGL and GLES desktopTest source-set delegates. Their configuration was preserved.

A separate JVM consumer used only Maven POM metadata for the local Arc repository,
explicitly disabling Gradle metadata redirection. Starting from arc-vulkan-desktop
without an application provider, it resolved both classpaths without Logback.
Kotlin Logging 8.0.6 was present on both. SLF4J resolved to 2.0.19 on compile and
2.0.20 at runtime, matching the in-tree graph.

## Reproduction

Use JDK 25 for builds and JDK 21 for Detekt with JAVA_HOME_25_X64 set. In this cloud
environment Gradle needed proxy settings, a writable ANDROID_USER_HOME for Android plugin
accessor generation and a writable Gradle user home. These are environment settings.
Run from the repository root. The version below refers to the tested code commit.

```bash
./gradlew -Parc.localDesktop=true :arc-core:generatePomFileForDesktopPublication \
    :arc-core:generateMetadataFileForDesktopPublication
./gradlew -Parc.localDesktop=true :arc-core:desktopTest :arc-glfw:desktopTest \
    :arc-opengl:desktopTest :demos:terrain:test :demos:voxel-runtime:test auditStyle -Parc.style.strict=true
ARC_TEST_EGL=true EGL_PLATFORM=surfaceless LIBGL_ALWAYS_SOFTWARE=1 \
    ARC_TEST_SDL_FRAMEBUFFER=true SDL_VIDEODRIVER=offscreen \
    ./gradlew -Parc.localDesktop=true :arc-opengl:desktopTest --rerun
./gradlew -Parc.localDesktop=true -Parc.consumer=true -PpublishingVersion=cdda32d stageConsumer
./gradlew -p build/consumer/application -ParcVersion=cdda32d checkRuntime
./gradlew -p build/consumer/application -ParcVersion=cdda32d -Pfull=true checkRuntime
./gradlew -Parc.localDesktop=true :arc-core:detekt :arc-opengl:detekt :arc-glfw:detekt
```

With the evidence archive extracted beside the checkout as `../evidence`:

```bash
python3 ../evidence/metadata.py
python3 ../evidence/staged.py
./gradlew -Parc.localDesktop=true -I ../evidence/graphs.gradle loggingGraphs
./gradlew -I ../evidence/sample-graphs.gradle :arc-samples:sampleLogging
./gradlew -p ../evidence/pom-consumer -Prepository="$PWD/build/consumer/repository" verifyPom
```
