package arc.d3d

import arc.annotations.InternalApi

@InternalApi
interface DxrBridge : D3dBridge {

    fun rayFeatures(): Int
    fun storageImage(id: Int, width: Int, height: Int)
    fun acceleration(id: Int, top: Boolean, update: Boolean, inputs: IntArray): LongArray
    fun rayProgram(id: Int, code: ByteArray, stages: Array<String>, recursion: Int)
    fun trace(program: Int, scene: Int, output: Int, storage: Int, constants: IntArray)
}
