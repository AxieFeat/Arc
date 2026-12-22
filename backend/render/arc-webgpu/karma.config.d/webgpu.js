// The pixel regression needs WebGPU on headless CI machines without a physical GPU.
// Explicit GC is limited to this trusted launcher for the separate upload-ownership test.
if (config.browsers.includes("ChromeHeadless")) {
    // karma-chrome-launcher's ChromeHeadless forcibly appends --disable-gpu. Adapter discovery
    // can still succeed in that mode while a real GPUBuffer.mapAsync aborts. Use headless Chrome without disabling its GPU service.
    const flags = ["--headless", "--disable-dev-shm-usage", "--remote-debugging-port=0", "--enable-unsafe-webgpu", "--js-flags=--expose-gc"];
    if (process.platform === "linux") {
        flags.push("--use-gl=angle", "--use-angle=swiftshader", "--enable-unsafe-swiftshader",
            "--enable-features=Vulkan", "--use-vulkan=swiftshader", "--disable-vulkan-surface");
    }
    config.set({
        customLaunchers: {
            ...config.customLaunchers,
            ArcWebGPUHeadless: { base: "Chrome", flags },
        },
        browsers: config.browsers.map(browser => browser === "ChromeHeadless" ? "ArcWebGPUHeadless" : browser),
    });
}
