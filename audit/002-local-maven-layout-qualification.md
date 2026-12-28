# Host-local Maven layout qualification

## Source and decision

Qualified source: `5c73abadaff628fadf57649931d63ef58e2b8b31`.

The selected layout provides the actual Arc API to Pixzel and Aurora through
ordinary Maven coordinates, with no cross-project composite build or dependency
on a machine-specific Android or iOS toolchain. This qualification checks the
publication closure, not just the source declaration. The normal full target
graph remains separate. The existing [framebuffer access qualification](001-framebuffer-access.md)
continues to describe its own functional source and device-backed scope.

The evidence was produced on 2026-12-28 UTC using JDK 25 on the Windows host, with
one Gradle worker and limited heap/metaspace. This audit is an independent
read-only inspection of those results and the physical artifacts; no new
Gradle or native test was launched for the audit commit.

## Executed checks

| Check | Observed result |
|---|---|
| Project and task discovery | Successful; no named remote publication task was registered for the local profile. |
| `:arc-core:desktopTest` | 20 tests, zero failures, errors or skips. |
| `:arc-common:desktopTest` | 103 tests, zero failures, errors or skips. |
| `:arc-opengl:compileTestKotlinDesktop` | Successful compilation, not a new native framebuffer execution. |
| Selected local publication, first offline attempt | Failed at common metadata resolution because `kotlinx-serialization-core:1.6.2` lacked its metadata JAR in the cache. Partial local output was recorded. |
| Same local publication, approved dependency-resolution retry | Successful with online dependency resolution and explicit `-PpublishRemote=false`; 12 module-level local tasks produced 29 individual Maven publications. No remote publication task ran. |

The independent review re-read 36 original XML test suites and aggregated all
123 test results, rather than counting a successful Gradle exit alone. It
compared lengths and SHA-256 digests of 91 recorded evidence files. The final
receipt itself is hashed separately, not against its pre-write placeholder.

## Physical artifacts and variants

All 29 publications have group `arc.engine` and version
`1.0-layout-SNAPSHOT`. The table lists every root; each also has the
`-desktop` JVM artifact, and only the five indicated roots have the
`-wasm-js` artifact.

| Root artifact | Additional Wasm target |
|---|---|
| `arc-annotations` | Yes |
| `arc-common` | Yes |
| `arc-core` | Yes |
| `arc-egl-common` | No |
| `arc-font-core` | No |
| `arc-font-native` | No |
| `arc-glfw` | No |
| `arc-input-common` | Yes |
| `arc-input-core` | Yes |
| `arc-opengl` | No |
| `arc-sdl` | No |
| `arc-vulkan` | No |

The independent review rehashed all 186 physical files (29 module descriptors,
29 POMs, 53 JARs, five KLIBs, 58 XML and 12 JSON files), with no mismatch.
It verified the coordinates of every POM, the metadata component ownership,
the reverse links of all 17 platform artifacts, all 51 variant redirect
entries and all 75 referenced payload entries against their local targets,
sizes and SHA-256 values. Forty-four previously staged artifacts were also
rehash-checked with no changes.

The supplementary platform-closure verifier examined the actual metadata
for all 29 publications. It confirmed API/runtime variant ownership, the
exact internal platform suffixes and version, consistent POM relationships,
and the intended LWJGL 3.4.3 native classifier sets on JVM runtime variants.
The five Wasm targets had no JVM-only dependencies detectable by that gate.
This is a metadata and payload-closure result; it is not evidence that a
Wasm application or every native runtime platform has executed.

## Evidence identifiers

The following names and SHA-256 values identify the retained local evidence.
No raw machine paths, credentials or command environment are copied into
this audit.

| Evidence | SHA-256 |
|---|---|
| `qualification.json` | `06dd5c9e440d0367ebade820516beac8ee7a694ec2aab286a2806e634943f68a` |
| `platform-variant-closure.json` | `9aa8054fdc3f67ea3187304a58b17a8912e19d39f3911aba34f70c365bbcc11e` |
| `03-desktop-qualification.log` | `032fd87ce42cd0a55aa266a9077ab4ae738e89699f35ec70a61d45d95d558d63` |
| `04-maven-local.log` | `f590707464706c9a87f692de547c9e30bfc6b6af8d05bc077db16f7852ae0bd3` |
| `04-maven-local-network-retry.log` | `cf076f80dda4dd5de2e05881ccf24dbff7d5580ca2570146b3e2cc188ab233b4` |
| `source-controls-retry.log` | `e30e878d87a9ed8a0aa531f411690df09033a9a91823fd9a822cf9c07a40ae0b` |

## Limitations and follow-up

The existing Node source-control harness first passed eight of 13 tests
and its Windows retry passed 11 of 13. The remaining two failures are
unchanged POSIX delay mock assertions: they expected a recorded `15`
delay, but observed an empty delay record. The retry counts and final
statuses were correct (three and two attempts respectively, successful
exit). The expected delay recording was not verified on this host. These
failures remain visible; do not describe the whole source harness or the
Linux workflow as passing without a genuine matching run.

No new GPU, audio, D3D, Android, iOS, consumer runtime or JDK 21 Detekt run
is claimed. Gradle emitted deprecation warnings, and the desktop test logs
reported native-access and Unsafe deprecation warnings; this audit neither
fixes nor waives them. No global Maven repository or external publication
was used. The mutable SNAPSHOT coordinate is qualified only for the
recorded exact source and artifact hashes; a later local publication must
be independently rechecked before it is treated as equivalent.

Pixzel and Aurora still need their own published-artifact consumer tests
against these coordinates. Their success is not implied by the producer
test and metadata results. No code, configuration, or test changed in this
audit-only commit.
