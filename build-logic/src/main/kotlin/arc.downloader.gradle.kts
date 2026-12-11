plugins {
    id("de.undercouch.download")
}

class DownloaderPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        val ext = project.extensions.create<DownloaderExtension>("downloader")

        project.afterEvaluate {
            println("Downloading ${ext.url.get()}")
        }
    }
}

abstract class DownloaderExtension {

    abstract val url: Property<String>

    init {
//        enabled.convention(true)
//        moduleName.convention("default")
    }
}
