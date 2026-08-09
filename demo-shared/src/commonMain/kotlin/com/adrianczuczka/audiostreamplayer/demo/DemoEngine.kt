package com.adrianczuczka.audiostreamplayer.demo

import com.adrianczuczka.audiostreamplayer.AudioStreamPlayer
import com.adrianczuczka.audiostreamplayer.AudioStreamPlayerEvent
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Everything the demo UI renders, in one immutable value. */
data class DemoUiState(
    val stateName: String = "IDLE",
    val bufferedMs: Long = 0,
    val underruns: Int = 0,
    val streaming: Boolean = false,
    val log: List<String> = emptyList(),
)

/**
 * Shared driver behind both demo apps: owns the [AudioStreamPlayer],
 * synthesizes utterances, feeds them with network-like jitter, and reduces
 * player state + events + buffer level into a single [DemoUiState]. Compose
 * collects [uiState] directly; SwiftUI subscribes through [watch].
 *
 * Everything runs on the main dispatcher, matching how a voice app would
 * drive the player from its UI layer.
 */
class DemoEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val player = AudioStreamPlayer(sampleRate = SAMPLE_RATE)
    private val random = Random.Default

    private val _uiState = MutableStateFlow(DemoUiState())
    val uiState: StateFlow<DemoUiState> = _uiState.asStateFlow()

    /** When true, chunk delivery is delayed like a congested network. */
    var jitterEnabled: Boolean = true

    private var streamJob: Job? = null

    init {
        scope.launch {
            player.state.collect { state ->
                update { copy(stateName = state.name) }
                log("state -> ${state.name.lowercase()}")
            }
        }
        scope.launch {
            player.events.collect { event ->
                when (event) {
                    AudioStreamPlayerEvent.Underrun -> {
                        update { copy(underruns = underruns + 1) }
                        log("underrun (buffer starved)")
                    }
                    is AudioStreamPlayerEvent.Error -> log("error: ${event.message}")
                }
            }
        }
        scope.launch {
            while (true) {
                update { copy(bufferedMs = player.bufferedDuration().inWholeMilliseconds) }
                delay(100)
            }
        }
    }

    /**
     * Feeds one synthesized utterance in ~100ms chunks. With jitter on,
     * chunks arrive every 50-120ms so the buffer slowly builds, and an
     * occasional 400ms hiccup drains it – demonstrating underrun recovery.
     */
    fun streamUtterance() {
        if (_uiState.value.streaming) return
        streamJob = scope.launch {
            update { copy(streaming = true) }
            log("streaming utterance...")
            try {
                player.play()
                for (chunk in synthesizeUtterance(random)) {
                    player.feed(chunk)
                    if (jitterEnabled) {
                        val hiccup = random.nextInt(10) == 0
                        delay(if (hiccup) 400L else 50L + random.nextInt(70))
                    }
                }
                log("end of stream, awaiting drain...")
                player.endOfStream()
                log("drained: utterance fully played")
            } finally {
                update { copy(streaming = false) }
            }
        }
    }

    fun pause() = player.pause()

    fun resume() = player.play()

    fun stop() {
        streamJob?.cancel()
        player.stop()
    }

    fun setVolume(volume: Float) = player.setVolume(volume)

    /** Swift-friendly subscription; fires immediately with the current state. */
    fun watch(onChange: (DemoUiState) -> Unit) {
        scope.launch { uiState.collect { onChange(it) } }
    }

    fun dispose() {
        scope.cancel()
        player.dispose()
    }

    private inline fun update(transform: DemoUiState.() -> DemoUiState) {
        _uiState.value = _uiState.value.transform()
    }

    private fun log(message: String) {
        update { copy(log = (listOf(message) + log).take(30)) }
    }
}
