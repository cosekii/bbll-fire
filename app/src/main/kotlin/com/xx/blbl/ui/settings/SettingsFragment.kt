package com.xx.blbl.ui.settings

import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.edit
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.os.bundleOf
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.cast.CastReceiver
import com.xx.blbl.model.common.ZoneModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.platform.CacheMaintenance
import com.xx.blbl.platform.FieldFocus
import com.xx.blbl.platform.Look
import com.xx.blbl.platform.RecyclerFocus
import com.xx.blbl.ui.card.Card
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.dialog.PhonePageDialog
import com.xx.blbl.ui.screen.BaseScreenFragment
import com.xx.blbl.ui.screen.ScreenResult
import java.util.Locale

private const val REOPEN = "appearance"

/** One line of a group. Without [open] it is a fact. */
internal class Setting(val title: String, val value: () -> String, val open: (() -> Unit)? = null)

/** The groups of settings on the left and the lines of one group on the right. */
class SettingsFragment : BaseScreenFragment() {
    private val lines = CardAdapter(::Line) { _, setting, _ -> setting.open?.invoke() }
    private val groups: Map<Int, () -> List<Setting>> = mapOf(
        R.id.button_setting_common to ::commonSettings,
        R.id.button_setting_appearance to ::appearanceSettings,
        R.id.button_setting_play to ::playerSettings,
        R.id.button_setting_dm to ::danmakuSettings,
        R.id.button_setting_about to { emptyList() },
        R.id.button_setting_device to ::device
    )
    private var list: RecyclerView? = null
    private var cacheSize = "0.0kb"
    private var zone = ""

    override fun layoutResource() = R.layout.fragment_settings

    override fun hasToolbar() = true

    override fun bindScreen(view: View) {
        setScreenTitle(getString(R.string.setting))
        lines.setHasLoadMoreRow(false)
        val list = view.findViewById<RecyclerView>(R.id.recyclerViewSetting)
        this.list = list
        list.layoutManager = LinearLayoutManager(context)
        list.adapter = lines
        list.itemAnimator = null
        for (group in groups.keys) {
            view.findViewById<View>(group).setOnClickListener { show(view, group) }
        }
        val changed = arguments?.getInt(REOPEN, -1) ?: -1
        arguments?.remove(REOPEN)
        if (changed >= 0) {
            show(view, R.id.button_setting_appearance)
            RecyclerFocus.request(list, changed)
        } else {
            show(view, R.id.button_setting_common)
            val first = view.findViewById<View>(R.id.button_setting_common)
            first.post(first::requestFocusFromTouch)
        }
        measureCache()
    }

    private fun show(view: View, chosen: Int) {
        for (group in groups.keys) view.findViewById<View>(group).isSelected = group == chosen
        val about = chosen == R.id.button_setting_about
        view.findViewById<View>(R.id.container_about).isVisible = about
        list?.isVisible = !about
        lines.replaceItems(groups.getValue(chosen)())
    }

    internal fun refresh() = lines.notifyItemRangeChanged(0, lines.itemCount)

    private fun measureCache() = runIo {
        val bytes = CacheMaintenance.size(AppController.instance())
        runOnMain {
            cacheSize = String.format(Locale.CHINA, "%.2f MB", bytes / 1048576.0)
            refresh()
        }
    }

    internal fun cache() = Setting(getString(R.string.clear_cache), { cacheSize }) {
        CacheMaintenance.clear(requireContext()) { measureCache() }
    }

    internal fun version() = Setting(getString(R.string.check_version), ::installed) {
        UpdateCheck.run(this, installed())
    }

    private fun installed(): String = with(requireContext()) {
        val app = packageManager.getPackageInfo(packageName, 0)
        "${app.versionName} (${PackageInfoCompat.getLongVersionCode(app)})"
    }

    internal fun castName() =
        Setting("投屏设备名称", { CastReceiver.deviceName(requireContext()) }, ::renameCast)

    private fun renameCast() {
        val field = EditText(requireContext())
        field.setSingleLine()
        FieldFocus.letLeave(field, null)
        field.setText(CastReceiver.deviceName(requireContext()))
        val inset = FrameLayout(requireContext())
        inset.setPadding(Look.px(40), Look.px(16), Look.px(40), 0)
        inset.addView(field)
        AlertDialog.Builder(requireContext())
            .setTitle("投屏设备名称（留空恢复默认）")
            .setView(inset)
            .setNegativeButton("取消", null)
            .setPositiveButton("确定") { _, _ ->
                val name = field.text.toString().trim()
                Look.prefs(requireContext()).edit { putString(CastReceiver.NAME, name) }
                refresh()
                requireHostActivity().restartCastReceiver()
            }
            .show()
    }

    internal fun phonePage() = Setting("手机投放与输入", { "扫码打开" }) {
        PhonePageDialog.show(requireHostActivity())
    }

    /** Every view has read its font, colours and corners already, so all are made again. */
    internal fun recreateAt(line: Int) {
        arguments = bundleOf(REOPEN to line)
        requireActivity().recreate()
    }

    private fun device(): List<Setting> {
        val network = AppController.network()
        network.getZoneInfo(
            ScreenResult.bind(
                this,
                { answer: BaseResponse<ZoneModel> ->
                    answer.data?.let { zone = "$it" }
                    refresh()
                },
                {}
            )
        )

        fun fact(title: String, value: String) = Setting(title, { value })
        val screen = applicationState()
        return listOf(
            fact("CPU", "${Build.HARDWARE} ${Build.SUPPORTED_ABIS.joinToString(" ")}"),
            fact("设备", "${Build.MANUFACTURER} ${Build.MODEL}"),
            fact("系统", "Android ${Build.VERSION.RELEASE} API${Build.VERSION.SDK_INT}"),
            fact("分辨率", "${screen.displayWidth}x${screen.displayHeight}"),
            Setting("网络", { zone }),
            Setting("User-Agent（按确定键刷新）", { network.currentUA }) {
                network.refreshUA()
                refresh()
            }
        )
    }

    override fun releaseScreenView() {
        list?.adapter = null
        list = null
        super.releaseScreenView()
    }
}

private class Line(parent: ViewGroup) : Card<Setting>(parent, R.layout.cell_setting) {
    override fun bind(item: Setting) {
        itemView.findViewById<TextView>(R.id.text_title).text = item.title
        itemView.findViewById<TextView>(R.id.text_sub).text = item.value()
        itemView.findViewById<View>(R.id.icon_more).isInvisible = item.open == null
    }
}
