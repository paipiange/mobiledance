package com.paipiange.mobiledance.onboarding

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.paipiange.mobiledance.launcher.HomeRoleController

/**
 * 引导页：说明默认桌面影响 → 发起 HOME 角色授权。
 * 拒绝时保持引导页可重试；获得角色后进入真实桌面。
 */
class SetupActivity : AppCompatActivity() {

    private lateinit var role: HomeRoleController
    private lateinit var statusView: TextView
    private var openHomePending = false

    private val homeRoleRequest = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        // 不依赖 resultCode：在 onResume 中重查 isRoleHeld
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        role = HomeRoleController(this)
        setContentView(buildUi())
    }

    override fun onResume() {
        super.onResume()
        refreshRoleState()
    }

    private fun refreshRoleState() {
        if (role.isRoleHeld()) {
            statusView.text = "✓ 已是默认桌面，正在进入…"
            if (!openHomePending) {
                openHomePending = true
                role.openRealHome(this)
            }
        } else {
            statusView.text = "尚未设置为默认桌面（按 Home 键仍会进入原桌面）"
        }
    }

    private fun requestHomeRole() {
        val intent = role.createRequestIntent()
        if (intent != null) {
            homeRoleRequest.launch(intent)
        } else {
            role.openHomeSettings()
        }
    }

    private fun buildUi(): ViewGroup {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(22, 19, 43))
            setPadding(dp(28), dp(40), dp(28), dp(28))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val title = TextView(this).apply {
            text = "手机桌面蹦迪"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            typeface = Typeface.DEFAULT_BOLD
        }
        val subtitle = TextView(this).apply {
            text = "MobileDance · 真实图标组成的跳舞桌面"
            setTextColor(Color.rgb(180, 160, 255))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        }
        val explain = TextView(this).apply {
            text = """
                · 设置为默认桌面后，按系统 Home 键进入会跳舞的桌面，图标组成本人形打篮球、跳舞。
                · 舞动的图标本身就是真实应用入口，点击即可启动应用。
                · 原厂桌面的图标布局不会自动迁移，首次使用会建立新的桌面布局（最多 2 页）。
                · 全部功能离线运行，不需要任何权限；随时可在系统“默认桌面”设置中换回原桌面，本应用不修改原桌面数据。
            """.trimIndent()
            setTextColor(Color.argb(230, 255, 255, 255))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setLineSpacing(dp(4).toFloat(), 1f)
        }
        statusView = TextView(this).apply {
            setTextColor(Color.rgb(255, 213, 79))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(10), 0, 0)
        }
        val requestButton = makeButton("设置为默认桌面", primary = true)
        requestButton.setOnClickListener { requestHomeRole() }
        val settingsButton = makeButton("打开系统桌面设置", primary = false)
        settingsButton.setOnClickListener { role.openHomeSettings() }

        content.addView(title)
        content.addView(subtitle, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(6)
        })
        content.addView(explain, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(24)
        })
        content.addView(statusView)
        content.addView(requestButton, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(52)).apply {
            topMargin = dp(28)
        })
        content.addView(settingsButton, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(52)).apply {
            topMargin = dp(12)
        })

        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        return root
    }

    private fun makeButton(text: String, primary: Boolean): Button =
        Button(this).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextColor(if (primary) Color.WHITE else Color.rgb(180, 160, 255))
            background = GradientDrawable().apply {
                if (primary) setColor(Color.rgb(108, 77, 246))
                else {
                    setColor(Color.TRANSPARENT)
                    setStroke(dp(1.5f), Color.rgb(108, 77, 246))
                }
                cornerRadius = dp(14).toFloat()
            }
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
        }

    private fun dp(v: Number): Int = (v.toFloat() * resources.displayMetrics.density).toInt()
}
