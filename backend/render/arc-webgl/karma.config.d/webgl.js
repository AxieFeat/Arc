// The pixel tests need WebGL2 even on headless CI machines without a GPU.
// The trusted local launcher also exposes GC for the WeakRef upload-ownership regression.
if (config.browsers.includes("ChromeHeadless")) {
    config.set({
        customLaunchers: {
            ...config.customLaunchers,
            ArcWebGLHeadless: {
                base: "ChromeHeadless",
                flags: ["--use-gl=angle", "--use-angle=swiftshader", "--enable-unsafe-swiftshader", "--js-flags=--expose-gc"],
            },
        },
        browsers: config.browsers.map(browser => browser === "ChromeHeadless" ? "ArcWebGLHeadless" : browser),
    });
}
