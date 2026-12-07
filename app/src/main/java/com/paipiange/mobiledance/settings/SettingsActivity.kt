package com.paipiange.mobiledance.settings

import android.app.ProgressDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CompoundButton
import android.widget.LinearLayout
import android.widget.ListPopupWindow
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.paipiange.mobiledance.dance.MotionAssetRepository
import com.paipiange.mobiledance.dance.MotionCatalogEntry
import com.paipiange.mobiledance.launcher.HomeRoleController
import com.paipiange.mobiledance.storage.LauncherSettings
import com.paipiange.mobiledance.storage.SettingsRepository
import com.paipiange.mobiledance.update.UpdateManager
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * 设置页（M4）：动作（103 个内置姿势下拉选择 + 自动连播）、速度、舞台比例、参与图标数、
 * 固定节拍、显示标签、表演锁、减少动效；以及系统桌面设置与许可证入口。
 * 全部写入 DataStore；速度与减少动效即时生效，其余下次开始跳舞时生效。
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var repo: SettingsRepository
    private lateinit var speedLabel: TextView
    private lateinit var stageLabel: TextView
    private lateinit var countLabel: TextView
    private lateinit var bpmLabel: TextView
    private lateinit var motionButton: Button
    private lateinit var autoSwitch: Switch
    private val controlBinders = ArrayList<(LauncherSettings) -> Unit>()
    private var currentSettings = LauncherSettings()
    private var syncing = false
    private var catalog: List<MotionCatalogEntry> = emptyList()
    private val updateManager by lazy { UpdateManager(this) }
    private var updateBusy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repo = SettingsRepository(applicationContext)
        catalog = loadCatalog()
        setContentView(buildUi())
        lifecycleScope.launch {
            repo.settings.collect { s -> render(s) }
        }
    }

    private fun render(s: LauncherSettings) {
        currentSettings = s
        motionButton.text = if (s.autoPlay) {
            "自动连播 · 依次跳完全部姿势"
        } else {
            catalog.firstOrNull { it.id == s.motionId }?.let { "动作：${formatEntry(it)}" }
                ?: "动作：${s.motionId}"
        }
        speedLabel.text = String.format(Locale.getDefault(), "速度  %.1f×", s.speed)
        stageLabel.text = String.format(Locale.getDefault(), "舞台比例  %d%%", (s.stageScale * 100).toInt())
        countLabel.text = "参与图标数  ${s.iconCount}"
        bpmLabel.text = "固定节拍  ${s.fixedBpm} BPM"
        syncing = true
        for (binder in controlBinders) binder(s)
        syncing = false
    }

    private fun buildUi(): ViewGroup {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(22, 19, 43))
            setPadding(dp(24), dp(32), dp(24), dp(24))
        }
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(28))
        }

        val title = TextView(this).apply {
            text = "设置"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            typeface = Typeface.DEFAULT_BOLD
        }
        content.addView(title)
        content.addView(sectionLabel("动作（停止后更换，下次开始生效）"))
        autoSwitch = makeSwitch("自动连播 · 依次跳完全部姿势") { checked ->
            if (!syncing) lifecycleScope.launch { repo.setAutoPlay(checked) }
        }
        controlBinders += { s -> autoSwitch.isChecked = s.autoPlay }
        content.addView(autoSwitch)

        motionButton = makeButton("", primary = true).apply {
            gravity = Gravity.CENTER
            setOnClickListener { showMotionDropdown() }
        }
        content.addView(motionButton, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(48)).apply { topMargin = dp(8) })

        content.addView(sectionLabel("速度（0.5×–2.0×，即时生效）"))
        speedLabel = valueLabel("")
        content.addView(speedLabel)
        val speedSeek = makeSeek(10, 40) { v ->
            if (syncing) return@makeSeek
            speedLabel.text = String.format(Locale.getDefault(), "速度  %.1f×", v / 20f)
            lifecycleScope.launch { repo.setSpeed(v / 20f) }
        }
        controlBinders += { s -> speedSeek.progress = ((s.speed * 20).toInt() - 10).coerceIn(0, speedSeek.max) }
        content.addView(speedSeek)

        content.addView(sectionLabel("舞台比例（40%–85%，下次开始生效）"))
        stageLabel = valueLabel("")
        content.addView(stageLabel)
        val stageSeek = makeSeek(40, 85) { v ->
            if (syncing) return@makeSeek
            stageLabel.text = "舞台比例  $v%"
            lifecycleScope.launch { repo.setStageScale(v / 100f) }
        }
        controlBinders += { s -> stageSeek.progress = ((s.stageScale * 100).toInt() - 40).coerceIn(0, stageSeek.max) }
        content.addView(stageSeek)

        content.addView(sectionLabel("参与图标数（5–24，下次开始生效）"))
        countLabel = valueLabel("")
        content.addView(countLabel)
        val countSeek = makeSeek(5, 24) { v ->
            if (syncing) return@makeSeek
            countLabel.text = "参与图标数  $v"
            lifecycleScope.launch { repo.setIconCount(v) }
        }
        controlBinders += { s -> countSeek.progress = (s.iconCount - 5).coerceIn(0, countSeek.max) }
        content.addView(countSeek)

        content.addView(sectionLabel("固定节拍（60–180 BPM，下次开始生效）"))
        bpmLabel = valueLabel("")
        content.addView(bpmLabel)
        val bpmSeek = makeSeek(60, 180) { v ->
            if (syncing) return@makeSeek
            bpmLabel.text = "固定节拍  $v BPM"
            lifecycleScope.launch { repo.setFixedBpm(v) }
        }
        controlBinders += { s -> bpmSeek.progress = (s.fixedBpm - 60).coerceIn(0, bpmSeek.max) }
        content.addView(bpmSeek)

        content.addView(sectionLabel("其他"))
        val labelsSwitch = makeSwitch("显示图标标签") { checked ->
            if (!syncing) lifecycleScope.launch { repo.setShowLabels(checked) }
        }
        controlBinders += { s -> labelsSwitch.isChecked = s.showLabels }
        content.addView(labelsSwitch)
        val lockSwitch = makeSwitch("表演锁：跳舞时不启动应用（防误触）") { checked ->
            if (!syncing) lifecycleScope.launch { repo.setPerformanceLock(checked) }
        }
        controlBinders += { s -> lockSwitch.isChecked = s.performanceLock }
        content.addView(lockSwitch)
        val reduceSwitch = makeSwitch("减少动效：约 30FPS 省电") { checked ->
            if (!syncing) lifecycleScope.launch { repo.setReduceMotion(checked) }
        }
        controlBinders += { s -> reduceSwitch.isChecked = s.reduceMotion }
        content.addView(reduceSwitch)

        content.addView(sectionLabel("关于与更新"))
        val versionLabel = valueLabel("当前版本  v${updateManager.currentVersion()}")
        content.addView(versionLabel)
        val githubLink = valueLabel("项目地址  ${UpdateManager.REPO_URL}").apply {
            setTextColor(Color.rgb(120, 160, 255))
            isClickable = true
            setOnClickListener {
                runCatching {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(UpdateManager.REPO_URL)))
                }
            }
        }
        content.addView(githubLink, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(4)
        })
        val checkUpdate = makeButton("检查更新", primary = true)
        checkUpdate.setOnClickListener { checkUpdate(checkUpdate) }
        content.addView(checkUpdate, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(48)).apply { topMargin = dp(10) })

        val homeSettings = makeButton("系统桌面设置", primary = false)
        homeSettings.setOnClickListener { HomeRoleController(this).openHomeSettings() }
        content.addView(homeSettings, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(48)).apply { topMargin = dp(18) })

        val license = makeButton("许可证（MIT）", primary = false)
        license.setOnClickListener { showLicense() }
        content.addView(license, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(48)).apply { topMargin = dp(10) })

        val note = TextView(this).apply {
            text = "内置 103 个原创动作（99 个姿势 + 4 个基础动作），参数化生成（MIT）；仅「检查更新」联网访问 GitHub Releases，其余功能离线运行，不采集任何数据。"
            setTextColor(Color.argb(150, 255, 255, 255))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setLineSpacing(dp(3).toFloat(), 1f)
        }
        content.addView(note, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(14)
        })

        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        return root
    }

    /** 在线更新：查 GitHub Releases 最新版；有新版本弹更新说明，确认后下载并拉起系统安装器。 */
    private fun checkUpdate(btn: Button) {
        if (updateBusy) return
        updateBusy = true
        btn.isEnabled = false
        btn.text = "检查中…"
        lifecycleScope.launch {
            val latest = updateManager.fetchLatest()
            updateBusy = false
            btn.isEnabled = true
            btn.text = "检查更新"
            if (latest == null) {
                toast("检查更新失败，请检查网络")
                return@launch
            }
            if (!updateManager.isNewer(latest.tag, updateManager.currentVersion())) {
                toast("已是最新版本  v${updateManager.currentVersion()}")
                return@launch
            }
            showUpdateDialog(latest)
        }
    }

    private fun showUpdateDialog(release: UpdateManager.Release) {
        val sizeMb = if (release.sizeBytes > 0) release.sizeBytes / 1048576.0 else 0.0
        val sizeText = if (sizeMb > 0) String.format(Locale.getDefault(), "（%.1f MB）", sizeMb) else ""
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("发现新版本  ${release.tag}")
            .setMessage("${release.title}$sizeText\n\n${release.notes.take(800)}")
            .setPositiveButton("下载并安装") { _, _ -> downloadAndInstall(release) }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun downloadAndInstall(release: UpdateManager.Release) {
        if (updateBusy) return
        updateBusy = true
        val progress = ProgressDialog(this).apply {
            setTitle("正在下载更新")
            setMessage(release.tag)
            setProgressStyle(ProgressDialog.STYLE_HORIZONTAL)
            isIndeterminate = false
            max = 100
            setCancelable(true)
            setOnCancelListener { updateManager.cancelDownload() }
            setButton(ProgressDialog.BUTTON_NEGATIVE, "取消下载") { _, _ ->
                updateManager.cancelDownload()
            }
            show()
        }
        lifecycleScope.launch {
            val apk = updateManager.downloadApk(release) { done, total ->
                if (total > 0) {
                    runOnUiThread {
                        progress.progress = (done * 100 / total).toInt().coerceIn(0, 100)
                    }
                }
            }
            updateBusy = false
            runOnUiThread { progress.dismiss() }
            if (apk == null) {
                toast(if (updateManager.isDownloadCancelled()) "已取消下载" else "下载失败，请重试")
            } else {
                updateManager.install(apk)
            }
        }
    }

    private fun toast(msg: String) =
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    private fun sectionLabel(text: String): TextView = TextView(this).apply {
        this.text = text
        setTextColor(Color.rgb(180, 160, 255))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Typeface.DEFAULT_BOLD
        setPadding(0, dp(18), 0, dp(4))
    }

    private fun valueLabel(text: String): TextView = TextView(this).apply {
        this.text = text
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
    }

    private fun makeSeek(min: Int, max: Int, onChanged: (Int) -> Unit): SeekBar =
        SeekBar(this).apply {
            this.max = max - min
            setPadding(dp(4), 0, dp(4), 0)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar, progress: Int, fromUser: Boolean) {
                    if (fromUser) onChanged(min + progress)
                }
                override fun onStartTrackingTouch(sb: SeekBar) {}
                override fun onStopTrackingTouch(sb: SeekBar) {}
            })
        }

    private fun makeSwitch(text: String, onChanged: (Boolean) -> Unit): Switch =
        Switch(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setOnCheckedChangeListener { _: CompoundButton, checked: Boolean ->
                onChanged(checked)
            }
        }

    /** 动作下拉列表：自动连播 + 103 个动作，选择单个动作时自动关闭连播。 */
    private fun showMotionDropdown() {
        val labels = ArrayList<String>(catalog.size + 1)
        labels.add("自动连播 · 依次跳完全部姿势")
        for (m in catalog) labels.add(formatEntry(m))

        val popup = ListPopupWindow(this)
        popup.anchorView = motionButton
        popup.width = motionButton.width.coerceAtLeast(dp(320))
        popup.height = dp(420)
        popup.isModal = true
        popup.setBackgroundDrawable(GradientDrawable().apply {
            setColor(Color.rgb(40, 34, 80))
            cornerRadius = dp(12).toFloat()
        })
        popup.setAdapter(object : ArrayAdapter<String>(
            this, android.R.layout.simple_list_item_1, labels
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getView(position, convertView, parent) as TextView
                v.setTextColor(Color.WHITE)
                v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                v.setBackgroundColor(Color.TRANSPARENT)
                v.setPadding(dp(16), dp(13), dp(16), dp(13))
                return v
            }
        })
        popup.setOnItemClickListener { _, _, position, _ ->
            popup.dismiss()
            if (position == 0) {
                lifecycleScope.launch { repo.setAutoPlay(true) }
            } else {
                val m = catalog[position - 1]
                lifecycleScope.launch {
                    repo.setMotionId(m.id)
                    repo.setAutoPlay(false)
                }
            }
        }
        popup.show()
    }

    private fun formatEntry(m: MotionCatalogEntry): String = buildString {
        append(m.name)
        if (m.durationSec > 0f) append(" · ${m.durationSec.toInt()}秒")
        if (m.hasBall) append(" · 含球")
    }

    private fun makeButton(text: String, primary: Boolean): Button =
        Button(this).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTextColor(if (primary) Color.WHITE else Color.rgb(180, 160, 255))
            background = GradientDrawable().apply {
                if (primary) setColor(Color.rgb(108, 77, 246))
                else {
                    setColor(Color.TRANSPARENT)
                    setStroke(dp(1.5f), Color.rgb(108, 77, 246))
                }
                cornerRadius = dp(12f).toFloat()
            }
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
        }

    /** 动作目录来自 assets/motions/index.json；缺失时兜底为原始 4 个动作。 */
    private fun loadCatalog(): List<MotionCatalogEntry> {
        val catalog = MotionAssetRepository(this).catalog()
        if (catalog.isNotEmpty()) return catalog
        return listOf(
            MotionCatalogEntry("basketball", "篮球运球", true, 8f),
            MotionCatalogEntry("idle", "静立呼吸", false, 4f),
            MotionCatalogEntry("wave", "摆臂挥手", false, 4f),
            MotionCatalogEntry("squat", "深蹲律动", false, 4f)
        )
    }

    private fun showLicense() {
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("许可证")
            .setMessage(
                "MIT License\n\nCopyright (c) 2026 paipiange\n\n" +
                    "Permission is hereby granted, free of charge, to any person obtaining a copy " +
                    "of this software and associated documentation files (the \"Software\"), to deal " +
                    "in the Software without restriction, including without limitation the rights " +
                    "to use, copy, modify, merge, publish, distribute, sublicense, and/or sell " +
                    "copies of the Software, and to permit persons to whom the Software is " +
                    "furnished to do so, subject to the following conditions:\n\n" +
                    "The above copyright notice and this permission notice shall be included in all " +
                    "copies or substantial portions of the Software.\n\n" +
                    "THE SOFTWARE IS PROVIDED \"AS IS\", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR " +
                    "IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, " +
                    "FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE " +
                    "AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER " +
                    "LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, " +
                    "OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE " +
                    "SOFTWARE.\n\n动作素材为原创参数化生成（tools/generate_motions.py），同仓库 MIT 授权。"
            )
            .setPositiveButton("关闭", null)
            .show()
    }

    private fun dp(v: Number): Int = (v.toFloat() * resources.displayMetrics.density).toInt()
}
