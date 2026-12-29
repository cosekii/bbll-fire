package com.xx.blbl.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy.LoadErrorInfo
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MediaRetriesTest {
    private val spec = DataSpec(Uri.parse("https://v"))

    private fun answered(code: Int) =
        InvalidResponseCodeException(code, null, null, emptyMap(), spec, ByteArray(0))

    private fun delay(error: IOException) = MediaRetries.getRetryDelayMsFor(
        LoadErrorInfo(LoadEventInfo(1, spec, 0), MediaLoadData(C.DATA_TYPE_MEDIA), error, 2)
    )

    @Test
    fun retriesAnythingButAnExpiredAddress() {
        assertEquals(C.TIME_UNSET, delay(answered(403)))
        assertEquals(1000, delay(answered(503)))
        assertEquals(1000, delay(IOException()))
    }
}
