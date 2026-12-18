package com.adrianczuczka.audiostreamplayer

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryOptionAllowBluetooth
import platform.AVFAudio.AVAudioSessionCategoryOptionDefaultToSpeaker
import platform.AVFAudio.AVAudioSessionCategoryPlayAndRecord
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioSessionInterruptionNotification
import platform.AVFAudio.AVAudioSessionInterruptionOptionKey
import platform.AVFAudio.AVAudioSessionInterruptionOptionShouldResume
import platform.AVFAudio.AVAudioSessionInterruptionTypeBegan
import platform.AVFAudio.AVAudioSessionInterruptionTypeEnded
import platform.AVFAudio.AVAudioSessionInterruptionTypeKey
import platform.AVFAudio.AVAudioSessionModeSpokenAudio
import platform.AVFAudio.AVAudioSessionModeVoiceChat
import platform.AVFAudio.AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation
import platform.AVFAudio.setActive
import platform.Foundation.NSError
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSRecursiveLock
import platform.darwin.NSObjectProtocol

private val observerLock = NSRecursiveLock()
private var interruptionObserver: NSObjectProtocol? = null

@OptIn(ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)
internal actual fun configureAppleAudioSession(config: AudioSessionConfig) {
    if (config == AudioSessionConfig.MANUAL) return
    memScoped {
        val error = alloc<ObjCObjectVar<NSError?>>()
        val session = AVAudioSession.sharedInstance()
        val ok = when (config) {
            AudioSessionConfig.PLAYBACK -> session.setCategory(
                category = AVAudioSessionCategoryPlayback,
                mode = AVAudioSessionModeSpokenAudio,
                options = 0u,
                error = error.ptr,
            )
            AudioSessionConfig.VOICE_CHAT -> session.setCategory(
                category = AVAudioSessionCategoryPlayAndRecord,
                mode = AVAudioSessionModeVoiceChat,
                options =
                    AVAudioSessionCategoryOptionDefaultToSpeaker or
                        AVAudioSessionCategoryOptionAllowBluetooth,
                error = error.ptr,
            )
            AudioSessionConfig.MANUAL -> true
        }
        if (!ok) {
            throw IllegalStateException(
                "Failed to configure audio session: ${error.value?.localizedDescription}",
            )
        }
    }
}

@OptIn(ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)
internal actual fun activateAppleAudioSession() {
    memScoped {
        val error = alloc<ObjCObjectVar<NSError?>>()
        val ok = AVAudioSession.sharedInstance().setActive(true, error = error.ptr)
        if (!ok) {
            throw IllegalStateException(
                "Failed to activate audio session: ${error.value?.localizedDescription}",
            )
        }
    }
}

@OptIn(ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)
internal actual fun deactivateAppleAudioSession() {
    memScoped {
        val error = alloc<ObjCObjectVar<NSError?>>()
        // The session is inactive even when this returns isBusy, so errors are
        // intentionally ignored.
        AVAudioSession.sharedInstance().setActive(
            false,
            withOptions = AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation,
            error = error.ptr,
        )
    }
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun ensureAppleInterruptionObserver(
    onBegan: () -> Unit,
    onEnded: (shouldResume: Boolean) -> Unit,
) {
    observerLock.lock()
    try {
        if (interruptionObserver != null) return
        interruptionObserver = NSNotificationCenter.defaultCenter.addObserverForName(
            name = AVAudioSessionInterruptionNotification,
            `object` = AVAudioSession.sharedInstance(),
            queue = NSOperationQueue.mainQueue,
        ) { note ->
            val info = note?.userInfo ?: return@addObserverForName
            val type = info[AVAudioSessionInterruptionTypeKey].toULongOrNull()
                ?: return@addObserverForName
            when (type) {
                AVAudioSessionInterruptionTypeBegan -> onBegan()
                AVAudioSessionInterruptionTypeEnded -> {
                    val options =
                        info[AVAudioSessionInterruptionOptionKey].toULongOrNull() ?: 0uL
                    val shouldResume =
                        (options and AVAudioSessionInterruptionOptionShouldResume) != 0uL
                    onEnded(shouldResume)
                }
            }
        }
    } finally {
        observerLock.unlock()
    }
}

private fun Any?.toULongOrNull(): ULong? = when (this) {
    is ULong -> this
    is Long -> this.toULong()
    is UInt -> this.toULong()
    is Int -> this.toULong()
    is NSNumber -> this.unsignedLongLongValue
    else -> null
}
