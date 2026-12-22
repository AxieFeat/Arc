// The lifetime fixture uses a recording device and explicit GC, not a physical GPU.
if (config.browsers.includes("ChromeHeadless")) {
    config.set({
        customLaunchers: {
            ...config.customLaunchers,
            ArcWebGPUHeadless: { base: "ChromeHeadless", flags: ["--js-flags=--expose-gc"] },
        },
        browsers: config.browsers.map(browser => browser === "ChromeHeadless" ? "ArcWebGPUHeadless" : browser),
    });
}
