package com.paipiange.dancecore.engine

import com.paipiange.dancecore.math.Bounds
import com.paipiange.dancecore.math.Vec2
import com.paipiange.dancecore.model.Joint
import com.paipiange.dancecore.model.MotionClip
import com.paipiange.dancecore.model.PoseBuffer
import com.paipiange.dancecore.model.SkeletonPose
import kotlin.math.atan2
import kotlin.math.min

/**
 * 编舞核心：骨骼采样 → 槽位几何 → 舞台映射 → PoseBuffer。
 * 会话期间零对象分配（除首次构造）；所有图标实例不变，只输出变换。
 *
 * @param bodyIconCount 身体图标数（不含球）
 * @param hasBallIcon 是否有独立篮球图标（最后一个参与项为球）
 * @param stageW/H 舞台 px
 * @param stageScale 用户舞台占比
 * @param iconWidthPx 图标基准宽度（用于 baseScale 计算）
 */
class DanceEngine(
    clip: MotionClip,
    bodyIconCount: Int,
    val hasBallIcon: Boolean,
    stageW: Float,
    stageH: Float,
    stageScale: Float,
    iconWidthPx: Float
) {

    val sampler = MotionSampler(clip)
    val totalIcons: Int = bodyIconCount + if (hasBallIcon) 1 else 0

    /** 槽位计划（会话内固定）。 */
    val slots: List<Slot> = IconAssignment.planFor(bodyIconCount)

    /** 每个槽的图标基准缩放（头部略大、肢体略小）。 */
    private val slotScales: FloatArray = FloatArray(slots.size) { i ->
        when (slots[i]) {
            Slot.HEAD, Slot.HEAD2 -> 1.0f
            Slot.TORSO, Slot.TORSO2, Slot.TORSO3, Slot.TORSO4, Slot.TORSO5, Slot.TORSO6 -> 0.92f
            Slot.SHO_L, Slot.SHO_R, Slot.HIP_L, Slot.HIP_R -> 0.8f
            else -> 0.85f
        }
    }

    /** 躯干槽的脊柱插值位置（按躯干槽数量均分，1..n/(n+1)）。 */
    private val torsoOrder = slots.mapIndexedNotNull { i, s ->
        if (s.name.startsWith("TORSO")) i else null
    }

    private val stage: StageTransform
    private val skeleton = SkeletonPose()
    private var spinDeg = 0f
    private val iconWidthPx = iconWidthPx

    /** 图标基准缩放（由数量与舞台决定，保证可点击性）。 */
    val baseScale: Float

    init {
        require(totalIcons >= 5) { "参与图标不足" }
        val marginNorm = 0.03f
        stage = StageMapper.compute(clip.bounds, stageW, stageH, stageScale, marginNorm)
        val diameter = min(stageW, stageH) / (4.5f + totalIcons * 0.45f)
        baseScale = (diameter / iconWidthPx.coerceAtLeast(1f)).coerceIn(0.4f, 1.0f)
    }

    /**
     * 采样一帧并写入 PoseBuffer。
     * @param clipTime 已考虑速度与节奏因子的剪辑时间（秒）
     */
    fun sampleInto(clipTime: Float, out: PoseBuffer) {
        require(out.capacity >= totalIcons) { "PoseBuffer 容量不足" }
        sampler.sample(clipTime, skeleton)
        var idx = 0
        for (i in slots.indices) {
            val (x, y, rot) = slotGeometry(slots[i], i)
            out.cx[idx] = stage.mapX(x)
            out.cy[idx] = stage.mapY(y)
            out.rotationDeg[idx] = rot
            out.scale[idx] = baseScale * slotScales[i]
            out.alpha[idx] = 1f
            idx++
        }
        if (hasBallIcon) {
            if (skeleton.hasBall) {
                out.cx[idx] = stage.mapX(skeleton.ballX)
                out.cy[idx] = stage.mapY(skeleton.ballY)
                val ballScale = (skeleton.ballRadius * 2f * stage.scale / iconWidthPx)
                    .coerceIn(0.25f, 1.6f)
                out.scale[idx] = ballScale
                out.alpha[idx] = skeleton.ballVisibility.coerceIn(0f, 1f)
                out.rotationDeg[idx] = spinDeg
            } else {
                // 无球轨迹帧：球图标留在原位附近（alpha 稍降）
                out.cx[idx] = stage.mapX(0.62f)
                out.cy[idx] = stage.mapY(0.3f)
                out.scale[idx] = baseScale
                out.alpha[idx] = 0.25f
                out.rotationDeg[idx] = 0f
            }
            idx++
        }
    }

    /** 推进球自转（由外部每帧调用，传秒）。 */
    fun advanceSpin(dt: Float) {
        spinDeg = (spinDeg + dt * 540f) % 360f
    }

    /** 槽位几何：返回（归一化 x, y, 旋转角）。 */
    private fun slotGeometry(slot: Slot, slotIndex: Int): Triple<Float, Float, Float> {
        fun mid(a: Joint, b: Joint): Vec2 {
            val pa = skeleton.getJoint(a)
            val pb = skeleton.getJoint(b)
            return Vec2((pa.x + pb.x) * 0.5f, (pa.y + pb.y) * 0.5f)
        }
        fun point(j: Joint): Vec2 = skeleton.getJoint(j).let { Vec2(it.x, it.y) }
        fun angleOf(a: Vec2, b: Vec2): Float {
            val dx = b.x - a.x
            val dy = b.y - a.y
            var deg = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat() + 90f
            deg = ((deg + 180f) % 360f + 360f) % 360f - 180f
            return deg.coerceIn(-75f, 75f)
        }
        return when (slot) {
            Slot.HEAD -> {
                val p = mid(Joint.NOSE, Joint.NECK)
                Triple(p.x, p.y, 0f)
            }
            Slot.HEAD2 -> {
                val nose = point(Joint.NOSE)
                val neck = point(Joint.NECK)
                Triple(nose.x + (neck.x - nose.x) * 0.25f,
                    nose.y + (neck.y - nose.y) * 0.25f, 0f)
            }
            Slot.TORSO, Slot.TORSO2, Slot.TORSO3, Slot.TORSO4, Slot.TORSO5, Slot.TORSO6 -> {
                val order = torsoOrder.indexOf(slotIndex)
                val f = if (order >= 0) (order + 1).toFloat() / (torsoOrder.size + 1) else 0.5f
                val neck = point(Joint.NECK)
                val root = point(Joint.ROOT)
                Triple(neck.x + (root.x - neck.x) * f, neck.y + (root.y - neck.y) * f, 0f)
            }
            Slot.ARM_L -> segment(Joint.LSHO, Joint.LWRI)
            Slot.ARM_R -> segment(Joint.RSHO, Joint.RWRI)
            Slot.ARM_L_U -> segment(Joint.LSHO, Joint.LELB)
            Slot.ARM_L_M -> segment(Joint.LELB, Joint.LWRI)
            Slot.ARM_L_L -> { val p = point(Joint.LWRI); Triple(p.x, p.y, 0f) }
            Slot.ARM_R_U -> segment(Joint.RSHO, Joint.RELB)
            Slot.ARM_R_M -> segment(Joint.RELB, Joint.RWRI)
            Slot.ARM_R_L -> { val p = point(Joint.RWRI); Triple(p.x, p.y, 0f) }
            Slot.LEG_L -> segment(Joint.LHIP, Joint.LANK)
            Slot.LEG_R -> segment(Joint.RHIP, Joint.RANK)
            Slot.LEG_L_U -> segment(Joint.LHIP, Joint.LKNE)
            Slot.LEG_L_M -> segment(Joint.LKNE, Joint.LANK)
            Slot.LEG_L_L -> { val p = point(Joint.LANK); Triple(p.x, p.y, 0f) }
            Slot.LEG_R_U -> segment(Joint.RHIP, Joint.RKNE)
            Slot.LEG_R_M -> segment(Joint.RKNE, Joint.RANK)
            Slot.LEG_R_L -> { val p = point(Joint.RANK); Triple(p.x, p.y, 0f) }
            Slot.LEG_C -> segment(mid(Joint.LHIP, Joint.RHIP), mid(Joint.LANK, Joint.RANK))
            Slot.SHO_L -> { val p = point(Joint.LSHO); Triple(p.x, p.y, 0f) }
            Slot.SHO_R -> { val p = point(Joint.RSHO); Triple(p.x, p.y, 0f) }
            Slot.HIP_L -> { val p = point(Joint.LHIP); Triple(p.x, p.y, 0f) }
            Slot.HIP_R -> { val p = point(Joint.RHIP); Triple(p.x, p.y, 0f) }
        }
    }

    private fun segment(a: Joint, b: Joint): Triple<Float, Float, Float> {
        val pa = skeleton.getJoint(a)
        val pb = skeleton.getJoint(b)
        val mx = (pa.x + pb.x) * 0.5f
        val my = (pa.y + pb.y) * 0.5f
        var deg = Math.toDegrees(
            atan2((pb.y - pa.y).toDouble(), (pb.x - pa.x).toDouble())
        ).toFloat() + 90f
        deg = ((deg + 180f) % 360f + 360f) % 360f - 180f
        return Triple(mx, my, deg.coerceIn(-75f, 75f))
    }

    private fun segment(from: Vec2, to: Vec2): Triple<Float, Float, Float> {
        val mx = (from.x + to.x) * 0.5f
        val my = (from.y + to.y) * 0.5f
        var deg = Math.toDegrees(atan2((to.y - from.y).toDouble(), (to.x - from.x).toDouble()))
            .toFloat() + 90f
        deg = ((deg + 180f) % 360f + 360f) % 360f - 180f
        return Triple(mx, my, deg.coerceIn(-75f, 75f))
    }
}
