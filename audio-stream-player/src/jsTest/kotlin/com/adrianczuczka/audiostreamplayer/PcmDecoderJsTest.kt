package com.adrianczuczka.audiostreamplayer

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.khronos.webgl.get

class PcmDecoderJsTest {
    @Test
    fun decodesMonoS16Le() {
        // 0, 16384 (0.5), -32768 (-1.0), 32767 (~1.0)
        val bytes = byteArrayOf(
            0x00, 0x00,
            0x00, 0x40,
            0x00, 0x80.toByte(),
            0xFF.toByte(), 0x7F,
        )
        val out = decodeChannelToFloat32(
            data = bytes,
            frames = 4,
            channels = 1,
            channel = 0,
            isFloat = false,
        )
        assertEquals(4, out.length)
        assertEquals(0f, out[0])
        assertEquals(0.5f, out[1])
        assertEquals(-1.0f, out[2])
        assertTrue(abs(out[3] - (32767f / 32768f)) < 1e-6f)
    }

    @Test
    fun deinterleavesStereoS16Le() {
        // Frame 0: L = 16384 (0.5), R = -16384 (-0.5)
        // Frame 1: L = -32768 (-1.0), R = 0 (0.0)
        val bytes = byteArrayOf(
            0x00, 0x40, 0x00, 0xC0.toByte(),
            0x00, 0x80.toByte(), 0x00, 0x00,
        )
        val left = decodeChannelToFloat32(bytes, frames = 2, channels = 2, channel = 0, isFloat = false)
        val right = decodeChannelToFloat32(bytes, frames = 2, channels = 2, channel = 1, isFloat = false)
        assertEquals(0.5f, left[0])
        assertEquals(-1.0f, left[1])
        assertEquals(-0.5f, right[0])
        assertEquals(0f, right[1])
    }

    @Test
    fun decodesStereoF32Le() {
        fun floatToLeBytes(v: Float): ByteArray {
            val bits = v.toBits()
            return byteArrayOf(
                (bits and 0xFF).toByte(),
                ((bits ushr 8) and 0xFF).toByte(),
                ((bits ushr 16) and 0xFF).toByte(),
                ((bits ushr 24) and 0xFF).toByte(),
            )
        }
        val bytes = floatToLeBytes(0.25f) + floatToLeBytes(-0.75f) +
            floatToLeBytes(1.0f) + floatToLeBytes(-0.5f)
        val left = decodeChannelToFloat32(bytes, frames = 2, channels = 2, channel = 0, isFloat = true)
        val right = decodeChannelToFloat32(bytes, frames = 2, channels = 2, channel = 1, isFloat = true)
        assertEquals(0.25f, left[0])
        assertEquals(1.0f, left[1])
        assertEquals(-0.75f, right[0])
        assertEquals(-0.5f, right[1])
    }
}
