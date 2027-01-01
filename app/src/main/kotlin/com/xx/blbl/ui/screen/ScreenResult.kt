package com.xx.blbl.ui.screen

import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.platform.RequestMessages

/** Passes an answer on only while the page that asked still shows the same view. */
object ScreenResult {
    fun interface Action<T> {
        fun accept(value: T)
    }

    fun <T> bind(
        page: BaseScreenFragment,
        success: Action<T>,
        failure: Action<Throwable?>
    ): NetResultCallback<T> {
        val asking = page.screenView
        val epoch = page.applicationState().accountEpoch

        fun ifShown(action: () -> Unit) = page.runOnMain {
            val sameAccount = epoch == page.applicationState().accountEpoch
            if (page.isAdded && sameAccount && asking != null && page.screenView === asking) {
                action()
            }
        }

        fun fail(error: Throwable?) {
            failure.accept(error)
            (page as? PagedListFragment<*>)?.showLoadFailed()
            // The page keeps what it already shows, or says why it is empty.
            if (page.showsStatus()) {
                page.showError(RequestMessages.error(page.requireContext(), error))
            }
        }

        return object : NetResultCallback<T> {
            override fun onResponse(value: T?) = ifShown {
                val error = ApiFailure.fromResponse(value)
                if (error != null) fail(error) else value?.let(success::accept)
            }

            override fun onFailure(error: Throwable?) = ifShown { fail(error) }
        }
    }
}
