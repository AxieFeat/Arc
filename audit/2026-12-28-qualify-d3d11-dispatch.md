# Qualify the D3D11 Panama dispatch bridge

## Scope and disposition

The exact tested source is `cf6012ba5fb5dd1e460e88b91e334fe63f922925`. JNI remains the default; the explicit D3D11 Panama profile routes compute dispatch via the versioned status C ABI. This qualification concerns Windows x64 native ABI and JVM fixtures without a GPU. It does not qualify hardware rendering or compute performance.

## Observed qualification

- Initial source `2b7a64b0d1629cf00b48f362aa78e97f5e62c59e`: Windows ABI/JVM run 52277692511 passed. The source verification run 52277692419 failed on the actual Detekt `TooManyFunctions` limit in `PanamaBridgeTest`; no suppression or Detekt configuration change was made.
- The tested child splits the two dispatch test methods into `PanamaDispatchTest`, preserves all required identities, updates strict receipt/diagnostics and changes no production code relative to the first result.
- [Windows x64 no-GPU run 52279800947](https://github.com/AxieFeat/Arc/actions/runs/52279800947), job 161676994267: success. Gradle reported BUILD SUCCESSFUL, then the independent strict receipt verifier accepted the exact source SHA. Its twelve synthetic rejection/acceptance controls also passed.
- [Verification workflow 52279800949](https://github.com/AxieFeat/Arc/actions/runs/52279800949): source/Detekt job 161676994217, Windows native job 161679973370 and macOS EGL job 161679973456 all succeeded. The external package publication job 161681910681 was skipped, as intended for an ordinary branch push.

## Independently inspected artifacts

Both actual public CI ZIPs were transferred to the local workspace and SHA-256 verified before parsing. The raw XML bytes were compared to the exact receipt hashes. Four distinct suites contain the actual 14 named cases (4 + 1 + 7 + 2), with zero failures, errors and skips. The receipt contains six compiled native test executable identities and the 34 actual direct DLL exports (19 JNI and 15 Panama), including both dispatch entrypoints. The DLL SHA is identical to the classloader resource reported by the real Panama test.

| Artifact | SHA-256 |
| --- | --- |
| No-GPU ZIP, ID 18043088882 | `143de2b3fe3666b0592c20cf4121f59156606f8dff15d53cd181528044a85eb0` |
| Raw receipt JSON | `2e8e0141968c5b2488a763d29e2bf25eda73cbe77ee4887bb3104a9607192f7b` |
| JUnit diagnostic ZIP, ID 18044800251 | `11167238c8e8269bcd69518f62615618e638f8b66a88d82dc61fa13c7b2ca128` |
| Native DLL / exercised loader resource | `bf5daf89eb95b7034b59b160f305926b206e90830f067a81664c54e44f3c4973` |

The native bridge remains opt-in. The actual receipt explicitly states `hardwareQualified: false`. This audit-only child does not alter source, configuration or test assertions.
