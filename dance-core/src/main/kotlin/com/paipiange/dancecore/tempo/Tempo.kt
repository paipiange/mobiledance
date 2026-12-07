package com.paipiange.dancecore.tempo

/** 当前节拍状态（主线程安全快照）。 */
data class TempoState(
    val bpm: Float,
    val confidence: Float,
    val factor: Float
)

interface TempoSource {
    fun currentState(): TempoState
}

object TempoMath {

    const val MIN_FACTOR = 0.75f
    const val MAX_FACTOR = 1.4f

    /** 节奏因子 = 当前 BPM / 动作参考 BPM，clamp 防抖。 */
    fun factorFor(bpm: Float, referenceBpm: Int): Float {
        val ref = referenceBpm.coerceAtLeast(30)
        return (bpm / ref).coerceIn(MIN_FACTOR, MAX_FACTOR)
    }
}
