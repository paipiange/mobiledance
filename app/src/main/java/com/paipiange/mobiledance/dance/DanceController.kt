package com.paipiange.mobiledance.dance

import android.graphics.Rect
import android.util.Log
import com.paipiange.dancecore.engine.DanceEngine
import com.paipiange.dancecore.model.MotionClip
import com.paipiange.dancecore.model.PoseBuffer
import com.paipiange.dancecore.tempo.TempoMath
import com.paipiange.mobiledance.home.IconView
import com.paipiange.mobiledance.home.WorkspacePageView
import com.paipiange.mobiledance.launcher.AppKey
import com.paipiange.mobiledance.storage.LauncherSettings
import kotlin.math.abs

enum class DanceState { IDLE, GATHERING, DANCING, PAUSED, RETURNING }

/** 顶栏 UI 状态（每次状态迁移回调一次，不逐帧调用）。 */
data class DanceUiState(
    val active: Boolean,
    val motionName: String = "",
    val speed: Float = 1f,
    val paused: Boolean = false
)

/**
 * 舞蹈状态机：IDLE → GATHERING → DANCING ↔ PAUSED → RETURNING → IDLE。
 * 所有状态变更主线程串行；每帧复用 PoseBuffer，不新建对象；
 * 参与图标实例从开始到结束不变（同一 View 移动，无副本）。
 * 任意异常/布局失效 → forceRestore()（幂等）。
 */
