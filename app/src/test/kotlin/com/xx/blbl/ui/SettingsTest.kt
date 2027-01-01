package com.xx.blbl.ui

import android.app.Dialog
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.google.android.material.tabs.TabLayout
import com.xx.blbl.R
import com.xx.blbl.cast.CastReceiver
import com.xx.blbl.model.common.ZoneModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.platform.Look
import com.xx.blbl.ui.catalog.CategoryFragment
import com.xx.blbl.ui.settings.SettingsFragment
import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.`when`
import org.robolectric.shadows.ShadowDialog

private const val ORDER = "分区顺序"

/** Every setting, what it saves and what the page shows for it. */
class SettingsTest : ListTest() {
    private lateinit var page: SettingsFragment
    private val list get() = page.requireView().findViewById<RecyclerView>(R.id.recyclerViewSetting)
    private val lines get() = (0 until checkNotNull(list.adapter).itemCount).map { line(it) }

    private val common = R.id.button_setting_common
    private val player = R.id.button_setting_play
    private val danmaku = R.id.button_setting_dm
    private val appearance = R.id.button_setting_appearance
    private val device = R.id.button_setting_device
    private val about = R.id.button_setting_about

    private fun open(group: Int = common) {
        page = show(SettingsFragment())
        choose(group)
    }

    private fun choose(group: Int) {
        page.requireView().findViewById<View>(group).performClick()
        idle()
    }

    private fun line(position: Int) = list.row(position).run { label(R.id.text_title) to info() }

    private fun View.info() = label(R.id.text_sub).orEmpty()

    private fun window(dialog: Dialog?) = checkNotNull(dialog?.window).decorView

    private fun words() = window(dialog()).all().filterIsInstance<TextView>()
        .map { it.text.toString() }.filter { it.isNotEmpty() }.toList()

    private fun options() = window(dialog()).all().filterIsInstance<RecyclerView>().single()

    private fun RecyclerView.labels() = (0 until checkNotNull(adapter).itemCount).map {
        row(it).label(R.id.text_view_primary)
    }

    /** Opens the row called [title] and takes [option]. */
    private fun pick(title: String, option: String) {
        list.row(lines.indexOfFirst { it.first == title }).performClick()
        idle()
        assertTrue(title, words().first().startsWith(title))
        val options = options()
        options.row(options.labels().indexOf(option)).performClick()
        idle()
        assertEquals(null, dialog())
    }

    private fun info(title: String) = lines.first { it.first == title }.second

    private fun saves(title: String, option: String, key: String, value: Any) {
        val row = list.row(lines.indexOfFirst { it.first == title })
        if (row.findViewById<View>(R.id.icon_more).isVisible) {
            pick(title, option)
        } else {
            row.requestFocusFromTouch()
            row.performClick()
            idle()
            assertEquals("a switch needs one press", null, dialog())
            assertTrue(title, row.isFocused)
        }
        assertEquals(title, value, preferences.all[key])
        assertEquals(title, option + if (key == "ffSeekSecond") "s" else "", info(title))
    }

    /** The layout cannot ask for it before Android 12. */
    @Test
    fun theListKeepsItsRoundCorners() {
        open()
        assertTrue(list.clipToOutline)
    }

    @Test
    fun startsWithTheCommonSettings() {
        preferences.edit().putInt("cacheLimit", 0).commit()
        open()
        assertTrue(page.requireView().findViewById<View>(common).isSelected)
        assertEquals(
            listOf(
                "默认启动页面", "图片质量", "主题", "接收手机投屏", "投屏设备名称",
                "手机投放与输入", "检查更新", "屏蔽关键词", "屏蔽的 UP 主", "分区顺序",
                "以全屏模式运行", "缓存限制", "清除缓存"
            ),
            lines.map { it.first }
        )
        assertEquals("不限制", info("缓存限制"))
        assertEquals(listOf("热门", "中尺寸", "深色（跟随封面）", "开"), lines.subList(0, 4).map { it.second })
        assertEquals("扫码打开", info("手机投放与输入"))
        assertTrue("(" in info("检查更新"))
        assertTrue(list.row(0).findViewById<View>(R.id.icon_more).isVisible)
    }

