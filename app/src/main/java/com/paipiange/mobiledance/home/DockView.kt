package com.paipiange.mobiledance.home

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.Color
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import com.paipiange.mobiledance.launcher.AppKey
import com.paipiange.mobiledance.storage.WorkspaceItemEntity
import kotlin.math.abs

/**
 * 底部 Dock：最多 4 个真实应用入口。长按拖拽换位/移出，点击启动。
 */
class DockView(
    context: Context,
    private val onIconClick: (IconView) -> Unit,
    private val dragHost: DragHost
) : ViewGroup(context) {

    private val slotCount = 4
    private val itemViews = LinkedHashMap<String, IconView>()
    private val itemSlots = HashMap<String, Int>()
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val longPressTimeout = ViewConfiguration.getLongPressTimeout()

    private var downX = 0f
    private var downY = 0f
    private var longPressFired = false
    private var longPressDragging = false
    private var downIcon: IconView? = null
    private val longPressRunnable = Runnable {
        if (longPressDragging || danceLocked) return@Runnable
        if (downIcon != null) {
            // 长按进入待定：不动则抬起弹菜单，移动超阈值转为拖动
            longPressFired = true
            downIcon?.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        }
    }

    private var slotWidth = 0f
    private val iconSizePx: Int = dp(52)

    var danceLocked = false

    init {
        clipChildren = false
        clipToPadding = false
        background = GradientDrawable().apply {
            setColor(Color.argb(46, 255, 255, 255))
            cornerRadius = dp(24).toFloat()
        }
    }

    fun setItems(items: List<WorkspaceItemEntity>, content: WorkspacePageView.IconContent) {
        val newIds = items.map { it.itemId }.toSet()
        val toRemove = itemViews.keys - newIds
        for (id in toRemove) {
            itemViews.remove(id)?.let { removeView(it) }
            itemSlots.remove(id)
        }
        for (item in items) {
            itemSlots[item.itemId] = item.cellX
            var v = itemViews[item.itemId]
            if (v == null) {
                v = IconView(context)
                v.clickHandler = onIconClick
                itemViews[item.itemId] = v
                addView(v)
            }
            val key = AppKey(item.componentFlat, item.userSerial)
            v.bind(
                item.itemId, key,
                content.labels[key] ?: item.componentFlat.substringAfterLast('/'),
                content.showLabels
            )
            content.icons[key]?.let { v.setIconDrawable(it) }
        }
        requestLayout()
    }

    fun updateIcon(itemId: String, drawable: Drawable) {
        itemViews[itemId]?.setIconDrawable(drawable)
    }

    fun resetTransforms() {
        for (v in itemViews.values) {
            v.translationX = 0f; v.translationY = 0f
            v.rotation = 0f; v.scaleX = 1f; v.scaleY = 1f
            v.alpha = 1f; v.translationZ = 0f
            v.elevation = 0f
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        slotWidth = w / slotCount.toFloat()
        // 按整格宽度测量：图像仍由高度限制决定大小，标签获得整格宽度不被截断
        val iw = slotWidth.toInt()
        val ih = (h * 0.55f).toInt().coerceAtMost(iconSizePx + dp(22))
        for (v in itemViews.values) {
            v.measure(
                MeasureSpec.makeMeasureSpec(iw, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(ih, MeasureSpec.EXACTLY)
            )
        }
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        for ((id, v) in itemViews) {
            val slot = itemSlots[id] ?: continue
            val centerX = (slot + 0.5f) * slotWidth
            val left = (centerX - v.measuredWidth / 2f).toInt()
            val top = (height - v.measuredHeight) / 2
            v.layout(left, top, left + v.measuredWidth, top + v.measuredHeight)
        }
    }

    fun slotAt(x: Float): Int? {
        if (x < 0f || x >= width) return null
        return (x / slotWidth).toInt().coerceIn(0, slotCount - 1)
    }

    fun viewAtSlot(slot: Int): IconView? =
        itemViews.values.firstOrNull { itemSlots[it.itemId] == slot }

    fun viewFor(itemId: String): IconView? = itemViews[itemId]

    fun iconViews(): Collection<IconView> = itemViews.values

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.rawX; downY = ev.rawY
                longPressFired = false
                longPressDragging = false
                downIcon = findIconAt(ev.x, ev.y)
                removeCallbacks(longPressRunnable)
                if (!danceLocked) postDelayed(longPressRunnable, longPressTimeout.toLong())
            }
            MotionEvent.ACTION_MOVE -> {
                if (longPressDragging) return true
                if (longPressFired && downIcon != null) {
                    // 长按已触发：移动超过阈值 → 转为拖动
                    if (abs(ev.rawX - downX) > touchSlop || abs(ev.rawY - downY) > touchSlop) {
                        longPressDragging = true
                        dragHost.onDragStart(downIcon!!, ev.rawX, ev.rawY)
                        return true
                    }
                    return false
                }
                if (abs(ev.rawX - downX) > touchSlop || abs(ev.rawY - downY) > touchSlop) {
                    removeCallbacks(longPressRunnable)
                }
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(longPressRunnable)
                if (longPressDragging) return true
                if (longPressFired) {
                    // 长按原地抬起：弹菜单（不移除图标）
                    longPressFired = false
                    downIcon?.let { dragHost.onLongPressMenu(it) }
                    downIcon = null
                    return true
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPressRunnable)
                if (longPressDragging) return true
                longPressFired = false
                downIcon = null
            }
        }
        return false
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                if (longPressDragging) {
                    dragHost.onDragMove(ev.rawX, ev.rawY)
                    return true
                }
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(longPressRunnable)
                if (longPressDragging) {
                    longPressDragging = false
                    dragHost.onDragEnd(ev.rawX, ev.rawY)
                    return true
                }
                return false
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPressRunnable)
                if (longPressDragging) {
                    longPressDragging = false
                    dragHost.onDragCancel()
                }
                return true
            }
        }
        return super.onTouchEvent(ev)
    }

    private fun findIconAt(x: Float, y: Float): IconView? =
        itemViews.values.firstOrNull { v ->
            x >= v.left && x < v.right && y >= v.top && y < v.bottom
        }

    private fun dp(v: Number): Int = (v.toFloat() * resources.displayMetrics.density).toInt()
}
