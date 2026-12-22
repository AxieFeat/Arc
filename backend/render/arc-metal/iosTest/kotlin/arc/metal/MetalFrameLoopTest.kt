package arc.metal

import arc.FrameScheduler
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

internal class MetalFrameLoopTest {

    private class Driver {

        val encoded = mutableListOf<String>()
        val submitted = mutableListOf<String>()
        val pauses = mutableListOf<Boolean>()
        var passRequests = 0
        var drawableRequests = 0
        var callbackTime = 0L
        var errorOnOpen = false
        var errorOnEnd = false
        var errorOnSubmit = false

        val loop = MetalFrameLoop<String, String, String, String>(
            setPaused = pauses::add,
            createBuffer = { "commands" },
            createEncoder = { commands, pass ->
                check(!errorOnOpen) { "create encoder" }
                "$commands:$pass"
            },
            endEncoding = { encoder ->
                encoded.add(encoder)
                check(!errorOnEnd) { "end encoding" }
            },
            submit = { commands, target ->
                check(!errorOnSubmit) { "submit" }
                submitted.add("$commands:$target")
            }
        )

        fun tick(pass: String? = "pass", target: String? = "target") {
            loop.deliver(
                acquirePass = {
                    passRequests++
                    pass
                },
                acquireDrawable = {
                    drawableRequests++
                    target
                },
                timeNanos = { ++callbackTime }
            )
        }
    }

    @Test
    fun frameAcquiresOnceAndCannotReenterOrPresentTwice() {
        val driver = Driver()
        with(driver.loop) {
            assertFalse(available)
            schedule { time ->
                assertEquals(1L, time)
                assertTrue(available)
                begin()
                assertEquals("commands:pass", activeEncoder)
                driver.tick("other pass", "other drawable")
                assertFailsWith<IllegalStateException> { begin() }
                end()
                assertFailsWith<IllegalStateException> { begin() }
                assertFailsWith<IllegalStateException> { end() }
            }
            driver.tick()
            assertFalse(available)
            assertFailsWith<IllegalStateException> { begin() }
        }
        assertEquals(1, driver.passRequests)
        assertEquals(1, driver.drawableRequests)
        assertEquals(listOf("commands:pass"), driver.encoded)
        assertEquals(listOf("commands:target"), driver.submitted)
    }

    @Test
    fun unfinishedEncoderIsDiscardedWithoutMaskingCallbackFailure() {
        val driver = Driver()
        val failure = IllegalArgumentException("draw failed")
        driver.errorOnEnd = true
        val first = driver.loop.schedule {
            driver.loop.begin()
            throw failure
        }
        assertSame(failure, assertFailsWith<IllegalArgumentException> { driver.tick() })
        assertEquals("end encoding", failure.suppressedExceptions.single().message)
        assertEquals(listOf("commands:pass"), driver.encoded)
        assertTrue(driver.submitted.isEmpty())
        assertFailsWith<IllegalStateException> { driver.loop.activeEncoder }
        first.close()

        driver.errorOnEnd = false
        driver.loop.schedule {
            driver.loop.begin()
            driver.loop.end()
        }
        driver.tick("next", "next drawable")
        assertEquals(listOf("commands:next drawable"), driver.submitted)
    }

    @Test
    fun unbalancedCallbackLeavesSurfaceClosable() {
        val driver = Driver()
        driver.loop.schedule { driver.loop.begin() }
        assertFailsWith<IllegalStateException> { driver.tick() }
        assertTrue(driver.submitted.isEmpty())
        assertEquals(listOf("commands:pass"), driver.encoded)
        driver.loop.close()
        driver.loop.close()
        assertTrue(driver.loop.closed)
    }

    @Test
    fun missingPassOrDrawableDeliversAnIdleTick() {
        val driver = Driver()
        var ticks = 0
        driver.loop.schedule {
            ticks++
            assertFalse(driver.loop.available)
            assertFailsWith<IllegalStateException> { driver.loop.begin() }
        }
        driver.tick(pass = null)
        driver.tick(target = null)
        assertEquals(2, ticks)
        assertEquals(2, driver.passRequests)
        assertEquals(1, driver.drawableRequests)
        assertTrue(driver.encoded.isEmpty())
    }

    @Test
    fun cancellingOldRegistrationCannotPauseItsReplacement() {
        val driver = Driver()
        var ticks = 0
        val callback = FrameScheduler.Callback { ticks++ }
        val first = driver.loop.schedule(callback)
        first.close()
        val second = driver.loop.schedule(callback)
        first.close()
        driver.tick()
        assertEquals(listOf(false, true, false), driver.pauses)
        second.close()
        driver.tick()
        assertEquals(1, ticks)
        assertEquals(listOf(false, true, false, true), driver.pauses)
    }

    @Test
    fun cancellationDuringAcquisitionDoesNotDeliverTheRetiredCallback() {
        val driver = Driver()
        var ticks = 0
        val callback = FrameScheduler.Callback { ticks++ }
        val original = driver.loop.schedule(callback)
        driver.loop.deliver(
            acquirePass = {
                original.close()
                driver.loop.schedule(callback)
                "pass"
            },
            acquireDrawable = { "drawable" },
            timeNanos = { 1L }
        )
        assertEquals(0, ticks)
        driver.tick()
        assertEquals(1, ticks)
    }

    @Test
    fun failedEncoderCreationOrSubmissionDoesNotReuseNativeHandles() {
        val driver = Driver()
        driver.loop.schedule {
            driver.loop.begin()
            driver.loop.end()
        }
        driver.errorOnOpen = true
        assertFailsWith<IllegalStateException> { driver.tick() }
        assertTrue(driver.encoded.isEmpty())

        driver.errorOnOpen = false
        driver.errorOnSubmit = true
        assertFailsWith<IllegalStateException> { driver.tick() }
        assertEquals(listOf("commands:pass"), driver.encoded)

        driver.errorOnSubmit = false
        driver.tick("fresh")
        assertEquals(listOf("commands:pass", "commands:fresh"), driver.encoded)
        assertEquals(listOf("commands:target"), driver.submitted)
    }
}
