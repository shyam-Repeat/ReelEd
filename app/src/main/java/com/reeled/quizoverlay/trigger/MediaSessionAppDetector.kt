package com.reeled.quizoverlay.trigger

import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import com.reeled.quizoverlay.service.ReelEdNotificationListenerService
import com.reeled.quizoverlay.util.PermissionChecker

class MediaSessionAppDetector(private val context: Context) {

    data class Snapshot(
        val notificationListenerGranted: Boolean,
        val sessionCount: Int,
        val detectedPackage: String?,
        val activePackages: List<String>,
        val playingPackages: List<String>,
        val audioPlaybackPackages: List<String> = emptyList()
    )

    private val mediaSessionManager by lazy {
        context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    }

    private val audioManager by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    private val packageManager by lazy {
        context.packageManager
    }

    fun getCurrentPlayingPackage(monitoredApps: Set<String> = emptySet()): String? {
        return getSnapshot(monitoredApps).detectedPackage
    }

    fun getSnapshot(monitoredApps: Set<String> = emptySet()): Snapshot {
        val hasAccess = PermissionChecker.hasNotificationListenerAccess(context)
        if (!hasAccess) {
            return Snapshot(
                notificationListenerGranted = false,
                sessionCount = 0,
                detectedPackage = null,
                activePackages = emptyList(),
                playingPackages = emptyList()
            )
        }

        val targets = if (monitoredApps.isNotEmpty()) monitoredApps else ForegroundAppDetector.TARGET_PACKAGES
        val listener = ComponentName(context, ReelEdNotificationListenerService::class.java)

        val sessions = try {
            mediaSessionManager.getActiveSessions(listener)
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Exception) {
            emptyList()
        }

        val activePackages = sessions.map { it.packageName }.distinct()
        val playingPackages = sessions
            .filter { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            .map { it.packageName }
            .distinct()

        val audioPlaybackPackages = getPackagesFromAudioConfigs()

        return Snapshot(
            notificationListenerGranted = true,
            sessionCount = sessions.size,
            detectedPackage = selectBestSessionPackage(sessions, targets),
            activePackages = activePackages,
            playingPackages = playingPackages,
            audioPlaybackPackages = audioPlaybackPackages
        )
    }

    private fun getPackagesFromAudioConfigs(): List<String> {
        return try {
            audioManager.activePlaybackConfigurations
                .mapNotNull { config ->
                    val uid = extractUid(config)
                    if (uid != -1) {
                        packageManager.getPackagesForUid(uid)?.toList()
                    } else null
                }
                .flatten()
                .distinct()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun extractUid(config: AudioPlaybackConfiguration): Int {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val method = config.javaClass.getMethod("getClientUid")
                method.invoke(config) as Int
            } else {
                val str = config.toString()
                val regex = Regex("uid:(\\d+)")
                val match = regex.find(str)
                match?.groupValues?.get(1)?.toInt() ?: -1
            }
        } catch (_: Exception) {
            try {
                val method = config.javaClass.getMethod("getClientUid")
                method.invoke(config) as Int
            } catch (_: Exception) {
                -1
            }
        }
    }

    fun isAudioPlaybackActive(): Boolean {
        return try {
            audioManager.activePlaybackConfigurations.any { config ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    try {
                        val method = config.javaClass.getMethod("getPlayerState")
                        val state = method.invoke(config) as Int
                        state == 3 // PLAYER_STATE_STARTED
                    } catch (_: Exception) {
                        true
                    }
                } else true
            }
        } catch (_: Exception) {
            audioManager.isMusicActive
        }
    }

    private fun selectBestSessionPackage(
        sessions: List<MediaController>,
        targets: Set<String>
    ): String? {
        // 1. Explicitly playing target via MediaSession (e.g. YouTube)
        val playingTarget = sessions.firstOrNull { controller ->
            controller.packageName in targets && controller.playbackState?.state == PlaybackState.STATE_PLAYING
        }
        if (playingTarget != null) return playingTarget.packageName

        // 2. Fallback: If any target is in foreground AND audio is active, 
        // we assume it's the one playing (e.g. Instagram Reels)
        val foregroundApp = ForegroundAppDetector(context).getCurrentForegroundPackage()
        if (foregroundApp in targets && isAudioPlaybackActive()) {
            return foregroundApp
        }

        // 3. Any app playing via MediaSession
        val playingAny = sessions.firstOrNull { controller ->
            controller.playbackState?.state == PlaybackState.STATE_PLAYING
        }
        if (playingAny != null) return playingAny.packageName

        // 4. Fallback: Target app with a paused session
        val pausedTarget = sessions.firstOrNull { controller ->
            controller.packageName in targets
        }
        return pausedTarget?.packageName
    }
}
