package com.paipiange.mobiledance.home

/**
 * 拖拽宿主接口：WorkspacePagerView 与 DockView 长按图标后，
 * 由 DragController 统一接管移动与落点判定；长按未移动直接抬起则弹菜单。
 */
interface DragHost {
    fun onDragStart(icon: IconView, rawX: Float, rawY: Float)
    fun onDragMove(rawX: Float, rawY: Float)
    fun onDragEnd(rawX: Float, rawY: Float)
    fun onDragCancel()
    fun onLongPressMenu(icon: IconView)
}
