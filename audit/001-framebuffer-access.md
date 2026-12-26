# Context-owned framebuffer inspection

## Change

Base: `77d67c4dd452c029db3ce34865b2f2b3b6853496`.
Functional commit: `8d36963120b54b545a29e8b2bc01a99981526ed4`.

A renderer's stated format and the observed storage of a live attachment are
different facts. Diagnostic reads also have to preserve the caller's packing
state and the actual range of floating-point colors. The public contract belongs
in arc-core rather than in applications' graphics-driver bindings.

- `RenderContext.framebuffer` is optional, with a default unsupported result.
  The desktop OpenGL implementation requires OpenGL 4.1.
- `FramebufferAccess` inspects the bound target and provides synchronous
  top-first RGBA8, depth and RGBA16F reads, and restoring sRGB write scopes.
- `LinearReadback` carries samples and the actual color limiting policy measured
  before, during and after the same transfer. Packing restoration is checked;
  an unsuccessful read never supplies a successful receipt.
- `GlFramebufferAccess` checks ownership, binding, attachment completeness and
  format. `GlPixelPack` handles layout, read selection, client memory and
  exception-safe restoration. No raw driver token is exposed by the added
  public methods, properties or result modes.
- `ImmediateContextState` holds one inspection service per generation and
  forgets it on release. This removes repeated service construction, not a
  measured frame-time improvement.
- The opt-in desktop SDL fixture uses the installed driver; its dependency is
  test-runtime only. Existing EGL test entry points remain available.

## Qualification of the functional tree

Qualification was performed on the identical code, test and build blobs in a
local checkout on 2026-12-26 UTC, before assembling this standalone publication
history. No new build was executed at the new commit identity. The complete
non-documentation tree (all tracked Git entries except `audit/` and `docs/`)
was compared byte-for-byte, including file names, modes and blob IDs:
1,445 entries. For reproduction, hash the full output of
`git ls-tree -r --full-tree 8d369631`, excluding entries with paths beginning
with `audit/` or `docs/`, as UTF-8 lines with LF separators and a final LF.
The SHA-256 is
`f4f9dc801475c951605a7ccea436dbc3299d612e705223906912b84237aee502`.

| Concern | Check | Result and boundary |
|---|---|---|
| Physical storage and lifecycle | `SdlFramebufferAccessTest` on Windows with SDL 3.4.14, OpenGL 4.1.0 NVIDIA 621.47 and GeForce RTX 4060 Ti | Test executed, not skipped. Same service within generation, different instance after close/reopen. No device-loss injection. |
| Ownership | `FramebufferOwnershipChecks` | Wrong thread, split read/draw bindings, foreign/closed targets and retired access rejected. |
| Range and orientation | `FramebufferChecks` | RGBA8 and depth rows matched; float values above 1 and below 0 survived. Same source under explicit color limiting produced the expected clipped control. |
| Transfer restoration | `ReadbackPackFixture`, `FramebufferChecks` | Seeded all six 2D pixel packing fields, a nonzero transfer destination and disabled color selection. Fields restored on success and a deliberately rejected native transfer; no observation after failure. |
| Scoped color conversion | `FramebufferChecks` | Nested writes and exceptional exit restored the prior sRGB state. |
| Compilation and style | Production Gradle 9.9.4 desktop compilation, KSP, tests, strict style audit and module Detekt | No errors. No new baselines, disabled checks or replaced dependencies. |

The device-backed report recorded these three individual observed readbacks:

| Before | During | After | Pack restored |
|---|---|---|---|
| ENABLED | DISABLED | ENABLED | true |
| FIXED_POINT_ONLY | DISABLED | FIXED_POINT_ONLY | true |
| DISABLED | DISABLED | DISABLED | true |

For each call the top-first RGBA sample array was
`[3.0, 0.0, 1.0, 1.0, 2.0, -1.0, 0.0, 1.0]`. The result was not inferred
from the declared attachment configuration.

## Reproduction and limits

Use the repository's Gradle conventions and installed toolchains. The
qualification used Gradle 9.9.4 with at most two workers, Temurin 25.0.5.1+2 for
compilation and tests, and a Java 21 daemon for Detekt as required by the CI
configuration. On Windows, run from the project directory with JDK 25 set for
compilation and tests:

```powershell
$env:ARC_TEST_SDL_FRAMEBUFFER = "true"
.\gradlew.bat --no-daemon --max-workers=2 :arc-core:desktopTest :arc-common:desktopTest :arc-opengl:desktopTest auditStyle -Parc.style.strict=true
```

The SDL test requires a working desktop driver and creates an initially hidden
window. Stock qualification: core 20 tests (up-to-date from a preceding
successful run), common 103, OpenGL 73 discovered with 4 executed and 69
environment-dependent tests skipped. Zero failures. Strict audit inspected
1,182 Kotlin files with zero findings.

With JDK 21 running Gradle and the JDK 25 toolchain available, run
`:arc-core:detekt :arc-common:detekt :arc-opengl:detekt`. Those three tasks
passed; core and common were up-to-date. The renderer test method that originally
exceeded the name length threshold was shortened before the qualifying run.

Stock local Maven publication of the desktop and root KMP metadata for the
required desktop graph also succeeded. The public JVM descriptors of the added
interface methods and framebuffer getter were checked from actual class files.
Root metadata is not evidence that every advertised platform binary is available
or works. Other graphics drivers, EGL-only tests, hardware reset, non-desktop
platforms, independent downstream runtime use, performance budgets and remote
CI/publication remain unverified. No remote publication was performed as part
of this qualification.
