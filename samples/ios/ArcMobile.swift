import ArcSamples
import MetalKit
import SwiftUI

@main
struct ArcMobile: App {
    @Environment(\.scenePhase) private var phase

    var body: some Scene {
        WindowGroup {
            ArcScreen(active: phase == .active).ignoresSafeArea()
        }
    }
}

private struct ArcScreen: UIViewControllerRepresentable {
    let active: Bool

    func makeUIViewController(context: Context) -> ArcController {
        ArcController()
    }

    func updateUIViewController(_ controller: ArcController, context: Context) {
        controller.loadViewIfNeeded()
        controller.pause(!active)
    }

    static func dismantleUIViewController(_ controller: ArcController, coordinator: ()) {
        controller.close()
    }
}

private final class ArcController: UIViewController {
    private var sample: MetalSample?
    private var pointers: [ObjectIdentifier: Int64] = [:]
    private var nextId: Int64 = 0

    override func loadView() {
        guard let device = MTLCreateSystemDefaultDevice(),
              let url = Bundle.main.url(forResource: "control", withExtension: "png"),
              let image = try? MTKTextureLoader(device: device).newTexture(URL: url, options: [
                .SRGB: false, .origin: MTKTextureLoader.Origin.topLeft
              ]) else {
            let label = UILabel()
            label.text = "Metal or control.png unavailable"
            view = label
            return
        }

        let canvas = MTKView(frame: .zero, device: device)
        canvas.isMultipleTouchEnabled = true
        view = canvas
        let forest = ProcessInfo.processInfo.arguments.contains("S37")
        sample = MetalSample(view: canvas, forest: forest, image: image)
    }

    override func viewSafeAreaInsetsDidChange() {
        super.viewSafeAreaInsetsDidChange()
        let area = view.safeAreaInsets
        sample?.safeArea(left: Float(area.left), top: Float(area.top), right: Float(area.right), bottom: Float(area.bottom))
    }

    func pause(_ value: Bool) {
        if value { pointers.removeAll() }
        sample?.setPaused(value: value)
    }

    func close() {
        pointers.removeAll()
        sample?.close()
        sample = nil
    }

    private func send(_ touches: Set<UITouch>, _ phase: Int32) {
        for touch in touches {
            let key = ObjectIdentifier(touch)
            if phase == 0 {
                nextId += 1
                pointers[key] = nextId
            }
            guard let id = pointers[key] else { continue }
            let p = touch.location(in: view)
            sample?.contact(id: id, phase: phase, x: Float(p.x), y: Float(p.y), nanos: Int64(touch.timestamp * 1e9))
            if phase >= 2 { pointers.removeValue(forKey: key) }
        }
    }

    override func touchesBegan(_ touches: Set<UITouch>, with event: UIEvent?) { send(touches, 0) }
    override func touchesMoved(_ touches: Set<UITouch>, with event: UIEvent?) { send(touches, 1) }
    override func touchesEnded(_ touches: Set<UITouch>, with event: UIEvent?) { send(touches, 2) }
    override func touchesCancelled(_ touches: Set<UITouch>, with event: UIEvent?) { send(touches, 3) }
}