    @Test
    fun switchesHaveNoArrow() {
        open()
        val switches = mutableListOf<String?>()
        for (group in listOf(common, appearance, player, danmaku)) {
            choose(group)
            switches += lines.indices
                .filterNot { list.row(it).findViewById<View>(R.id.icon_more).isVisible }
                .map { lines[it].first }
        }
        assertEquals(
            listOf(
                "接收手机投屏", "以全屏模式运行", "减少动画", "都播完后退出播放器",
                "显示快进快退按钮", "默认启用字幕", "显示视频调试信息", "显示视频详情页",
                "显示底部常驻进度条", "简化操作按键", "显示上下集切换按钮", "显示弹幕开关按钮",
                "播放时显示时钟", "高能进度条", "番剧自动跳过片头片尾", "音量均衡", "弹幕开关",
                "允许顶部悬停弹幕", "允许底部悬停弹幕", "允许会员彩色弹幕"
            ),
            switches
        )
    }

    @Test
    fun savesTheCommonSettings() {
        open()
        pick("缓存限制", "100M")
        assertEquals(100, preferences.getInt("cacheLimit", 0))
        pick("缓存限制", "10M")
        assertEquals(10, preferences.getInt("cacheLimit", 0))
        pick("缓存限制", "不限制")
        assertEquals(0, preferences.getInt("cacheLimit", -1))
        saves("默认启动页面", "推荐", "defaultStartPage", 0)
        saves("默认启动页面", "稍后观看", "defaultStartPage", 8)
        saves("默认启动页面", "订阅合集", "defaultStartPage", 9)
        saves("图片质量", "原图", "imageQualityLevel", 3)
        assertEquals(3, account.imageQuality)
        saves("以全屏模式运行", "关", "fullscreenEnable", false)
        assertEquals(text(R.string.fullscreen_app_tip), lastToast())
        saves("以全屏模式运行", "开", "fullscreenEnable", true)
        saves("接收手机投屏", "关", CastReceiver.ENABLED, false)
        choose(player)
        choose(common)
        assertEquals("订阅合集", info("默认启动页面"))
        assertEquals("关", info("接收手机投屏"))
    }

    @Test
    fun savesThePlayerSettings() {
        account.premiumMember = false
        open(player)
        assertEquals(22, lines.size)
        saves("默认画质", "720P", "defaultResolution", 64)
        assertEquals(null, lastToast())
        saves("默认画质", "1080P", "defaultResolution", 80)
        assertEquals(text(R.string.change_resolution_need_login), lastToast())
        saves("默认画质", "Dolby Vision", "defaultResolution", 126)
        assertEquals(text(R.string.change_resolution_need_vip), lastToast())
        saves("默认音轨", "Hi-Res", "defaultAudioTrack", 30251)
        saves("默认音轨", "64Kbps", "defaultAudioTrack", 30216)
        saves("默认播放速度", "1.25", "defaultPlaySpeed", 1.25f)
        saves("播放完成后", "播列表中的下一个", "continuationPlayType", 2)
        assertEquals(2, account.continuationMode)
        saves("都播完后退出播放器", "开", "exitPlayerAfterPlay", true)
        saves("显示快进快退按钮", "开", "showFfRe", true)
        saves("视频编码", "AV1", "videoCodec", 2)
        saves("默认启用字幕", "开", "showSubtitle", 1)
        saves("默认启用字幕", "关", "showSubtitle", 0)
        saves("字幕字号", "60", "subtitleTextSize", 60)
        saves("字幕描边加粗", "描边", "subtitleEdge", 1)
        saves("字幕描边加粗", "关", "subtitleEdge", 0)
        saves("字幕描边加粗", "加粗", "subtitleEdge", 2)
        saves("显示视频调试信息", "开", "showDebug", true)
        saves("显示视频详情页", "开", "showVideoDetail", true)
        assertTrue(account.showVideoDetails)
        saves("显示底部常驻进度条", "开", "showBottomProgressBar", true)
        saves("简化操作按键", "开", "simpleKeyPress", true)
        assertTrue(account.simpleRemoteKeys)
        saves("默认投币数", "1", "giveCoinNumber", 1)
        saves("显示上下集切换按钮", "开", "showNextPrevious", true)
        assertEquals("开", info("显示弹幕开关按钮"))
        saves("显示弹幕开关按钮", "关", "showDmSwitch", false)
        saves("显示弹幕开关按钮", "开", "showDmSwitch", true)
        saves("快进快退间隔", "30", "ffSeekSecond", 30)
        assertEquals("30s", info("快进快退间隔"))
        saves("播放时显示时钟", "开", "clockWhilePlaying", true)
        saves("高能进度条", "关", "showHeatBar", false)
        saves("番剧自动跳过片头片尾", "关", "skipOpeningEnding", false)
        assertEquals("关", info("音量均衡"))
        saves("音量均衡", "开", "loudnessBalance", true)
        choose(device)
        choose(player)
        assertEquals(
            listOf(
                "Dolby Vision", "64Kbps", "1.25", "播列表中的下一个", "开", "开", "AV1", "关",
                "60", "加粗", "开", "开", "开", "开", "1", "开", "开", "30s", "开", "关", "关", "开"
            ),
            lines.map { it.second }
        )
        account.premiumMember = true
        // Shown as what this device can play.
        pick("默认画质", "8K")
        assertEquals(127, preferences.getInt("defaultResolution", 0))
    }

