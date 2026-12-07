package com.paipiange.mobiledance.home

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import com.paipiange.dancecore.engine.MotionSampler
import com.paipiange.dancecore.model.Joint
import com.paipiange.dancecore.model.MotionClip
import com.paipiange.dancecore.model.SkeletonPose

/**
 * 舞蹈中的姿势小预览：按当前剪辑时间采样骨骼并画火柴人（含球轨迹）。
 * 复用单例 SkeletonPose，逐帧零分配；剪辑切换时重建采样器。
 */
class MotionPreviewView(context: Context) : View(context) {

    private var sampler: MotionSampler? = null
    private var clip: MotionClip? = null
    private var time = -1f
    private val pose = SkeletonPose()

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(201, 184, 255)
        style = Paint.Style.STROKE
        strokeWidth = dp(2.5f)
        strokeCap = Paint.Cap.ROUND
    }
    private val faintLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(140, 201, 184, 255)
        style = Paint.Style.STROKE
        strokeWidth = dp(1.5f)
        strokeCap = Paint.Cap.ROUND
    }
    private val jointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val ballPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 171, 64)
        style = Paint.Style.FILL
    }
    private val ballStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 220, 160)
        style = Paint.Style.STROKE
        strokeWidth = dp(1.5f)
    }

    fun setClip(c: MotionClip?) {
        if (clip === c) return
        clip = c
        sampler = c?.let { MotionSampler(it) }
        time = -1f
        invalidate()
    }

    fun setTime(t: Float) {
        if (time != t) {
            time = t
            invalidate()
        }
    }

    fun clear() {
        setClip(null)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val c = clip ?: return
        val sm = sampler ?: return
        val t = if (time >= 0f) time else 0f
        sm.sample(t, pose)

        val b = c.bounds.expanded(0.02f)
        if (!b.isValid() || b.width <= 0f || b.height <= 0f) return
        val pad = dp(8f)
        val availW = (width - pad * 2).coerceAtLeast(1f)
        val availH = (height - pad * 2).coerceAtLeast(1f)
        val s = (availW / b.width).coerceAtMost(availH / b.height)
        val ox = pad + (availW - b.width * s) * 0.5f
        val oy = pad + (availH - b.height * s) * 0.5f

        fun px(x: Float) = (x - b.minX) * s + ox
        fun py(y: Float) = (y - b.minY) * s + oy
        fun line(a: Joint, bj: Joint, paint: Paint) {
            if (!pose.jointPresent(a) || !pose.jointPresent(bj)) return
            canvas.drawLine(px(pose.xs[a.ordinal]), py(pose.ys[a.ordinal]),
                px(pose.xs[bj.ordinal]), py(pose.ys[bj.ordinal]), paint)
        }
        fun jointDot(j: Joint, r: Float) {
            if (!pose.jointPresent(j)) return
            canvas.drawCircle(px(pose.xs[j.ordinal]), py(pose.ys[j.ordinal]), r, jointPaint)
        }

        // 躯干与四肢（耳部连线用淡色）
        line(Joint.NOSE, Joint.NECK, linePaint)
        line(Joint.NECK, Joint.ROOT, linePaint)
        line(Joint.NECK, Joint.LSHO, linePaint)
        line(Joint.LSHO, Joint.LELB, linePaint)
        line(Joint.LELB, Joint.LWRI, linePaint)
        line(Joint.NECK, Joint.RSHO, linePaint)
        line(Joint.RSHO, Joint.RELB, linePaint)
        line(Joint.RELB, Joint.RWRI, linePaint)
        line(Joint.ROOT, Joint.LHIP, linePaint)
        line(Joint.LHIP, Joint.LKNE, linePaint)
        line(Joint.LKNE, Joint.LANK, linePaint)
        line(Joint.ROOT, Joint.RHIP, linePaint)
        line(Joint.RHIP, Joint.RKNE, linePaint)
        line(Joint.RKNE, Joint.RANK, linePaint)
        line(Joint.LSHO, Joint.RSHO, faintLinePaint)
        line(Joint.LHIP, Joint.RHIP, faintLinePaint)
        line(Joint.NOSE, Joint.LEAR, faintLinePaint)
        line(Joint.NOSE, Joint.REAR, faintLinePaint)

        // 球（按可见度淡入淡出）
        if (pose.hasBall && pose.ballVisibility > 0.04f) {
            val r = (pose.ballRadius * s).coerceAtLeast(dp(2f))
            ballPaint.alpha = (pose.ballVisibility * 255).toInt().coerceIn(0, 255)
            ballStrokePaint.alpha = ballPaint.alpha
            canvas.drawCircle(px(pose.ballX), py(pose.ballY), r, ballPaint)
            canvas.drawCircle(px(pose.ballX), py(pose.ballY), r, ballStrokePaint)
        }

        // 关节点（头颈髋略大）
        jointDot(Joint.NOSE, dp(2.6f))
        jointDot(Joint.NECK, dp(2.2f))
        jointDot(Joint.ROOT, dp(2.2f))
        for (j in listOf(Joint.LSHO, Joint.RSHO, Joint.LELB, Joint.RELB,
                Joint.LWRI, Joint.RWRI, Joint.LHIP, Joint.RHIP,
                Joint.LKNE, Joint.RKNE, Joint.LANK, Joint.RANK)) {
            jointDot(j, dp(1.8f))
        }
    }

    private fun dp(v: Number): Float = v.toFloat() * resources.displayMetrics.density
}
