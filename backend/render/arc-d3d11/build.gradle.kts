plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.detekt")
}

kotlin {
    sourceSets {
        desktopMain.get().resources.srcDir(layout.buildDirectory.dir("generated/native"))
        desktopMain.dependencies {
            api(projects.arcD3dCommon)
        }
        desktopTest.dependencies {
            implementation(kotlin("test"))
            implementation("org.junit.jupiter:junit-jupiter:5.13.4")
            runtimeOnly("org.junit.platform:junit-platform-launcher:1.13.4")
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

apply(from = "../d3d.gradle.kts")
apply(from = "../d3d-tests.gradle.kts")
