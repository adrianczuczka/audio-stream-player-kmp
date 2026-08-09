package com.adrianczuczka.audiostreamplayer.demo

import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

internal const val SAMPLE_RATE = 24_000

/**
 * Robot-speech synthesis: pitched tone bursts with speech-like cadence,
 * enveloped to avoid clicks, chunked into ~100ms s16le mono buffers – the
 * shape and pacing of audio coming out of a streaming TTS API.
 */
internal fun synthesizeUtterance(random: Random): List<ByteArray> {
    val chunkFrames = SAMPLE_RATE / 10
    val pentatonic = doubleArrayOf(220.0, 247.5, 277.2, 330.0, 370.0)
    val syllables = 6 + random.nextInt(6)
    val samples = ArrayList<Double>()
    repeat(syllables) {
        val f = pentatonic[random.nextInt(pentatonic.size)]
        val durMs = 120 + random.nextInt(180)
        val n = SAMPLE_RATE * durMs / 1000
        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            val envelope = sin(PI * i / n) // smooth attack/decay
            val vibrato = 1 + 0.01 * sin(2 * PI * 6 * t)
            samples.add(
                0.5 * envelope * (
                    sin(2 * PI * f * vibrato * t) +
                        0.4 * sin(2 * PI * 2 * f * t) +
                        0.15 * sin(2 * PI * 3 * f * t)
                    ),
            )
        }
        // Inter-syllable gap.
        repeat(SAMPLE_RATE * (30 + random.nextInt(70)) / 1000) { samples.add(0.0) }
    }

    val chunks = ArrayList<ByteArray>()
    var offset = 0
    while (offset < samples.size) {
        val end = min(offset + chunkFrames, samples.size)
        val bytes = ByteArray(2 * (end - offset))
        for (i in offset until end) {
            val sample = (samples[i] * 32767).toInt()
            bytes[2 * (i - offset)] = (sample and 0xFF).toByte()
            bytes[2 * (i - offset) + 1] = ((sample shr 8) and 0xFF).toByte()
        }
        chunks.add(bytes)
        offset = end
    }
    return chunks
}
