package com.adrianczuczka.audiostreamplayer

/** Events emitted by the platform player, possibly from a non-main thread. */
internal sealed interface PlatformEvent {
    data class StateChanged(val state: PlayerState) : PlatformEvent
    data object Underrun : PlatformEvent
    data object Drained : PlatformEvent
    data class Error(val message: String) : PlatformEvent
}

/**
 * The native PCM streaming engine: AudioTrack on Android, AVAudioEngine +
 * AVAudioPlayerNode on Apple platforms, and Web Audio AudioContext on JS.
 *
 * Receives only frame-aligned data — alignment is handled by
 * [AudioStreamPlayer] before it reaches this class.
 */
internal expect class PlatformPcmPlayer(
    sampleRate: Int,
    channels: Int,
    isFloat: Boolean,
    audioSession: AudioSessionConfig,
    emit: (PlatformEvent) -> Unit,
) {
    fun feed(data: ByteArray)
    fun play()
    fun pause()
    fun stop()
    fun endOfStream()
    fun setVolume(volume: Float)
    fun bufferedDurationMicros(): Long
    fun release()
}

// iOS AVAudioSession lifecycle hooks invoked by AppleAudioSessionCoordinator.
// No-ops on Android, macOS, and JS.
internal expect fun configureAppleAudioSession(config: AudioSessionConfig)

internal expect fun activateAppleAudioSession()

internal expect fun deactivateAppleAudioSession()

internal expect fun ensureAppleInterruptionObserver(
    onBegan: () -> Unit,
    onEnded: (shouldResume: Boolean) -> Unit,
)
