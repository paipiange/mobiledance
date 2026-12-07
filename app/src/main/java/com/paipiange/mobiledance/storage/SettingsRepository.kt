package com.paipiange.mobiledance.storage

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 用户偏好：只保存设置，不保存动画坐标、帧索引或“正在跳舞”状态。 */
data class LauncherSettings(
    val motionId: String = "basketball",
    val autoPlay: Boolean = false,
    val speed: Float = 1.0f,
    val stageScale: Float = 0.65f,
    val iconCount: Int = 24,
    val showLabels: Boolean = true,
    val ballItemId: String? = null,
    val fixedBpm: Int = 120,
    val performanceLock: Boolean = false,
    val reduceMotion: Boolean = false
)

private val Context.dataStore by preferencesDataStore("launcher_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val MOTION_ID = stringPreferencesKey("motionId")
        val AUTO_PLAY = booleanPreferencesKey("autoPlay")
        val SPEED = floatPreferencesKey("speed")
        val STAGE_SCALE = floatPreferencesKey("stageScale")
        val ICON_COUNT = intPreferencesKey("iconCount")
        val SHOW_LABELS = booleanPreferencesKey("showLabels")
        val BALL_ITEM_ID = stringPreferencesKey("ballItemId")
        val FIXED_BPM = intPreferencesKey("fixedBpm")
        val PERFORMANCE_LOCK = booleanPreferencesKey("performanceLock")
        val REDUCE_MOTION = booleanPreferencesKey("reduceMotion")
    }

    val settings: Flow<LauncherSettings> = context.dataStore.data.map { prefs ->
        LauncherSettings(
            motionId = prefs[Keys.MOTION_ID] ?: "basketball",
            autoPlay = prefs[Keys.AUTO_PLAY] ?: false,
            speed = (prefs[Keys.SPEED] ?: 1.0f).coerceIn(0.5f, 2.0f),
            stageScale = (prefs[Keys.STAGE_SCALE] ?: 0.65f).coerceIn(0.4f, 0.85f),
            iconCount = (prefs[Keys.ICON_COUNT] ?: 24).coerceIn(5, 24),
            showLabels = prefs[Keys.SHOW_LABELS] ?: true,
            ballItemId = prefs[Keys.BALL_ITEM_ID],
            fixedBpm = (prefs[Keys.FIXED_BPM] ?: 120).coerceIn(60, 180),
            performanceLock = prefs[Keys.PERFORMANCE_LOCK] ?: false,
            reduceMotion = prefs[Keys.REDUCE_MOTION] ?: false
        )
    }

    suspend fun setMotionId(v: String) = context.dataStore.edit { it[Keys.MOTION_ID] = v }
    suspend fun setAutoPlay(v: Boolean) = context.dataStore.edit { it[Keys.AUTO_PLAY] = v }
    suspend fun setSpeed(v: Float) = context.dataStore.edit { it[Keys.SPEED] = v.coerceIn(0.5f, 2.0f) }
    suspend fun setStageScale(v: Float) = context.dataStore.edit { it[Keys.STAGE_SCALE] = v.coerceIn(0.4f, 0.85f) }
    suspend fun setIconCount(v: Int) = context.dataStore.edit { it[Keys.ICON_COUNT] = v.coerceIn(5, 24) }
    suspend fun setShowLabels(v: Boolean) = context.dataStore.edit { it[Keys.SHOW_LABELS] = v }
    suspend fun setBallItemId(v: String?) {
        context.dataStore.edit {
            if (v == null) it.remove(Keys.BALL_ITEM_ID) else it[Keys.BALL_ITEM_ID] = v
        }
    }
    suspend fun setFixedBpm(v: Int) = context.dataStore.edit { it[Keys.FIXED_BPM] = v.coerceIn(60, 180) }
    suspend fun setPerformanceLock(v: Boolean) = context.dataStore.edit { it[Keys.PERFORMANCE_LOCK] = v }
    suspend fun setReduceMotion(v: Boolean) = context.dataStore.edit { it[Keys.REDUCE_MOTION] = v }
}
