package com.adrianczuczka.audiostreamplayer

// macOS has no AVAudioSession; output routing is system-managed.
internal actual fun configureAppleAudioSession(config: AudioSessionConfig) {}

internal actual fun activateAppleAudioSession() {}

internal actual fun deactivateAppleAudioSession() {}

internal actual fun ensureAppleInterruptionObserver(
    onBegan: () -> Unit,
    onEnded: (shouldResume: Boolean) -> Unit,
) {}
