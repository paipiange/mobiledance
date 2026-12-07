package com.paipiange.mobiledance.home

import android.content.Context
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import com.paipiange.mobiledance.launcher.AppKey
import com.paipiange.mobiledance.storage.WorkspaceItemEntity

/**
 * 一个桌面页：网格布局容纳当前页真实图标。
 * 数据库存网格索引，这里按实测尺寸计算像素；动画期间不改 LayoutParams。
 */
class WorkspacePageView(
    context: Context,
    val pageId: String,
    private val cols: Int,
    private val rows: Int,
    private val onIconClick: (IconView) -> Unit
) : ViewGroup(context) {

    private val itemViews = LinkedHashMap<String, IconView>()
    private val itemCells = HashMap<String, Pair<Int, Int>>()
    private val paddingPx = dp(12)

    var cellWidth = 0f
        private set
    var cellHeight = 0f
        private set

    init {
        clipChildren = false
        clipToPadding = false
    }

    data class IconContent(
        val labels: Map<AppKey, String>,
        val icons: Map<AppKey, Drawable>,
        val showLabels: Boolean
    )

    fun setItems(items: List<WorkspaceItemEntity>, content: IconContent) {
        val newIds = items.map { it.itemId }.toSet()
        val toRemove = itemViews.keys - newIds
        for (id in toRemove) {
            itemViews.remove(id)?.let { removeView(it) }
            itemCells.remove(id)
        }
        for (item in items) {
            itemCells[item.itemId] = item.cellX to item.cellY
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

    /** 仅更新某个图标的位图（异步加载完成后回填）。 */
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
        val availW = (w - 2 * paddingPx).coerceAtLeast(cols)
        val availH = (h - 2 * paddingPx).coerceAtLeast(rows)
        cellWidth = availW / cols.toFloat()
        cellHeight = availH / rows.toFloat()
        val cw = cellWidth.toInt()
        val ch = cellHeight.toInt()
        for (v in itemViews.values) {
            v.measure(
                MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(ch, MeasureSpec.EXACTLY)
            )
        }
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        for ((id, v) in itemViews) {
            val (cx, cy) = itemCells[id] ?: continue
            val left = (paddingPx + cx * cellWidth).toInt()
            val top = (paddingPx + cy * cellHeight).toInt()
            v.layout(left, top, left + cellWidth.toInt(), top + cellHeight.toInt())
        }
    }

    fun cellAt(x: Float, y: Float): Pair<Int, Int>? {
        val cx = ((x - paddingPx) / cellWidth).toInt()
        val cy = ((y - paddingPx) / cellHeight).toInt()
        if (cx !in 0 until cols || cy !in 0 until rows) return null
        return cx to cy
    }

    /** 格位中心（页坐标，px）。 */
    fun centerForCell(cx: Int, cy: Int): FloatArray =
        floatArrayOf(paddingPx + (cx + 0.5f) * cellWidth, paddingPx + (cy + 0.5f) * cellHeight)

    fun iconViews(): Collection<IconView> = itemViews.values
    fun viewFor(itemId: String): IconView? = itemViews[itemId]
    fun cellOf(itemId: String): Pair<Int, Int>? = itemCells[itemId]
    fun itemIds(): Set<String> = itemViews.keys
    fun iconCount(): Int = itemViews.size

    private fun dp(v: Number): Int = (v.toFloat() * resources.displayMetrics.density).toInt()
}
