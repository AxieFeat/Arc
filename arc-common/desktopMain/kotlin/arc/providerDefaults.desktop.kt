package arc

import arc.graphics.NativeDrawBuffer
import io.github.oshai.kotlinlogging.KotlinLogging
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap

private val logger = KotlinLogging.logger("arc.ArcRuntime")

internal actual fun providerDefaults() = ProviderDefaults(
    drawBuffer = NativeDrawBuffer.Factory,
    log = { message -> logger.info { message } },
    singletons = Object2ObjectOpenHashMap(),
    factories = Object2ObjectOpenHashMap(),
)
