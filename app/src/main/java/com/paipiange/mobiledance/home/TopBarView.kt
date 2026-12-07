package com.paipiange.mobiledance.home

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import com.paipiange.mobiledance.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 顶部栏：正常态显示时钟与“开始蹦迪”；
 * 舞蹈态切换为控制区（动作名、速度、暂停/继续、停止），控制区不加入编舞。
 */
class TopBarView(context: Context) : FrameLayout(context) {

    private val content = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14), 0, dp(14), 0)
    }

    private val clockBox = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_VERTICAL
    }
    private val clockView = TextClock(context).apply {
        format12Hour = "hh:mm"
        format24Hour = "HH:mm"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
        setTextColor(Color.WHITE)
        setShadowLayer(3f, 0f, 1f, Color.argb(140, 0, 0, 0))
        setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
    }
    private val dateView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        setTextColor(Color.argb(230, 255, 255, 255))
        setShadowLayer(2f, 0f, 1f, Color.argb(140, 0, 0, 0))
    }

    private val startButton = makeButton(context.getString(R.string.topbar_start))
    private val settingsButton = makeButton(context.getString(R.string.topbar_settings))
    private val drawerButton = makeButton(context.getString(R.string.topbar_apps))
    private val exitButton = makeButton(context.getString(R.string.topbar_exit)).apply {
        background = GradientDrawable().apply {
            setColor(Color.argb(200, 176, 40, 40))
            cornerRadius = dp(20).toFloat()
        }
    }
    private val nextButton = makeButton(context.getString(R.string.topbar_next))
    private val pauseButton = makeButton(context.getString(R.string.topbar_pause))
    private val stopButton = makeButton(context.getString(R.string.topbar_stop))
    private val speedButton = makeButton("1.0×")
    private val motionLabel = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setTextColor(Color.argb(220, 255, 255, 255))
        setShadowLayer(2f, 0f, 1f, Color.argb(140, 0, 0, 0))
        gravity = Gravity.CENTER
    }

    /** 设置按钮右上角红点：发现新版本时点亮。 */
    private val updateBadge = TextView(context).apply {
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.rgb(232, 60, 60))
        }
        visibility = View.GONE
    }
    private val settingsWrapper = FrameLayout(context).apply {
        addView(settingsButton, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(updateBadge, FrameLayout.LayoutParams(dp(15), dp(15), Gravity.TOP or Gravity.END))
    }

    var onStartDance: (() -> Unit)? = null
    var onNextDance: (() -> Unit)? = null
    var onPauseResume: (() -> Unit)? = null
    var onStopDance: (() -> Unit)? = null
    var onSpeedTap: (() -> Unit)? = null
    var onOpenDrawer: (() -> Unit)? = null
    var onOpenSettings: (() -> Unit)? = null
    var onExit: (() -> Unit)? = null

    private var danceMode = false

    init {
        clipChildren = false
        clockBox.addView(clockView)
        clockBox.addView(dateView)
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, dp(56)))
        startButton.setOnClickListener { onStartDance?.invoke() }
        settingsButton.setOnClickListener { onOpenSettings?.invoke() }
        drawerButton.setOnClickListener { onOpenDrawer?.invoke() }
        nextButton.setOnClickListener { onNextDance?.invoke() }
        pauseButton.setOnClickListener { onPauseResume?.invoke() }
        stopButton.setOnClickListener { onStopDance?.invoke() }
        speedButton.setOnClickListener { onSpeedTap?.invoke() }
        exitButton.setOnClickListener { onExit?.invoke() }
        updateDate()
    }

    fun updateDate() {
        dateView.text = SimpleDateFormat(context.getString(R.string.topbar_date_format), Locale.getDefault()).format(Date())
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        content.measure(
            MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(dp(56), MeasureSpec.EXACTLY)
        )
        setMeasuredDimension(w, paddingTop + dp(56))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        content.layout(0, paddingTop, width, paddingTop + dp(56))
    }

    fun setNormalMode() {
        danceMode = false
        content.removeAllViews()
        content.addView(clockBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        content.addView(drawerButton, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        content.addView(settingsWrapper, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        content.addView(startButton, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        content.addView(exitButton, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    fun setUpdateBadge(show: Boolean) {
        updateBadge.visibility = if (show) View.VISIBLE else View.GONE
    }

    fun setDanceMode(motionName: String, speed: Float, paused: Boolean) {
        danceMode = true
        motionLabel.text = motionName
        speedButton.text = String.format(Locale.getDefault(), "%.1f×", speed)
        pauseButton.text = context.getString(if (paused) R.string.topbar_resume else R.string.topbar_pause)
        content.removeAllViews()
        content.addView(motionLabel, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        content.addView(nextButton, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        content.addView(speedButton, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        content.addView(pauseButton, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        content.addView(stopButton, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    fun updatePaused(paused: Boolean) {
        pauseButton.text = context.getString(if (paused) R.string.topbar_resume else R.string.topbar_pause)
    }

    fun updateSpeed(speed: Float) {
        speedButton.text = String.format(Locale.getDefault(), "%.1f×", speed)
    }

    private fun makeButton(text: String): TextView = TextView(context).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        minWidth = dp(64)
        setPadding(dp(14), 0, dp(14), 0)
        background = GradientDrawable().apply {
            setColor(Color.argb(200, 108, 77, 246))
            cornerRadius = dp(20).toFloat()
        }
        // 48dp 触达面积
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, dp(40))
        isClickable = true
        isFocusable = true
        elevation = dp(2).toFloat()
    }

    private fun dp(v: Number): Int = (v.toFloat() * resources.displayMetrics.density).toInt()
}
