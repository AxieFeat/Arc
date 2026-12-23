package arc.window.android

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import arc.ArcSession
import arc.window.SurfaceHost
import arc.window.WindowEvents
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.IOException
import kotlin.coroutines.CoroutineContext

/**
 * A SurfaceView borrows its holder surface only between matching callbacks.
 */
class AndroidSurfaceView(
    context: Context,
    private val open: (Surface, WindowEvents) -> AndroidRenderer,
    private val onFailure: (Throwable) -> Unit = { throw it }
) : SurfaceView(context), SurfaceHolder.Callback, AutoCloseable {

    private val thread = HandlerThread("Arc renderer").apply { start() }
    private val render = Handler(thread.looper)
    private val scope = CoroutineScope(object : CoroutineDispatcher() {

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            render.post(block)
        }
    })
    private val events = WindowEvents()
    private val gate = Any()
    private val host = Host()
    private var session: ArcSession? = null
    private var closed = false
    private val input = AndroidSurfaceInput(this, render, events) { closed }

    init {
        isFocusableInTouchMode = true
        holder.addCallback(this)
        scope.launch {
            val current = ArcSession.create(host) { callback ->
                AndroidScheduler().schedule { time ->
                    try {
                        synchronized(gate) { callback.onFrame(time) }
                    } catch (failure: IllegalStateException) {
                        failed(failure)
                    } catch (failure: IOException) {
                        failed(failure)
                    } catch (failure: LinkageError) {
                        failed(failure)
                    }
                }
            }
            session = current
            current.onFrame { frame ->
                events.drainAutomatically()
                checkNotNull(host.renderer).draw(frame)
            }
            current.start()
        }
    }

    private fun failed(failure: Throwable) {
        session?.close()
        synchronized(gate) { host.deferRetirement() }
        post {
            if (!closed) {
                close()
                onFailure(failure)
            }
        }
    }

    private inner class Host : SurfaceHost {

        var renderer: AndroidRenderer? = null
        var surface: Surface? = null
        var resumed = false
        override var surfaceGeneration = 0L
        override var deviceGeneration = 0L
        override var width = 0
        override var height = 0
        override val isAvailable get() = resumed && surface?.isValid == true

        override fun beginFrame() {
            if (renderer == null) {
                renderer = open(checkNotNull(surface), events)
                deviceGeneration++
            }
        }

        override fun endFrame() {
            if (!checkNotNull(renderer).present()) deferRetirement()
        }

        fun deferRetirement() {
            val old = renderer ?: return
            renderer = null
            render.postAtFrontOfQueue { old.close() }
        }

        fun retire() {
            val old = renderer ?: return
            renderer = null
            old.close()
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        synchronized(gate) {
            if (closed) return
            host.surface = holder.surface
            host.surfaceGeneration++
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        synchronized(gate) {
            if (closed || host.surface == null) return
            if (host.width != width || host.height != height) {
                host.surfaceGeneration++
                host.deferRetirement()
            }
            host.width = width
            host.height = height
        }
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        synchronized(gate) {
            host.surface = null
            host.width = 0
            host.height = 0
            host.surfaceGeneration++
            host.deferRetirement()
        }
    }

    fun resume() {
        if (closed) return
        render.post {
            host.resumed = true
            session?.resume()
            input.focus(true)
        }
    }

    fun pause() {
        if (closed) return
        render.post {
            host.resumed = false
            session?.pause()
            input.focus(false)
        }
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!closed) render.post { input.focus(hasWindowFocus) }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean = input.onTouchEvent(event)

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection = input.onCreateInputConnection(outAttrs)

    override fun close() {
        if (closed) return
        closed = true
        holder.removeCallback(this)
        synchronized(gate) { host.surface = null }
        render.post {
            try {
                session?.close()
                session = null
                host.retire()
                events.close()
            } finally {
                scope.cancel()
                thread.quitSafely()
            }
        }
    }

}