class DanceController(
    private val settingsProvider: () -> LauncherSettings,
    private val motionRepo: MotionAssetRepository,
    private val pageProvider: () -> WorkspacePageView?,
    private val stageProvider: () -> Pair<Int, Int>,
    private val launchApp: (AppKey, Rect) -> Unit,
    private val onUiState: (DanceUiState) -> Unit,
    private val onActiveChanged: (Boolean) -> Unit,
    private val onSpeedPersist: (Float) -> Unit,
    private val onToast: (String) -> Unit,
    private val toastStageNotReady: String,
    private val toastMotionUnavailable: String,
    private val toastNotEnoughIcons: (Int) -> String,
    private val onPreviewFrame: ((MotionClip, Float) -> Unit)? = null,
    private val onMotionPersist: (String) -> Unit = {}
) {

    companion object {
        private const val TAG = "DanceController"
        private const val GATHER_SEC = 0.65f
        private const val RETURN_SEC = 0.45f
        private const val MORPH_SEC = 0.6f
        private const val MAX_FRAME_DT = 0.1f
        private const val LOW_ALPHA = 0.3f
        private const val REDUCE_MOTION_INTERVAL_NANOS = 33_000_000L
    }

    private class Session(
        var clip: MotionClip,
        var engine: DanceEngine,
        /** 全部参与图标（原始排序），跨剪辑切换时不变。 */
        val participants: List<IconView>,
        var bodyViews: List<IconView>,
        var ballView: IconView?,
        /** [i*2]=anchorX [i*2+1]=anchorY，顺序 = bodyViews + ball。 */
        var anchors: FloatArray,
        val current: PoseBuffer,
        val target: PoseBuffer,
        val fromPose: PoseBuffer,
        val anchorsPose: PoseBuffer,
        val stageW: Float,
        val stageH: Float,
        val iconW: Float
    )

    private var state = DanceState.IDLE
    private var session: Session? = null
    private var clipTime = 0f
    private var gatherElapsed = 0f
    private var returnElapsed = 0f
    private var lastFrameNanos = 0L
    private var speed = 1f

    /** 自动连播：playlist = 目录顺序动作 id；morph 平滑过渡到下一曲。 */
    private var autoPlay = false
    private var playlist: List<String> = emptyList()
    private var playlistIndex = -1
    private var morphing = false
    private var morphElapsed = 0f

    private val scheduler = FrameScheduler(
        render = { nanos -> onFrame(nanos) },
        onRenderError = { e ->
            Log.w(TAG, "帧渲染异常，强制复位", e)
            forceRestore()
        }
    )

    fun isActive(): Boolean = state != DanceState.IDLE

    private fun clipName(clip: MotionClip?): String =
        clip?.let { localizedMotionName(it.name, it.nameEn) } ?: ""

    // ---------- 状态机入口 ----------

    fun start() {
        if (state != DanceState.IDLE) return
        val page = pageProvider()
        if (page == null) {
            onToast(toastStageNotReady)
            return
        }
        val (sw, sh) = stageProvider()
        if (sw <= 0 || sh <= 0) {
            onToast(toastStageNotReady)
            return
        }
        val settings = settingsProvider()
        autoPlay = settings.autoPlay
        playlist = emptyList()
        playlistIndex = -1
        if (autoPlay) {
            val catalog = motionRepo.catalog()
            if (catalog.isEmpty()) {
                autoPlay = false
            } else {
                playlist = catalog.map { it.id }
                playlistIndex = playlist.indexOf(settings.motionId).let { if (it >= 0) it else 0 }
            }
        }
        val firstId = if (autoPlay) playlist[playlistIndex] else settings.motionId
        val clip = motionRepo.load(firstId)
        if (clip == null) {
            onToast(toastMotionUnavailable)
            return
        }
        val sorted = page.iconViews().sortedWith(
            compareBy({ page.cellOf(it.itemId)?.second ?: 0 },
                { page.cellOf(it.itemId)?.first ?: 0 })
        )
        val minTotal = if (clip.hasBall) 6 else 5
        if (sorted.size < minTotal) {
            onToast(toastNotEnoughIcons(minTotal))
            return
        }
        val wanted = settings.iconCount.coerceIn(minTotal, sorted.size)
        val participants = sorted.take(wanted)
        val ball = if (clip.hasBall) resolveBall(participants, settings.ballItemId) else null
        val body = if (ball != null) participants.filter { it !== ball } else participants
        val iconW = participants.map { it.imageSize().toFloat() }.average().toFloat()
        val engine = DanceEngine(
            clip, body.size,
            hasBallIcon = ball != null,
            stageW = sw.toFloat(), stageH = sh.toFloat(),
            stageScale = settings.stageScale,
            iconWidthPx = iconW
        )
        val total = engine.totalIcons
        val ordered = body + (ball?.let { listOf(it) } ?: emptyList())
        val anchors = FloatArray(total * 2)
        for ((i, v) in ordered.withIndex()) {
            anchors[i * 2] = v.left + v.imageCenterOffsetX()
            anchors[i * 2 + 1] = v.top + v.imageCenterOffsetY()
        }
        val current = PoseBuffer(total)
        val target = PoseBuffer(total)
        val fromPose = PoseBuffer(total)
        val anchorsPose = PoseBuffer(total)
        for (i in 0 until total) {
            fromPose.cx[i] = anchors[i * 2]
            fromPose.cy[i] = anchors[i * 2 + 1]
            fromPose.rotationDeg[i] = 0f
            fromPose.scale[i] = 1f
            anchorsPose.cx[i] = anchors[i * 2]
            anchorsPose.cy[i] = anchors[i * 2 + 1]
            anchorsPose.rotationDeg[i] = 0f
            anchorsPose.scale[i] = 1f
        }
        engine.sampleInto(0f, target)
        session = Session(clip, engine, participants, body, ball, anchors,
            current, target, fromPose, anchorsPose,
            sw.toFloat(), sh.toFloat(), iconW)
        clipTime = 0f
        gatherElapsed = 0f
        morphing = false
        morphElapsed = 0f
        lastFrameNanos = 0L
        speed = settings.speed
        state = DanceState.GATHERING
        onActiveChanged(true)
        onUiState(DanceUiState(active = true, motionName = clipName(clip), speed = speed, paused = false))
        onPreviewFrame?.invoke(clip, 0f)
        scheduler.start()
    }

    fun stop() {
        val s = session ?: return
        if (state == DanceState.RETURNING) {
            forceRestore()
            return
        }
        when (state) {
            DanceState.GATHERING, DanceState.DANCING, DanceState.PAUSED -> {
                s.fromPose.copyFrom(s.current)
                returnElapsed = 0f
                state = DanceState.RETURNING
                onUiState(DanceUiState(true, clipName(s.clip), speed, paused = false))
                scheduler.start()
            }
            else -> {}
        }
    }

    fun togglePause() {
        when (state) {
            DanceState.DANCING -> {
                state = DanceState.PAUSED
                scheduler.stop()
                onUiState(DanceUiState(true, clipName(session?.clip), speed, paused = true))
            }
            DanceState.PAUSED -> {
                state = DanceState.DANCING
                lastFrameNanos = 0L
                onUiState(DanceUiState(true, clipName(session?.clip), speed, paused = false))
                scheduler.start()
            }
            else -> {}
        }
    }

    fun cycleSpeed() {
        val steps = floatArrayOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val cur = settingsProvider().speed
        val next = steps.firstOrNull { it > cur + 1e-3f } ?: steps[0]
        speed = next
        onSpeedPersist(next)
        onUiState(DanceUiState(true, clipName(session?.clip), next, state == DanceState.PAUSED))
    }

    /** 强制复位：幂等，任何状态可调用；清零所有参与 View 的变换。 */
    fun forceRestore() {
        val s = session
        val wasActive = state != DanceState.IDLE
        session = null
        state = DanceState.IDLE
        scheduler.stop()
        lastFrameNanos = 0L
        clipTime = 0f
        gatherElapsed = 0f
        returnElapsed = 0f
        autoPlay = false
        playlist = emptyList()
        playlistIndex = -1
        morphing = false
        morphElapsed = 0f
        if (s != null) restoreViews(s)
        if (wasActive) {
            onActiveChanged(false)
            onUiState(DanceUiState(active = false))
        }
    }

    /** 舞蹈中点击图标：先复位，再启动真实 App（表演锁时不启动，D05）。 */
    fun onIconClicked(view: IconView) {
        if (state == DanceState.IDLE) return
        if (settingsProvider().performanceLock) return
        val key = view.appKey
        val bounds = view.transformedBoundsInWindow()
        forceRestore()
        if (key != null) launchApp(key, bounds)
    }

    fun onPageChangeRequested() {
        if (isActive()) forceRestore()
    }

    fun stopForDrawer() {
        if (isActive()) forceRestore()
    }

    // ---------- 帧循环 ----------

    private fun onFrame(frameTimeNanos: Long) {
        val s = session
        if (s == null || !validateSession(s)) {
            forceRestore()
            return
        }
        scheduler.frameIntervalNanos =
            if (settingsProvider().reduceMotion) REDUCE_MOTION_INTERVAL_NANOS else 0L
        syncSpeedFromSettings(s)
        val dt = computeDt(frameTimeNanos)
        when (state) {
            DanceState.GATHERING -> {
                gatherElapsed += dt
                val u = smoothstep(gatherElapsed / GATHER_SEC)
                s.current.lerpInto(s.fromPose, s.target, u)
                applyPose(s, s.current)
                if (u >= 1f) {
                    state = DanceState.DANCING
                    lastFrameNanos = 0L
                }
            }
            DanceState.DANCING -> {
                val st = settingsProvider()
                val factor = TempoMath.factorFor(st.fixedBpm.toFloat(), s.clip.referenceBpm)
                val adv = dt * st.speed * factor
                clipTime += adv
                s.engine.advanceSpin(dt * st.speed)
                s.engine.sampleInto(clipTime, s.target)
                if (morphing) {
                    morphElapsed += dt
                    val u = smoothstep(morphElapsed / MORPH_SEC)
                    s.current.lerpInto(s.fromPose, s.target, u)
                    if (u >= 1f) {
                        morphing = false
                        s.current.copyFrom(s.target)
                    }
                } else {
                    s.current.copyFrom(s.target)
                }
                applyPose(s, s.current)
                onPreviewFrame?.invoke(s.clip, clipTime)
                if (autoPlay && clipTime >= s.clip.durationSec) {
                    advanceToNextClip(s, clipTime - s.clip.durationSec)
                }
            }
            DanceState.RETURNING -> {
                returnElapsed += dt
                val u = smoothstep(returnElapsed / RETURN_SEC)
                s.current.lerpInto(s.fromPose, s.anchorsPose, u)
                applyPose(s, s.current)
                if (u >= 1f) finishRestore()
            }
            else -> {}
        }
    }

    private fun finishRestore() {
        val s = session
        session = null
        state = DanceState.IDLE
        scheduler.stop()
        if (s != null) restoreViews(s)
        onActiveChanged(false)
        onUiState(DanceUiState(active = false))
    }

    // ---------- 自动连播：剪辑切换 ----------

    /** 当前剪辑播完一轮 → 顺序切换到下一曲（跳过无法加载的，绕圈；无可用则继续循环当前）。 */
    private fun advanceToNextClip(s: Session, leftover: Float) {
        if (playlist.isEmpty()) return
        val start = playlistIndex
        repeat(playlist.size) {
            playlistIndex = (playlistIndex + 1) % playlist.size
            if (playlistIndex == start) return
            val next = motionRepo.load(playlist[playlistIndex]) ?: return@repeat
            switchClip(s, next, leftover)
            return
        }
    }

    /** 顶栏「下一个」：手动跳到目录顺序的下一曲（单曲与连播模式均可；仅跳舞中生效）。 */
    fun nextClip() {
        val s = session ?: return
        if (state != DanceState.DANCING) return
        if (playlist.isEmpty()) {
            val catalog = motionRepo.catalog()
            if (catalog.isEmpty()) return
            playlist = catalog.map { it.id }
            playlistIndex = playlist.indexOf(s.clip.id).let { if (it >= 0) it else 0 }
        }
        val start = playlistIndex
        repeat(playlist.size) {
            playlistIndex = (playlistIndex + 1) % playlist.size
            if (playlistIndex == start) return
            val next = motionRepo.load(playlist[playlistIndex]) ?: return@repeat
            switchClip(s, next, 0f)
            onMotionPersist(next.id)
            return
        }
    }

    /**
     * 换曲：同一批 View 复用，重新分配身体/球与槽位，锚点不变（View 的 left/top
     * 不受变换影响）；从当前显示姿态 morph 到新曲首姿态，避免跳变。
     */
    private fun switchClip(s: Session, next: MotionClip, leftover: Float) {
        val st = settingsProvider()
        val participants = s.participants
        val ball = if (next.hasBall) resolveBall(participants, st.ballItemId) else null
        val body = if (ball != null) participants.filter { it !== ball } else participants
        val ordered = body + (ball?.let { listOf(it) } ?: emptyList())
        val engine = DanceEngine(
            next, body.size,
            hasBallIcon = ball != null,
            stageW = s.stageW, stageH = s.stageH,
            stageScale = st.stageScale,
            iconWidthPx = s.iconW
        )
        val anchors = FloatArray(ordered.size * 2)
        for ((i, v) in ordered.withIndex()) {
            anchors[i * 2] = v.left + v.imageCenterOffsetX()
            anchors[i * 2 + 1] = v.top + v.imageCenterOffsetY()
        }
        s.fromPose.copyFrom(s.current)
        s.clip = next
        s.engine = engine
        s.bodyViews = body
        s.ballView = ball
        s.anchors = anchors
        for (i in ordered.indices) {
            s.anchorsPose.cx[i] = anchors[i * 2]
            s.anchorsPose.cy[i] = anchors[i * 2 + 1]
            s.anchorsPose.rotationDeg[i] = 0f
            s.anchorsPose.scale[i] = 1f
        }
        for (v in body) v.interactionBlocked = false
        morphing = true
        morphElapsed = 0f
        clipTime = leftover.coerceAtLeast(0f)
        s.engine.sampleInto(clipTime, s.target)
        onUiState(DanceUiState(active = true, motionName = clipName(next), speed = speed, paused = false))
        onPreviewFrame?.invoke(next, clipTime)
    }

    private fun syncSpeedFromSettings(s: Session) {
        val st = settingsProvider()
        if (abs(st.speed - speed) > 1e-3f) {
            speed = st.speed
            onUiState(DanceUiState(true, clipName(s.clip), speed, state == DanceState.PAUSED))
        }
    }

    private fun computeDt(frameTimeNanos: Long): Float {
        if (lastFrameNanos == 0L) {
            lastFrameNanos = frameTimeNanos
            return 0f
        }
        val dt = ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, MAX_FRAME_DT)
        lastFrameNanos = frameTimeNanos
        return dt
    }

    private fun validateSession(s: Session): Boolean {
        for (v in s.bodyViews) {
            if (v.parent == null || v.width <= 0) return false
        }
        val b = s.ballView
        return b == null || (b.parent != null && b.width > 0)
    }

    // ---------- 姿态应用与复位（pivot/anchor 统一为图标图像中心） ----------

    private fun applyPose(s: Session, buf: PoseBuffer) {
        for (i in s.bodyViews.indices) {
            applyViewPose(s.bodyViews[i], buf, i, s.anchors)
        }
        val ball = s.ballView
        if (ball != null) {
            val i = s.bodyViews.size
            applyViewPose(ball, buf, i, s.anchors)
            ball.interactionBlocked = buf.alpha[i] < LOW_ALPHA
        }
    }

    private fun applyViewPose(v: IconView, buf: PoseBuffer, i: Int, anchors: FloatArray) {
        v.pivotX = v.imageCenterOffsetX()
        v.pivotY = v.imageCenterOffsetY()
        v.translationX = buf.cx[i] - anchors[i * 2]
        v.translationY = buf.cy[i] - anchors[i * 2 + 1]
        v.rotation = buf.rotationDeg[i]
        v.scaleX = buf.scale[i]
        v.scaleY = buf.scale[i]
        v.alpha = buf.alpha[i]
    }

    private fun restoreViews(s: Session) {
        for (v in s.bodyViews) restoreView(v)
        s.ballView?.let { restoreView(it) }
    }

    private fun restoreView(v: IconView) {
        v.translationX = 0f
        v.translationY = 0f
        v.rotation = 0f
        v.scaleX = 1f
        v.scaleY = 1f
        v.alpha = 1f
        v.translationZ = 0f
        v.pivotX = v.width * 0.5f
        v.pivotY = v.height * 0.5f
        v.interactionBlocked = false
    }

    private fun resolveBall(participants: List<IconView>, ballItemId: String?): IconView? {
        if (ballItemId != null) {
            participants.firstOrNull { it.itemId == ballItemId }?.let { return it }
        }
        return participants.lastOrNull()
    }

    private fun smoothstep(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }
}