    @Test
    fun putsCategoriesFirst() {
        val categories = show(CategoryFragment())

        fun tabs() = categories.requireView().findViewById<TabLayout>(R.id.tabLayout)
            .run { (0 until tabCount).map { getTabAt(it)?.text } }
        val usual = tabs()
        open()

        fun take(option: String) {
            options().run { row(labels().indexOf(option)).performClick() }
            idle()
        }
        assertEquals("默认", info(ORDER))
        list.row(lines.indexOfFirst { it.first == ORDER }).performClick()
        idle()
        assertEquals("nothing to restore yet", usual, options().labels())
        take("游戏")
        assertEquals("the list stays open", "游戏", options().labels()[0])
        take("知识")
        assertEquals("知识、游戏、全站", info(ORDER))
        assertEquals(listOf("知识", "游戏") + (usual - setOf("知识", "游戏")), tabs())
        take("恢复默认顺序")
        assertEquals(usual, tabs())
        assertEquals("默认", info(ORDER))
        assertEquals(usual, options().labels())
    }

    @Test
    fun savesTheDanmakuSettings() {
        open(danmaku)
        assertEquals(10, lines.size)
        assertEquals("关", info("弹幕智能屏蔽等级"))
        saves("弹幕开关", "关", "dmSwitch", 0)
        saves("弹幕开关", "开", "dmSwitch", 1)
        saves("弹幕透明度", "0.8", "dmAlpha", 0.8f)
        saves("弹幕字体大小", "55", "dmTextSize", 55)
        saves("弹幕占屏比", "1/8", "dmScreenArea", -1)
        saves("弹幕占屏比", "全屏", "dmScreenArea", 15)
        saves("弹幕速度", "9", "dmSpeed", 9)
        saves("允许顶部悬停弹幕", "开", "dmAllowTop", true)
        saves("允许底部悬停弹幕", "开", "dmAllowBottom", true)
        saves("弹幕智能屏蔽等级", "10", "dmFilterWeight", 10)
        saves("弹幕智能屏蔽等级", "关", "dmFilterWeight", 12)
        saves("允许会员彩色弹幕", "开", "allowVipColorfulDm", true)
    }

    @Test
    fun marksTheCurrentChoice() {
        preferences.edit().putFloat("dmAlpha", 0.3f).putInt("ffSeekSecond", 25)
            .putInt("subtitleTextSize", 40).commit()
        open(danmaku)

        fun marked(title: String): String {
            list.row(lines.indexOfFirst { it.first == title }).performClick()
            idle()
            val options = options()
            val chosen = (0 until checkNotNull(options.adapter).itemCount)
                .filter { options.row(it).isSelected }
            val label = options.row(chosen.single()).run {
                assertTrue(all().any { (it as? TextView)?.text == "✓" })
                label(R.id.text_view_primary).orEmpty()
            }
            assertTrue("返回" in words())
            checkNotNull(dialog()).dismiss()
            idle()
            return label
        }
        assertEquals("0.3", marked("弹幕透明度"))
        choose(player)
        assertEquals("25", marked("快进快退间隔"))
        assertEquals("40", marked("字幕字号"))
    }

    @Test
    fun returnsToTheRowAfterADialog() {
        open(danmaku)
        val row = list.row(3)
        row.requestFocusFromTouch()
        row.performClick()
        idle()
        assertTrue("方向键选择 · 确认保存 · 返回取消" in words())
        val close = window(dialog()).all().filterIsInstance<TextView>()
            .single { it.text == "返回" }
        close.performClick()
        idle()
        assertEquals(null, dialog())
        assertTrue(list.row(3).isFocused)
        list.row(7).performClick()
        idle()
        assertTrue(text(R.string.dm_filter_weight_tip) in words())
    }

    @Test
    fun aNewThemeLeavesThePage() {
        preferences.edit().putInt("theme", 1).commit()
        open()
        val pages = activity.supportFragmentManager
        list.row(2).performClick()
        idle()
        options().run { row(labels().indexOf("深色（跟随封面）")).performClick() }
        idle()
        assertEquals(1, preferences.getInt("theme", 0))
        assertFalse(page.isAdded)
        assertEquals(0, pages.backStackEntryCount)
        open(appearance)
        list.row(0).performClick()
        idle()
        options().run { row(labels().indexOf("浅色")).performClick() }
        assertEquals(2, preferences.getInt("theme", 0))
    }

