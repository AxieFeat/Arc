# Verify named and direct PE exports in the actual UCRT64 objdump format

Public Windows D3D12 no-GPU run 52249954859, job 161578667065, at exact
6fca319551960c00ec23ea98306cfc155c0b5669 completed the Detekt gate (12 executed tasks) and the
JDK25 DLL, C++ fixture and JVM verification build (64 executed tasks). Its receipt verifier reached
line 98 after the required test XML, loaded resource SHA-256, compiled native fixture and PE architecture
checks, then incorrectly rejected the export names. The verified exact public artifact ID 18032011129,
80233 bytes, SHA-256 79619b0567aaa649ab073f87d66c56baa785d887e223176166681db9300fba84,
contains the original actual objdump output and JUnit XML. The export dump SHA-256 is
5659554be88faf05a7e8769563ff0018952d6f03de84f649e2bee14aee923583.
The independent actual export table shows 23 named direct RVAs, exactly the 22 retained JNI symbols
and arc_d3d12_ray_features_v1, without Java_arc_d3d12_Native_rayFeatures. The actual row format is
`[ 22] +base[ 23] 0016 arc_d3d12_ray_features_v1` under the exact Ordinal/Name Pointer table;
the previous regex only accepted a row containing an index and a bare name. No native ABI change is needed.

Parse the actual bounded export address and name-pointer tables, with unique headers, count equality,
ordinal indices, adjusted ordinal bases, unique hints and case-sensitive names. Require nonzero direct
Export RVA entries rather than forwarded/unnamed entries. Only the exact table bodies count as actual
exports; arbitrary symbols elsewhere in the dump cannot satisfy the gate. Retain all original required
JNI symbols, the exact versioned FFM symbol and obsolete JNI exclusion, and refuse extra named exports.
There is no modification to any native/Kotlin source, compiler/export flags, test framework,
resource equality check, workflow, publication or hardware policy.

Direct execution of the repaired parser on the SHA-256 verified actual public export dump returned 23
named direct exports, 22 retained JNI, new FFM present, old JNI absent. Actual required XML inspected
independently: D3dLibraryCacheTest four, BridgeLifecycleTest one, RayFeatureBindingTest three;
all eight desktop tests executed, none skipped, failed or errored. The actual bridge test reported the
loaded resource SHA-256 0c99c54eebccf0a8f1996f827857b09399c3d58952647c6246d61f76c68bc591.
The previous workflow receipt remained rejected; this is independent inspection of its existing artifact,
not retroactively changing its status. Actual-format synthetic acceptance: 1 positive and 21 rejection
controls passed, including bad adjusted ordinal, duplicate ordinal/name/hint, inconsistent row counts,
null/forwarded RVA, duplicated table and forged export outside the actual table. No local JVM/Gradle,
native compilation, GPU test, push or publication invoked. The exact successor needs a fresh actual
hosted no-GPU qualification; real hardware remains untested.
