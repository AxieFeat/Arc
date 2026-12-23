@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgl

import arc.graphics.CanvasProgram
import arc.graphics.canvasRgba8Pixels
import arc.graphics.toJsFloats

/** GPU objects owned by one linked renderer; frame state is borrowed separately. */
internal external interface WebGlResources : JsAny {

    val program: JsAny

    val array: JsAny

    val texture: JsAny

    val scene: JsAny?

    fun close()
}

internal fun allocateResources(gl: JsAny, program: CanvasProgram): WebGlResources {
    val pixels = canvasRgba8Pixels(program.image)
    return uploadResources(
        gl,
        ownedResources(gl),
        program.vertex,
        program.fragment,
        program.vertices.toJsFloats(),
        program.packedColors(),
        program.image,
        pixels,
    )
}

// Keep the escaping cleanup method outside the upload scope: it must own native handles,
// not the source image, shader strings or staging arrays shared by the setup helpers.
@Suppress("UnusedParameter") // JavaScript uses the native WebGL context directly.
private fun ownedResources(gl: JsAny): WebGlResources = js("""({
    program:null, array:null, points:null, instances:null, texture:null, scene:null,
    close() {
        const {program, array, points, instances, texture} = this;
        if (!gl.isContextLost()) {
            // Deleting another renderer must never unbind the replacement's program or vertex array.
            if (program && gl.getParameter(gl.CURRENT_PROGRAM) === program) gl.useProgram(null);
            if (array) gl.deleteVertexArray(array);
            if (points) gl.deleteBuffer(points);
            if (instances) gl.deleteBuffer(instances);
            if (texture) gl.deleteTexture(texture);
            if (program) gl.deleteProgram(program);
        }
        this.program = this.array = this.points = this.instances = this.texture = this.scene = null;
    }
})""")

