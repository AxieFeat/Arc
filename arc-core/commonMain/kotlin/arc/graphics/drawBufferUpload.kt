package arc.graphics

import arc.graphics.vertex.VertexArrayBuffer
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexConsumer

/**
 * Takes ownership of this temporary writer, appends [write], uploads once, then closes the writer.
 * The caller owns the returned vertex buffer. If writing, uploading or closing fails, no uploaded
 * buffer is returned; the primary failure is preserved and any cleanup failure is suppressed.
 *
 * @param write Vertex attributes to append before the upload; omit when the vertices are already written.
 * @return Newly uploaded buffer, independent of the closed writer.
 */
inline fun DrawBuffer.buildAndClose(write: VertexConsumer.() -> Unit = {}): VertexBuffer = closeAfterUpload {
    write()
    build()
}

/**
 * Like [buildAndClose], but uploads a buffer with its vertex attribute layout.
 *
 * @param write Vertex attributes to append before the upload.
 * @return Newly uploaded vertex array owned by the caller.
 */
inline fun DrawBuffer.buildArrayAndClose(write: VertexConsumer.() -> Unit = {}): VertexArrayBuffer = closeAfterUpload {
    write()
    buildArray()
}

@PublishedApi
internal inline fun <T : VertexBuffer> DrawBuffer.closeAfterUpload(upload: DrawBuffer.() -> T): T {
    var uploaded: T? = null
    try {
        return use { writer -> writer.upload().also { uploaded = it } }
    } catch (failure: Throwable) {
        try {
            uploaded?.close()
        } catch (cleanupFailure: Throwable) {
            failure.addSuppressed(cleanupFailure)
        }
        throw failure
    }
}
