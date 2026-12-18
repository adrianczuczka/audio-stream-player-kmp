# Changelog

## 0.2.0

### Behavior changes

Check these before upgrading. They apply when the player manages the audio
session and audio focus, which is the default (`AudioSessionConfig.PLAYBACK`).
`AudioSessionConfig.MANUAL` preserves the 0.1.0 session behavior.

- `play()` can now throw `AudioFocusDeniedException` on Android when the system
  refuses audio focus (for example, during a phone call), or
  `IllegalStateException` on iOS if session activation fails.
- The system can now transition a player to `PlayerState.PAUSED` during iOS
  audio session interruptions or Android audio focus losses. After a permanent
  focus loss, or an interruption that ends without `.shouldResume`, the player
  stays paused until you call `play()`. A pending `endOfStream()` call does not
  complete until playback resumes or `stop()` is called.
- Android: other apps' audio now ducks while the player plays instead of
  playing over it. Short focus losses that would duck your speech (such as a
  notification sound or navigation prompt) pause playback instead.
- iOS: with the default `AudioSessionConfig.PLAYBACK`, the library deactivates
  the audio session about a second after every player is idle. Deactivation
  stops other running audio objects in your app. If your app plays audio
  outside this library, use `AudioSessionConfig.MANUAL`.
  `AudioSessionConfig.VOICE_CHAT` never deactivates the session on idle, so a
  microphone recorder keeps running between utterances.

### Changes

- Added `AudioSessionConfig` (`PLAYBACK`, `VOICE_CHAT`, `MANUAL`) and the
  `audioSession` parameter on `AudioStreamPlayer`.
- Deprecated the `configureAudioSession: Boolean` constructor in favor of
  `audioSession = AudioSessionConfig.MANUAL`.
- Added Web (`js`) target backed by the Web Audio API (`AudioContext`), with
  gapless scheduling, underrun events, `endOfStream()` drain suspension, and
  `bufferedDuration()`.
- Android: added automatic `AudioManager` transient audio focus management
  (`AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`, pause-when-ducked, 1-second idle
  abandon, pause/resume on focus loss/gain) and `AudioFocusDeniedException`.
  Application `Context` is captured automatically via a bundled
  `ContentProvider` (with `AudioStreamPlayerAndroid.init(context)` available
  as a fallback for custom processes/tests).
- iOS: added `AVAudioSessionInterruptionNotification` handling (pause on
  interruption, automatic resume when `.shouldResume` is set), delayed
  deactivation with `.notifyOthersOnDeactivation` in `PLAYBACK` mode, and
  `VOICE_CHAT` (`.playAndRecord` + `.voiceChat` + `.defaultToSpeaker` +
  `.allowBluetooth`) for simultaneous recording and playback.
- iOS and macOS: added `AVAudioEngineConfigurationChangeNotification` recovery
  to automatically restart `AVAudioEngine` after audio route changes (such as
  connecting Bluetooth headphones mid-utterance), plus delayed idle engine
  teardown.
- Added GitHub Actions CI covering Android, JS, iOS, and macOS compilation and
  tests, plus monthly Dependabot updates.

## 0.1.0

Initial release.

- Raw PCM streaming player (`s16le` and `f32le`, mono or stereo, arbitrary
  chunk sizes and sample rates) with `StateFlow<PlayerState>`,
  `SharedFlow<AudioStreamPlayerEvent>`, `bufferedDuration()`, volume control,
  and suspending `endOfStream()`.
- Targets: Android (`AudioTrack`), iOS and macOS (`AVAudioEngine`).