@Suppress("UnusedParameter", "LongParameterList", "LongMethod") // JavaScript reads the parameters from the js expression.
private fun uploadResources(
    gl: JsAny,
    owned: WebGlResources,
    vertex: String,
    fragment: String,
    vertices: JsAny,
    colors: JsAny,
    image: JsAny,
    pixels: JsAny?,
): WebGlResources = js("""{
    // DOM layout and video display sizes need not equal the pixels uploaded by texImage2D.
    // ImageBitmap, ImageData and canvas expose exact backing dimensions; DOM media may not.
    const browserSized = 'naturalWidth' in image || 'videoWidth' in image || 'codedWidth' in image;
    const width = image.width, height = image.height;
    // Typed uploads also have to query and restore two host pixel-store settings. Keep small images on the native source path.
    const minTypedBytes = 512 * 1024;
    const typed = pixels && pixels.byteLength >= minTypedBytes && (gl.unpackColorSpace ?? 'srgb') === 'srgb' ? pixels : null;
    if (!browserSized) {
        const maximum = gl.getParameter(gl.MAX_TEXTURE_SIZE);
        if (!Number.isInteger(width) || !Number.isInteger(height) || width < 1 || height < 1 || width > maximum || height > maximum) {
            throw Error('Image dimensions are outside the WebGL2 texture limits');
        }
        if (pixels && pixels.byteLength !== width * height * 4) throw Error('ImageData storage does not match its RGBA8 dimensions');
    }

    const required = (object, kind) => {
        if (!object) throw Error('Cannot create WebGL2 ' + kind);
        return object;
    };
    const attach = (type, source) => {
        const shader = required(gl.createShader(type), 'shader');
        try {
            gl.shaderSource(shader, source);
            gl.compileShader(shader);
            if (!gl.getShaderParameter(shader, gl.COMPILE_STATUS)) throw Error(gl.getShaderInfoLog(shader) || 'WebGL2 shader compilation failed');
            gl.attachShader(owned.program, shader);
            return shader;
        } catch (failure) {
            gl.deleteShader(shader);
            throw failure;
        }
    };
    const link = () => {
        let vs, fs;
        try {
            vs = attach(gl.VERTEX_SHADER, vertex);
            fs = attach(gl.FRAGMENT_SHADER, fragment);
            gl.linkProgram(owned.program);
            if (!gl.getProgramParameter(owned.program, gl.LINK_STATUS)) {
                throw Error(gl.getProgramInfoLog(owned.program) || 'WebGL2 shader link failed');
            }
        } finally {
            if (vs) { gl.detachShader(owned.program, vs); gl.deleteShader(vs); }
            if (fs) { gl.detachShader(owned.program, fs); gl.deleteShader(fs); }
        }
    };
    const upload = (buffer, values) => {
        gl.bindBuffer(gl.ARRAY_BUFFER, buffer);
        gl.bufferData(gl.ARRAY_BUFFER, values, gl.STATIC_DRAW);
        if (gl.getBufferParameter(gl.ARRAY_BUFFER, gl.BUFFER_SIZE) !== values.byteLength) throw Error('WebGL2 vertex upload failed');
    };
    const layout = () => {
        const previousArray = gl.getParameter(gl.VERTEX_ARRAY_BINDING);
        const previousBuffer = gl.getParameter(gl.ARRAY_BUFFER_BINDING);
        try {
            gl.bindVertexArray(owned.array);
            upload(owned.points, vertices);
            gl.enableVertexAttribArray(0);
            gl.vertexAttribPointer(0, 4, gl.FLOAT, false, 16, 0);
            upload(owned.instances, colors);
            gl.enableVertexAttribArray(1);
            gl.vertexAttribPointer(1, 4, gl.UNSIGNED_BYTE, true, 4, 0);
            gl.vertexAttribDivisor(1, 1);
        } finally {
            gl.bindVertexArray(previousArray);
            gl.bindBuffer(gl.ARRAY_BUFFER, previousBuffer);
        }
    };
    const uploadLevel = () => {
        if (!browserSized) {
            gl.texStorage2D(gl.TEXTURE_2D, 1, gl.RGBA8, width, height);
            if (!gl.getTexParameter(gl.TEXTURE_2D, gl.TEXTURE_IMMUTABLE_FORMAT)) throw Error('WebGL2 texture allocation failed');
            if (typed) gl.texSubImage2D(gl.TEXTURE_2D, 0, 0, 0, width, height, gl.RGBA, gl.UNSIGNED_BYTE, typed);
            else gl.texSubImage2D(gl.TEXTURE_2D, 0, 0, 0, gl.RGBA, gl.UNSIGNED_BYTE, image);
            return;
        }
        // Let the browser determine srcset/SVG/video backing pixels, then validate the resulting
        // image without consuming an unrelated error from the host or disturbing its draw FBO.
        gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA8, gl.RGBA, gl.UNSIGNED_BYTE, image);
        const previous = gl.getParameter(gl.READ_FRAMEBUFFER_BINDING);
        const check = required(gl.createFramebuffer(), 'image validation framebuffer');
        try {
            gl.bindFramebuffer(gl.READ_FRAMEBUFFER, check);
            gl.framebufferTexture2D(gl.READ_FRAMEBUFFER, gl.COLOR_ATTACHMENT0, gl.TEXTURE_2D, owned.texture, 0);
            if (gl.checkFramebufferStatus(gl.READ_FRAMEBUFFER) !== gl.FRAMEBUFFER_COMPLETE) throw Error('WebGL2 image upload failed');
        } finally {
            gl.bindFramebuffer(gl.READ_FRAMEBUFFER, previous);
            gl.deleteFramebuffer(check);
        }
    };
    const uploadImage = () => {
        // DOM images supply their own stride. A typed RGBA8 view also obeys the host row length and byte alignment.
        const parameters = [gl.UNPACK_SKIP_PIXELS, gl.UNPACK_SKIP_ROWS, gl.UNPACK_FLIP_Y_WEBGL,
            gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, gl.UNPACK_COLORSPACE_CONVERSION_WEBGL];
        const defaults = [0, 0, false, false, gl.BROWSER_DEFAULT_WEBGL];
        if (typed) {
            parameters.push(gl.UNPACK_ROW_LENGTH, gl.UNPACK_ALIGNMENT);
            defaults.push(0, 4);
        }
        const saved = parameters.map(parameter => gl.getParameter(parameter));
        const bound = gl.getParameter(gl.TEXTURE_BINDING_2D);
        const unpack = gl.getParameter(gl.PIXEL_UNPACK_BUFFER_BINDING);
        try {
            gl.bindTexture(gl.TEXTURE_2D, owned.texture);
            if (unpack) gl.bindBuffer(gl.PIXEL_UNPACK_BUFFER, null);
            parameters.forEach((parameter, index) => {
                if (saved[index] !== defaults[index]) gl.pixelStorei(parameter, defaults[index]);
            });
            gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.NEAREST);
            gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.NEAREST);
            uploadLevel();
        } finally {
            parameters.forEach((parameter, index) => {
                if (saved[index] !== defaults[index]) gl.pixelStorei(parameter, saved[index]);
            });
            if (unpack) gl.bindBuffer(gl.PIXEL_UNPACK_BUFFER, unpack);
            gl.bindTexture(gl.TEXTURE_2D, bound);
        }
    };
    try {
        owned.program = required(gl.createProgram(), 'program');
        link();
        owned.array = required(gl.createVertexArray(), 'vertex array');
        owned.points = required(gl.createBuffer(), 'vertex buffer');
        owned.instances = required(gl.createBuffer(), 'instance buffer');
        owned.texture = required(gl.createTexture(), 'texture');
        layout();
        uploadImage();
        if (gl.isContextLost()) throw Error('WebGL2 context lost during setup');
        // Sampler uniforms default to unit zero after link. No program bind or getError() on the host's context is needed for setup.
        owned.scene = gl.getUniformLocation(owned.program, 'scene');
        return owned;
    } catch (failure) {
        owned.close();
        throw failure;
    }
}""")
