# D3D12 Panama development integration

The exact tested merge `0bc2b3f613f7dcc86df3c2da0598f437ed989e13` combines the verified audio/EGL/D3D11 development parent `c7f74dbeefedc7cdf19f3730546528696336c3f8` and the D3D12 qualification parent `43cbe41475bee9e827760f78c4878142147a9391`. The ordinary merge has no conflicts. Relative to the development parent, the 19 changed paths are exclusively D3D12 source, tests, documentation and dedicated verification; shared D3D, EGL, D3D11 and audio sources are unchanged.

The exact merge passed all three hosted runs:

- [52254691658](https://github.com/AxieFeat/Arc/actions/runs/52254691658), job `161593907669`: Windows D3D11 C++ and JVM no-GPU tests, including precise JUnit diagnostics.
- [52254691676](https://github.com/AxieFeat/Arc/actions/runs/52254691676), job `161593907805`: D3D12 source style, JDK 25 actual native DLL and no-GPU test execution with required actual unskipped tests and matching loaded DLL bytes.
- [52254691638](https://github.com/AxieFeat/Arc/actions/runs/52254691638): Detekt `161593907359`, Windows native `161596043017` and macOS universal EGL `161596043054` succeeded; publish skipped.

The D3D12 bridge migrates the ray-feature query only. Hardware activation and performance are unqualified, and 22 other JNI operations remain. D3D11 retains the existing opt-in FFM path; no default selection has changed. This does not overwrite the ordinary local Maven snapshots or publish artifacts.
