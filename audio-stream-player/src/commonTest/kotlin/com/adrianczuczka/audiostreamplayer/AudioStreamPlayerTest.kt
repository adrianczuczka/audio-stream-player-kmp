package com.adrianczuczka.audiostreamplayer

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class AudioStreamPlayerTest {
    @Test
    fun rejectsSampleRateOutOfRange() {
        assertFailsWith<IllegalArgumentException> {
            AudioStreamPlayer(sampleRate = 0)
        }
        assertFailsWith<IllegalArgumentException> {
            AudioStreamPlayer(sampleRate = 3999)
        }
        assertFailsWith<IllegalArgumentException> {
            AudioStreamPlayer(sampleRate = 384001)
        }
    }

    @Test
    fun rejectsChannelsOutOfRange() {
        assertFailsWith<IllegalArgumentException> {
            AudioStreamPlayer(sampleRate = 24000, channels = 0)
        }
        assertFailsWith<IllegalArgumentException> {
            AudioStreamPlayer(sampleRate = 24000, channels = 3)
        }
    }

    @Test
    fun audioSessionConfigHasExpectedModes() {
        assertEquals(
            listOf(
                AudioSessionConfig.PLAYBACK,
                AudioSessionConfig.VOICE_CHAT,
                AudioSessionConfig.MANUAL,
            ),
            AudioSessionConfig.entries,
        )
    }

    @Test
    fun audioFocusDeniedExceptionIsIllegalStateException() {
        val defaultEx = AudioFocusDeniedException()
        assertIs<IllegalStateException>(defaultEx)
        assertTrue(defaultEx.message!!.contains("audio focus"))

        val customEx = AudioFocusDeniedException("custom")
        assertEquals("custom", customEx.message)
    }

    @Test
    fun pcmFormatBytesPerSampleMatchesEncoding() {
        assertEquals(2, PcmFormat.S16LE.bytesPerSample)
        assertEquals(4, PcmFormat.F32LE.bytesPerSample)
    }

    @Test
    fun frameAlignerHandlesStereoFloat32Frames() {
        val aligner = FrameAligner(2 * PcmFormat.F32LE.bytesPerSample) // 8 bytes/frame
        val part1 = ByteArray(5) { it.toByte() }
        val part2 = ByteArray(5) { (it + 5).toByte() }
        assertTrue(aligner.align(part1).isEmpty())
        assertEquals(8, aligner.align(part2).size)
    }
}
