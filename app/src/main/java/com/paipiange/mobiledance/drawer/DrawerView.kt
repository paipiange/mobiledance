package com.paipiange.mobiledance.drawer

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.paipiange.mobiledance.R
import com.paipiange.mobiledance.launcher.LaunchableApp
import com.paipiange.mobiledance.util.PinyinIndex

/**
 * 应用抽屉：底部滑出面板。点击启动应用，长按添加到桌面。
 */
class DrawerView(
    context: Context,
    private val onLaunch: (LaunchableApp) -> Unit,
    private val onAddToDesktop: (LaunchableApp) -> Unit,
    private val loadIcon: (LaunchableApp, ImageView) -> Unit,
    private val onRefresh: () -> Unit
) : FrameLayout(context) {

    private val panel = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            setColor(Color.rgb(28, 25, 48))
            cornerRadii = floatArrayOf(dp(20).toFloat(), dp(20).toFloat(), dp(20).toFloat(), dp(20).toFloat(), 0f, 0f, 0f, 0f)
        }
        setPadding(dp(16), dp(10), dp(16), dp(16))
    }

    private val searchBox = EditText(context).apply {
        hint = context.getString(R.string.drawer_search_hint)
        setHintTextColor(Color.argb(120, 255, 255, 255))
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        background = GradientDrawable().apply {
            setColor(Color.argb(36, 255, 255, 255))
            cornerRadius = dp(20).toFloat()
        }
        setPadding(dp(16), dp(10), dp(16), dp(10))
        isSingleLine = true
    }

    private val adapter = DrawerAdapter(onLaunch, onAddToDesktop, loadIcon)
    private val recycler = RecyclerView(context).apply {
        layoutManager = GridLayoutManager(context, 4)
        adapter = this@DrawerView.adapter
        isVerticalScrollBarEnabled = true
        clipChildren = false
    }

    private var allApps: List<LaunchableApp> = emptyList()
    private var open = false
    private var panelHeight = 0
    private var animating = false

    init {
        clipChildren = false
        isClickable = true
        background = null
        setOnClickListener { close() } // 点击遮罩关闭
        val titleRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(context).apply {
            text = context.getString(R.string.drawer_title)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.DEFAULT_BOLD
        }
        val closeBtn = TextView(context).apply {
            text = context.getString(R.string.drawer_close)
            setTextColor(Color.rgb(180, 160, 255))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(16), dp(10), 0, dp(10))
            isClickable = true
            setOnClickListener { close() }
        }
        val refreshBtn = TextView(context).apply {
            text = context.getString(R.string.drawer_refresh)
            setTextColor(Color.rgb(180, 160, 255))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(16), dp(10), 0, dp(10))
            isClickable = true
            setOnClickListener { onRefresh() }
        }
        titleRow.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        titleRow.addView(refreshBtn)
        titleRow.addView(closeBtn)
        panel.addView(titleRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        panel.addView(searchBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        })
        panel.addView(recycler, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
            topMargin = dp(8)
        })
        searchBox.doAfterTextChanged { filter() }
        panel.setOnClickListener { /* 拦截，避免关闭 */ }
        addView(panel, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        visibility = GONE
    }

    fun setApps(apps: List<LaunchableApp>) {
        allApps = apps
        filter()
    }

    /** 全量重绑可见项（图标/标签刷新后调用；DiffUtil 对相同内容不会自动重绑）。 */
    fun refreshIcons() {
        adapter.notifyDataSetChanged()
    }

    private fun filter() {
        val q = searchBox.text?.toString()?.trim().orEmpty()
        val ql = q.lowercase()
        val filtered = if (q.isEmpty()) allApps
        else allApps.filter {
            it.label.contains(q, ignoreCase = true) ||
                PinyinIndex.forLabel(it.label).let { e -> e.pinyin.contains(ql) || e.initials.contains(ql) }
        }
        adapter.submitList(filtered)
    }

    fun isOpen(): Boolean = open

    fun open() {
        if (open || animating) return
        open = true
        animating = true
        if (panelHeight == 0) panelHeight = (height * 0.75f).toInt().coerceAtLeast(dp(300))
        panel.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, panelHeight, Gravity.BOTTOM)
        visibility = VISIBLE
        translationY = height.toFloat()
        animate().translationY(0f).setDuration(220).withEndAction { animating = false }.start()
        searchBox.requestFocus()
    }

    fun close() {
        if (!open || animating) return
        open = false
        animating = true
        animate().translationY(height.toFloat()).setDuration(200).withEndAction {
            visibility = GONE
            translationY = 0f
            animating = false
        }.start()
    }

    fun closeImmediately() {
        open = false
        animating = false
        animate().cancel()
        visibility = GONE
        translationY = 0f
    }

    private fun dp(v: Number): Int = (v.toFloat() * resources.displayMetrics.density).toInt()

    private class DrawerAdapter(
        private val onLaunch: (LaunchableApp) -> Unit,
        private val onAdd: (LaunchableApp) -> Unit,
        private val loadIcon: (LaunchableApp, ImageView) -> Unit
    ) : ListAdapter<LaunchableApp, DrawerAdapter.Holder>(DIFF) {

        class Holder(val root: LinearLayout, val icon: ImageView, val label: TextView) :
            RecyclerView.ViewHolder(root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val ctx = parent.context
            val density = ctx.resources.displayMetrics.density
            val root = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding((4 * density).toInt(), (8 * density).toInt(), (4 * density).toInt(), (8 * density).toInt())
            }
            val icon = ImageView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams((44 * density).toInt(), (44 * density).toInt())
            }
            val label = TextView(ctx).apply {
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                gravity = Gravity.CENTER
                maxLines = 1
                setSingleLine(true)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            root.addView(icon)
            root.addView(label)
            return Holder(root, icon, label)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val app = getItem(position)
            holder.label.text = app.label
            holder.icon.tag = app.key.componentFlat
            holder.icon.setImageDrawable(null)
            holder.root.contentDescription = app.label
            loadIcon(app, holder.icon)
            holder.root.setOnClickListener { onLaunch(app) }
            holder.root.setOnLongClickListener { onAdd(app); true }
        }

        companion object {
            val DIFF = object : DiffUtil.ItemCallback<LaunchableApp>() {
                override fun areItemsTheSame(oldItem: LaunchableApp, newItem: LaunchableApp) =
                    oldItem.key == newItem.key

                override fun areContentsTheSame(oldItem: LaunchableApp, newItem: LaunchableApp) =
                    oldItem == newItem
            }
        }
    }
}
