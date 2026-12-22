package arc.metal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame
import kotlin.test.assertSame

internal class MetalPipelineCacheTest {

    @Test
    fun pipelinesFollowAttachmentFormatsAndSamplesNotDrawableSize() {
        val builds = mutableListOf<MetalTargetFormats>()
        val cache = MetalPipelineCache { _, _, targets ->
            builds.add(targets)
            Any()
        }
        val single = MetalTargetFormats(1u, 2u, 2u, 1u)
        val first = cache.get("vs", "fs", single)
        assertSame(first, cache.get("vs", "fs", single.copy()))
        val variants = listOf(single.copy(samples = 4u), single.copy(color = 3u), single.copy(stencil = 0u), single.copy(depth = 0u))
        for (targets in variants) {
            assertFailsWith<IllegalArgumentException> { cache.requireCompatible(first, targets) }
            val replacement = cache.get("vs", "fs", targets)
            assertNotSame(first, replacement)
            cache.requireCompatible(replacement, targets)
        }
        assertEquals(listOf(single) + variants, builds)
        assertSame(first, cache.get("vs", "fs", single))
    }

    @Test
    fun failureDoesNotCacheAPlaceholderAndExternalStatesStayUsable() {
        var fail = true
        val cache = MetalPipelineCache { _, _, _ ->
            check(!fail) { "compile" }
            Any()
        }
        val targets = MetalTargetFormats(1u, 0u, 0u, 1u)
        assertFailsWith<IllegalStateException> { cache.get("vs", "fs", targets) }
        fail = false
        val state = cache.get("vs", "fs", targets)
        cache.requireCompatible(Any(), targets)
        assertNotSame(state, cache.get("other vertex", "fs", targets))
        assertNotSame(state, cache.get("vs", "other fragment", targets))
        cache.clear()
        assertNotSame(state, cache.get("vs", "fs", targets))
    }
}
