plugins {
    id("arc.base")
    `java-library`
}

dependencies {
    api(project(":demos:runtime"))
    api(projects.arcExtensions.arcRaytracing.arcRaytracingVulkan)
    api(projects.arcExtensions.arcRaytracing.arcRaytracingCommon)
}
