# Local qualification of listener context and voice ownership

The tested source is `6fef6ea56a3ffa15b7c56aea11fed17cfb4c357c`. The hosted source and native bridge checks succeeded in run 52242214737 (#242); the package publication job was skipped. The OpenAL desktop test task ran there, and the same exact source was independently exercised on a local Windows x64 Java 25 host.

## Local evidence

- Fresh `:arc-extensions:arc-audio:arc-audio-openal:desktopTest` completed 34 tasks with the existing `ALSOFT_DRIVERS=null` fixture. Nine actual XML suites record 22 passing cases, zero errors/failures and one explicitly opt-in allocation diagnostic skipped. The two listener-pose tests and three listener/voice ownership tests passed, including context restart and stale voice refusal.
- The first offline resolution failed because the exact OpenAL 3.4.3 payload was absent from the workspace cache. The retry used an existing quiescent read-only dependency cache, retaining the pinned version and source. Initial failure SHA-256: `7d4dcc411fbc0062c543f8e09bd128a2e402931cd12e429770fe86898ffeba93`.
- Actual test log SHA-256: `f95f58b665ec3f1a9a4f2fe4cc7dd3c200ac9b905d172d925470cc962b26e0b8`. Actual dependency observer SHA-256: `31607e7b8bc2584c43d2a16d6335fa0c9b2ea75361a356f6915f69733549520c`. Selected OpenAL JVM payload SHA-256 `4a0049c8554d6890718fee76507572f2f9f8f3f6144d25d7d2ea76bccc2d9605`; Windows native payload SHA-256 `2d48d9ab49badd70a2af9a5299f7b337f4813def20d4216f456a8b49dbe00824`.
- Independent review rehashed all nine XML documents, five actual OpenAL payloads, the initial failed log and both successful logs. The aggregate qualification receipt SHA-256 is `b3b0f11963f2b168f056b28b2a88af3018b2f6a9e90d5ac31329e9716d4405b1`. Existing `Sound` and `SoundEngine` public source bytes match the prior qualified source exactly. The standard and isolated game Maven repositories remained unchanged.

## Qualification boundary

The actual null-mixer runtime and optional spatial contracts are qualified on the tested host. This is not a hardware audio output, allocation/performance, other-OS runtime, remote publication or default Aurora activation claim. The allocation benchmark remains intentionally opt-in. This commit records evidence only; source and build configuration are unchanged.
