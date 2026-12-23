pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        exclusiveContent {
            forRepository { maven { url = uri("../repository") } }
            filter { includeGroup("arc.engine") }
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "arc-consumer"
