// The pixel regression needs WebGPU on headless CI machines without a physical GPU.
// Explicit GC is limited to this trusted launcher for the separate upload-ownership test.
if (config.browsers.includes("ChromeHeadless")) {
    const flags = ["--enable-unsafe-webgpu", "--js-flags=--expose-gc"];
    if (process.platform === "linux") {
        flags.push("--use-gl=angle", "--use-angle=swiftshader", "--enable-unsafe-swiftshader",
            "--enable-features=Vulkan", "--use-vulkan=swiftshader", "--disable-vulkan-surface");
    }
    config.set({
        customLaunchers: {
            ...config.customLaunchers,
            ArcWebGPUHeadless: { base: "ChromeHeadless", flags },
        },
        browsers: config.browsers.map(browser => browser === "ChromeHeadless" ? "ArcWebGPUHeadless" : browser),
    });
}
