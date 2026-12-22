package arc.demo

import arc.Application
import arc.DriverLifetime
import arc.font.NativeFontProvider
import pixzel.Ui
import pixzel.UiSettings
import pixzel.arc.graphics.ArcUiBackend
import pixzel.arc.graphics.ArcUiOptions
import pixzel.arc.platform.ArcUiHost
import pixzel.arc.text.ArcTextService
import pixzel.text.CachingTextService
import pixzel.ui

internal fun DriverLifetime.createUi(app: Application, embedded: Boolean): Ui {
    val provider = NativeFontProvider.of()
    defer { provider.close() }
    val path = "/arc/demo/font/NotoSans-Regular.ttf"
    val bytes = checkNotNull(ScenePanel::class.java.getResourceAsStream(path)).use { it.readBytes() }
    val text = ArcTextService.of(listOf(provider.load("noto", bytes)))
    val backend = ArcUiBackend.of(app.renderContext, text, ArcUiOptions(supersampling = 1, embedded = embedded))
    val view = ui(ArcUiHost.of(app.window), backend, CachingTextService.of(text), UiSettings(debug = false))
    defer { view.close() }

    return view
}
