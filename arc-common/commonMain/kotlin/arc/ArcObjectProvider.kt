package arc

import arc.asset.AssetStack
import arc.asset.FileAsset
import arc.asset.MutableAssetStack
import arc.asset.RuntimeAsset
import arc.asset.SimpleAssetStack
import arc.asset.SimpleFileAsset
import arc.asset.SimpleRuntimeAsset
import arc.graphics.Camera
import arc.graphics.DrawBuffer
import arc.graphics.KorlibsCamera
import arc.graphics.vertex.InstanceBuffer
import arc.graphics.vertex.PackedInstanceBuffer
import arc.graphics.vertex.SimpleVertexFormat
import arc.graphics.vertex.SimpleVertexFormatElement
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.math.AABB
import arc.math.KorlibsAABB
import arc.math.KorlibsRay
import arc.math.Ray
import arc.shader.ShaderSettings
import arc.shader.SimpleShaderSettings
import arc.util.Color
import arc.util.SimpleColor
import arc.util.provider.ObjectProvider
import arc.util.provider.register
import kotlin.jvm.JvmStatic
import kotlin.reflect.KClass

object ArcObjectProvider : ObjectProvider {

    private val defaults = providerDefaults()
    private val catalog = DriverCatalog()
    private val shared = ObjectBindings()
    private var active = shared
    private var driver: ObjectBindings? = null

    internal fun publish(bindings: ObjectBindings, application: Application.Provider) {
        active = shared.withDriver(bindings, application)
        driver = bindings
    }

    internal fun log(message: String) = defaults.log(message)

    override fun <T : Any> provideSingle(type: KClass<T>): T {
        return active.provideSingle(type)
    }

    override fun <T : Any> provideFactory(type: KClass<T>): T {
        return active.provideFactory(type)
    }

    override fun <T : Any> register(type: KClass<T>, obj: T, overwrite: Boolean) {
        require(driver?.contains(type) != true) { "Driver already provides $type" }
        shared.register(type, obj, overwrite)
        if (active !== shared) active.register(type, obj, overwrite)
    }

    override fun <T : Any> register(type: KClass<T>, factory: () -> T, overwrite: Boolean) {
        require(driver?.contains(type) != true) { "Driver already provides $type" }
        shared.register(type, factory, overwrite)
        if (active !== shared) active.register(type, factory, overwrite)
    }

    @JvmStatic
    fun install() {
        Arc.install(this)
    }

    @JvmStatic
    fun bootstrap() {
        register(catalog)
        register<Ray.Factory>(KorlibsRay.Factory)
        register<AABB.Factory>(KorlibsAABB.Factory)

        register<Color.Factory>(SimpleColor.Factory)
        register<Camera.Factory>(KorlibsCamera.Factory)

        register<VertexFormat.Builder>({ SimpleVertexFormat.Builder() })
        register<VertexFormatElement.Factory>(SimpleVertexFormatElement.Factory)
        register<InstanceBuffer.Factory>(PackedInstanceBuffer.Factory)
        register<DrawBuffer.Factory>(defaults.drawBuffer)
        register<ShaderSettings.Factory>(SimpleShaderSettings.Factory)

        register<RuntimeAsset.Factory>(SimpleRuntimeAsset.Factory)
        register<FileAsset.Factory>(SimpleFileAsset.Factory)
        register<AssetStack.Factory>(SimpleAssetStack.Factory)
        register<MutableAssetStack.Factory>(SimpleAssetStack.MutableFactory)
    }

}
