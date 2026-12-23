@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgl

import kotlin.js.Promise

internal external interface VideoImage : JsAny {

    fun close()
}

internal fun densityImage(): Promise<JsAny> = js("""{
    const source = document.createElement('canvas');
    source.width = source.height = 4;
    const paint = source.getContext('2d');
    paint.fillStyle = '#00ff00'; paint.fillRect(0,0,4,4);
    const element = new Image();
    element.srcset = source.toDataURL() + ' 2x';
    return element.decode().then(() => element);
}""")

internal fun videoFrame(): VideoImage = js("""{
    const pixels = new Uint8Array(4 * 4 * 4);
    for (let i=0; i<pixels.length; i+=4) { pixels[i] = 255; pixels[i + 3] = 255; }
    return new VideoFrame(pixels, {format:'RGBA', codedWidth:4, codedHeight:4, timestamp:1, displayWidth:2, displayHeight:2});
}""")
