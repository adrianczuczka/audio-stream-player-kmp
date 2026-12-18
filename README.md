# audio-stream-player

**Low-latency raw PCM streaming audio player for Kotlin Multiplatform
(Android, iOS, macOS, Web).**

[![CI](https://github.com/adrianczuczka/audio-stream-player-kmp/actions/workflows/ci.yml/badge.svg)](https://github.com/adrianczuczka/audio-stream-player-kmp/actions/workflows/ci.yml)
[![Maven Central](https://img.shields.io/maven-central/v/com.adrianczuczka/audio-stream-player)](https://central.sonatype.com/artifact/com.adrianczuczka/audio-stream-player)
![License](https://img.shields.io/badge/License-MIT-blue.svg)
![Kotlin](https://img.shields.io/badge/Kotlin-2.3-7F52FF?logo=kotlin&logoColor=white)
![Platforms](https://img.shields.io/badge/Platforms-Android_%7C_iOS_%7C_macOS_%7C_Web-3DDC84)

Designed for feeding audio as it arrives from a TTS or realtime voice API
(OpenAI, ElevenLabs, Cartesia, Google, ...): feed arbitrary-length PCM chunks,
playback starts immediately and plays gaplessly.

```kotlin
implementation("com.adrianczuczka:audio-stream-player:0.2.0")
```

```kotlin
val player = AudioStreamPlayer(sampleRate = 24000)
player.play()
ttsResponse.collect { chunk -> player.feed(chunk) }
player.endOfStream() // suspends until the last sample has played
player.dispose()
```

<div align="center">

<img src="doc/demo.gif" width="636" alt="The demo app running side by side on Android (Jetpack Compose) and iOS (SwiftUI), streaming a jittery TTS-style byte stream from shared Kotlin code, with a buffer gauge and underrun recovery">

*One shared engine, two native UIs: the [demo apps](#demo-apps) stream a
jittery synthetic utterance while showing buffered audio and underrun
recovery.*

🔊 **[Watch the demo with sound](doc/demo-sound.mp4)** – real captured
playback: first Android streams with jitter off (gapless), then iOS streams
over a simulated congested network and audibly recovers from underruns.

</div>

## Installation

Available on Maven Central. Add `mavenCentral()` to your repositories, then:

```kotlin
// build.gradle.kts
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("com.adrianczuczka:audio-stream-player:0.2.0")
        }
    }
}
```

With a version catalog:

```toml
# gradle/libs.versions.toml
[libraries]
audio-stream-player = { module = "com.adrianczuczka:audio-stream-player", version = "0.2.0" }
```

- In a plain Android project the same coordinate resolves to the Android
  variant through Gradle module metadata; no `-android` suffix needed.
- `kotlinx-coroutines-core` is an `api` dependency, so `Flow` and `StateFlow`
  are available without declaring it yourself.

## Usage

```kotlin
val player = AudioStreamPlayer(sampleRate = 24000)
player.play()
ttsResponse.collect { chunk -> player.feed(chunk) }
player.endOfStream() // suspends until the last sample has played
player.dispose()
```

- Chunks may be any length – frame alignment across chunk boundaries is
  handled internally.
- `sampleRate`/`channels`/`format` describe the data you feed, not the device;
  resampling is handled natively.
- Buffering is unbounded; use `bufferedDuration()` for backpressure if the
  source can outrun playback indefinitely.

### Observing playback

```kotlin
player.state    // StateFlow<PlayerState>: IDLE, PLAYING, PAUSED
player.events   // SharedFlow<AudioStreamPlayerEvent>: Underrun, Error
```

An underrun (buffer ran dry mid-stream) keeps the player in `PLAYING`;
playback resumes automatically when more data is fed.

### Audio session, focus, and interruptions

By default (`AudioSessionConfig.PLAYBACK`):

- **iOS**: configures `AVAudioSession` with `.playback` / `.spokenAudio`,
  activates it on `play()`, pauses on system interruptions (phone calls, Siri)
  and resumes when `.shouldResume` is set, restarts `AVAudioEngine` across
  route changes (such as connecting AirPods mid-utterance), and deactivates the
  session ~1 second after every player is idle so other apps' audio resumes.
- **Android**: requests transient audio focus
  (`AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`, pausing instead of ducking speech) on
  `play()`, pauses/resumes on focus loss/gain, abandons focus ~1 second after
  every player is idle, and throws `AudioFocusDeniedException` if the system
  refuses focus. The application `Context` is captured automatically via a
  bundled `ContentProvider` (or supply one manually with
  `AudioStreamPlayerAndroid.init(context)` in custom processes/tests).
- **macOS**: restarts `AVAudioEngine` across route changes and stops idle
  engines after ~1 second.

For realtime voice apps that record from the microphone while playing, use
`AudioSessionConfig.VOICE_CHAT`:

```kotlin
val player = AudioStreamPlayer(
    sampleRate = 24000,
    audioSession = AudioSessionConfig.VOICE_CHAT,
)
```

To manage the iOS audio session and Android audio focus yourself, pass
`AudioSessionConfig.MANUAL`.

### Web notes

- Browsers only allow audio playback after a user gesture — make the first
  `play()` call from a user interaction handler.
- The Web Audio spec guarantees sample rates from 8000–96000 Hz (most browsers
  accept a wider range).

## Demo apps

The GIF above is the checked-in demo, one app per platform sharing one
engine:

- [`demo-shared`](demo-shared/src/commonMain/kotlin/com/adrianczuczka/audiostreamplayer/demo)
  – common Kotlin driving the player: synthesizes a robot-speech utterance,
  feeds it in ~100ms chunks with network-like jitter, and reduces state,
  events, and buffer level into one UI state.
- [`demo-android`](demo-android/src/main/kotlin/com/adrianczuczka/audiostreamplayer/demo/MainActivity.kt)
  – Jetpack Compose UI. Run with `./gradlew :demo-android:installDebug`.
- [`demo-ios`](demo-ios/iosApp/DemoApp.swift) – SwiftUI consuming the shared
  engine through a Kotlin/Native framework. Boot a simulator, then run
  `./demo-ios/build-and-run.sh` (no Xcode project needed).

## Supported targets

This library is part of the `audio_stream_player` family alongside the
[`audio_stream_player`](https://pub.dev/packages/audio_stream_player) Flutter
package and
[`audio-stream-player-rn`](https://www.npmjs.com/package/audio-stream-player-rn)
React Native / Expo package, sharing the same native backends.

| Platform | Backend | Targets | Minimum |
| --- | --- | --- | --- |
| Android | `AudioTrack` (`MODE_STREAM`) | `android` | API 23 |
| iOS | `AVAudioEngine` | `iosArm64`, `iosSimulatorArm64`, `iosX64` | 14.0 |
| macOS | `AVAudioEngine` | `macosArm64`, `macosX64` | 11.0 |
| Web | Web Audio API (`AudioContext`) | `js` (`browser`, `nodejs`) | Modern browsers |

## License

[MIT](LICENSE)
