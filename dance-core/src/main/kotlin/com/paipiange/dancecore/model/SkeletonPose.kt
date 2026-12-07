package com.paipiange.dancecore.model

import com.paipiange.dancecore.math.Bounds

/**
 * 采样输出骨骼：预分配数组，避免每帧分配对象。
 * 缺失关节 confidence=0，位置为回退值。
 */
class SkeletonPose {
    val xs = FloatArray(Joint.COUNT)
    val ys = FloatArray(Joint.COUNT)
    val conf = FloatArray(Joint.COUNT)

    var ballX = 0f
    var ballY = 0f
    var ballRadius = 0f
    var ballVisibility = 0f
    var hasBall = false

    fun setJoint(j: Joint, x: Float, y: Float, confidence: Float) {
        xs[j.ordinal] = x
        ys[j.ordinal] = y
        conf[j.ordinal] = confidence
    }

    fun getJoint(j: Joint): JointPoint = JointPoint(xs[j.ordinal], ys[j.ordinal], conf[j.ordinal])

    fun jointPresent(j: Joint): Boolean = conf[j.ordinal] > 0f

    fun copyFrom(o: SkeletonPose) {
        System.arraycopy(o.xs, 0, xs, 0, Joint.COUNT)
        System.arraycopy(o.ys, 0, ys, 0, Joint.COUNT)
        System.arraycopy(o.conf, 0, conf, 0, Joint.COUNT)
        ballX = o.ballX; ballY = o.ballY; ballRadius = o.ballRadius
        ballVisibility = o.ballVisibility; hasBall = o.hasBall
    }

    fun boundsWithBall(): Bounds {
        var b = Bounds.EMPTY
        for (i in 0 until Joint.COUNT) {
            if (conf[i] <= 0f) continue
            b = b.union(Bounds(xs[i], ys[i], xs[i], ys[i]))
        }
        if (hasBall) {
            b = b.union(Bounds(ballX - ballRadius, ballY - ballRadius,
                ballX + ballRadius, ballY + ballRadius))
        }
        return b
    }
}
