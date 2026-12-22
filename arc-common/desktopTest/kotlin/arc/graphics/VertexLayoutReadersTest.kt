package arc.graphics

import arc.ArcObjectProvider
import arc.graphics.vertex.VertexBinding
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.graphics.vertex.VertexLayout
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals

internal class VertexLayoutReadersTest {

    @Test
    fun parallelReadersKeepTheirKey() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
        val color = VertexFormat.builder().add(VertexFormatElement.COLOR).build()
        val position = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
        val layout = VertexLayout(listOf(VertexBinding(position)))
        val gate = CountDownLatch(1)
        val count = 4
        val iterations = 10_000
        val pool = Executors.newFixedThreadPool(count)
        try {
            val readers = List(count) { worker ->
                pool.submit {
                    gate.await()
                    repeat(iterations) { index ->
                        val format = if ((worker + index) % 2 == 0) color else position
                        val derived = layout.withInstances(format)
                        assertEquals(format.nextOffset, derived.streams.last().stride)
                    }
                }
            }
            gate.countDown()
            readers.forEach { it.get() }
        } finally {
            pool.shutdownNow()
        }
    }
}
