# Arc local publication audit

Source review of Arc `77d67c4dd452c029db3ce34865b2f2b3b6853496`. See the [Russian guide](local-maven_ru.md) for the exact command.

## Desktop dependency closure

| Consumer | Direct Arc dependencies | Additional Arc dependencies |
| --- | --- | --- |
| Pixzel `e04619ff6471de650485e0939f336fc790cbf02e` | `pixzel-arc` compiles against arc-core, arc-input-core and arc-font-core. Tests use arc-font-native. The demo uses arc-opengl, arc-glfw, arc-vulkan, arc-input-common and arc-font-native. | arc-common, arc-annotations |
| Aurora `6573e9febeef0aadb3e11ba6a4de0b9c1ab6d7d7` | Local desktop and verification clients use arc-opengl, arc-sdl and arc-font-native. | arc-common, arc-core, arc-annotations, arc-font-core, arc-egl-common, arc-glfw |

The union has 12 modules. OpenGL and Vulkan each declare GLFW at desktop runtime. SDL uses EGL common internally.
The backends expose common, which exposes core and then annotations. Native fonts expose font core.
Input common exposes input core. Both core extensions expose Arc core.
The annotation processor is a build dependency. Extension containers, demos and verification apps have no role in this closure.

Model core/simple and audio core/OpenAL are optional public libraries. Model simple uses renderer common only in desktop tests.
The input adapters and simple font provider are also optional. Neither consumer declares them.

## Expected metadata

Use the unsuffixed `arc.engine` coordinates with Gradle metadata enabled. For each of the 12 expect a KMP root and a
`-desktop` JVM publication. Only arc-annotations, arc-core, arc-common, arc-input-core and arc-input-common
opt into `wasmBrowser()` here. Check their `-wasm-js` targets too. The full desktop stack has no Wasm variant.
Module-level publication includes other configured targets supported on the host. Android targets use SDK 36.
QA should inspect POM and module files, follow target links, verify JAR/KLIB files and check all Arc dependency versions
against `1.0-layout-SNAPSHOT`. Resolve from a clean Maven Local directory to detect stale artifacts.
The version is stable across commits and intentionally mutable. No binary reproducibility claim is made.

## Known integration blockers

- Pixzel pins `9507184-optimization` and its settings omit Maven Local. Consumer settings and catalog changes are required.
- Aurora forces `404f1532-local` in `gradle/private-arc-desktop.settings.gradle.kts`, with exclusive resolution and
  an inventory verified by hash. Its boundary checks also reference the inventory. Adding a repository alone cannot redirect it.
  The pinned producer supplies `arc.graphics.LinearReadback` and `FramebufferAccess`, absent from this Arc baseline.
  Aurora's HdrLinearReceipt uses LinearReadback and HdrCleanupFixture uses FramebufferAccess.
  A compatible producer or consumer change and a reviewed boundary update are required.
- No Gradle configuration, compilation or publication was run in this source-only review. These consumer issues do not establish
  a producer failure. QA owns the first actual local publish. Avoid a build-wide selector that also builds unrelated D3D bridges.

## Publication controls

Only the layout version of Arc libraries is eligible for Maven Local lookup. External repositories remain available.
The explicit publishingVersion property already wins over environment and Git fallbacks. No sibling checkout is included.
The root wrapper matches Explode `6b055dac98e544d1811a86938369a5cc5b30868a` with the Gradle 9.9.4 binary distribution checksum.
The separate arc-native wrapper is unused by the root command.

Pushes retain verification. Only manual dispatch with an existing tag and containing branch can enter the publish job.
Only its final step sets `-PpublishRemote=true`. The current convention registers neither remote destination by default.
The job uses `packages: write`, the built-in `GITHUB_TOKEN`, `REPOSILITE_USERNAME` and `REPOSILITE_TOKEN`.
Historical tags execute their own Gradle conventions. Review the selected tag before dispatch.
