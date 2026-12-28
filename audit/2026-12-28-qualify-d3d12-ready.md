# Qualify the D3D12 opt-in readiness bridge

## Scope

Exact source `21ce9bbc97368ba699b250ab1cc4fab5e711aa6e`, an ordinary merge of previously qualified D3D11 dev `65e4643560936d5c856f3266cdc4765df63a00ad` and D3D12 readiness `9eaa2c50eb3e69fe8e0cedf235c2c840ba45a8ed`. JNI readiness remains the default. The separate opt-in property selects `arc_d3d12_ready_v1`; the shared readiness implementation detects the removed-device fence sentinel as an error instead of falsely reporting readiness. The real driver probe exercises the default and opt-in initialization in isolated JVMs without changing parent process properties. The prior ray-feature FFM export remains intact.

## Observed actual CI

- [D3D12 no-GPU run 52282471183](https://github.com/AxieFeat/Arc/actions/runs/52282471183), job 161685887726: success. The official qualification ZIP was transferred to the local workspace; its actual receipt, five compiler/JDK/DLL description files and all 14 required named cases were independently hash-checked. All ten actual JUnit suites contain 29/29 passing cases, no failures, errors or skips. The exact combined DLL has 22 JNI and two FFM exports, including ready and ray features. Both native fixture identities appear in the receipt, and the exercised resource hash equals the compiled DLL hash.
- [D3D11 no-GPU run 52282471167](https://github.com/AxieFeat/Arc/actions/runs/52282471167), job 161685887586: success. Both official ZIP hashes and all four actual JUnit XML hashes independently match the exact receipt; all 14 named cases pass. The six native fixture and 34 export identities remain present. The prior D3D11 product source is unchanged in the merge.
- [Verification run 52282471184](https://github.com/AxieFeat/Arc/actions/runs/52282471184): Detekt job 161685887421, Windows native 161688266022 and macOS EGL 161688266102 all succeeded. External package publication job 161690320819 was skipped.

| Physical evidence | SHA-256 |
| --- | --- |
| D3D12 ZIP artifact 18045377166 | `83153e175c36ef2b78ac1d9bab2646b6e307527c551304b2f31d75c371c8ece9` |
| D3D12 raw qualification JSON | `0d5e054aa69bc64a4ac3bfe13714660a1406e6c7c96f0d72cb59be54b189df24` |
| D3D12 compiled/loaded DLL | `2d31ea82be9bb71486d52be7c1a4525f7739db022665fccaeae0170a5dba3cc3` |
| D3D11 ZIP artifact 18043848411 | `7c9d292c606b37e66b2579ce93ce5d892da38a1d86a9df2c33e3dac7ce4ba403` |
| D3D11 diagnostics ZIP artifact 18044418888 | `9d1a09b0e346b6b3c57b0fc1c216fe529fae06da274ff657776866baf7f16e17` |
| D3D11 combined raw no-GPU JSON | `10a3be70477906d33a57d80e6d98f0940b4efd5d4459ceb191e66646bdd3b4c5` |
| D3D11 combined compiled/loaded DLL | `5ea041e32fc196009ef60f493c9e87a89eb116e1a9cd8f1c535497d85e280bb4` |

Both receipts explicitly state hardware qualification was not performed. No GPU execution, hardware device loss reproduction, DXR performance, or default migration is claimed. This audit-only child changes no production code, test, build configuration or workflow.
