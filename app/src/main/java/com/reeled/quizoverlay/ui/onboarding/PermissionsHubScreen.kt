package com.reeled.quizoverlay.ui.onboarding

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.reeled.quizoverlay.ui.theme.Primary
import com.reeled.quizoverlay.ui.theme.ReelEdTheme
import com.reeled.quizoverlay.util.PermissionChecker

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionsHubScreen(
    onAllGranted: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var overlayGranted by remember { mutableStateOf(PermissionChecker.hasOverlayPermission(context)) }
    var usageGranted by remember { mutableStateOf(PermissionChecker.hasUsageStatsPermission(context)) }
    var notifGranted by remember { mutableStateOf(PermissionChecker.hasNotificationPermission(context)) }
    var batteryGranted by remember { mutableStateOf(PermissionChecker.isIgnoringBatteryOptimizations(context)) }

    // Active floating support window / guidance step (0 = none, 1 = Overlay, 2 = Usage, 3 = Notifications, 4 = Battery)
    var activeGuidanceStep by remember { mutableStateOf(0) }
    var awaitingOverlayReturn by remember { mutableStateOf(false) }
    var isGuidedFlowActive by remember { mutableStateOf(false) }

    LaunchedEffect(awaitingOverlayReturn) {
        if (awaitingOverlayReturn) {
            while (!PermissionChecker.hasOverlayPermission(context)) {
                kotlinx.coroutines.delay(500)
            }
            awaitingOverlayReturn = false
            context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }?.let { context.startActivity(it) }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayGranted = PermissionChecker.hasOverlayPermission(context)
                usageGranted = PermissionChecker.hasUsageStatsPermission(context)
                notifGranted = PermissionChecker.hasNotificationPermission(context)
                batteryGranted = PermissionChecker.isIgnoringBatteryOptimizations(context)

                // Auto-advance only when all 4 permissions are granted
                if (overlayGranted && usageGranted && notifGranted && batteryGranted) {
                    isGuidedFlowActive = false
                    onAllGranted()
                } else if (isGuidedFlowActive) {
                    activeGuidanceStep = when {
                        !overlayGranted -> 1
                        !usageGranted -> 2
                        !notifGranted -> 3
                        else -> 4
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val allGranted = overlayGranted && usageGranted && notifGranted && batteryGranted

    Box(modifier = Modifier.fillMaxSize()) {
        // Main Screen Layout
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Top App Bar
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = "Permissions & Guided Setup",
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )

            // Subtitle & Header instructions
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Turn scrolling into learning! Enable permissions below to display educational quizzes for children during video viewing.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(4.dp))

                // 1. Display Over Other Apps (Overlay)
                PermissionItemCard(
                    title = "1. Display over other apps",
                    description = "Shows learning quiz overlays on top of video apps.",
                    isGranted = overlayGranted,
                    onClick = {
                        activeGuidanceStep = 1
                    }
                )

                // 2. Usage Access
                PermissionItemCard(
                    title = "2. Usage Access",
                    description = "Detects when video apps are active so learning quizzes appear.",
                    isGranted = usageGranted,
                    onClick = {
                        activeGuidanceStep = 2
                    }
                )

                // 3. Notifications
                PermissionItemCard(
                    title = "3. Notifications",
                    description = "Allows ReelEd to send reminders and active learning status notifications.",
                    isGranted = notifGranted,
                    onClick = {
                        activeGuidanceStep = 3
                    }
                )

                // 4. Battery Optimization
                PermissionItemCard(
                    title = "4. Battery Optimization",
                    description = "Keeps learning active without being closed by the OS.",
                    isGranted = batteryGranted,
                    onClick = {
                        activeGuidanceStep = 4
                    }
                )
            }

            // Bottom CTA Footer
            Surface(
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (!allGranted) {
                        Text(
                            text = "For easy setup, tap below — we'll guide you step by step!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 10.dp)
                        )
                    }
                    Button(
                        onClick = {
                            if (allGranted) {
                                onAllGranted()
                            } else {
                                isGuidedFlowActive = true
                                if (!overlayGranted) activeGuidanceStep = 1
                                else if (!usageGranted) activeGuidanceStep = 2
                                else if (!notifGranted) activeGuidanceStep = 3
                                else if (!batteryGranted) activeGuidanceStep = 4
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Primary)
                    ) {
                        Text(
                            text = if (allGranted) "Continue to App" else "Start Guided Setup",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Floating Guided Support Overlay Window drawn LAST on top in bottom-right PIP corner
        if (activeGuidanceStep != 0) {
            when (activeGuidanceStep) {
                1 -> {
                    GuidanceCardOverlay(
                        stepNumber = 1,
                        title = "Display over other apps",
                        instructions = listOf(
                            "Select ReelEd from the list",
                            "Turn on the toggle switch to allow overlay"
                        ),
                        totalSteps = 4,
                        onDismiss = {
                            isGuidedFlowActive = false
                            activeGuidanceStep = 0
                        },
                        onGotIt = {
                            activeGuidanceStep = 0
                            awaitingOverlayReturn = true
                            try {
                                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                awaitingOverlayReturn = false
                                context.startActivity(Intent(Settings.ACTION_SETTINGS))
                            }
                        }
                    )
                }
                2 -> {
                    val step2Instructions = listOf(
                        "Tap on 'Installed apps' or select ReelEd",
                        "Turn on 'Permit usage access'"
                    )
                    GuidanceCardOverlay(
                        stepNumber = 2,
                        title = "Usage Access",
                        instructions = step2Instructions,
                        totalSteps = 4,
                        onDismiss = {
                            isGuidedFlowActive = false
                            activeGuidanceStep = 0
                        },
                        onGotIt = {
                            activeGuidanceStep = 0
                            try {
                                val intent = Intent(
                                    Settings.ACTION_USAGE_ACCESS_SETTINGS,
                                    Uri.parse("package:${context.packageName}")
                                ).apply {
                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                }
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                            }
                        }
                    )
                }
                3 -> {
                    val step3Instructions = listOf(
                        "Allow notifications for ReelEd",
                        "Keep alerts and reminders enabled"
                    )
                    GuidanceCardOverlay(
                        stepNumber = 3,
                        title = "Notifications",
                        instructions = step3Instructions,
                        totalSteps = 4,
                        onDismiss = {
                            isGuidedFlowActive = false
                            activeGuidanceStep = 0
                        },
                        onGotIt = {
                            activeGuidanceStep = 0
                            try {
                                val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                } else {
                                    Intent(Settings.ACTION_SETTINGS).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                }
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                context.startActivity(Intent(Settings.ACTION_SETTINGS).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                })
                            }
                        }
                    )
                }
                4 -> {
                    val step4Instructions = listOf(
                        "Select ReelEd from battery optimization",
                        "Choose 'Unrestricted' or 'Don't optimize'"
                    )
                    GuidanceCardOverlay(
                        stepNumber = 4,
                        title = "Unrestricted Battery",
                        instructions = step4Instructions,
                        totalSteps = 4,
                        onDismiss = {
                            isGuidedFlowActive = false
                            activeGuidanceStep = 0
                        },
                        onGotIt = {
                            activeGuidanceStep = 0
                            try {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                            Uri.parse("package:${context.packageName}")
                                        ).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                } else {
                                    context.startActivity(Intent(Settings.ACTION_SETTINGS).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    })
                                }
                            } catch (_: Exception) {
                                try {
                                    context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    })
                                } catch (_: Exception) {
                                    context.startActivity(Intent(Settings.ACTION_SETTINGS).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    })
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun PermissionItemCard(
    title: String,
    description: String,
    isGranted: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = if (isGranted) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(
            width = 1.dp,
            color = if (isGranted) Primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isGranted) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Granted",
                    tint = Primary,
                    modifier = Modifier.size(32.dp)
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Primary,
                    modifier = Modifier.height(36.dp)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Allow",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
fun PermissionHubScreenPreview() {
    ReelEdTheme {
        PermissionsHubScreen(onAllGranted = {}, onBack = {})
    }
}
