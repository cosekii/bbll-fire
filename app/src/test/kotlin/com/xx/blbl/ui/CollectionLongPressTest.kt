package com.xx.blbl.ui

import android.view.KeyEvent
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.CollectionsResponse
import com.xx.blbl.network.response.SubscriptionsResponse
import com.xx.blbl.ui.user.CollectionFragment
import com.xx.blbl.ui.user.CollectionsFragment
import com.xx.blbl.ui.user.SubscriptionsFragment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Long press on a collection card offers a menu and must not act as OK to open the detail. */
class CollectionLongPressTest : ListTest() {
    private val opened: Fragment get() = activity.supportFragmentManager.fragments.last()

    private fun holdOk(view: View) {
        view.requestFocus()
        idle()
        view.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER))
        idle(1500)
        view.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER))
        idle()
    }

    private fun menuNames(): List<String> {
        val menu = dialog() as? AlertDialog ?: return emptyList()
        return List(menu.listView.count) { "${menu.listView.adapter.getItem(it)}" }
    }

    private fun closeMenu() {
        (dialog() as? AlertDialog)?.dismiss()
        idle()
    }

    @Test
    fun longPressOnUserCollectionOpensMenuWithoutOpeningDetail() {
        val page = show(CollectionsFragment().apply { arguments = bundleOf("userId" to "5") })
        val body = """{"data":{"items_lists":{"page":{"total":1},"seasons_list":[
            {"meta":{"mid":5,"season_id":7,"name":"season","total":31}}],"series_list":[]}}}"""
        answer("getCollections", json<BaseResponse<CollectionsResponse>>(body))
        idle()
        val row = page.list().row(0)
        assertTrue(row.performLongClick())
        idle()
        assertEquals(listOf("订阅合集"), menuNames())
        closeMenu()

        holdOk(row)
        assertEquals(listOf("订阅合集"), menuNames())
        assertTrue("long press opened ${opened.javaClass.simpleName}", page.isAdded)
        assertTrue(opened is CollectionsFragment)
        assertTrue(asked("getCollectionVideos").isEmpty())
        closeMenu()

        row.performClick()
        idle()
        assertTrue(opened is CollectionFragment)
    }

    @Test
    fun longPressOnSubscribedCollectionOpensMenuWithoutOpeningDetail() = signedIn {
        account.userId = 77L
        val page = show(SubscriptionsFragment())
        val body = """{"data":{"has_more":false,"list":[
            {"id":7,"mid":5,"type":21,"state":0,"title":"sub","media_count":3}]}}"""
        answer("getSubscriptions", json<BaseResponse<SubscriptionsResponse>>(body))
        idle()
        val row = page.list().row(0)
        assertTrue(row.performLongClick())
        idle()
        assertEquals(listOf("取消订阅合集"), menuNames())
        closeMenu()

        holdOk(row)
        assertEquals(listOf("取消订阅合集"), menuNames())
        assertTrue("long press opened ${opened.javaClass.simpleName}", page.isAdded)
        assertTrue(opened is SubscriptionsFragment)
        assertTrue(asked("getCollectionVideos").isEmpty())
        closeMenu()

        row.performClick()
        idle()
        assertTrue(opened is CollectionFragment)
    }
}
