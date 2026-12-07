package com.paipiange.dancecore.engine

import com.paipiange.dancecore.math.Bounds
import com.paipiange.dancecore.math.Vec2

/**
 * 舞台映射：根据整个动作的稳定包围盒求统一比例（不做每帧呼吸缩放），
 * 平移至舞台中心，保留源宽高比。输出为动作归一化坐标 → 舞台 px。
 */
data class StageTransform(val scale: Float, val offsetX: Float, val offsetY: Float) {
    fun mapX(x: Float): Float = offsetX + x * scale
    fun mapY(y: Float): Float = offsetY + y * scale
    fun map(p: Vec2): Vec2 = Vec2(mapX(p.x), mapY(p.y))
}

object StageMapper {

    /**
     * @param motionBounds 动作稳定包围盒（归一化）
     * @param stageW/stateH 可用舞台（px）
     * @param stageScale 用户舞台占比 0.4..0.85
     * @param iconMarginNormalized 最大图标半径的安全边距（归一化单位）
     */
    fun compute(
        motionBounds: Bounds,
        stageW: Float,
        stageH: Float,
        stageScale: Float,
        iconMarginNormalized: Float
    ): StageTransform {
        require(stageW > 0f && stageH > 0f) { "舞台尺寸非法 $stageW x $stageH" }
        var b = motionBounds
        if (!b.isValid()) b = Bounds(0.3f, 0.1f, 0.7f, 0.8f)
        b = b.expanded(iconMarginNormalized.coerceAtLeast(0f))
        val bw = b.width.coerceAtLeast(0.01f)
        val bh = b.height.coerceAtLeast(0.01f)
        val s = stageScale.coerceIn(0.1f, 1f)
        val scale = minOf(stageW / bw, stageH / bh) * s
        val offsetX = (stageW - bw * scale) * 0.5f - b.minX * scale
        val offsetY = (stageH - bh * scale) * 0.5f - b.minY * scale
        return StageTransform(scale, offsetX, offsetY)
    }

    /** 安全保护：整体平移使内容回到舞台内（不逐点 clamp 以免骨架变形）。 */
    fun ensureInside(t: StageTransform, stageW: Float, stageH: Float, contentBounds: Bounds): StageTransform {
        val minX = t.mapX(contentBounds.minX)
        val maxX = t.mapX(contentBounds.maxX)
        val minY = t.mapY(contentBounds.minY)
        val maxY = t.mapY(contentBounds.maxY)
        var dx = 0f
        var dy = 0f
        if (minX < 0f) dx = -minX
        if (maxX > stageW) dx = stageW - maxX
        if (minY < 0f) dy = -minY
        if (maxY > stageH) dy = stageH - maxY
        return if (dx == 0f && dy == 0f) t
        else StageTransform(t.scale, t.offsetX + dx, t.offsetY + dy)
    }
}
