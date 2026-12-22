package arc.samples

import arc.DriverCatalog
import arc.DriverLifetime
import arc.graphics.FeaturePolicy
import arc.graphics.GraphicsDriver
import arc.util.provider.ObjectProvider
import arc.window.SurfaceRequest
import arc.window.WindowDriver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class DriverCatalogTest {

    @Test
    fun rejectsDuplicateIds() {
        val catalog = DriverCatalog()
        val driver = Host("first")
        catalog.register(driver)
        catalog.register(driver)
        catalog.register(Host("second"))
        catalog.register(Renderer("first"))

        assertFailsWith<IllegalArgumentException> { catalog.register(Host("first")) }
        assertFailsWith<IllegalArgumentException> { catalog.register(Renderer("first")) }
        assertFailsWith<IllegalArgumentException> { catalog.register(Host("auto")) }
        assertFailsWith<IllegalArgumentException> { catalog.register(Renderer("")) }
    }

    @Test
    fun rollsBackEveryStep() {
        val events = mutableListOf<String>()
        val lifetime = DriverLifetime()
        val failure = IllegalStateException("Device release")
        val secondary = IllegalStateException("Surface release")
        lifetime.defer { events += "window" }
        lifetime.defer {
            events += "surface"
            throw secondary
        }
        lifetime.defer {
            events += "device"
            throw failure
        }

        val result = assertFailsWith<IllegalStateException> { lifetime.close() }
        assertSame(failure, result)
        assertSame(secondary, result.suppressedExceptions.single())
        lifetime.close()
        assertEquals(listOf("device", "surface", "window"), events)
        assertFailsWith<IllegalStateException> { lifetime.defer {} }
    }

    @Test
    fun resolvesFeaturePolicy() {
        val disabled = FeaturePolicy.DISABLED
        val required = FeaturePolicy.REQUIRED
        assertEquals(disabled, FeaturePolicy.resolve(disabled))
        assertEquals(required, FeaturePolicy.resolve(disabled, required))
        assertEquals(disabled, FeaturePolicy.resolve(required, enabled = false))
        assertEquals(FeaturePolicy.AUTO, FeaturePolicy.resolve(disabled, enabled = true))
        assertFailsWith<IllegalArgumentException> { FeaturePolicy.resolve(disabled, required, false) }
        assertFailsWith<IllegalArgumentException> { FeaturePolicy.resolve(required, disabled, true) }
    }

    private class Host(override val id: String) : WindowDriver {

        override fun factory(request: SurfaceRequest) = error("Negotiation during registration")
    }

    private class Renderer(override val id: String) : GraphicsDriver {

        override val surface: SurfaceRequest get() = error("Surface query during registration")
        override fun register(provider: ObjectProvider) = error("Factory publication during registration")
    }
}
