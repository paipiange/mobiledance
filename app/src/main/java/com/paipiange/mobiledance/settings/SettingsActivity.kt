package com.paipiange.mobiledance.settings

import android.app.ProgressDialog
import android.content.Context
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
import com.paipiange.mobiledance.R
import com.paipiange.mobiledance.dance.MotionAssetRepository
import com.paipiange.mobiledance.dance.MotionCatalogEntry
import com.paipiange.mobiledance.dance.localizedMotionName
import com.paipiange.mobiledance.launcher.HomeRoleController
import com.paipiange.mobiledance.storage.LauncherSettings
import com.paipiange.mobiledance.storage.SettingsRepository
import com.paipiange.mobiledance.update.UpdateManager
import com.paipiange.mobiledance.util.AppLocale
import kotlinx.coroutines.launch

/**
 * 设置页（M4）：动作（124 个内置动作下拉选择 + 自动连播）、速度、舞台比例、参与图标数、
 * 固定节拍、语言（跟随系统/中文/英文）、显示标签、表演锁、减少动效；
 * 以及系统桌面设置、官网/项目地址与许可证入口。返回按钮退出设置。
 * 全部写入 DataStore；速度与减少动效即时生效，其余下次开始跳舞时生效。
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var repo: SettingsRepository
    private lateinit var speedLabel: TextView
    private lateinit var stageLabel: TextView
    private lateinit var countLabel: TextView
    private lateinit var bpmLabel: TextView
    private lateinit var motionButton: Button
    private lateinit var languageButton: Button
    private lateinit var autoSwitch: Switch
    private val controlBinders = ArrayList<(LauncherSettings) -> Unit>()
    private var currentSettings = LauncherSettings()
    private var syncing = false
    private var catalog: List<MotionCatalogEntry> = emptyList()
    private val updateManager by lazy { UpdateManager(this) }
    private var updateBusy = false
    private var uiLangTag: String? = null

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        uiLangTag = AppLocale.appliedTag
        repo = SettingsRepository(applicationContext)
        catalog = loadCatalog()
        setContentView(buildUi())
        lifecycleScope.launch {
            repo.settings.collect { s -> render(s) }
        }
    }

    override fun onResume() {
        super.onResume()
        if (uiLangTag != AppLocale.appliedTag) recreate()
    }

    private fun render(s: LauncherSettings) {
        currentSettings = s
        motionButton.text = if (s.autoPlay) {
            getString(R.string.settings_auto_play)
        } else {
            catalog.firstOrNull { it.id == s.motionId }?.let {
                getString(R.string.settings_motion_value, formatEntry(it))
            } ?: getString(R.string.settings_motion_value, s.motionId)
        }
        speedLabel.text = getString(R.string.settings_speed_label, s.speed)
        stageLabel.text = getString(R.string.settings_stage_label, (s.stageScale * 100).toInt())
        countLabel.text = getString(R.string.settings_count_label, s.iconCount)
        bpmLabel.text = getString(R.string.settings_bpm_label, s.fixedBpm)
        languageButton.text = getString(R.string.settings_language_value, currentLanguageName())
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

        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val backButton = makeButton(getString(R.string.settings_back), primary = false).apply {
            minWidth = dp(76)
            setOnClickListener { finish() }
        }
        titleRow.addView(backButton, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, dp(42)))
        val title = TextView(this).apply {
            text = getString(R.string.settings_title)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(16), 0, 0, 0)
        }
        titleRow.addView(title, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        content.addView(titleRow)
        content.addView(sectionLabel(getString(R.string.settings_motion_section)))
        autoSwitch = makeSwitch(getString(R.string.settings_auto_play)) { checked ->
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

        content.addView(sectionLabel(getString(R.string.settings_speed_section)))
        speedLabel = valueLabel("")
        content.addView(speedLabel)
        val speedSeek = makeSeek(10, 40) { v ->
            if (syncing) return@makeSeek
            speedLabel.text = getString(R.string.settings_speed_label, v / 20f)
            lifecycleScope.launch { repo.setSpeed(v / 20f) }
        }
        controlBinders += { s -> speedSeek.progress = ((s.speed * 20).toInt() - 10).coerceIn(0, speedSeek.max) }
        content.addView(speedSeek)

        content.addView(sectionLabel(getString(R.string.settings_stage_section)))
        stageLabel = valueLabel("")
        content.addView(stageLabel)
        val stageSeek = makeSeek(40, 85) { v ->
            if (syncing) return@makeSeek
            stageLabel.text = getString(R.string.settings_stage_label, v)
            lifecycleScope.launch { repo.setStageScale(v / 100f) }
        }
        controlBinders += { s -> stageSeek.progress = ((s.stageScale * 100).toInt() - 40).coerceIn(0, stageSeek.max) }
        content.addView(stageSeek)

        content.addView(sectionLabel(getString(R.string.settings_count_section)))
        countLabel = valueLabel("")
        content.addView(countLabel)
        val countSeek = makeSeek(5, 24) { v ->
            if (syncing) return@makeSeek
            countLabel.text = getString(R.string.settings_count_label, v)
            lifecycleScope.launch { repo.setIconCount(v) }
        }
        controlBinders += { s -> countSeek.progress = (s.iconCount - 5).coerceIn(0, countSeek.max) }
        content.addView(countSeek)

        content.addView(sectionLabel(getString(R.string.settings_bpm_section)))
        bpmLabel = valueLabel("")
        content.addView(bpmLabel)
        val bpmSeek = makeSeek(60, 180) { v ->
            if (syncing) return@makeSeek
            bpmLabel.text = getString(R.string.settings_bpm_label, v)
            lifecycleScope.launch { repo.setFixedBpm(v) }
        }
        controlBinders += { s -> bpmSeek.progress = (s.fixedBpm - 60).coerceIn(0, bpmSeek.max) }
        content.addView(bpmSeek)

        content.addView(sectionLabel(getString(R.string.settings_language_section)))
        languageButton = makeButton("", primary = false).apply {
            gravity = Gravity.CENTER
            setOnClickListener { showLanguageDropdown() }
        }
        content.addView(languageButton, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(48)).apply { topMargin = dp(4) })

        content.addView(sectionLabel(getString(R.string.settings_other)))
        val labelsSwitch = makeSwitch(getString(R.string.settings_show_labels)) { checked ->
            if (!syncing) lifecycleScope.launch { repo.setShowLabels(checked) }
        }
        controlBinders += { s -> labelsSwitch.isChecked = s.showLabels }
        content.addView(labelsSwitch)
        val lockSwitch = makeSwitch(getString(R.string.settings_perf_lock)) { checked ->
            if (!syncing) lifecycleScope.launch { repo.setPerformanceLock(checked) }
        }
        controlBinders += { s -> lockSwitch.isChecked = s.performanceLock }
        content.addView(lockSwitch)
        val reduceSwitch = makeSwitch(getString(R.string.settings_reduce_motion)) { checked ->
            if (!syncing) lifecycleScope.launch { repo.setReduceMotion(checked) }
        }
        controlBinders += { s -> reduceSwitch.isChecked = s.reduceMotion }
        content.addView(reduceSwitch)

        content.addView(sectionLabel(getString(R.string.settings_about)))
        val versionLabel = valueLabel(
            getString(R.string.settings_version, updateManager.currentVersion()))
        content.addView(versionLabel)
        val githubLink = valueLabel(
            getString(R.string.settings_repo, UpdateManager.REPO_URL)).apply {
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
        val websiteLink = valueLabel(
            getString(R.string.settings_website, UpdateManager.WEBSITE_URL)).apply {
            setTextColor(Color.rgb(120, 160, 255))
            isClickable = true
            setOnClickListener {
                runCatching {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(UpdateManager.WEBSITE_URL)))
                }
            }
        }
        content.addView(websiteLink, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(4)
        })
        val checkUpdate = makeButton(getString(R.string.settings_check_update), primary = true)
        checkUpdate.setOnClickListener { checkUpdate(checkUpdate) }
        content.addView(checkUpdate, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(48)).apply { topMargin = dp(10) })

        val homeSettings = makeButton(getString(R.string.settings_home_settings), primary = false)
        homeSettings.setOnClickListener { HomeRoleController(this).openHomeSettings() }
        content.addView(homeSettings, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(48)).apply { topMargin = dp(18) })

        val license = makeButton(getString(R.string.settings_license), primary = false)
        license.setOnClickListener { showLicense() }
        content.addView(license, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(48)).apply { topMargin = dp(10) })

        val note = TextView(this).apply {
            text = getString(R.string.settings_footer_note)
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
        btn.text = getString(R.string.settings_checking)
        lifecycleScope.launch {
            val latest = updateManager.fetchLatest()
            updateBusy = false
            btn.isEnabled = true
            btn.text = getString(R.string.settings_check_update)
            if (latest == null) {
                toast(getString(R.string.settings_check_failed))
                return@launch
            }
            if (!updateManager.isNewer(latest.tag, updateManager.currentVersion())) {
                toast(getString(R.string.settings_already_latest, updateManager.currentVersion()))
                return@launch
            }
            showUpdateDialog(latest)
        }
    }

    private fun showUpdateDialog(release: UpdateManager.Release) {
        val sizeMb = if (release.sizeBytes > 0) release.sizeBytes / 1048576.0 else 0.0
        val sizeText = if (sizeMb > 0) getString(R.string.settings_size_mb, sizeMb) else ""
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(getString(R.string.settings_new_version, release.tag))
            .setMessage("${release.title}$sizeText\n\n${release.notes.take(800)}")
            .setPositiveButton(getString(R.string.settings_download_install)) { _, _ -> downloadAndInstall(release) }
            .setNegativeButton(getString(R.string.settings_cancel), null)
            .show()
    }

    private fun downloadAndInstall(release: UpdateManager.Release) {
        if (updateBusy) return
        updateBusy = true
        val progress = ProgressDialog(this).apply {
            setTitle(getString(R.string.settings_downloading))
            setMessage(release.tag)
            setProgressStyle(ProgressDialog.STYLE_HORIZONTAL)
            isIndeterminate = false
            max = 100
            setCancelable(true)
            setOnCancelListener { updateManager.cancelDownload() }
            setButton(ProgressDialog.BUTTON_NEGATIVE, getString(R.string.settings_cancel_download)) { _, _ ->
                updateManager.cancelDownload()
            }
            show()
        }
        lifecycleScope.launch {
            val apk = updateManager.downloadApk(
                release,
                onProgress = { done, total ->
                    if (total > 0) {
                        runOnUiThread {
                            progress.progress = (done * 100 / total).toInt().coerceIn(0, 100)
                        }
                    }
                },
                onMirrorSwitched = { mirror ->
                    runOnUiThread {
                        progress.setMessage(
                            if (mirror) "${release.tag} ${getString(R.string.settings_download_mirror)}"
                            else release.tag
                        )
                    }
                }
            )
            updateBusy = false
            runOnUiThread { progress.dismiss() }
            if (apk == null) {
                toast(getString(
                    if (updateManager.isDownloadCancelled()) R.string.settings_download_cancelled
                    else R.string.settings_download_failed))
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

    /** 动作下拉列表：自动连播 + 124 个动作，选择单个动作时自动关闭连播。 */
    private fun showMotionDropdown() {
        val labels = ArrayList<String>(catalog.size + 1)
        labels.add(getString(R.string.settings_auto_play))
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

    /** 语言下拉：跟随系统 / 简体中文 / English，选择后立即切换并重建界面。 */
    private fun showLanguageDropdown() {
        val labels = listOf(
            getString(R.string.language_system),
            getString(R.string.language_zh),
            getString(R.string.language_en)
        )
        val tags = listOf(AppLocale.TAG_SYSTEM, AppLocale.TAG_ZH, AppLocale.TAG_EN)
        val current = AppLocale.currentTag(this)

        val popup = ListPopupWindow(this)
        popup.anchorView = languageButton
        popup.width = languageButton.width.coerceAtLeast(dp(320))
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
                v.text = "${labels[position]}${if (tags[position] == current) "  ✓" else ""}"
                return v
            }
        })
        popup.setOnItemClickListener { _, _, position, _ ->
            popup.dismiss()
            val tag = tags[position]
            if (tag != AppLocale.currentTag(this)) {
                AppLocale.setTag(this, tag)
                recreate()
            }
        }
        popup.show()
    }

    private fun currentLanguageName(): String = when (AppLocale.currentTag(this)) {
        AppLocale.TAG_ZH -> getString(R.string.language_zh)
        AppLocale.TAG_EN -> getString(R.string.language_en)
        else -> getString(R.string.language_system)
    }

    private fun formatEntry(m: MotionCatalogEntry): String = buildString {
        append(localizedMotionName(m.name, m.nameEn))
        if (m.durationSec > 0f) append(getString(R.string.settings_motion_duration, m.durationSec.toInt()))
        if (m.hasBall) append(getString(R.string.settings_motion_ball))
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
            MotionCatalogEntry("basketball",
                getString(R.string.settings_fallback_basketball),
                getString(R.string.settings_fallback_basketball), true, 8f),
            MotionCatalogEntry("idle",
                getString(R.string.settings_fallback_idle),
                getString(R.string.settings_fallback_idle), false, 4f),
            MotionCatalogEntry("wave",
                getString(R.string.settings_fallback_wave),
                getString(R.string.settings_fallback_wave), false, 4f),
            MotionCatalogEntry("squat",
                getString(R.string.settings_fallback_squat),
                getString(R.string.settings_fallback_squat), false, 4f)
        )
    }

    private fun showLicense() {
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(getString(R.string.settings_license_title))
            .setMessage(getString(R.string.settings_license_body))
            .setPositiveButton(getString(R.string.settings_close), null)
            .show()
    }

    private fun dp(v: Number): Int = (v.toFloat() * resources.displayMetrics.density).toInt()
}
