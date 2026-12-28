package arc.d3d12

import arc.d3d.D3dBridge
import arc.d3d.D3dDriver
import arc.graphics.GraphicsDriver

/** A fresh process initializes the real singleton once without registering an application or loading the DLL. */
internal object ReadyDriverProbe {

    @JvmStatic
    fun main(args: Array<String>) {
        val enabled = args.single().toBooleanStrict()
        val driver = Direct3D12
        // Inspect the actual delegate without relying on the Kotlin compiler's synthetic field name.
        val field = driver.javaClass.declaredFields.single { candidate ->
            candidate.type != driver.javaClass && GraphicsDriver::class.java.isAssignableFrom(candidate.type)
        }
        check(field.trySetAccessible())
        val delegate = field.get(driver) as D3dDriver
        val bridge = D3dDriver::class.java.declaredFields.single { it.type == D3dBridge::class.java }
        check(bridge.trySetAccessible())
        val expected = if (enabled) ReadyBridge else Native
        check(bridge.get(delegate) === expected) { "Incorrect D3D12 readiness bridge for opt-in=$enabled" }
    }
}
