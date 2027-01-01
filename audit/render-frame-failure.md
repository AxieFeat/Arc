# Preserving a draw failure across frame presentation

Reviewed AxieFeat/Arc at `cbf37e09442a5db2150897af2386fe8f975fd0da` on `dev`.

## Finding

A failing draw could lose its entire exception chain at the boundary between a render callback and the surface host. In `ArcSession.tick`, the original `finally` called `host.endFrame()`. When both operations threw, the presentation exception replaced the draw exception. This also hid any restoration failure already attached by a scoped pass.

The regression uses two distinct exceptions of the same type. Before the fix, the caller received the presentation exception. Afterward, the caller receives the original draw object with the presentation object as its sole suppressed exception on JVM. The host ends one frame, the session counts zero completed frames and the scheduler cancels once.

## Execution and ownership

1. `ArcSession` serializes delivery and skips unavailable drawables. A failed `beginFrame` requires no matching end. After acquisition, the session checks drawability again because the host may dispatch events. Device changes reset timing and trigger the reload callback before drawing. The mutable `arc.graphics.RenderFrame` is borrowed for the callback.
2. In `renderPassExtras.kt`, `renderTo` opens `scopedPass`, binds the borrowed target, sets a full-size viewport and runs the block. The inline `use` covers binding, viewport setup, drawing and nonlocal returns. Failed acquisition creates no close obligation. A successful scope restores in LIFO order on the render thread. A null unit set preserves all units. Explicit sets must cover every modified unit.
3. The creator manages the context-bound `RenderTarget` on its render thread. Attachment views expire on resize or cleanup. Neither an active target nor one referenced by an open snapshot may be resized or destroyed. Restoration does not undo texture writes. The DSL neither clears nor presents.
4. `RenderGraph.execute` prepares enabled features, then executes live passes in dependency order. Imported buffers and storage images skip target binding. The graph borrows imports and owns transient slots. `GraphPlan` only recycles a compatible slot after the last reader's pass and rolls back acquired slots on allocation failure.
5. The host presents after callback scopes unwind. The session owns the subscription and pending loads. The application retains the host and scene resources.

## Change and limits

A private `AutoCloseable` delegates each close to `host.endFrame()`. It is created once per session and reused under the existing serialization guard. Kotlin `use` starts only after successful acquisition. Early returns still end the frame, a lone end failure still propagates, and the success counter remains after the scope. The outer session shutdown path is unchanged. A separate failure during subscription cancellation is outside this regression.

The CPU test injects failures at the callback and host boundaries. It does not simulate driver restoration. No backend, public signature, dependency or Gradle convention changed.

## Verification

The test-only commit `03bacca9` reproduced one failure in 11 tests. With `4d69e0ab`, all 11 passed. The focused run compiled the six real production files and three test files for `ArcSessionTest` and `SessionRecoveryTest` with Kotlin/JVM 2.4.21, JDK 25 and coroutines 1.11.0, then ran JUnit Platform 1.13.4. The evidence includes the direct compiler command and both logs.

ArcStyle in strict mode reported zero findings across 1,225 tracked Kotlin files. Detekt 1.23.8 passed on the three changed Kotlin files using the shared configuration and defaults. These direct checks cover the frame logic and source style. GPU behavior and other KMP targets were not tested.

Four additional standalone checks passed for failed acquisition, early return after acquisition, a lone presentation failure and nested cleanup failures. The nested check used Kotlin `use` inside the callback and verified suppression order by identity. The public JVM member listing of `ArcSession` was identical before and after the change. The bytecode places the adapter field assignment in the constructor.
