package com.paipiange.mobiledance.home

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Rect
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.paipiange.mobiledance.storage.CONTAINER_DOCK
import com.paipiange.mobiledance.storage.CONTAINER_WORKSPACE

/**
 * 图标拖拽编辑控制器：长按抬起 → 跟随手指 → 落点判定（格位互换 / Dock / 移除）。
 * 只有成功 drop 才提交 Room；编辑态与舞蹈态互斥（由 HomeController 保证）。
 */
class DragController(
    private val context: Context,
    private val home: HomeController
) : DragHost {

    var dragActive = false
        private set

    private var icon: IconView? = null
    private var itemId: String? = null
    private var windowStartX = 0f
    private var windowStartY = 0f
    private var animator: ValueAnimator? = null

    override fun onDragStart(iconView: IconView, rawX: Float, rawY: Float) {
        if (dragActive || home.isDancing()) return
        dragActive = true
        icon = iconView
        itemId = iconView.itemId
        iconView.elevation = dp(10).toFloat()
        iconView.scaleX = 1.15f
        iconView.scaleY = 1.15f
        val loc = IntArray(2)
        iconView.getLocationInWindow(loc)
        windowStartX = loc[0] + iconView.imageCenterOffsetX()
        windowStartY = loc[1] + iconView.imageCenterOffsetY()
        home.showRemoveZone(true)
        moveTo(rawX, rawY)
    }

    private fun moveTo(rawX: Float, rawY: Float) {
        val v = icon ?: return
        v.translationX = rawX - windowStartX
        v.translationY = rawY - windowStartY
    }

    override fun onDragMove(rawX: Float, rawY: Float) {
        if (!dragActive) return
        moveTo(rawX, rawY)
        home.updateRemoveZoneHighlight(insideRemoveZone(rawX, rawY))
    }

    override fun onDragEnd(rawX: Float, rawY: Float) {
        if (!dragActive) return
        dragActive = false
        home.showRemoveZone(false)
        val v = icon ?: return
        val id = itemId ?: return
        if (insideRemoveZone(rawX, rawY)) {
            resetIcon(v)
            home.removeFromDesktop(id)
            return
        }
        val dockRect = home.dockWindowRect()
        if (dockRect != null && dockRect.contains(rawX.toInt(), rawY.toInt())) {
            val localX = rawX - dockRect.left
            val slot = home.dockSlotAt(localX)
            if (slot != null) {
                commitWithReturn(v) { home.relocateToDock(id, slot) }
                return
            }
        }
        val pagerRect = home.pagerWindowRect()
        val page = home.currentPageView()
        if (pagerRect != null && page != null &&
            pagerRect.contains(rawX.toInt(), rawY.toInt())
        ) {
            val localX = rawX - pagerRect.left
            val localY = rawY - pagerRect.top
            val cell = page.cellAt(localX, localY)
            if (cell != null) {
                val current = page.cellOf(id)
                if (current != cell) {
                    commitWithReturn(v) {
                        home.relocateToWorkspace(id, page.pageId, cell.first, cell.second)
                    }
                } else {
                    resetIcon(v)
                }
                return
            }
        }
        // 无效落点：取消
        resetIcon(v)
    }

    override fun onDragCancel() {
        if (!dragActive) return
        dragActive = false
        home.showRemoveZone(false)
        icon?.let { resetIcon(it) }
    }

    /** 提交并动画回到原位（新位置由 Room 流重建时生效）。 */
    private fun commitWithReturn(v: IconView, commit: () -> Unit) {
        val startTx = v.translationX
        val startTy = v.translationY
        val anim = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = 130
            interpolator = DecelerateInterpolator()
            addUpdateListener { a ->
                val f = a.animatedValue as Float
                v.translationX = startTx * f
                v.translationY = startTy * f
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    resetIcon(v)
                }
            })
        }
        animator?.cancel()
        animator = anim
        commit()
        anim.start()
    }

    private fun resetIcon(v: IconView) {
        animator?.cancel()
        animator = null
        v.translationX = 0f
        v.translationY = 0f
        v.scaleX = 1f
        v.scaleY = 1f
        v.elevation = 0f
    }

    fun cancel() {
        onDragCancel()
    }

    private fun insideRemoveZone(rawX: Float, rawY: Float): Boolean {
        val rect = home.removeZoneWindowRect() ?: return false
        return rect.contains(rawX.toInt(), rawY.toInt())
    }

    private fun dp(v: Number): Int = (v.toFloat() * context.resources.displayMetrics.density).toInt()
}
