package com.paipiange.mobiledance.onboarding

import android.app.Activity
import android.content.Context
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
import com.paipiange.mobiledance.R
import com.paipiange.mobiledance.launcher.HomeRoleController
import com.paipiange.mobiledance.util.AppLocale

/**
 * 引导页：说明默认桌面影响 → 发起 HOME 角色授权。
 * 拒绝时保持引导页可重试；获得角色后进入真实桌面。
 */
class SetupActivity : AppCompatActivity() {

    private lateinit var role: HomeRoleController
    private lateinit var statusView: TextView
    private var openHomePending = false
    private var uiLangTag: String? = null

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    private val homeRoleRequest = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        // 不依赖 resultCode：在 onResume 中重查 isRoleHeld
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        uiLangTag = AppLocale.appliedTag
        role = HomeRoleController(this)
        setContentView(buildUi())
    }

    override fun onResume() {
        super.onResume()
        if (uiLangTag != AppLocale.appliedTag) {
            recreate()
            return
        }
        refreshRoleState()
    }

    private fun refreshRoleState() {
        if (role.isRoleHeld()) {
            statusView.text = getString(R.string.setup_role_granted)
            if (!openHomePending) {
                openHomePending = true
                role.openRealHome(this)
            }
        } else {
            statusView.text = getString(R.string.setup_role_missing)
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
            text = getString(R.string.setup_title)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            typeface = Typeface.DEFAULT_BOLD
        }
        val subtitle = TextView(this).apply {
            text = getString(R.string.setup_subtitle)
            setTextColor(Color.rgb(180, 160, 255))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        }
        val explain = TextView(this).apply {
            text = getString(R.string.setup_explain)
            setTextColor(Color.argb(230, 255, 255, 255))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setLineSpacing(dp(4).toFloat(), 1f)
        }
        statusView = TextView(this).apply {
            setTextColor(Color.rgb(255, 213, 79))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(10), 0, 0)
        }
        val requestButton = makeButton(getString(R.string.setup_request_button), primary = true)
        requestButton.setOnClickListener { requestHomeRole() }
        val settingsButton = makeButton(getString(R.string.setup_settings_button), primary = false)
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
