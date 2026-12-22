const assert = require("node:assert/strict")
const fs = require("node:fs")
const http = require("node:http")
const path = require("node:path")
const { PNG } = require("pngjs")
const playwright = require("playwright")

const [bundle = "production", engine = "chromium"] = process.argv.slice(2)
const integration = path.resolve(__dirname, "../integration")
const root = path.join(integration, "build/dist/wasmJs", bundle + "Executable")
const mime = { ".wasm": "application/wasm", ".js": "application/javascript", ".html": "text/html", ".png": "image/png" }

// Check the shared reference image before testing runtime asset failures in the browser.
const reference = "arc/samples/control.png"
const source = fs.readFileSync(path.join(integration, "commonMain/resources", reference))
assert(fs.readFileSync(path.join(root, reference)).equals(source), "The Wasm bundle contains a different control image")

const server = http.createServer((request, response) => {
    const url = new URL(request.url, "http://localhost")
    const file = path.resolve(root, "." + (url.pathname === "/" ? "/index.html" : url.pathname))
    if (!file.startsWith(root + path.sep) || !mime[path.extname(file)] || !fs.existsSync(file)) {
        response.writeHead(404).end()
        return
    }
    response.writeHead(200, { "Content-Type": mime[path.extname(file)] })
    fs.createReadStream(file).pipe(response)
})

