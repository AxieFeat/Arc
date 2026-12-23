@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgl

/** Observe the actual WebGL2 overload and read its initialized RGBA8 level without disturbing the host read framebuffer. */
internal external interface TextureUploadProbe : JsAny {

    val image: JsAny

    val arguments: Int

    val originalSource: Boolean

    fun checkPixels()

    fun close()
}

@Suppress("UnusedParameter") // Isolate the observer to this one native WebGL context and restore the original methods on close.
internal fun textureUploadProbe(
    canvas: JsAny,
    foreign: Boolean,
    wide: Boolean,
    small: Boolean = false,
    wideTarget: Boolean = false,
): TextureUploadProbe = js("""{
    const gl = canvas.getContext('webgl2'), width = small ? 7 : 513, height = small ? 3 : 257, size = 4*width*height;
    const frame = foreign ? document.body.appendChild(document.createElement('iframe')) : null;
    const realm = frame ? frame.contentWindow : globalThis;
    const bytes = new realm.Uint8ClampedArray(new realm.ArrayBuffer(size + 32), 12, size);
    const alpha = [0,1,7,30,128,255,255];
    for (let i=0; i<width*height; ++i) {
        bytes[i*4]=(37*i+63)&255; bytes[i*4+1]=(183-17*i)&255; bytes[i*4+2]=(113*i+27)&255; bytes[i*4+3]=alpha[i%alpha.length];
    }
    const image = new realm.ImageData(bytes,width,height,{colorSpace:wide ? 'display-p3' : 'srgb'});
    const read = texture => {
        const previous = gl.getParameter(gl.READ_FRAMEBUFFER_BINDING), buffer = gl.createFramebuffer();
        try {
            gl.bindFramebuffer(gl.READ_FRAMEBUFFER,buffer);
            gl.framebufferTexture2D(gl.READ_FRAMEBUFFER,gl.COLOR_ATTACHMENT0,gl.TEXTURE_2D,texture,0);
            if (gl.checkFramebufferStatus(gl.READ_FRAMEBUFFER) !== gl.FRAMEBUFFER_COMPLETE) throw Error('Texture is not readable');
            const pixels = new Uint8Array(size);
            gl.readPixels(0,0,width,height,gl.RGBA,gl.UNSIGNED_BYTE,pixels);
            return pixels;
        } finally {gl.bindFramebuffer(gl.READ_FRAMEBUFFER,previous); gl.deleteFramebuffer(buffer);}
    };
    if (wideTarget) {
        if (!('unpackColorSpace' in gl)) throw Error('A Chromium WebGL2 context supporting unpackColorSpace is required for this test');
        gl.unpackColorSpace = 'display-p3';
    }
    let expected = bytes.slice();
    if (wide || wideTarget) {
        const previous = gl.getParameter(gl.TEXTURE_BINDING_2D), reference = gl.createTexture();
        try {
            gl.bindTexture(gl.TEXTURE_2D,reference);
            gl.texStorage2D(gl.TEXTURE_2D,1,gl.RGBA8,width,height);
            gl.texSubImage2D(gl.TEXTURE_2D,0,0,0,gl.RGBA,gl.UNSIGNED_BYTE,image);
            expected = read(reference);
            if (expected.every((component,index) => component === bytes[index])) throw Error('Reference image was not converted');
        } finally {gl.bindTexture(gl.TEXTURE_2D,previous); gl.deleteTexture(reference);}
    }
    const make = gl.createTexture, upload = gl.texSubImage2D;
    let texture, count = 0, original = false;
    gl.createTexture = function() {return texture = make.call(this);};
    gl.texSubImage2D = function(...args) {
        count = args.length;
        original = count === 7 ? args[count-1] === image : args[count-1] === image.data && args[count-1].byteOffset === 12;
        return upload.apply(this,args);
    };
    return {
        image, get arguments() {return count;}, get originalSource() {return original;},
        checkPixels() {
            bytes.fill(0); // The uploaded level must no longer alias the caller's data.
            if (wideTarget && gl.unpackColorSpace !== 'display-p3') throw Error('Host unpack color space was changed');
            const pixels = read(texture);
            for (let i=0; i<size; ++i) if (pixels[i] !== expected[i]) throw Error('Texture byte mismatch at ' + i);
        },
        close() {gl.createTexture = make; gl.texSubImage2D = upload; frame?.remove();}
    };
}""")
