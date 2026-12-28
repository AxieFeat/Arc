# Qualify the desktop EGL FFM bridge in public CI

Tested source: `bcecedb672b06a87227be75ca553a8abd8397f3a` (`feat/panama-egl`).
Independently retrieved the job conclusions, decoded logs and artifact metadata for
[public run 248 (52246479850)](https://github.com/AxieFeat/Arc/actions/runs/52246479850).
All three executed jobs checked out the exact tested source and succeeded. The publish
job was skipped. This audit records the preceding source commit; it changes no build,
runtime, ABI or publication behavior.

## Observed verification

- [Detekt and compiled checks (161567604701)](https://github.com/AxieFeat/Arc/actions/runs/52246479850/job/161567604701):
  the source-check script's four Node tests passed (zero failures, skips or cancellations).
  The isolated JDK 21 Detekt run completed at 07:18:26 UTC (51 seconds, 39/39 tasks executed).
  The JDK 25 run completed at 07:19:38 UTC (71 seconds, 89 executed and six up-to-date);
  it compiled OpenGL/OpenGL ES desktop tests, executed the native check and strict auditStyle.
  The EGL positive/incompatible C stubs, desktopTest and separate native-access-denied
  process executed under verifyEglBridge. OpenGL/OpenGL ES tests were compiled, not run.
- [Windows native builds (161568702415)](https://github.com/AxieFeat/Arc/actions/runs/52246479850/job/161568702415):
  JDK 25 x64 and UCRT64 built both existing Direct3D bridge DLLs; 12/12 tasks executed,
  BUILD SUCCESSFUL at 07:22:01 UTC (63 seconds). Both DLL artifacts were uploaded.
  This was a build and artifact check, not a Windows EGL or Direct3D graphical smoke.
- [macOS EGL native (161568702800)](https://github.com/AxieFeat/Arc/actions/runs/52246479850/job/161568702800):
  actual macOS 15 arm64 runner and Temurin JDK 25.0.5 arm64. The ABI detection step
  enabled the native lane. The isolated local Maven command selected
  `1.0-layout-SNAPSHOT` and required packaged native bytes. Actual task output
  includes :arc-native:compileMacEglBridge, :arc-egl:stageMacEglBridge,
  :arc-egl:verifyPackagedEglBridge, both EGL C stubs, desktopTest,
  verifyEglNativeAccessDenied, verifyEglBridge and both local publications.
  All 66 tasks executed, BUILD SUCCESSFUL at 07:23:06 UTC (193 seconds).
  The positive tests exercise ABI word round trips, incompatible library rejection,
  binding lifecycle, platform/word checks, and the packaged dylib's null/off-main-thread
  guards. The strict permission-denial process is independently required by the gate.
  The log confirms task completion, not a separately retrieved JUnit case count.

The actual macOS shell step retained `set -euo pipefail` and succeeded after the
Gradle run. Its mandatory input-first lipo command checked arm64 and x86_64.
For each architecture, nm and grep required the exact exported
`_arc_egl_get_native_layer_v1` symbol. The script required the physical
`arc.engine:arc-egl-desktop:1.0-layout-SNAPSHOT` JAR, extracted
`macos-universal/libArcEGLBridge.dylib` and compared it byte-for-byte with the
built library. A failure in any command would have failed that step; no such failure
occurred, and the subsequent required artifact upload completed. This closes the
specific command-order failure recorded in [audit 005](005-panama-egl-lipo-cli-order.md).

The artifact API independently returned the same three upload IDs, sizes and digests
as the job logs, each tied to this run and the exact tested head:

| Artifact | ID | Archive bytes | Reported SHA-256 |
| --- | --- | ---: | --- |
| arc-egl-macos-universal | 18029508184 | 3227 | `429da5026fefe52ab871641c8ccb2ac60c5aeed41d84760803ce31d492691bb7` |
| arc-d3d11-windows-x64 | 18029204098 | 647296 | `09c5459e152b64f38072662945e33121b37763d87aff8699c521ce803cc7f5cc` |
| arc-d3d12-windows-x64 | 18029204102 | 672062 | `d3049d425500750acf2205f49faafbdae69badadb74c4be43f8c191ea76d12b2` |

These are GitHub artifact archive digests, not independently rehashed raw native
binaries. No artifact download or reproduction of the hosted binary was performed
for this audit.

## Qualification boundary

The evidence qualifies the versioned EGL FFM bridge's hosted source checks,
native ABI compilation, arm64 host tests, universal macOS packaging, local Maven
JAR payload equality and artifact delivery. The x86_64 slice was inspected but
not run on an Intel host. The separately defined macEglBridgeSmoke task did not
run: real Cocoa GLFW-window layer installation, a real ANGLE/EGL rendering
session, a macOS application consuming the isolated Maven artifact and a graphical
result remain independent future qualification. No full graphics-driver migration,
native GPU benchmark, real Windows/Linux EGL window, remote Maven release or
completed application smoke is implied. The existing Gradle native-platform
restricted System.load warnings occurred during JDK 25 Gradle startup, not in
the successful explicit EGL permission-denial process.

Publish job 161570461255 was skipped; the workflow's manual remote publication
and full release staging were not invoked. No local Gradle/JVM/native execution,
remote publication or push was performed in this audit-only change.
