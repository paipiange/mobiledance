package com.paipiange.mobiledance.home

import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.paipiange.mobiledance.launcher.AppKey
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 真实应用入口图标 View：绑定 itemId/AppKey 与启动回调，
 * 普通态与舞蹈态使用同一个实例；动画只改 transform 不换绑定。
 */
class IconView(context: Context) : FrameLayout(context) {

    var itemId: String = ""
        private set
    var appKey: AppKey? = null
        private set
    var label: String = ""
        private set

    val imageView: ImageView = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        isDuplicateParentStateEnabled = false
    }

    val labelView: TextView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        setTextColor(Color.WHITE)
        setShadowLayer(2f, 0f, 1f, Color.argb(150, 0, 0, 0))
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        gravity = Gravity.CENTER_HORIZONTAL
        maxLines = 1
        setSingleLine(true)
        ellipsize = android.text.TextUtils.TruncateAt.END
        isDuplicateParentStateEnabled = false
    }

    /** 点击回调由 Workspace 设置：普通态直接启动；舞蹈态先复位再启动。 */
    var clickHandler: ((IconView) -> Unit)? = null

    /** 舞蹈/表演锁期间禁止交互。 */
    var interactionBlocked: Boolean = false
        set(value) {
            field = value
            isClickable = !value
            importantForAccessibility =
                if (value) IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                else IMPORTANT_FOR_ACCESSIBILITY_AUTO
        }

    private var imageSizePx = 0
    private var labelHeightPx = 0

    init {
        clipChildren = false
        clipToPadding = false
        isClickable = true
        isFocusable = true
        addView(imageView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        addView(labelView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        setOnClickListener { if (!interactionBlocked) clickHandler?.invoke(this) }
    }

    fun bind(itemId: String, key: AppKey, label: String, showLabel: Boolean) {
        this.itemId = itemId
        this.appKey = key
        this.label = label
        labelView.text = label
        contentDescription = label
        labelView.visibility = if (showLabel) VISIBLE else INVISIBLE
    }

    fun setIconDrawable(drawable: Drawable?) {
        imageView.setImageDrawable(drawable)
    }

    fun setShowLabel(show: Boolean) {
        labelView.visibility = if (show) VISIBLE else INVISIBLE
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val cw = MeasureSpec.getSize(widthMeasureSpec)
        val ch = MeasureSpec.getSize(heightMeasureSpec)
        imageSizePx = (min(cw, ch) * 0.62f).roundToInt().coerceIn(dp(32), dp(64))
        val imgSpec = MeasureSpec.makeMeasureSpec(imageSizePx, MeasureSpec.EXACTLY)
        imageView.measure(imgSpec, imgSpec)
        val labelSpecW = MeasureSpec.makeMeasureSpec((cw - dp(6)).coerceAtLeast(0), MeasureSpec.AT_MOST)
        val labelSpecH = MeasureSpec.makeMeasureSpec(dp(20), MeasureSpec.AT_MOST)
        labelView.measure(labelSpecW, labelSpecH)
        labelHeightPx = labelView.measuredHeight
        setMeasuredDimension(cw, ch)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val imageTop = (height * 0.06f).roundToInt()
        val imageLeft = (width - imageSizePx) / 2
        imageView.layout(imageLeft, imageTop, imageLeft + imageSizePx, imageTop + imageSizePx)
        val labelTop = imageTop + imageSizePx + dp(2)
        labelView.layout(dp(3), labelTop, width - dp(3), labelTop + labelHeightPx)
    }

    /** 图标图像中心在自身坐标系中的偏移（pivot 与 anchor 统一使用图像中心）。 */
    fun imageCenterOffsetX(): Float = width * 0.5f
    fun imageCenterOffsetY(): Float = height * 0.06f + imageSizePx * 0.5f

    /** 当前图像位图边长（px），舞蹈引擎用它计算基准缩放。 */
    fun imageSize(): Int = imageSizePx

    /** 当前实际变换后的图像区域（窗口坐标），用于启动 sourceBounds。 */
    fun transformedBoundsInWindow(): Rect {
        val loc = IntArray(2)
        getLocationInWindow(loc)
        val cx = loc[0] + imageCenterOffsetX() * scaleX
        val cy = loc[1] + imageCenterOffsetY() * scaleY
        val half = imageSizePx * 0.5f * min(scaleX, scaleY) * 1.4143f
        return Rect(
            (cx - half).roundToInt(), (cy - half).roundToInt(),
            (cx + half).roundToInt(), (cy + half).roundToInt()
        )
    }

    private fun dp(v: Number): Int = (v.toFloat() * resources.displayMetrics.density).roundToInt()
}
