# Shared assets

`RuntimeAsset.from(bytes)` captures a stable byte snapshot. Callers own each `bytes` result; mutating it or the original input cannot change the asset, its UTF-8 text or its hash. Binary assets no longer decode text until it is actually requested. Hashing is cached after its first use. `FileAsset` still reflects its underlying file on each read.

`AssetStack.of(...)` returns an immutable collection of references in insertion order. `MutableAssetStack.of(...)` exposes the same read-only view, updated by `add` and `remove`. Neither view allows mutation through a cast or iterator; the contained assets themselves retain their own contracts.

For a reproducible JVM probe, run `./gradlew :arc-common:benchmarkRuntimeAssets`. It measures the median of seven warmed runs for creating 64 KiB binary assets and repeatedly hashing one asset. The byte and hash checksums must agree. On the cloud HotSpot 21 CPU, three paired fresh-JVM runs gave median creation times of 183,133 to 8,303 ns and allocation of 316,512 to 65,656 B per binary asset; repeat hashing went from 3,510 to 49 ns. This is a binary-only CPU workload with deliberately invalid UTF-8 and does not predict text-first or GPU performance.
