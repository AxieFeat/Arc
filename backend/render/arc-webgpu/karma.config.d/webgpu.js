// Explicit GC is limited to this trusted launcher for the separate upload-ownership test.
if (config.browsers.includes("ChromeHeadless")) {
    // karma-chrome-launcher's ChromeHeadless forcibly appends --disable-gpu: adapter discovery can succeed while native mapAsync aborts.
    const flags = ["--headless", "--enable-gpu", "--disable-dev-shm-usage", "--remote-debugging-port=0",
        "--enable-unsafe-webgpu", "--js-flags=--expose-gc"];
    if (process.platform === "linux") {
        flags.push("--enable-features=Vulkan", "--disable-vulkan-surface");
        if (process.env.ARC_WEBGPU_SOFTWARE === "1") {
            // Opt in only on headless hosts without a usable native presentation driver.
            flags.push("--use-gl=angle", "--use-angle=swiftshader", "--enable-unsafe-swiftshader", "--use-vulkan=swiftshader");
        }
    }
    config.set({
        customLaunchers: {
            ...config.customLaunchers,
            ArcWebGPUHeadless: { base: "Chrome", flags },
        },
        browsers: config.browsers.map(browser => browser === "ChromeHeadless" ? "ArcWebGPUHeadless" : browser),
    });
}
