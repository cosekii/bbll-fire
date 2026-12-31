package com.xx.blbl.ui

import android.view.KeyEvent
import android.view.View
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.CollectionsResponse
import com.xx.blbl.network.response.SubscriptionsResponse
import com.xx.blbl.ui.user.CollectionFragment
import com.xx.blbl.ui.user.CollectionsFragment
import com.xx.blbl.ui.user.SubscriptionsFragment
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Long press on a collection card must not act as OK when there is no collection menu. */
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

    @Test
    fun longPressOnUserCollectionDoesNotOpenIt() {
        val page = show(CollectionsFragment().apply { arguments = bundleOf("userId" to "5") })
        val body = """{"data":{"items_lists":{"page":{"total":1},"seasons_list":[
            {"meta":{"mid":5,"season_id":7,"name":"season","total":31}}],"series_list":[]}}}"""
        answer("getCollections", json<BaseResponse<CollectionsResponse>>(body))
        idle()
        val row = page.list().row(0)
        assertTrue(row.performLongClick())
        idle()
        assertNull(dialog())
        holdOk(row)
        assertTrue("long press opened ${opened.javaClass.simpleName}", page.isAdded)
        assertTrue(opened is CollectionsFragment)
        assertTrue(asked("getCollectionVideos").isEmpty())
        row.performClick()
        idle()
        assertTrue(opened is CollectionFragment)
    }

    @Test
    fun longPressOnSubscribedCollectionDoesNotOpenIt() = signedIn {
        account.userId = 77
        val page = show(SubscriptionsFragment())
        val body = """{"data":{"has_more":false,"list":[
            {"id":7,"mid":5,"type":21,"state":0,"title":"sub","media_count":3}]}}"""
        answer("getSubscriptions", json<BaseResponse<SubscriptionsResponse>>(body))
        idle()
        val row = page.list().row(0)
        assertTrue(row.performLongClick())
        idle()
        assertNull(dialog())
        holdOk(row)
        assertTrue("long press opened ${opened.javaClass.simpleName}", page.isAdded)
        assertTrue(opened is SubscriptionsFragment)
        assertTrue(asked("getCollectionVideos").isEmpty())
        row.performClick()
        idle()
        assertTrue(opened is CollectionFragment)
    }
}
