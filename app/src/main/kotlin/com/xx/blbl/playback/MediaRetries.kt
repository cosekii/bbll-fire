package com.xx.blbl.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy.LoadErrorInfo

private const val FORBIDDEN = 403

/** Reports an expired address at once, so that the page asks for a new one. */
@OptIn(UnstableApi::class)
internal object MediaRetries : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(info: LoadErrorInfo): Long {
        val expired = (info.exception as? InvalidResponseCodeException)?.responseCode == FORBIDDEN
        return if (expired) C.TIME_UNSET else super.getRetryDelayMsFor(info)
    }
}
