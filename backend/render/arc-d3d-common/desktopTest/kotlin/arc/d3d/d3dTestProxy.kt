package arc.d3d

import java.lang.reflect.Proxy

internal inline fun <reified T : Any> d3dTestProxy(crossinline call: (String, Array<out Any?>) -> Any?): T {
    val type = T::class.java
    return type.cast(Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, args ->
        call(method.name, args ?: emptyArray())
    })
}