    @Test
    fun showsTheAppearance() {
        preferences.edit().putInt(Look.BACKGROUND, 1).putInt(Look.ACCENT, 2)
            .putInt(Look.RADIUS, 2).commit()
        open(appearance)
        assertEquals(
            listOf("界面风格", "背景通透度", "文字粗细", "选中效果", "强调色", "封面圆角", "减少动画"),
            lines.map { it.first }
        )
        assertEquals(
            listOf("深色（跟随封面）", "高", "中等", "放大和阴影", "蓝色", "大", "关"),
            lines.map { it.second }
        )
        pick("强调色", "蓝色")
        assertEquals(null, page.arguments)
        list.row(3).performClick()
        idle()
        options().run { row(2).performClick() }
        assertEquals(2, preferences.getInt(Look.FOCUS, 0))
        assertEquals(1, page.requireArguments().size())
    }

    @Test
    fun reopensTheAppearanceAfterAChange() {
        open(appearance)
        list.row(4).performClick()
        idle()
        options().run { row(1).performClick() }
        idle()
        val screens = ActivityLifecycleMonitorRegistry.getInstance()
        val screen = screens.getActivitiesInStage(Stage.RESUMED).single() as MainActivity
        page = screen.supportFragmentManager.fragments.filterIsInstance<SettingsFragment>().single()
        assertTrue(page.requireView().findViewById<View>(appearance).isSelected)
        assertEquals("粉色", info("强调色"))
        assertTrue(list.row(4).isFocused)
        assertTrue(page.requireArguments().isEmpty)
    }

    @Test
    fun showsTheDevice() {
        open(device)
        assertEquals(
            listOf("CPU", "设备", "系统", "分辨率", "网络", "User-Agent（按确定键刷新）"),
            lines.map { it.first }
        )
        assertEquals("${account.displayWidth}x${account.displayHeight}", info("分辨率"))
        assertFalse(list.row(0).findViewById<View>(R.id.icon_more).isVisible)
        assertEquals("agent", info("User-Agent（按确定键刷新）"))
        `when`(network.currentUA).thenReturn("another")
        list.row(5).performClick()
        idle()
        assertEquals(1, asked("refreshUA").size)
        assertEquals("another", info("User-Agent（按确定键刷新）"))
        list.row(1).performClick()
        idle()
        assertEquals(null, dialog())
        fail("getZoneInfo", IOException())
        answer("getZoneInfo", null)
        assertEquals("", info("网络"))
        val place = """{"addr":"1.2.3.4","country":"C","province":"P","city":"D"}"""
        val zone = """{"code":0,"data":$place}"""
        answer("getZoneInfo", json<BaseResponse<ZoneModel>>(zone))
        idle()
        assertEquals("1.2.3.4 CPD", info("网络"))
    }

    @Test
    fun showsAbout() {
        open(about)
        assertFalse(list.isVisible)
        val text = page.requireView().findViewById<View>(R.id.container_about)
        assertTrue(text.isVisible)
        choose(danmaku)
        assertTrue(list.isVisible)
        assertFalse(text.isVisible)
        assertFalse(page.requireView().findViewById<View>(about).isSelected)
        assertTrue(page.requireView().findViewById<View>(danmaku).isSelected)
    }

    @Test
    fun clearsTheCache() {
        File(app.cacheDir, "big").writeBytes(ByteArray(3 shl 20))
        open()
        waitFor("the size") { info("清除缓存").startsWith("3.") }
        list.row(lines.lastIndex).performClick()
        File(app.cacheDir, "big").delete()
        waitFor("the new size") { info("清除缓存") == "0.00 MB" }
    }

    @Test
    fun namesTheCastDevice() {
        open()

        fun rename(name: String) {
            list.row(4).performClick()
            idle()
            val dialog = dialog() as AlertDialog
            window(dialog).all().filterIsInstance<EditText>().single().setText(name)
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
            idle()
        }
        rename(" 客厅 ")
        assertEquals("客厅", preferences.getString(CastReceiver.NAME, ""))
        assertEquals("客厅", info("投屏设备名称"))
        rename("")
        assertTrue(info("投屏设备名称").startsWith("火幕 · "))
        list.row(9).performClick()
        idle()
        assertTrue(ShadowDialog.getLatestDialog().isShowing)
    }
}
