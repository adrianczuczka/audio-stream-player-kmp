package com.adrianczuczka.audiostreamplayer

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Optional Android initialization hook.
 *
 * The library automatically captures the application [Context] at startup via
 * [AudioStreamPlayerInitProvider], so normal Android apps do not need to call
 * [init]. Call it only in custom processes or tests where ContentProviders are
 * not installed.
 */
public object AudioStreamPlayerAndroid {
    @Volatile
    internal var appContext: Context? = null

    /** Supplies an Android [Context] for [AudioManager] audio focus management. */
    public fun init(context: Context) {
        appContext = context.applicationContext
    }
}

/**
 * Automatically captures [Context.getApplicationContext] on process startup so
 * [AudioStreamPlayer] can manage Android audio focus without manual setup.
 */
public class AudioStreamPlayerInitProvider : ContentProvider() {
    public override fun onCreate(): Boolean {
        context?.let { AudioStreamPlayerAndroid.init(it) }
        return true
    }

    public override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    public override fun getType(uri: Uri): String? = null

    public override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    public override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    public override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}

/**
 * Coordinates transient [AudioManager] audio focus across all focus-managing
 * [PlatformPcmPlayer] instances in the process.
 */
internal object AndroidAudioFocusCoordinator {
    private const val IDLE_DELAY_MS = 1000L

    private val players = CopyOnWriteArraySet<PlatformPcmPlayer>()
    private val focusLock = Any()
    private val mainHandler: Handler? by lazy {
        Looper.getMainLooper()?.let { Handler(it) }
    }

    private var focusHeld = false
    private var focusRequest: AudioFocusRequest? = null

    private val abandonFocusIfIdle = Runnable {
        synchronized(focusLock) {
            if (managedPlayers().all { it.isIdle }) {
                abandonFocusLocked()
            }
        }
    }

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        val handler = mainHandler
        if (handler == null || Looper.myLooper() == Looper.getMainLooper()) {
            onFocusChange(change)
        } else {
            handler.post { onFocusChange(change) }
        }
    }

    private fun audioManager(): AudioManager? =
        AudioStreamPlayerAndroid.appContext?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    fun register(player: PlatformPcmPlayer) {
        players.add(player)
    }

    fun unregister(player: PlatformPcmPlayer) {
        players.remove(player)
        scheduleIdleCheck()
    }

    fun requestFocus(): Boolean {
        val manager = audioManager() ?: return true
        synchronized(focusLock) {
            mainHandler?.removeCallbacks(abandonFocusIfIdle)
            if (focusHeld) return true
            val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val request = focusRequest ?: AudioFocusRequest.Builder(
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
                )
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build(),
                    )
                    // Ducked speech is hard to follow: pause instead.
                    .setWillPauseWhenDucked(true)
                    .apply {
                        val handler = mainHandler
                        if (handler != null) {
                            setOnAudioFocusChangeListener(focusListener, handler)
                        } else {
                            setOnAudioFocusChangeListener(focusListener)
                        }
                    }
                    .build()
                    .also { focusRequest = it }
                manager.requestAudioFocus(request)
            } else {
                @Suppress("DEPRECATION")
                manager.requestAudioFocus(
                    focusListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
                )
            }
            focusHeld = granted == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            return focusHeld
        }
    }

    fun scheduleIdleCheck() {
        val handler = mainHandler ?: return
        handler.removeCallbacks(abandonFocusIfIdle)
        val shouldSchedule = synchronized(focusLock) {
            focusHeld && managedPlayers().all { it.isIdle }
        }
        if (shouldSchedule) {
            handler.postDelayed(abandonFocusIfIdle, IDLE_DELAY_MS)
        }
    }

    private fun managedPlayers(): List<PlatformPcmPlayer> =
        players.filter { it.managesFocus }

    private fun abandonFocusLocked() {
        if (!focusHeld) return
        focusHeld = false
        val manager = audioManager() ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { manager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            manager.abandonAudioFocus(focusListener)
        }
    }

    private fun onFocusChange(change: Int) {
        val held = synchronized(focusLock) { focusHeld }
        if (!held) return
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                for (player in managedPlayers()) {
                    player.pauseForFocusLoss(resumable = true)
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                for (player in managedPlayers()) {
                    player.resumeAfterFocusGain()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                for (player in managedPlayers()) {
                    player.pauseForFocusLoss(resumable = false)
                }
                synchronized(focusLock) {
                    abandonFocusLocked()
                }
            }
        }
    }
}

internal actual fun configureAppleAudioSession(config: AudioSessionConfig) {}

internal actual fun activateAppleAudioSession() {}

internal actual fun deactivateAppleAudioSession() {}

internal actual fun ensureAppleInterruptionObserver(
    onBegan: () -> Unit,
    onEnded: (shouldResume: Boolean) -> Unit,
) {}
