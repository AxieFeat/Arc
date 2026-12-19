import arc.build.wasmBrowser

plugins {
    id("arc.multiplatform")
    id("arc.publishing")
}

kotlin {
    wasmBrowser()
}
