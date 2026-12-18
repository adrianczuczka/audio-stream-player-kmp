package com.adrianczuczka.audiostreamplayer

import org.khronos.webgl.Float32Array
import org.khronos.webgl.set

/**
 * Streams raw PCM chunks through a Web Audio `AudioContext`.
 *
 * Fed chunks become `AudioBuffer`s scheduled back-to-back on the context
 * timeline, which plays gaplessly. Each buffer carries the stream's sample
 * rate, so the browser resamples to the hardware rate. Pause and resume map
 * to suspending and resuming the context, which freezes the timeline —
 * scheduled buffers survive a pause untouched.
 */
internal actual class PlatformPcmPlayer actual constructor(
    private val sampleRate: Int,
    private val channels: Int,
    private val isFloat: Boolean,
    @Suppress("UNUSED_PARAMETER") audioSession: AudioSessionConfig,
    private val emit: (PlatformEvent) -> Unit,
) {
    private val ctx: dynamic = createAudioContextOrNull()
        ?: throw IllegalStateException(
            "Web Audio API (AudioContext) is not available in this environment",
        )
    private val gain: dynamic
    private val sources = mutableSetOf<dynamic>()

    private var playing = false
    private var paused = false
    private var eosPending = false
    private var underrunReported = false
    private var closed = false
    private var framesScheduled = 0L
    private var framesCompleted = 0L
    private var buffersPending = 0
    private var nextTime = 0.0
    // Bumped on stop/dispose so ended events from cleared sources are ignored.
    private var generation = 0L

    init {
        // Probe the sample rate up front so construction fails fast instead of
        // every feed() failing later (the Web Audio spec only guarantees
        // 8000-96000 Hz, though most browsers accept a wider range).
        ctx.createBuffer(channels, 1, sampleRate)
        gain = ctx.createGain()
        gain.connect(ctx.destination)
        // A fresh context may already be running if the page has had a user
        // gesture; playback must not start before play().
        settle(ctx.suspend())
    }

    actual fun feed(data: ByteArray) {
        if (closed) return
        underrunReported = false
        val bytesPerFrame = channels * (if (isFloat) 4 else 2)
        val frames = data.size / bytesPerFrame
        if (frames == 0) return

        val buffer: dynamic = ctx.createBuffer(channels, frames, sampleRate)
        for (ch in 0 until channels) {
            val channelData = decodeChannelToFloat32(
                data = data,
                frames = frames,
                channels = channels,
                channel = ch,
                isFloat = isFloat,
            )
            buffer.copyToChannel(channelData, ch)
        }

        val source: dynamic = ctx.createBufferSource()
        source.buffer = buffer
        source.connect(gain)

        val now = (ctx.currentTime as Number).toDouble()
        val startTime = if (nextTime > now) nextTime else now
        nextTime = startTime + frames.toDouble() / sampleRate.toDouble()

        buffersPending += 1
        framesScheduled += frames
        sources.add(source)

        val myGeneration = generation
        source.addEventListener("ended", {
            sources.remove(source)
            source.disconnect()
            bufferPlayedBack(frames.toLong(), myGeneration)
        })
        source.start(startTime)
    }

    actual fun play() {
        if (closed || (playing && !paused)) return
        playing = true
        paused = false
        settle(ctx.resume())
        emit(PlatformEvent.StateChanged(PlayerState.PLAYING))
    }

    actual fun pause() {
        if (closed || !playing || paused) return
        paused = true
        settle(ctx.suspend())
        emit(PlatformEvent.StateChanged(PlayerState.PAUSED))
    }

    actual fun stop() {
        if (closed) return
        val wasActive = playing
        reset()
        if (wasActive) emit(PlatformEvent.StateChanged(PlayerState.IDLE))
    }

    actual fun endOfStream() {
        if (closed) return
        eosPending = true
        if (buffersPending == 0) {
            drain()
        }
    }

    actual fun setVolume(volume: Float) {
        if (closed) return
        gain.gain.value = volume
    }

    actual fun bufferedDurationMicros(): Long {
        val frames = (framesScheduled - framesCompleted).coerceAtLeast(0L)
        return frames * 1_000_000L / sampleRate
    }

    actual fun release() {
        if (closed) return
        closed = true
        reset()
        settle(ctx.close())
    }

    private fun reset() {
        generation += 1
        for (source in sources) {
            try {
                source.stop()
            } catch (_: Throwable) {
                // stop() on an already-ended source throws on some browsers.
            }
            source.disconnect()
        }
        sources.clear()
        playing = false
        paused = false
        eosPending = false
        underrunReported = false
        framesScheduled = 0L
        framesCompleted = 0L
        buffersPending = 0
        nextTime = 0.0
        if (!closed) {
            settle(ctx.suspend())
        }
    }

    private fun bufferPlayedBack(frames: Long, bufferGeneration: Long) {
        if (bufferGeneration != generation) return
        framesCompleted += frames
        buffersPending -= 1
        if (buffersPending > 0) return
        if (eosPending) {
            drain()
        } else if (playing && !paused && !underrunReported) {
            underrunReported = true
            emit(PlatformEvent.Underrun)
        }
    }

    private fun drain() {
        val wasActive = playing
        reset()
        if (wasActive) emit(PlatformEvent.StateChanged(PlayerState.IDLE))
        emit(PlatformEvent.Drained)
    }

    /**
     * Detaches suspend/resume/close promises: results are irrelevant and
     * rejections (e.g. resume() before the first user gesture on Safari) must
     * not surface as unhandled rejections.
     */
    private fun settle(promise: dynamic) {
        if (promise != null && jsTypeOf(promise.then) == "function") {
            promise.then({}, {})
        }
    }
}

/**
 * Decodes one channel from interleaved little-endian PCM bytes (`s16le` or
 * `f32le`) into a Web Audio [Float32Array].
 */
internal fun decodeChannelToFloat32(
    data: ByteArray,
    frames: Int,
    channels: Int,
    channel: Int,
    isFloat: Boolean,
): Float32Array {
    val out = Float32Array(frames)
    val bytesPerSample = if (isFloat) 4 else 2
    val frameStride = channels * bytesPerSample
    val channelOffset = channel * bytesPerSample
    if (isFloat) {
        for (f in 0 until frames) {
            val idx = f * frameStride + channelOffset
            val bits = (data[idx].toInt() and 0xFF) or
                ((data[idx + 1].toInt() and 0xFF) shl 8) or
                ((data[idx + 2].toInt() and 0xFF) shl 16) or
                ((data[idx + 3].toInt() and 0xFF) shl 24)
            out[f] = Float.fromBits(bits)
        }
    } else {
        for (f in 0 until frames) {
            val idx = f * frameStride + channelOffset
            val lo = data[idx].toInt() and 0xFF
            val hi = data[idx + 1].toInt()
            out[f] = ((hi shl 8) or lo).toFloat() / 32768f
        }
    }
    return out
}

private fun createAudioContextOrNull(): dynamic = js(
    "(function() { var C = globalThis.AudioContext || globalThis.webkitAudioContext; return C ? new C() : null; })()",
)

internal actual fun configureAppleAudioSession(config: AudioSessionConfig) {}

internal actual fun activateAppleAudioSession() {}

internal actual fun deactivateAppleAudioSession() {}

internal actual fun ensureAppleInterruptionObserver(
    onBegan: () -> Unit,
    onEnded: (shouldResume: Boolean) -> Unit,
) {}
