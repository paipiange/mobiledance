package com.paipiange.mobiledance.dance

import android.view.Choreographer

/**
 * Choreographer 帧调度（主线程构造）。
 * generation + posted 标记保证每代至多一个待执行 callback：
 * render 内 stop 后立刻 start 不会产生重复 post；异常分支真正停止并回调复位。
 */
class FrameScheduler(
    private val render: (Long) -> Unit,
    private val onRenderError: (Exception) -> Unit
) : Choreographer.FrameCallback {

    private val choreographer = Choreographer.getInstance()
    private var generation = 0
    private var postedGeneration = -1
    private var lastRenderNanos = 0L

    /** 省电档：小于该间隔的 vsync 只转发不渲染（0 = 每帧渲染，约 60FPS）。 */
    var frameIntervalNanos: Long = 0L

    val running: Boolean get() = postedGeneration >= 0

    fun start() {
        if (running) return
        lastRenderNanos = 0L
        postedGeneration = generation
        choreographer.postFrameCallback(this)
    }

    fun stop() {
        postedGeneration = -1
        generation++
        choreographer.removeFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (postedGeneration < 0) return
        val g = postedGeneration
        postedGeneration = -1
        val interval = frameIntervalNanos
        if (interval > 0 && lastRenderNanos != 0L &&
            frameTimeNanos - lastRenderNanos < interval
        ) {
            repostIfCurrent(g)
            return
        }
        lastRenderNanos = frameTimeNanos
        try {
            render(frameTimeNanos)
        } catch (e: Exception) {
            stop()
            onRenderError(e)
            return
        }
        repostIfCurrent(g)
    }

    private fun repostIfCurrent(g: Int) {
        if (g == generation) {
            postedGeneration = g
            choreographer.postFrameCallback(this)
        }
    }
}
