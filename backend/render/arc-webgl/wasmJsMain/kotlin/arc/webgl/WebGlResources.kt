@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgl

/** GPU objects owned by one linked renderer; frame state is borrowed separately. */
internal external interface WebGlResources : JsAny {

    val program: JsAny

    val array: JsAny

    val texture: JsAny

    val scene: JsAny?

    fun close()
}

@Suppress("UnusedParameter", "LongParameterList", "LongMethod") // JavaScript reads the parameters from the js expression.
internal fun allocateResources(
    gl: JsAny,
    vertex: String,
    fragment: String,
    vertices: JsAny,
    colors: JsAny,
    image: JsAny,
): WebGlResources = js("""{
    // DOM layout and video display sizes need not equal the pixels uploaded by texImage2D.
    // ImageBitmap, ImageData and canvas expose exact backing dimensions; DOM media may not.
    const browserSized = 'naturalWidth' in image || 'videoWidth' in image || 'codedWidth' in image;
    const width = image.width, height = image.height;
    if (!browserSized) {
        const maximum = gl.getParameter(gl.MAX_TEXTURE_SIZE);
        if (!Number.isInteger(width) || !Number.isInteger(height) || width < 1 || height < 1 || width > maximum || height > maximum) {
            throw Error('Image dimensions are outside the WebGL2 texture limits');
        }
    }

    let program, array, points, instances, texture;
    const required = (object, kind) => {
        if (!object) throw Error('Cannot create WebGL2 ' + kind);
        return object;
    };
    const close = () => {
        // Deleting another renderer must never unbind the replacement's program or vertex array.
        if (program && gl.getParameter(gl.CURRENT_PROGRAM) === program) gl.useProgram(null);
        if (array) gl.deleteVertexArray(array);
        if (points) gl.deleteBuffer(points);
        if (instances) gl.deleteBuffer(instances);
        if (texture) gl.deleteTexture(texture);
        if (program) gl.deleteProgram(program);
    };
    const attach = (type, source) => {
        const shader = required(gl.createShader(type), 'shader');
        try {
            gl.shaderSource(shader, source);
            gl.compileShader(shader);
            if (!gl.getShaderParameter(shader, gl.COMPILE_STATUS)) throw Error(gl.getShaderInfoLog(shader) || 'WebGL2 shader compilation failed');
            gl.attachShader(program, shader);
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
            gl.linkProgram(program);
            if (!gl.getProgramParameter(program, gl.LINK_STATUS)) throw Error(gl.getProgramInfoLog(program) || 'WebGL2 shader link failed');
        } finally {
            if (vs) { gl.detachShader(program, vs); gl.deleteShader(vs); }
            if (fs) { gl.detachShader(program, fs); gl.deleteShader(fs); }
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
            gl.bindVertexArray(array);
            upload(points, vertices);
            gl.enableVertexAttribArray(0);
            gl.vertexAttribPointer(0, 4, gl.FLOAT, false, 16, 0);
            upload(instances, colors);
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
            gl.texSubImage2D(gl.TEXTURE_2D, 0, 0, 0, gl.RGBA, gl.UNSIGNED_BYTE, image);
            return;
        }
        // Let the browser determine srcset/SVG/video backing pixels, then validate the resulting
        // image without consuming an unrelated error from the host or disturbing its draw FBO.
        gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA8, gl.RGBA, gl.UNSIGNED_BYTE, image);
        const previous = gl.getParameter(gl.READ_FRAMEBUFFER_BINDING);
        const check = required(gl.createFramebuffer(), 'image validation framebuffer');
        try {
            gl.bindFramebuffer(gl.READ_FRAMEBUFFER, check);
            gl.framebufferTexture2D(gl.READ_FRAMEBUFFER, gl.COLOR_ATTACHMENT0, gl.TEXTURE_2D, texture, 0);
            if (gl.checkFramebufferStatus(gl.READ_FRAMEBUFFER) !== gl.FRAMEBUFFER_COMPLETE) throw Error('WebGL2 image upload failed');
        } finally {
            gl.bindFramebuffer(gl.READ_FRAMEBUFFER, previous);
            gl.deleteFramebuffer(check);
        }
    };
    const uploadImage = () => {
        // TexImageSource already describes its stride. Only the 2D subrect, DOM conversion and PBO states matter here.
        const parameters = [gl.UNPACK_SKIP_PIXELS, gl.UNPACK_SKIP_ROWS, gl.UNPACK_FLIP_Y_WEBGL,
            gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, gl.UNPACK_COLORSPACE_CONVERSION_WEBGL];
        const defaults = [0, 0, false, false, gl.BROWSER_DEFAULT_WEBGL];
        const saved = parameters.map(parameter => gl.getParameter(parameter));
        const bound = gl.getParameter(gl.TEXTURE_BINDING_2D);
        const unpack = gl.getParameter(gl.PIXEL_UNPACK_BUFFER_BINDING);
        try {
            gl.bindTexture(gl.TEXTURE_2D, texture);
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
        program = required(gl.createProgram(), 'program');
        link();
        array = required(gl.createVertexArray(), 'vertex array');
        points = required(gl.createBuffer(), 'vertex buffer');
        instances = required(gl.createBuffer(), 'instance buffer');
        texture = required(gl.createTexture(), 'texture');
        layout();
        uploadImage();
        if (gl.isContextLost()) throw Error('WebGL2 context lost during setup');
        // Sampler uniforms default to unit zero after link. No program bind or getError() on the host's context is needed for setup.
        return {program, array, texture, scene:gl.getUniformLocation(program, 'scene'), close};
    } catch (failure) {
        if (!gl.isContextLost()) close();
        throw failure;
    }
}""")
