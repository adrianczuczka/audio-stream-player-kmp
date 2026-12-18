package com.adrianczuczka.audiostreamplayer

/**
 * Thrown by [AudioStreamPlayer.play] on Android when the system refuses to
 * grant audio focus (for example, during an active phone call).
 */
public class AudioFocusDeniedException(
    message: String = "The system denied audio focus, for example during a phone call",
) : IllegalStateException(message)
