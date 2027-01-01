# Cover shared Arc inputs in D3D12 CI triggers

The D3D12 no-GPU workflow directly runs :arc-d3d-common:desktopTest and :arc-d3d12:desktopTest. The D3D12 desktop source set exposes arc-d3d-common, which exposes arc-common, and arc-common exposes arc-core. The D3D12 desktop tests also consume arc-glfw, whose common source set exposes arc-common. Both shared modules can therefore change the inputs to the D3D12 qualification.

The previous push and pull-request path filters omitted arc-common/** and arc-core/**. The frame-failure integration at f33cc274615362e231bd4887b34d9e62e242952f changed ArcSession in arc-common, and its automatic push workflow list showed the general and D3D11 checks but no dedicated D3D12 run. The previously successful D3D12 workflow at 75d390b83b5628a13ac410581ac6dd400d6acd99 cannot establish a test result for the new shared source.

Add both shared module paths to both trigger lists. Also add gradlew.bat, which the D3D12 workflow invokes directly for its style and qualification commands; the sibling D3D11 workflow already watches this exact Windows wrapper in both trigger lists. The change leaves the existing branch filters, job commands, no-GPU fixtures, DLL provenance checks, permissions, toolchain, and publication behavior unchanged.

This is a trigger-only correction, not a new successful D3D12 test or a hardware qualification claim. The ordinary automatic push checks must run on the resulting exact source before promotion. No manual workflow or release is requested.
