package com.reeled.quizoverlay.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.reeled.quizoverlay.R
import com.reeled.quizoverlay.ui.theme.Primary
import com.reeled.quizoverlay.ui.theme.ReelEdTheme
import com.reeled.quizoverlay.util.PermissionChecker
import kotlinx.coroutines.*

/**
 * Floating bottom-right PIP guidance window that stays visible on top of
 * Android Settings after Display Over Other Apps (overlay) permission is granted,
 * and automatically returns to ReelEd once the target permission is enabled.
 */
class GuidedOverlayService : Service(), LifecycleOwner, SavedStateRegistryOwner {

    companion object {
        private const val NOTIF_ID = 1002
        private const val CHANNEL_ID = "guided_setup_channel"
        private const val EXTRA_STEP = "extra_step"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_INSTRUCTIONS = "extra_instructions"

        fun start(
            context: Context,
            stepNumber: Int,
            title: String,
            instructions: ArrayList<String>
        ) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, GuidedOverlayService::class.java).apply {
                putExtra(EXTRA_STEP, stepNumber)
                putExtra(EXTRA_TITLE, title)
                putStringArrayListExtra(EXTRA_INSTRUCTIONS, instructions)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, GuidedOverlayService::class.java))
        }
    }

    private lateinit var windowManager: WindowManager
    private var overlayView: ComposeView? = null
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var pollJob: Job? = null

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        startForeground(NOTIF_ID, createNotification())
    }

    private fun createNotification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Guided Setup",
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("ReelEd Guided Setup")
            .setContentText("Follow the floating guide to enable permissions")
            .setSmallIcon(R.drawable.ic_brain)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        val step = intent?.getIntExtra(EXTRA_STEP, 1) ?: 1
        val title = intent?.getStringExtra(EXTRA_TITLE) ?: "Permission Setup"
        val instructions = intent?.getStringArrayListExtra(EXTRA_INSTRUCTIONS) ?: arrayListOf()

        showFloatingCard(step, title, instructions)
        startPermissionPolling(step)
        return START_NOT_STICKY
    }

    private fun startPermissionPolling(step: Int) {
        pollJob?.cancel()
        pollJob = serviceScope.launch {
            while (isActive) {
                delay(500)
                val granted = when (step) {
                    2 -> PermissionChecker.hasUsageStatsPermission(this@GuidedOverlayService)
                    3 -> PermissionChecker.hasAccessibilityPermission(this@GuidedOverlayService)
                    4 -> PermissionChecker.hasNotificationPermission(this@GuidedOverlayService)
                    5 -> PermissionChecker.isIgnoringBatteryOptimizations(this@GuidedOverlayService)
                    else -> false
                }
                if (granted) {
                    bringAppToFront()
                    stopSelf()
                    break
                }
            }
        }
    }

    private fun bringAppToFront() {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }
        if (launchIntent != null) {
            startActivity(launchIntent)
        }
    }

    private fun showFloatingCard(step: Int, title: String, instructions: List<String>) {
        removeOverlayView()

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            x = 24
            y = 48
        }

        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@GuidedOverlayService)
            setViewTreeSavedStateRegistryOwner(this@GuidedOverlayService)
            setContent {
                ReelEdTheme {
                    FloatingGuidanceCard(
                        stepNumber = step,
                        title = title,
                        instructions = instructions,
                        onClose = { stopSelf() }
                    )
                }
            }
        }

        overlayView = composeView
        windowManager.addView(composeView, params)
    }

    private fun removeOverlayView() {
        overlayView?.let { view ->
            try {
                windowManager.removeView(view)
            } catch (_: Exception) {
            }
        }
        overlayView = null
    }

    override fun onDestroy() {
        pollJob?.cancel()
        serviceScope.cancel()
        removeOverlayView()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

@Composable
private fun FloatingGuidanceCard(
    stepNumber: Int,
    title: String,
    instructions: List<String>,
    onClose: () -> Unit
) {
    Surface(
        modifier = Modifier
            .widthIn(min = 240.dp, max = 300.dp)
            .wrapContentHeight(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, Primary),
        shadowElevation = 12.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Primary.copy(alpha = 0.15f)
                ) {
                    Text(
                        text = "Step $stepNumber of 4",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        color = Primary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close guidance",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface
            )

            instructions.forEachIndexed { index, text ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(16.dp)
                            .background(Primary, RoundedCornerShape(50)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${index + 1}",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
