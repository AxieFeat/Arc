@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

import arc.graphics.BrowserRenderer
import arc.graphics.CanvasCommands
import arc.graphics.CanvasProgram
import kotlinx.coroutines.await
import kotlinx.coroutines.test.runTest
import kotlin.js.Promise
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

internal class CanvasOwnerTest {

    @Test
    fun closesAndDropsNativeCommands() = runTest {
        for (failing in listOf(false, true)) {
            val lease = commandLease(failing)
            val program = CanvasProgram(FloatArray(4), intArrayOf(-1), lease, "vertex", "fragment")
            val renderer = BrowserRenderer("test", lease.take(), program)
            renderer.begin()
            if (failing) assertFails { renderer.close() } else renderer.close()
            renderer.close()
            assertFails { renderer.begin() }
            assertFails { renderer.end() }
            assertFails { renderer.triangles(0, 1, 1, FloatArray(4)) }
            lease.awaitRelease().await()
            assertEquals(1, lease.closed)
            assertEquals(1, lease.calls)
            assertEquals("test", renderer.driver) // The Kotlin facade itself is still alive.
        }
    }
}

private external interface CommandLease : JsAny {

    val calls: Int

    val closed: Int

    fun take(): CanvasCommands

    fun awaitRelease(): Promise<JsAny>
}

@Suppress("UnusedParameter") // JavaScript injects a native cleanup failure.
private fun commandLease(failing: Boolean): CommandLease = js("""{
    let calls = 0, closed = 0;
    let commands = {
        begin() { ++calls; }, draw() { ++calls; }, end() { ++calls; },
        close() { ++closed; if (failing) throw Error('Cleanup failure'); }
    };
    const reference = new WeakRef(commands);
    return {
        get calls() { return calls; }, get closed() { return closed; },
        take() { const native = commands; commands = null; return native; },
        async awaitRelease() {
            for (let i=0; i<8; ++i) {
                await new Promise(resolve => setTimeout(resolve, 16));
                gc();
                if (reference.deref() === undefined) return true;
            }
            throw Error('Closed facade retained its native commands');
        }
    };
}""")
