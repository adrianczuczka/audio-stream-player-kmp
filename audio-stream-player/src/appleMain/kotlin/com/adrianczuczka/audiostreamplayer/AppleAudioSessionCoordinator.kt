package com.adrianczuczka.audiostreamplayer

import platform.Foundation.NSRecursiveLock
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.dispatch_after
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time

/**
 * Coordinates the shared iOS `AVAudioSession` and delayed idle engine teardown
 * across all live Apple [PlatformPcmPlayer] instances (iOS and macOS).
 */
internal object AppleAudioSessionCoordinator {
    private const val IDLE_DELAY_NS = 1_000_000_000L

    private val lock = NSRecursiveLock()
    private val players = mutableListOf<PlatformPcmPlayer>()
    private var sessionConfig: AudioSessionConfig = AudioSessionConfig.PLAYBACK
    private var sessionActive = false
    private var idleToken = 0L

    private val managesSession: Boolean
        get() = sessionConfig != AudioSessionConfig.MANUAL

    private inline fun <T> locked(block: () -> T): T {
        lock.lock()
        try {
            return block()
        } finally {
            lock.unlock()
        }
    }

    fun register(player: PlatformPcmPlayer, config: AudioSessionConfig) {
        ensureAppleInterruptionObserver(
            onBegan = ::handleInterruptionBegan,
            onEnded = ::handleInterruptionEnded,
        )
        locked {
            sessionConfig = config
            if (!players.contains(player)) {
                players.add(player)
            }
        }
        configureAppleAudioSession(config)
    }

    fun unregister(player: PlatformPcmPlayer) {
        locked {
            players.remove(player)
        }
        scheduleIdleCheck()
    }

    fun prepareForPlay() {
        val shouldActivate = locked {
            idleToken += 1
            managesSession
        }
        if (shouldActivate) {
            activateAppleAudioSession()
            locked { sessionActive = true }
        }
    }

    fun scheduleIdleCheck() {
        val token = locked {
            idleToken += 1
            if (players.all { it.isIdle }) idleToken else null
        } ?: return

        dispatch_after(
            dispatch_time(DISPATCH_TIME_NOW, IDLE_DELAY_NS),
            dispatch_get_main_queue(),
        ) {
            handleIdle(token)
        }
    }

    private fun handleIdle(token: Long) {
        val snapshot = locked {
            if (idleToken != token) return
            if (!players.all { it.isIdle }) return
            players.toList()
        }
        // Map before checking so every idle engine stops, not just the ones
        // before the first that keeps running.
        val enginesStopped = snapshot
            .map { it.stopEngineIfIdle() }
            .all { it }

        // Deactivating stops every running audio object in the app, not just
        // ours. In VOICE_CHAT mode a recorder is expected to outlive each
        // utterance, so the session stays active until the app deactivates it.
        // A player with audio fed ahead of play() keeps its engine running,
        // so the session stays active until it drains or stops.
        val shouldDeactivate = locked {
            if (idleToken != token || !players.all { it.isIdle }) {
                false
            } else if (sessionActive && sessionConfig == AudioSessionConfig.PLAYBACK && enginesStopped) {
                sessionActive = false
                true
            } else {
                false
            }
        }
        if (shouldDeactivate) {
            deactivateAppleAudioSession()
        }
    }

    private fun handleInterruptionBegan() {
        val snapshot = locked {
            sessionActive = false
            players.toList()
        }
        for (player in snapshot) {
            player.interruptionBegan()
        }
    }

    private fun handleInterruptionEnded(shouldResume: Boolean) {
        val (managed, interrupted) = locked {
            managesSession to players.filter { it.pausedByInterruption }
        }
        if (!shouldResume || !managed || interrupted.isEmpty()) {
            for (player in interrupted) {
                player.clearInterruption()
            }
            return
        }
        try {
            locked { idleToken += 1 }
            activateAppleAudioSession()
            locked { sessionActive = true }
        } catch (e: Throwable) {
            for (player in interrupted) {
                player.clearInterruption()
                player.emitError("Could not reactivate the audio session: ${e.message}")
            }
            return
        }
        // Resume on the main queue matching AVAudioEngine notification threading.
        dispatch_async(dispatch_get_main_queue()) {
            for (player in interrupted) {
                player.resumeAfterInterruption()
            }
        }
    }
}
