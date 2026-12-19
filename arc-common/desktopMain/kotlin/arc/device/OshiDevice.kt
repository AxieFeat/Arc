package arc.device

import arc.OSPlatform
import io.github.oshai.kotlinlogging.KotlinLogging
import oshi.SystemInfo
import oshi.util.PlatformEnum

/**
 * This class is abstract because we can't get `usedGpu` from OSHI library.
 * You need to implement it in backend renderer.
 */
abstract class OshiDevice : Device {

    private val logger = KotlinLogging.logger {}
    private val systemInfo = SystemInfo()

    override val os: OSPlatform = PlatformEnum.getCurrentPlatform().toOsPlatform().also {
        if(it == OSPlatform.UNKNOWN) {
            logger.error { "OS not supported: ${PlatformEnum.getCurrentPlatform().name}" }
        }
    }

    override val java: String = Runtime.version().version().joinToString(".")
    override val cpu: CPU = OshiCPU(systemInfo)
    override val gpu: List<GPU> = systemInfo.hardware.graphicsCards.map { OshiGPU(it) }
    override val usedGpu: GPU by lazy {
        findUsedGpu() ?:
        checkNotNull(gpu.firstOrNull()) { GPU_NOT_FOUND }
    }
    override val powerSources: List<PowerSource> = systemInfo.hardware.powerSources.map { OshiPowerSource(it) }
    override val motherBoard: MotherBoard = OshiMotherBoard(systemInfo)
    override val ram: RAM = OshiRAM(systemInfo)
    override val model: String = systemInfo.hardware.computerSystem.model
    override val serial: String = systemInfo.hardware.computerSystem.serialNumber
    override val uuid: String = systemInfo.hardware.computerSystem.hardwareUUID
    override val manufacturer: String = systemInfo.hardware.computerSystem.manufacturer

    private fun PlatformEnum.toOsPlatform(): OSPlatform {
        return when(this) {
            PlatformEnum.WINDOWS -> OSPlatform.WINDOWS
            PlatformEnum.LINUX -> OSPlatform.LINUX
            PlatformEnum.MACOS -> OSPlatform.MACOS
            PlatformEnum.ANDROID -> OSPlatform.ANDROID

            else -> OSPlatform.UNKNOWN
        }
    }

    /**
     * This function should return instance of some [GPU] from [gpu] list that is used by current renderer.
     * If you can't find used GPU, return null and [usedGpu] will return first GPU from [gpu] list or throw exception if list is empty.
     *
     * @return Active graphics processor, or null if it could not be identified.
     */
    abstract fun findUsedGpu(): GPU?

    companion object {

        private const val GPU_NOT_FOUND = "Can't find any GPU via Oshi, please report to developer!"
    }
}