async function verify() {
    const options = engine === "firefox" ? {
        ...(process.env.ARC_FIREFOX ? { executablePath:process.env.ARC_FIREFOX } : {}),
        firefoxUserPrefs: { "webgl.force-enabled": true }
    } : {
        channel: "chrome",
        args: ["--enable-unsafe-webgpu", "--enable-unsafe-swiftshader", "--use-angle=swiftshader"]
    }
    const browser = await playwright[engine].launch({ headless: true, ...options })
    try {
        const origin = "http://127.0.0.1:" + server.address().port
        // Fixed viewport to compare the same pixel centers.
        const page = await browser.newPage({ viewport: { width: 640, height: 480 }, deviceScaleFactor: 1 })
        console.log(bundle, engine, browser.version())
        page.on("pageerror", e => console.error("Page error", e.message.slice(0, 400)))
        page.on("console", event => { if (event.type() === "error") console.error(event.text().slice(0, 360)) })
        await page.addInitScript(() => {
            const request = window.requestAnimationFrame.bind(window)
            const cancel = window.cancelAnimationFrame.bind(window)
            const pending = new Set()
            window.arcCallbacks = () => pending.size
            window.requestAnimationFrame = callback => {
                const handle = request(time => {
                    pending.delete(handle)
                    callback(time)
                })
                pending.add(handle)
                return handle
            }
            window.cancelAnimationFrame = handle => {
                pending.delete(handle)
                cancel(handle)
            }
        })
        const status = page.locator("#status")
        const canvas = page.locator("#arc")
        async function open(query, expected) {
            await page.goto(origin + "/?" + query)
            await page.waitForFunction(() => !document.getElementById("status").textContent.startsWith("Loading"), null, {timeout: 10000})
            const result = await status.innerText()
            console.log(query, result)
            assert.match(result, expected)
            await page.waitForTimeout(300)
        }
        async function capture() {
            return PNG.sync.read(await canvas.screenshot())
        }
        async function suspendAndResume() {
            const before = await capture()
            await canvas.focus()
            await canvas.evaluate(c => {
                c.dispatchEvent(new KeyboardEvent("keydown", { code:"KeyW", bubbles:true }))
                Object.defineProperty(document, "hidden", { configurable:true, value:true })
                document.dispatchEvent(new Event("visibilitychange"))
            })
            assert.equal(await page.evaluate(() => window.arcCallbacks()), 0)
            await page.waitForTimeout(120)
            await page.evaluate(() => {
                delete document.hidden
                document.dispatchEvent(new Event("visibilitychange"))
                document.dispatchEvent(new Event("visibilitychange"))
            })
            await page.waitForTimeout(160)
            assert.equal(await page.evaluate(() => window.arcCallbacks()), 1)
            assert((await capture()).data.equals(before.data), "Stuck movement after visibility change")
        }

        await open("sample=S38", /S38 · WebGL2/)
        const reference = await capture()
        const pixel = (x, y) => reference.data.readUInt32BE((Math.floor(y * reference.height) * reference.width + Math.floor(x * reference.width)) * 4)
        assert.equal(pixel(0.12, 0.1), 0xff644eff)
        assert.equal(pixel(0.9, 0.1), 0xffb63dff)
        assert.equal(pixel(0.5, 0.5), 0x13203aff)
        assert.equal(pixel(0.12, 0.88), 0x7252dfff)
        assert.equal(pixel(0.9, 0.88), 0xee528eff)

        await page.evaluate(() => { document.body.style.zoom = "125%" })
        await page.waitForFunction(() => {
            const canvas = document.getElementById("arc")
            const bounds = canvas.getBoundingClientRect()
            return canvas.width === Math.round(bounds.width) && canvas.height === Math.round(bounds.height)
        })
        await page.evaluate(() => { document.body.style.zoom = "" })
        await page.setViewportSize({ width: 512, height: 412 })
        await page.waitForFunction(() => document.getElementById("arc").width === 512)
        await page.getByText("Restart").click()
        await page.waitForTimeout(250)
        assert.equal(await canvas.count(), 1)
        assert.equal(await page.evaluate(() => window.arcCallbacks()), 1)
        await page.evaluate(() => window.dispatchEvent(new PageTransitionEvent("pagehide")))
        assert.equal(await page.evaluate(() => window.arcCallbacks()), 0)
        await page.evaluate(() => window.dispatchEvent(new PageTransitionEvent("pageshow", {persisted:true})))
        await page.waitForTimeout(300)
        assert.equal(await page.evaluate(() => window.arcCallbacks()), 1)
        await page.addInitScript(() => {
            HTMLCanvasElement.prototype.requestPointerLock = () => Promise.reject(new Error("denied"))
        })
        await open("sample=S39", /S39 · WebGL2/)
        await suspendAndResume()
        const initial = await capture()
        await page.mouse.move(110, 110)
        await page.mouse.down()
        await page.mouse.move(163, 128, {steps:5})
        await page.mouse.up()
        await page.waitForTimeout(120)
        const forest = await capture()
        assert(!forest.data.equals(initial.data), "Drag after pointer lock refusal failed")
        await canvas.focus()
        await page.keyboard.down("w")
        await page.waitForTimeout(220)
        await page.keyboard.up("w")
        await page.waitForTimeout(80)
        const moved = await capture()
        assert(!moved.data.equals(forest.data), "W did not move the camera")
        await canvas.evaluate(c => {
            window.restoreArc = c.getContext("webgl2").getExtension("WEBGL_lose_context")
            window.restoreArc.loseContext()
        })
        await page.waitForFunction(() => document.getElementById("status").textContent.includes("context lost"))
        await page.evaluate(() => window.restoreArc.restoreContext())
        await page.waitForFunction(() => document.getElementById("status").textContent.includes("S39"))
        await page.waitForTimeout(180)
        assert((await capture()).data.equals(moved.data), "Camera changed on restore")

        await open("sample=S40&graphics=webgl", /S40 · WebGL2/)
        const cpu = await capture()
        if (engine === "chromium") {
            await page.addInitScript(() => {
                if (!window.GPUAdapter) return
                window.arcAllocations = 0
                window.arcDestroyed = 0
                for (const name of ["createBuffer", "createTexture"]) {
                    const allocate = GPUDevice.prototype[name]
                    GPUDevice.prototype[name] = function (...args) {
                        ++window.arcAllocations
                        return allocate.apply(this, args)
                    }
                }
                const destroy = GPUDevice.prototype.destroy
                GPUDevice.prototype.destroy = function () {
                    ++window.arcDestroyed
                    destroy.call(this)
                }
                const request = GPUAdapter.prototype.requestDevice
                GPUAdapter.prototype.requestDevice = async function (...args) {
                    const device = await request.apply(this, args)
                    window.destroyArcDevice = () => device.destroy()
                    if (location.search.includes("delayed")) {
                        await new Promise(resolve => { window.completeArcDevice = resolve })
                    }
                    return device
                }
            })
            await open("sample=S40&graphics=webgpu", /S40 · WebGPU/)
            const gpu = await capture()
            const allocations = await page.evaluate(() => window.arcAllocations)
            assert(allocations > 0)
            await suspendAndResume()
            await page.keyboard.down("w")
            await page.waitForTimeout(220)
            await page.keyboard.up("w")
            assert(!(await capture()).data.equals(gpu.data), "WebGPU camera did not move")
            assert.equal(await page.evaluate(() => window.arcAllocations), allocations)
            await open("sample=S40&graphics=webgpu&compute=cpu", /S40 · WebGPU/)
            assert((await capture()).data.equals(gpu.data), "WebGPU compute differs from CPU colors")
            let different = 0
            for (let i = 0; i < cpu.data.length; ++i) {
                if (Math.abs(cpu.data[i] - gpu.data[i]) > 1) different++
            }
            console.log("channels outside tolerance", different, "/", cpu.data.length)
            if (different > 0) {
                for (const [name, frame] of Object.entries({cpu, gpu})) {
                    fs.writeFileSync(path.resolve(__dirname, "../../build/web-test", bundle + name + ".png"), PNG.sync.write(frame))
                }
            }
            // The common horizontal base can land on different sides of a pixel center
            // after vertex coordinates are rounded to the rasterizer subpixel grid.
            for (let y = 0; y < cpu.height; ++y) {
                const row = (y + 0.5) * 100 / cpu.height - 0.85
                const edge = Math.abs(row - Math.round(row)) * cpu.height / 100
                if (edge < 1 / 32) continue
                const start = y * cpu.width * 4
                for (let i = start; i < start + cpu.width * 4; ++i) {
                    assert(Math.abs(cpu.data[i] - gpu.data[i]) <= 1, "interior mismatch at row " + y)
                }
            }
            assert(different < cpu.data.length * 0.015)
            await page.evaluate(() => window.destroyArcDevice())
            await page.waitForFunction(() => document.getElementById("status").textContent.includes("restart"))
            await page.getByText("Restart", {exact:true}).click()
            await page.waitForFunction(() => document.getElementById("status").textContent === "S40 · WebGPU")
            await page.waitForTimeout(300)
            assert((await capture()).data.equals(gpu.data), "Device restart differs")

            await page.goto(origin + "/?sample=S40&graphics=webgpu&delayed")
            await page.waitForFunction(() => !!window.completeArcDevice)
            await page.evaluate(() => {
                window.dispatchEvent(new PageTransitionEvent("pagehide"))
                window.completeArcDevice()
            })
            await page.waitForFunction(() => window.arcDestroyed > 0)
            assert.deepEqual(await page.evaluate(() => [window.arcCallbacks(), window.arcAllocations, window.arcDestroyed]), [0, 0, 1])
        }

        await page.addInitScript(() => Object.defineProperty(navigator, "gpu", {value: { requestAdapter: async () => null }}))
        await open("sample=S40", /WebGL2 · .*adapter/)
        const fallback = await capture()
        console.log("fallback", fallback.width, fallback.height, "cpu", cpu.width, cpu.height)
        assert(fallback.data.equals(cpu.data))
        await open("sample=S40&graphics=webgpu", /Graphics · .*adapter/)
        await page.addInitScript(() => {
            const getContext = HTMLCanvasElement.prototype.getContext
            HTMLCanvasElement.prototype.getContext = function(type, ...options) {
                if (type === "webgl2") return null
                return getContext.call(this, type, ...options)
            }
        })
        await open("sample=S38", /Graphics · .*WebGL2/)
        assert.equal(await page.evaluate(() => window.arcCallbacks()), 0)
        await page.route("**/arc/samples/control.png", route => route.fulfill({ status:404 }))
        await open("sample=S38", /Asset · .*404/)

        await page.route("**/arc.js", route => route.fulfill({ status:404 }))
        await open("sample=S38", /Load · missing application bundle/)
        assert.equal(await page.evaluate(() => window.arcCallbacks()), 0)
        await page.addInitScript(() => Object.defineProperty(window, "WebAssembly", {value:undefined}))
        await open("sample=S38", /Runtime · WebAssembly unavailable/)
        assert.equal(await page.evaluate(() => window.arcCallbacks()), 0)

        const retina = await browser.newPage({ viewport:{ width:320, height:300 }, deviceScaleFactor:2 })
        await retina.goto(origin)
        await retina.waitForFunction(() => document.getElementById("arc").width === 640)
        console.log("PASS")
    } finally {
        await browser.close()
    }
}

server.listen(0, "127.0.0.1", () => verify().catch(error => {
    console.error(error)
    process.exitCode = 1
}).finally(() => server.close()))
