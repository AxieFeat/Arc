package arc.gltest

import arc.ArcObjectProvider
import arc.shader.ShaderSettings

internal val testShaderSettings by lazy {
    ArcObjectProvider.install()
    ArcObjectProvider.bootstrap()
    ShaderSettings.of()
}

internal val shaderProfile = if (EMBEDDED) "#version 300 es\nprecision highp float;\n" else "#version 410 core\n"
