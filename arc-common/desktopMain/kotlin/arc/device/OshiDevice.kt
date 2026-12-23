package arc.device

import arc.OSPlatform
import io.github.oshai.kotlinlogging.KotlinLogging
import oshi.SystemInfo
import oshi.util.PlatformEnum

/**
 * Desktop device information backed by OSHI. Each successful hardware query is cached on first use of its corresponding property.
 * Constructing a renderer does not require access to diagnostic sources such as Linux sysfs. Explicit queries still report provider failures.
 */
abstract class OshiDevice internal constructor(loadSystemInfo: () -> SystemInfo) : Device {

    private val logger = KotlinLogging.logger {}
    private val systemInfo by lazy(loadSystemInfo)

    override val os: OSPlatform = PlatformEnum.getCurrentPlatform().toOsPlatform().also {
        if (it == OSPlatform.UNKNOWN) {
            logger.error { "OS not supported: ${PlatformEnum.getCurrentPlatform().name}" }
        }
    }

    override val java: String = Runtime.version().version().joinToString(".")
    override val cpu: CPU by lazy { OshiCPU(systemInfo) }
    override val gpu: List<GPU> by lazy { systemInfo.hardware.graphicsCards.map { OshiGPU(it) } }
    override val usedGpu: GPU by lazy { findUsedGpu() ?: checkNotNull(gpu.firstOrNull()) { GPU_NOT_FOUND } }
    override val powerSources: List<PowerSource> by lazy { systemInfo.hardware.powerSources.map { OshiPowerSource(it) } }
    override val motherBoard: MotherBoard by lazy { OshiMotherBoard(systemInfo) }
    override val ram: RAM by lazy { OshiRAM(systemInfo) }
    override val model: String by lazy { systemInfo.hardware.computerSystem.model }
    override val serial: String by lazy { systemInfo.hardware.computerSystem.serialNumber }
    override val uuid: String by lazy { systemInfo.hardware.computerSystem.hardwareUUID }
    override val manufacturer: String by lazy { systemInfo.hardware.computerSystem.manufacturer }

    /** Creates a device that discovers local hardware only when requested. */
    constructor() : this(::SystemInfo)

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
