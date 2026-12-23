package arc

import arc.graphics.DrawBuffer
import arc.graphics.PackedDrawBuffer
import kotlin.reflect.KClass

internal class ProviderDefaults(
    val drawBuffer: DrawBuffer.Factory = PackedDrawBuffer.Factory,
    val log: (String) -> Unit = { println(it) },
    val singletons: MutableMap<KClass<*>, Any> = HashMap(),
    val factories: MutableMap<KClass<*>, () -> Any> = HashMap(),
)

internal expect fun providerDefaults(): ProviderDefaults
