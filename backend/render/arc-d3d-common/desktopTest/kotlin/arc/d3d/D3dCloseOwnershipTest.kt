package arc.d3d

import arc.Application
import arc.ArcRuntime
import arc.d3d.D3dCloseFixture.Companion.FAILED_OPEN
import arc.d3d.D3dCloseFixture.Companion.FAILED_WINDOW
import arc.d3d.D3dCloseFixture.Companion.FEATURE
import arc.window.Window
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * No device or window mutation is permitted from a rejected owner.
 * The actual application lifetime and runtime owners are exercised with fake native collaborators.
 */
internal class D3dCloseOwnershipTest {

    @Test
    fun rejectsForeignCloseAndRetries() {
        val fixture = D3dCloseFixture()
        val application = fixture.open()
        val window = application.window
        val context = application.renderContext
        val before = fixture.snapshot()
        try {
            raceForeignCloses(application, window, fixture.driver)
            assertEquals(before, fixture.snapshot())
            assertSame(window, application.window)
            assertSame(context, application.renderContext)
            assertEquals(setOf(FEATURE), ArcRuntime.enabledFeatures)
            assertFailsWith<IllegalStateException> { ArcRuntime.configure {} }
        } finally {
            application.close()
        }

        window.close()
        application.close()
        assertEquals(before + listOf(BRIDGE_CLOSE, WINDOW_CLOSE), fixture.snapshot())
        assertEquals(1, fixture.deviceReleases)
        assertEquals(emptySet<String>(), ArcRuntime.enabledFeatures)

        val retry = FutureTask {
            fixture.failNextWindow = true
            val failure = assertFailsWith<IllegalStateException> { application.init() }
            assertEquals(FAILED_WINDOW, failure.message)
            assertEquals(1, fixture.deviceReleases)
            assertEquals(2, fixture.snapshot().count { it == WINDOW_CLOSE })

            application.init()
            application.close()
        }
        Thread.ofPlatform().start(retry)
        retry.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        assertEquals(2, fixture.deviceReleases)
        assertEquals(3, fixture.snapshot().count { it == WINDOW_CLOSE })
    }

    @Test
    fun preservesOwnerAfterFailedOpen() {
        val fixture = D3dCloseFixture()
        val application = fixture.open()
        val window = application.window
        try {
            fixture.failNextOpen = true
            val context = application.renderContext as Direct3DContext
            val failure = assertFailsWith<IllegalStateException> { context.recreateDevice() }
            assertEquals(FAILED_OPEN, failure.message)
            assertEquals(1, fixture.deviceReleases)
            assertFailsWith<IllegalStateException> { application.renderContext }

            val before = fixture.snapshot()
            raceForeignCloses(application, window, fixture.driver)
            assertEquals(before, fixture.snapshot())
            assertSame(window, application.window)
            assertEquals(setOf(FEATURE), ArcRuntime.enabledFeatures)
            assertFailsWith<IllegalStateException> { ArcRuntime.configure {} }
        } finally {
            application.close()
        }

        assertEquals(1, fixture.deviceReleases)
        assertEquals(1, fixture.snapshot().count { it == WINDOW_CLOSE })

        application.init()
        application.close()
        assertEquals(2, fixture.deviceReleases)
        assertEquals(2, fixture.snapshot().count { it == WINDOW_CLOSE })
    }

    private fun raceForeignCloses(application: Application, window: Window, driver: D3dApplication) {
        val ready = CountDownLatch(2)
        val start = CountDownLatch(1)
        val platform = FutureTask {
            ready.countDown()
            assertTrue(start.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
            requireRefused(application::close)
            requireRefused(driver::close)
        }
        val virtual = FutureTask {
            ready.countDown()
            assertTrue(start.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
            requireRefused(window::close)
            requireRefused(driver::close)
        }
        Thread.ofPlatform().start(platform)
        Thread.ofVirtual().start(virtual)
        try {
            assertTrue(ready.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
        } finally {
            start.countDown()
        }
        platform.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        virtual.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)
    }

    private fun requireRefused(action: () -> Unit) {
        val failure = assertFailsWith<IllegalStateException>(block = action)
        assertTrue(OWNER in failure.message.orEmpty())
    }

    private companion object {

        const val OWNER = "owning platform render thread"
        const val WINDOW_CLOSE = "window.close"
        const val BRIDGE_CLOSE = "bridge.close"
        const val TIMEOUT_SECONDS = 5L
    }
}
