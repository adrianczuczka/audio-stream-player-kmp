package com.adrianczuczka.audiostreamplayer

/**
 * How an [AudioStreamPlayer] manages the platform audio session (iOS) and
 * audio focus (Android).
 *
 * The audio session is shared by every player in the app. On iOS, the
 * configuration of the most recently created player wins. On macOS and web
 * this setting has no effect.
 */
public enum class AudioSessionConfig {
    /**
     * Speech playback that interrupts other apps' audio while it plays.
     *
     * - iOS: the `.playback` category with `.spokenAudio` mode. The session
     *   is activated on [AudioStreamPlayer.play] and deactivated ~1 second
     *   after every player is idle, so music from other apps resumes after an
     *   utterance. This category blocks microphone capture; use [VOICE_CHAT]
     *   if you record while the player plays.
     * - Android: requests transient audio focus
     *   (`AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`) on [AudioStreamPlayer.play] and
     *   abandons it ~1 second after every player is idle.
     */
    PLAYBACK,

    /**
     * Speech playback alongside microphone capture, for realtime voice apps.
     *
     * - iOS: the `.playAndRecord` category with `.voiceChat` mode and the
     *   `.defaultToSpeaker` and `.allowBluetooth` options, so a recorder can
     *   capture the microphone while the player plays and output goes to the
     *   speaker rather than the receiver. The session is activated on
     *   [AudioStreamPlayer.play], but the player never deactivates it on idle:
     *   deactivating stops every running audio object in the app, including a
     *   recorder that keeps capturing between utterances. Deactivate the
     *   session yourself when the conversation ends so other apps' audio
     *   resumes.
     * - Android: same as [PLAYBACK]. Android lets you record while an
     *   `AudioTrack` plays without extra configuration.
     */
    VOICE_CHAT,

    /**
     * The player never touches the iOS audio session or Android audio focus.
     *
     * Use this when you manage the session and focus yourself.
     */
    MANUAL,
}
