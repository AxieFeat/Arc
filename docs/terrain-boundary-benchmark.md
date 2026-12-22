# Terrain neighbor refresh benchmark

Terrain neighbor refresh now inspects only the relevant face or edge of each
section, checks top and bottom levels independently, and skips middle levels
once same-section occupancy is established. For a section with eight loaded
neighbors, the maximum candidate positions visited fall from 32,768 to 1,088;
the set of dirty sections is represented as a primitive bitmask and rebuilt
in ascending order. Two regression tests compared 960 direction/occupancy
cases against an exhaustive scan and explicitly checked diagonal corners.
Run `./gradlew :demos:terrain:benchmarkBoundaries` for the CPU-only fixture:
128 synthetic 4,096-cell sections, eight directions, identical mask sum 2,398.
The warmed five-round medians were 5,145,180 ns for an exhaustive index-based
scan and 102,874 ns for the restricted scan. This fixture uses occupancy
markers rather than real block models, and excludes neighbor meshing, uploads,
GPU rendering and frame rate.
