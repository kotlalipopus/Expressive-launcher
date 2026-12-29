package com.example.expressivelauncher

import com.example.expressivelauncher.data.copyLockVideo
import com.example.expressivelauncher.data.isSupportedLockVideo
import com.example.expressivelauncher.data.lockVideoCoverScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class LockVideoRulesTest {
    @Test fun importIsBoundedEvenWithoutProviderMetadata() {
        val bytes = ByteArray(40_000) { 1 }
        val file = ByteArrayOutputStream()
        assertFalse(copyLockVideo(bytes.inputStream(), file, limit = 33_000L))
        assertEquals(32_768, file.size())
    }

    @Test fun emptyFileIsRejectedAndExactLimitIsAllowed() {
        assertFalse(copyLockVideo(byteArrayOf().inputStream(), ByteArrayOutputStream(), limit = 4L))
        val out = ByteArrayOutputStream()
        assertTrue(copyLockVideo(byteArrayOf(1, 2, 3, 4).inputStream(), out, limit = 4L))
        assertEquals(listOf<Byte>(1, 2, 3, 4), out.toByteArray().toList())
    }

    @Test fun decoderBudgetAcceptsTypicalPhoneVideoButRejectsMissingOrOversizedMetadata() {
        assertTrue(isSupportedLockVideo(12_000L, 1080, 2400))
        assertFalse(isSupportedLockVideo(null, 1080, 2400))
        assertFalse(isSupportedLockVideo(61_000L, 1080, 2400))
        assertFalse(isSupportedLockVideo(1000L, 2560, 2560))
        assertFalse(isSupportedLockVideo(1000L, 4096, 2160))
    }

    @Test fun coverUsesUniformScreenScaleForBothOrientations() {
        assertEquals(1f to 1f, lockVideoCoverScale(1080, 2400, 1080, 2400))
        assertEquals(3f to 1f, lockVideoCoverScale(1920, 1280, 540, 1080))
        assertEquals(1f to 3f, lockVideoCoverScale(540, 1080, 1920, 1280))
        assertEquals(1f to 1f, lockVideoCoverScale(0, 0, 1920, 1080))
    }
}
