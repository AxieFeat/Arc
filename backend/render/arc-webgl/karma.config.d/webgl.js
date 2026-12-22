// The pixel tests need WebGL2 even on headless CI machines without a GPU.
// Opt in to Chromium's software renderer for this trusted, local test launcher only.
if (config.browsers.includes("ChromeHeadless")) {
    config.set({
        customLaunchers: {
            ...config.customLaunchers,
            ArcWebGLHeadless: {
                base: "ChromeHeadless",
                flags: ["--use-gl=angle", "--use-angle=swiftshader", "--enable-unsafe-swiftshader"],
            },
        },
        browsers: config.browsers.map(browser => browser === "ChromeHeadless" ? "ArcWebGLHeadless" : browser),
    });
}
