plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.detekt")
}

kotlin {
    sourceSets {
        desktopMain.dependencies {
            api(projects.arcCommon)
        }
        desktopTest.dependencies {
            implementation(kotlin("test"))
            implementation("org.junit.jupiter:junit-jupiter:5.13.4")
            runtimeOnly("org.junit.platform:junit-platform-launcher:1.13.4")
        }
    }
}

tasks.withType<Test>().configureEach { useJUnitPlatform() }

apply(from = "../d3d-tests.gradle.kts")
