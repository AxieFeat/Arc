# Correct the reported Direct3D library cache test style findings

Hosted Arc workflow run 243, job 161557238719, on exact candidate
`3adfb0df8e24bc18c1aadeeccf3854b289c785a6` failed at `:arc-d3d-common:detekt`.
The actual findings in D3dLibraryCacheTest were duplicated driver literals, three function names longer than the
configured 30-character maximum, and inline timeout literals.

This isolated correction names D3D11/D3D12 and the five-second timeout once and shortens the affected test names
to retriesFailedLoad, concurrentLoadIsDeduplicated and retriesAfterRecursiveLoad. The original assertions,
driver identifiers, retry count, synchronization barriers, timeout duration and four test cases remain identical.
No production source, lint switches, suppressions, Gradle tasks, native settings or publication path changes.

Source review confirms every test name is at most 30 characters and all timeout references share the same constant;
git diff --check passed. No Gradle/JVM/native build or Git push was performed in this source-only lane.
The independent hosted Detekt rerun still determines whether the style gate actually passes.
