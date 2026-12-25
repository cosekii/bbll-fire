package com.xx.blbl.playback

import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.ui.playback.PlaybackFragment
import java.io.IOException
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import retrofit2.Call

/** The requests for the video that plays. They end when another one is chosen. */
internal class PlaybackRequests(private val state: PlaybackCoordinator) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Runs [block] at once, up to its first request. */
    fun start(block: suspend CoroutineScope.(PlaybackFragment) -> Unit): Job? {
        val page = state.openPage ?: return null
        return scope.launch(start = CoroutineStart.UNDISPATCHED) { block(page) }
    }

    /** Waits for the answer to what [send] sends. Does not return if the page was closed. */
    suspend fun <T> ask(send: (NetResultCallback<T>) -> Call<*>?): Result<T?> {
        val answer = suspendCancellableCoroutine { waiting ->
            val call = send(
                object : NetResultCallback<T> {
                    override fun onFailure(error: Throwable?) =
                        waiting.resume(Result.failure(error ?: IOException()))

                    override fun onResponse(value: T?) = waiting.resume(Result.success(value))
                }
            )
            waiting.invokeOnCancellation { call?.cancel() }
        }
        if (state.openPage == null) throw CancellationException("the page was closed")
        return answer
    }

    fun cancel() = scope.coroutineContext.cancelChildren()
}
