package com.paipiange.mobiledance.home

import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.Scroller
import kotlin.math.abs
import kotlin.math.max

/**
 * 桌面分页容器：水平滑动切页；当前页图标直接作为子 View（clipChildren=false），
 * 保证舞蹈时图标可以自由移动出格位。舞蹈态禁止切页与长按编辑。
 */
class WorkspacePagerView(
    context: Context,
    private val onIconClick: (IconView) -> Unit,
    private val dragHost: DragHost
) : ViewGroup(context) {

    private var pages: List<WorkspacePageView> = emptyList()
    private var currentPage = 0
    private var offsetX = 0f
    private val scroller = Scroller(context)
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val longPressTimeout = ViewConfiguration.getLongPressTimeout()

    var onPageChanged: ((Int) -> Unit)? = null
    var onPagerSizeChanged: ((Int, Int) -> Unit)? = null

    /** 舞蹈进行中：禁用切页与编辑，点击仍可达图标。 */
    var danceLocked = false

    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var tracking = false
    private var longPressFired = false
    private var longPressDragging = false
    private var downIcon: IconView? = null
    private val longPressRunnable = Runnable {
        if (!tracking && !danceLocked && downIcon != null) {
            // 长按进入待定：不动则抬起弹菜单，移动超阈值转为拖动
            longPressFired = true
            downIcon?.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        }
    }

    init {
        clipChildren = false
        clipToPadding = false
    }

    fun rebuild(newPages: List<WorkspacePageView>) {
        removeAllViews()
        pages = newPages
        for (p in pages) addView(p)
        currentPage = currentPage.coerceIn(0, max(0, pages.size - 1))
        offsetX = currentPage * width.toFloat()
        requestLayout()
    }

    fun currentPageView(): WorkspacePageView? = pages.getOrNull(currentPage)
    fun pageViewAt(index: Int): WorkspacePageView? = pages.getOrNull(index)
    fun allPageViews(): List<WorkspacePageView> = pages
    fun pageCount(): Int = pages.size
    fun currentPageIndex(): Int = currentPage

    fun snapToPage(index: Int) {
        val target = index.coerceIn(0, max(0, pages.size - 1))
        if (target == currentPage && abs(offsetX - target * width) < 1f) return
        currentPage = target
        offsetX = target * width.toFloat()
        requestLayout()
        onPageChanged?.invoke(currentPage)
    }

    fun cancelTouchState() {
        tracking = false
        longPressFired = false
        longPressDragging = false
        removeCallbacks(longPressRunnable)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        for (p in pages) {
            p.measure(
                MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
            )
        }
        setMeasuredDimension(w, h)
        onPagerSizeChanged?.invoke(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        for ((i, p) in pages.withIndex()) {
            val left = (i * width - offsetX).toInt()
            p.layout(left, 0, left + width, height)
        }
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            offsetX = scroller.currX.toFloat()
            requestLayout()
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x; downY = ev.y; lastX = ev.x
                tracking = false
                longPressFired = false
                longPressDragging = false
                downIcon = findIconAt(ev.x, ev.y)
                if (!danceLocked) postDelayed(longPressRunnable, longPressTimeout.toLong())
            }
            MotionEvent.ACTION_MOVE -> {
                if (longPressDragging) return true
                if (longPressFired && downIcon != null) {
                    // 长按已触发：移动超过阈值 → 转为拖动
                    if (abs(ev.x - downX) > touchSlop || abs(ev.y - downY) > touchSlop) {
                        longPressDragging = true
                        dragHost.onDragStart(downIcon!!, ev.rawX, ev.rawY)
                        return true
                    }
                    return false
                }
                val dx = ev.x - downX
                val dy = ev.y - downY
                if (abs(dx) > touchSlop && abs(dx) > abs(dy) && !danceLocked) {
                    tracking = true
                    removeCallbacks(longPressRunnable)
                    return true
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
            MotionEvent.ACTION_DOWN -> {
                if (!scroller.isFinished) scroller.abortAnimation()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (longPressDragging) {
                    dragHost.onDragMove(ev.rawX, ev.rawY)
                    return true
                }
                if (tracking && pages.isNotEmpty()) {
                    val delta = lastX - ev.x
                    offsetX = (offsetX + delta)
                        .coerceIn(0f, (pages.size - 1).toFloat() * width)
                    lastX = ev.x
                    requestLayout()
                    return true
                }
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(longPressRunnable)
                if (longPressDragging) {
                    longPressDragging = false
                    longPressFired = false
                    dragHost.onDragEnd(ev.rawX, ev.rawY)
                    return true
                }
                if (tracking) {
                    tracking = false
                    snapToNearestPage()
                    return true
                }
                return false
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPressRunnable)
                if (longPressDragging) {
                    longPressDragging = false
                    longPressFired = false
                    dragHost.onDragCancel()
                }
                tracking = false
                return true
            }
        }
        return super.onTouchEvent(ev)
    }

    private fun findIconAt(x: Float, y: Float): IconView? {
        val page = currentPageView() ?: return null
        val px = x - page.left
        val py = y - page.top
        return page.iconViews().firstOrNull { v ->
            px >= v.left && px < v.right && py >= v.top && py < v.bottom
        }
    }

    private fun snapToNearestPage() {
        if (pages.isEmpty()) return
        val target = ((offsetX + width * 0.5f) / width).toInt()
            .coerceIn(0, pages.size - 1)
        val startX = offsetX.toInt()
        val dx = target * width - startX
        if (dx != 0) {
            scroller.startScroll(startX, 0, dx, 0, 220)
            postInvalidateOnAnimation()
        } else {
            offsetX = target * width.toFloat()
            requestLayout()
        }
        if (target != currentPage) {
            currentPage = target
            onPageChanged?.invoke(currentPage)
        }
    }
}
