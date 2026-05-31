package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.DeepCrimson
import kotlin.math.cos
import kotlin.math.sin

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // Saveable state for OLED theme
            var isOledMode by rememberSaveable { mutableStateOf(true) }

            MyApplicationTheme(isOledMode = isOledMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    OledDisplayAppContent(
                        isOledMode = isOledMode,
                        onOledThemeToggle = { isOledMode = it }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OledDisplayAppContent(
    isOledMode: Boolean,
    onOledThemeToggle: (Boolean) -> Unit
) {
    val context = LocalContext.current

    // Overlay settings state
    var isFilterActive by rememberSaveable { mutableStateOf(false) }
    var warmthVal by rememberSaveable { mutableStateOf(0.0f) }
    var dimVal by rememberSaveable { mutableStateOf(0.0f) }

    // Screen brightness reference for battery consumption calculations (slider)
    var averagePanelBrightness by rememberSaveable { mutableStateOf(0.6f) }

    // In-app test image calibration states
    var imageSaturation by rememberSaveable { mutableStateOf(1.5f) }    // 1.0 to 3.0
    var imageBlackCrush by rememberSaveable { mutableStateOf(0.15f) }    // 0.0 to 0.4
    var imageWarmth by rememberSaveable { mutableStateOf(0.0f) }         // 0.0 to 1.0

    // Tab state: 0 = Dashboard/Overlay, 1 = Calibrator, 2 = Panel Diagnostics, 3 = Guides & Intents
    var currentTab by rememberSaveable { mutableStateOf(0) }

    // System overlay permission tracker
    var hasOverlayPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Settings.canDrawOverlays(context)
            } else {
                true
            }
        )
    }

    // Diagnostics fullscreen state
    var showDiagFullscreen by remember { mutableStateOf(false) }
    var diagColor by remember { mutableStateOf(Color.Black) }
    var diagLabel by remember { mutableStateOf("") }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        hasOverlayPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
        if (hasOverlayPermission) {
            Toast.makeText(context, "System overlay permission granted!", Toast.LENGTH_SHORT).show()
        }
    }

    // Track permission check periodically when screen gains focus
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            hasOverlayPermission = Settings.canDrawOverlays(context)
        }
    }

    // Effect to update or shut down filter overlay service dynamically when values change
    LaunchedEffect(isFilterActive, warmthVal, dimVal, hasOverlayPermission) {
        if (isFilterActive && hasOverlayPermission) {
            updateFilterService(context, true, warmthVal, dimVal)
        } else if (!isFilterActive) {
            updateFilterService(context, false, warmthVal, dimVal)
        }
    }

    // Layout Scaffold
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            NavigationBar(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bottom_nav_bar"),
                containerColor = if (isOledMode) Color.Black else MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp
            ) {
                NavigationBarItem(
                    icon = { Icon(Icons.Default.Tune, contentDescription = "Overlay") },
                    label = { Text("Filter Base") },
                    selected = currentTab == 0,
                    modifier = Modifier.testTag("tab_overlay"),
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = NeonAmber,
                        selectedTextColor = NeonAmber,
                        indicatorColor = NeonAmber.copy(alpha = 0.2f),
                        unselectedIconColor = Color.LightGray
                    ),
                    onClick = { currentTab = 0 }
                )
                NavigationBarItem(
                    icon = { Icon(Icons.Default.Brush, contentDescription = "Calibration") },
                    label = { Text("Booster") },
                    selected = currentTab == 1,
                    modifier = Modifier.testTag("tab_booster"),
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = NeonCyan,
                        selectedTextColor = NeonCyan,
                        indicatorColor = NeonCyan.copy(alpha = 0.2f),
                        unselectedIconColor = Color.LightGray
                    ),
                    onClick = { currentTab = 1 }
                )
                NavigationBarItem(
                    icon = { Icon(Icons.Default.Grid4x4, contentDescription = "Diagnostics") },
                    label = { Text("Diagnostics") },
                    selected = currentTab == 2,
                    modifier = Modifier.testTag("tab_diagnostics"),
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = NeonGreen,
                        selectedTextColor = NeonGreen,
                        indicatorColor = NeonGreen.copy(alpha = 0.2f),
                        unselectedIconColor = Color.LightGray
                    ),
                    onClick = { currentTab = 2 }
                )
                NavigationBarItem(
                    icon = { Icon(Icons.Default.Settings, contentDescription = "System Shortcuts") },
                    label = { Text("Shortcuts") },
                    selected = currentTab == 3,
                    modifier = Modifier.testTag("tab_shortcuts"),
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                        unselectedIconColor = Color.LightGray
                    ),
                    onClick = { currentTab = 3 }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(if (isOledMode) Color.Black else MaterialTheme.colorScheme.background)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 20.dp)
            ) {
                // Header Display Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "OLED CONTROLLER",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 1.5.sp
                            ),
                            color = NeonAmber
                        )
                        Text(
                            text = "Hardware Battery-saving & Night Utility",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.LightGray
                        )
                    }

                    // Pure Black OLED Mode Toggle Button
                    IconButton(
                        onClick = { onOledThemeToggle(!isOledMode) },
                        modifier = Modifier
                            .background(
                                if (isOledMode) NeonAmber.copy(alpha = 0.15f) else Color.DarkGray,
                                RoundedCornerShape(12.dp)
                            )
                            .border(
                                width = 1.2.dp,
                                color = if (isOledMode) NeonAmber else Color.Transparent,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .testTag("toggle_oled_mode")
                    ) {
                        Icon(
                            imageVector = if (isOledMode) Icons.Default.Brightness1 else Icons.Default.BrightnessMedium,
                            contentDescription = "OLED Core Mode Toggle",
                            tint = if (isOledMode) NeonAmber else Color.White
                        )
                    }
                }

                // Divider line
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(NeonAmber.copy(alpha = 0.25f))
                        .padding(bottom = 16.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))

                // Dynamic tabs content
                when (currentTab) {
                    0 -> DashboardOverlayTab(
                        context = context,
                        isFilterActive = isFilterActive,
                        warmthVal = warmthVal,
                        dimVal = dimVal,
                        averagePanelBrightness = averagePanelBrightness,
                        isOledMode = isOledMode,
                        hasOverlayPermission = hasOverlayPermission,
                        onFilterToggle = { isFilterActive = it },
                        onWarmthChange = { warmthVal = it },
                        onDimChange = { dimVal = it },
                        onBrightnessChange = { averagePanelBrightness = it },
                        onRequestPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                                overlayPermissionLauncher.launch(intent)
                            }
                        }
                    )
                    1 -> ColorCalibratorTab(
                        isOledMode = isOledMode,
                        saturation = imageSaturation,
                        blackCrush = imageBlackCrush,
                        warmth = imageWarmth,
                        onSaturationChange = { imageSaturation = it },
                        onBlackCrushChange = { imageBlackCrush = it },
                        onWarmthChange = { imageWarmth = it }
                    )
                    2 -> DiagnosticsTab(
                        isOledMode = isOledMode,
                        onSelectTestColor = { color, label ->
                            diagColor = color
                            diagLabel = label
                            showDiagFullscreen = true
                        }
                    )
                    3 -> SupportShortcutsTab(context = context, isOledMode = isOledMode)
                }
            }

            // Fullscreen burn-in diagnostic overlay
            if (showDiagFullscreen) {
                FullscreenDiagnosticScreen(
                    color = diagColor,
                    labelText = diagLabel,
                    onDismiss = { showDiagFullscreen = false }
                )
            }
        }
    }
}

// -------------------------------------------------------------
// TAB 0: Active Black Mode & Screen Filter Overlay Controller
// -------------------------------------------------------------
@Composable
fun DashboardOverlayTab(
    context: Context,
    isFilterActive: Boolean,
    warmthVal: Float,
    dimVal: Float,
    averagePanelBrightness: Float,
    isOledMode: Boolean,
    hasOverlayPermission: Boolean,
    onFilterToggle: (Boolean) -> Unit,
    onWarmthChange: (Float) -> Unit,
    onDimChange: (Float) -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onRequestPermission: () -> Unit
) {
    // 1. Battery Saving Meter Widget
    // Estimates power metrics in OLED context
    // Formulas based on display current profiles:
    // Pure black background yields 0mA. Dark Gray utilizes 12% current. Light mode utilizes 100%.
    // In-app "extra dim" physical overlay blocks pixels, saving up to 60% of the active light current dynamically.
    val baseBackgroundDraw = if (isOledMode) 0f else 180f
    val activeGlowDraw = (averagePanelBrightness * 850f)
    val overlayReductionFactor = 1.0f - (dimVal * 0.55f) - (warmthVal * 0.15f)
    val estimatedTotalPower = ((baseBackgroundDraw + activeGlowDraw) * overlayReductionFactor).coerceIn(0f, 1000f)
    
    // Ideal white screen max consumption: 1030 mW
    val referenceLightPower = 1030f
    val savedPercentage = ((referenceLightPower - estimatedTotalPower) / referenceLightPower * 100f).coerceIn(0f, 99.9f)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("power_saving_widget")
            .padding(bottom = 16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isOledMode) Color.Black else MaterialTheme.colorScheme.surfaceVariant
        ),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (isOledMode) 1.5.dp else 1.dp,
            color = if (isOledMode) NeonAmber else NeonAmber.copy(alpha = 0.35f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.BatteryChargingFull,
                        contentDescription = "Power Metrics",
                        tint = NeonGreen,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "OLED POWER EFFICIENCY",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }

                Box(
                    modifier = Modifier
                        .background(NeonGreen.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "SAVING: ${String.format("%.1f", savedPercentage)}%",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = NeonGreen
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Dual Grid representing Current Draw and Status
            Row(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Est. Screen Draw", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "${estimatedTotalPower.toInt()}",
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace
                            ),
                            color = if (estimatedTotalPower < 350f) NeonGreen else NeonCyan
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("mW", style = MaterialTheme.typography.bodyMedium, color = Color.Gray, modifier = Modifier.padding(bottom = 6.dp))
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text("Pixel Health Mode", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(if (isOledMode) NeonGreen else Color.Yellow, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isOledMode) "Super OLED Black (0mw)" else "Dark Gray (12% glow)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Pure OLED absolute blacks #000000 emit zero luminescence. In comparison, dark-gray surfaces still emit light and trigger organic diode current leakage.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.LightGray
            )
        }
    }

    // 2. Overlay Activator Module
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isOledMode) Color.Black else MaterialTheme.colorScheme.surfaceVariant
        ),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (isOledMode) 1.5.dp else 1.dp,
            color = if (isOledMode) NeonCyan else NeonCyan.copy(alpha = 0.35f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Heading + Switch
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.Visibility,
                        contentDescription = "Active Screen Filter",
                        tint = NeonCyan,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "SYSTEM-WIDE SCREEN MASS FILTER",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                        Text(
                            text = "Overlay physical filter over other apps",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                        )
                    }
                }

                Switch(
                    checked = isFilterActive,
                    onCheckedChange = {
                        if (it && !hasOverlayPermission) {
                            Toast.makeText(context, "Requires overlay permission to operate!", Toast.LENGTH_LONG).show()
                        } else {
                            onFilterToggle(it)
                        }
                    },
                    modifier = Modifier.testTag("toggle_screen_filter"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = NeonCyan,
                        checkedTrackColor = NeonCyan.copy(alpha = 0.3f),
                        uncheckedThumbColor = Color.Gray,
                        uncheckedTrackColor = Color.DarkGray
                    )
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Non-granted Permission Banner
            if (!hasOverlayPermission) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(DeepCrimson.copy(alpha = 0.15f))
                        .border(1.dp, DeepCrimson, RoundedCornerShape(10.dp))
                        .clickable { onRequestPermission() }
                        .padding(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = "Alert", tint = DeepCrimson)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "SYSTEM OVERLAY NOT ENABLED",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            Text(
                                "Draw-over permission is required to dim pixels system-wide & filter blue-light. Tap here to approve.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.LightGray
                            )
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = "Grant", tint = Color.White)
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Warmth slider
            Column {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Warmth Intensity (Blue Light Shield)", style = MaterialTheme.typography.bodySmall, color = Color.White)
                    Text("${(warmthVal * 100).toInt()}%", style = MaterialTheme.typography.bodySmall, color = NeonCyan)
                }
                Slider(
                    value = warmthVal,
                    onValueChange = {
                        onWarmthChange(it)
                        if (!isFilterActive && hasOverlayPermission) {
                            onFilterToggle(true)
                        }
                    },
                    modifier = Modifier.testTag("slider_warmth"),
                    colors = SliderDefaults.colors(
                        thumbColor = NeonCyan,
                        activeTrackColor = NeonCyan,
                        inactiveTrackColor = Color.DarkGray
                    )
                )
            }

            // Dim/Transparency slider
            Column(modifier = Modifier.padding(top = 10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Extra Physical Dimmer (OLED Subpixel Gate)", style = MaterialTheme.typography.bodySmall, color = Color.White)
                    Text("${(dimVal * 100).toInt()}%", style = MaterialTheme.typography.bodySmall, color = NeonCyan)
                }
                Slider(
                    value = dimVal,
                    onValueChange = {
                        onDimChange(it)
                        if (!isFilterActive && hasOverlayPermission) {
                            onFilterToggle(true)
                        }
                    },
                    modifier = Modifier.testTag("slider_dimmer"),
                    colors = SliderDefaults.colors(
                        thumbColor = NeonCyan,
                        activeTrackColor = NeonCyan,
                        inactiveTrackColor = Color.DarkGray
                    )
                )
            }

            // System Brightness reference slider to calculate battery metrics
            Column(modifier = Modifier.padding(top = 10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Simulated Hardware Panel Brightness", style = MaterialTheme.typography.bodySmall, color = Color.White)
                    Text("${(averagePanelBrightness * 100).toInt()}%", style = MaterialTheme.typography.bodySmall, color = NeonCyan)
                }
                Slider(
                    value = averagePanelBrightness,
                    onValueChange = onBrightnessChange,
                    modifier = Modifier.testTag("slider_panel_brightness"),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.Gray,
                        activeTrackColor = Color.DarkGray,
                        inactiveTrackColor = Color.Black
                    )
                )
            }
        }
    }
}

// Helper filter service activator
private fun updateFilterService(context: Context, active: Boolean, warmth: Float, dim: Float) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
        return
    }
    val intent = Intent(context, ScreenFilterService::class.java).apply {
        action = ScreenFilterService.ACTION_UPDATE
        putExtra(ScreenFilterService.EXTRA_ACTIVE, active)
        putExtra(ScreenFilterService.EXTRA_WARMTH, warmth)
        putExtra(ScreenFilterService.EXTRA_DIM, dim)
    }

    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }
}

// -------------------------------------------------------------
// TAB 1: Color Calibrator & Highlight Saturation Booster
// -------------------------------------------------------------
@Composable
fun ColorCalibratorTab(
    isOledMode: Boolean,
    saturation: Float,
    blackCrush: Float,
    warmth: Float,
    onSaturationChange: (Float) -> Unit,
    onBlackCrushChange: (Float) -> Unit,
    onWarmthChange: (Float) -> Unit
) {
    Text(
        text = "IN-APP SCREEN BOOSTER & CRUSHER",
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = NeonCyan,
        modifier = Modifier.padding(bottom = 6.dp)
    )
    Text(
        text = "Drag controls below to test how content behaves under high saturation boosts (improving OLED visual pop) and black crushed masks (eliminating glow).",
        style = MaterialTheme.typography.bodySmall,
        color = Color.LightGray,
        modifier = Modifier.padding(bottom = 14.dp)
    )

    // Compute GPU shader-based ColorMatrix based on constraints
    val computedColorMatrix = remember(saturation, blackCrush, warmth) {
        val matrix = android.graphics.ColorMatrix()
        
        // 1. Saturation
        matrix.setSaturation(saturation)
        
        // 2. Black Crush (Shadow thresholds)
        if (blackCrush > 0f) {
            val scale = 1.0f + blackCrush * 0.9f
            val offset = -blackCrush * 0.22f * 255f
            val contrastMatrix = android.graphics.ColorMatrix(floatArrayOf(
                scale, 0f, 0f, 0f, offset,
                0f, scale, 0f, 0f, offset,
                0f, 0f, scale, 0f, offset,
                0f, 0f, 0f, 1f, 0f
            ))
            matrix.postConcat(contrastMatrix)
        }

        // 3. Night Warmth
        if (warmth > 0f) {
            val rScale = 1.0f + (warmth * 0.15f)
            val gScale = 1.0f - (warmth * 0.05f)
            val bScale = 1.0f - (warmth * 0.50f)
            val warmthMatrix = android.graphics.ColorMatrix(floatArrayOf(
                rScale, 0f, 0f, 0f, 0f,
                0f, gScale, 0f, 0f, 0f,
                0f, 0f, bScale, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            ))
            matrix.postConcat(warmthMatrix)
        }

        ColorMatrix(matrix.array)
    }

    // 1. Interactive Canvas Mock Render Image showing colorful sci-fi vectors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black)
            .border(1.2.dp, NeonCyan.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("calibration_demo_canvas")
        ) {
            val canvasWidth = size.width
            val canvasHeight = size.height
            val cf = ColorFilter.colorMatrix(computedColorMatrix)

            // Draw starry galaxy background
            drawRect(Color(0xFF0D0B1C), size = size, colorFilter = cf)

            // Nebula gas clouds (glowing gradients)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF8A2BE2).copy(alpha = 0.5f), Color.Transparent),
                    center = Offset(canvasWidth * 0.3f, canvasHeight * 0.4f),
                    radius = canvasWidth * 0.4f
                ),
                center = Offset(canvasWidth * 0.3f, canvasHeight * 0.4f),
                radius = canvasWidth * 0.35f,
                colorFilter = cf
            )

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF00FFFF).copy(alpha = 0.4f), Color.Transparent),
                    center = Offset(canvasWidth * 0.7f, canvasHeight * 0.6f),
                    radius = canvasWidth * 0.35f
                ),
                center = Offset(canvasWidth * 0.7f, canvasHeight * 0.6f),
                radius = canvasWidth * 0.30f,
                colorFilter = cf
            )

            // High Contrast grid pattern
            val gridSpacers = 8
            val cellW = canvasWidth / gridSpacers
            for (i in 1 until gridSpacers) {
                drawLine(
                    color = Color.DarkGray.copy(alpha = 0.35f),
                    start = Offset(i * cellW, 0f),
                    end = Offset(i * cellW, canvasHeight),
                    strokeWidth = 1.dp.toPx(),
                    colorFilter = cf
                )
                drawLine(
                    color = Color.DarkGray.copy(alpha = 0.35f),
                    start = Offset(0f, i * (canvasHeight / 4)),
                    end = Offset(canvasWidth, i * (canvasHeight / 4)),
                    strokeWidth = 1.dp.toPx(),
                    colorFilter = cf
                )
            }

            // Centered Futuristic Saturated Planet Sphere
            val planetX = canvasWidth / 2f
            val planetY = canvasHeight / 2f
            val planetRadius = canvasHeight * 0.28f

            // Deep Shadows / Crush check gradient background
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.LightGray, Color.DarkGray, Color(0xFF101010), Color.Black),
                    center = Offset(planetX - planetRadius * 0.3f, planetY - planetRadius * 0.3f),
                    radius = planetRadius
                ),
                center = Offset(planetX, planetY),
                radius = planetRadius,
                colorFilter = cf
            )

            // Planet glowing ring
            drawOval(
                color = Color(0xFFFF4500).copy(alpha = 0.82f),
                topLeft = Offset(planetX - planetRadius * 1.5f, planetY - planetRadius * 0.15f),
                size = Size(planetRadius * 3f, planetRadius * 0.3f),
                style = Stroke(width = 3.dp.toPx()),
                colorFilter = cf
            )

            // Glowing Neon stars
            val starPath1 = Path().apply {
                moveTo(canvasWidth * 0.25f, canvasHeight * 0.2f)
                lineTo(canvasWidth * 0.26f, canvasHeight * 0.23f)
                lineTo(canvasWidth * 0.30f, canvasHeight * 0.24f)
                lineTo(canvasWidth * 0.26f, canvasHeight * 0.25f)
                lineTo(canvasWidth * 0.25f, canvasHeight * 0.29f)
                lineTo(canvasWidth * 0.24f, canvasHeight * 0.25f)
                lineTo(canvasWidth * 0.20f, canvasHeight * 0.24f)
                lineTo(canvasWidth * 0.24f, canvasHeight * 0.23f)
                close()
            }
            drawPath(starPath1, Color(0xFFFFD700), colorFilter = cf)

            val starPath2 = Path().apply {
                moveTo(canvasWidth * 0.78f, canvasHeight * 0.22f)
                lineTo(canvasWidth * 0.79f, canvasHeight * 0.24f)
                lineTo(canvasWidth * 0.82f, canvasHeight * 0.25f)
                lineTo(canvasWidth * 0.79f, canvasHeight * 0.26f)
                lineTo(canvasWidth * 0.78f, canvasHeight * 0.29f)
                lineTo(canvasWidth * 0.77f, canvasHeight * 0.26f)
                lineTo(canvasWidth * 0.74f, canvasHeight * 0.25f)
                lineTo(canvasWidth * 0.77f, canvasHeight * 0.24f)
                close()
            }
            drawPath(starPath2, Color(0xFF00FF7F), colorFilter = cf)

            // Diagnostic Color bands at the bottom to verify raw contrast boosts
            val bandHeight = canvasHeight * 0.12f
            val bandY = canvasHeight - bandHeight
            val colorsList = listOf(Color.Red, Color.Green, Color.Blue, Color.Cyan, Color.Magenta, Color.Yellow, Color.White, Color.Black)
            val segmentWidth = canvasWidth / colorsList.size

            for (idx in colorsList.indices) {
                drawRect(
                    color = colorsList[idx],
                    topLeft = Offset(idx * segmentWidth, bandY),
                    size = Size(segmentWidth, bandHeight),
                    colorFilter = cf
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(20.dp))

    // Controls Adjuster list
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isOledMode) Color.Black else Color(0xFF040A10)
        ),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = if (isOledMode) 1.5.dp else 1.dp,
            color = if (isOledMode) NeonCyan else NeonCyan.copy(alpha = 0.25f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Slider 1: Saturation boost
            Column {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Palette, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Vibrancy Saturation Boost", style = MaterialTheme.typography.bodySmall, color = Color.White)
                    }
                    Text("${String.format("%.1f", saturation)}x", style = MaterialTheme.typography.bodySmall, color = NeonCyan)
                }
                Slider(
                    value = saturation,
                    onValueChange = onSaturationChange,
                    valueRange = 1.0f..3.0f,
                    modifier = Modifier.testTag("slider_saturation_boost"),
                    colors = SliderDefaults.colors(
                        thumbColor = NeonCyan,
                        activeTrackColor = NeonCyan,
                        inactiveTrackColor = Color.DarkGray
                    )
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Slider 2: Black crush threshold
            Column {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Nightlight, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Shadow Black Crusher (OLED Gate)", style = MaterialTheme.typography.bodySmall, color = Color.White)
                    }
                    Text("${(blackCrush * 100).toInt()}%", style = MaterialTheme.typography.bodySmall, color = NeonCyan)
                }
                Slider(
                    value = blackCrush,
                    onValueChange = onBlackCrushChange,
                    valueRange = 0.0f..0.4f,
                    modifier = Modifier.testTag("slider_black_crush"),
                    colors = SliderDefaults.colors(
                        thumbColor = NeonCyan,
                        activeTrackColor = NeonCyan,
                        inactiveTrackColor = Color.DarkGray
                    )
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Slider 3: In-app reading tint warmth
            Column {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.LocalCafe, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Comfort Reading Warmth", style = MaterialTheme.typography.bodySmall, color = Color.White)
                    }
                    Text("${(warmth * 100).toInt()}%", style = MaterialTheme.typography.bodySmall, color = NeonCyan)
                }
                Slider(
                    value = warmth,
                    onValueChange = onWarmthChange,
                    valueRange = 0.0f..1.0f,
                    modifier = Modifier.testTag("slider_calc_warmth"),
                    colors = SliderDefaults.colors(
                        thumbColor = NeonCyan,
                        activeTrackColor = NeonCyan,
                        inactiveTrackColor = Color.DarkGray
                    )
                )
            }
        }
    }
}

// -------------------------------------------------------------
// TAB 2: Screen Defect Diagnostics & OLED Burn-In Test Utility
// -------------------------------------------------------------
@Composable
fun DiagnosticsTab(
    isOledMode: Boolean,
    onSelectTestColor: (Color, String) -> Unit
) {
    Text(
        text = "OLED MATRIX INTEGRITY CHECK",
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = NeonGreen,
        modifier = Modifier.padding(bottom = 6.dp)
    )
    Text(
        text = "OLED displays use organic subpixels representing Red, Green, and Blue. They degrade at different rates, potentially causing burn-in or color tint retention. Target-test full-screen patterns below list to confirm panel health.",
        style = MaterialTheme.typography.bodySmall,
        color = Color.LightGray,
        modifier = Modifier.padding(bottom = 14.dp)
    )

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        DiagnosticPresetButton(
            color = Color.Black,
            label = "Pitch Black",
            isOledMode = isOledMode,
            tag = "btn_diag_black",
            icon = Icons.Default.Brightness3,
            modifier = Modifier.weight(1f),
            onSelect = { onSelectTestColor(Color.Black, "PITCH BLACK SCREEN (OLED zero luminescence test)") }
        )
        DiagnosticPresetButton(
            color = Color(0xFFFF9F00),
            label = "Warm Amber",
            isOledMode = isOledMode,
            tag = "btn_diag_amber",
            icon = Icons.Default.FilterVintage,
            modifier = Modifier.weight(1f),
            onSelect = { onSelectTestColor(Color(0xFFFF9F00), "WARM AMBER (Blue-light emission check)") }
        )
    }

    Spacer(modifier = Modifier.height(10.dp))

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        DiagnosticPresetButton(
            color = NeonCyan,
            label = "Vibrant Cyan",
            isOledMode = isOledMode,
            tag = "btn_diag_cyan",
            icon = Icons.Default.Contrast,
            modifier = Modifier.weight(1f),
            onSelect = { onSelectTestColor(NeonCyan, "VIBRANT CYAN (Blue-Green panel diagnostic)") }
        )
        DiagnosticPresetButton(
            color = Color.White,
            label = "High White",
            isOledMode = isOledMode,
            tag = "btn_diag_white",
            icon = Icons.Default.BrightnessHigh,
            modifier = Modifier.weight(1f),
            onSelect = { onSelectTestColor(Color.White, "FULL WHITE (Uniformity & maximum current wear check)") }
        )
    }

    Spacer(modifier = Modifier.height(16.dp))

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isOledMode) Color.Black else MaterialTheme.colorScheme.surfaceVariant
        ),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = if (isOledMode) 1.5.dp else 1.dp,
            color = if (isOledMode) NeonGreen else NeonGreen.copy(alpha = 0.35f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "HOW TO OPERATE PRESET CHECKS:",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = NeonGreen
            )
            Spacer(modifier = Modifier.height(8.dp))
            BulletPoint("Tap any color above to trigger full-bleed immersive screen coverage.")
            BulletPoint("Inspect closely: Look for uneven brightness, ghost letters, or pixels that do not switch off entirely in 'Pitch Black' check.")
            BulletPoint("To exit the diagnostic pattern test, simple tap anywhere on the screen.")
        }
    }
}

@Composable
fun DiagnosticPresetButton(
    color: Color,
    label: String,
    isOledMode: Boolean,
    tag: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onSelect: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (isOledMode) Color.Black else Color(0xFF0F1511))
            .border(
                width = if (isOledMode) 1.5.dp else 1.2.dp,
                color = if (isOledMode) color else color.copy(alpha = 0.5f),
                shape = RoundedCornerShape(14.dp)
            )
            .clickable { onSelect() }
            .testTag(tag)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = label,
                color = Color.White,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
            )
        }
    }
}

@Composable
fun BulletPoint(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text("▪", color = NeonGreen, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 8.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
    }
}

// -------------------------------------------------------------
// TAB 3: System Shortcuts & Monochromatic Developer Guides
// -------------------------------------------------------------
@Composable
fun SupportShortcutsTab(context: Context, isOledMode: Boolean) {
    Text(
        text = "SYSTEM DISPLAY CONFIGURATORS",
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 6.dp)
    )
    Text(
        text = "Open system interfaces directly of other screen settings to customize absolute battery optimization.",
        style = MaterialTheme.typography.bodySmall,
        color = Color.LightGray,
        modifier = Modifier.padding(bottom = 16.dp)
    )

    // System Intents Trigger List
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SystemIntentRow(
            title = "Display & Sleep Configuration",
            description = "Adjust sleep timer, dark-gray mode, and overall adaptive screen dim level.",
            tag = "btn_system_display_settings",
            isOledMode = isOledMode,
            onClick = {
                val intent = Intent(Settings.ACTION_DISPLAY_SETTINGS)
                try {
                    context.startActivity(intent)
                } catch (e: Exception) {
                    Toast.makeText(context, "Direct shortcut unavailable.", Toast.LENGTH_SHORT).show()
                }
            }
        )

        SystemIntentRow(
            title = "System Eye Comfort / Night Light Page",
            description = "Activate system-level hardware level amber tint filtering directly.",
            tag = "btn_system_night_light_settings",
            isOledMode = isOledMode,
            onClick = {
                val intent = Intent("android.settings.NIGHT_DISPLAY_SETTINGS")
                try {
                    context.startActivity(intent)
                } catch (e: Exception) {
                    // Fallback to display settings
                    try {
                        context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS))
                    } catch (ex: Exception) {
                        Toast.makeText(context, "Direct shortcut unavailable.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )

        SystemIntentRow(
            title = "Android Developer Preferences Page",
            description = "Access advanced screen control parameters to customize monochromatic colour spaces.",
            tag = "btn_system_dev_settings",
            isOledMode = isOledMode,
            onClick = {
                val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                try {
                    context.startActivity(intent)
                } catch (e: Exception) {
                    Toast.makeText(context, "Developer preferences are locked on your device. Please click 'Build Number' 7 times inside System Settings first.", Toast.LENGTH_LONG).show()
                }
            }
        )
    }

    Spacer(modifier = Modifier.height(18.dp))

    // Monochromatic Grayscale Help Card
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isOledMode) Color.Black else Color(0xFF140C20)
        ),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = if (isOledMode) 1.5.dp else 1.dp,
            color = if (isOledMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "OLED EXTREME TRICK: MONOCHROMATIC MODE",
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Converting the absolute display to gray-scale forces the Android GPU to process elements in single channel luminance, converting light subpixels off or low. Tap 'Developer Settings' above, search for 'Simulate Color Space' or 'Simulate Colour Space' and choose 'Monochromatic'. Doing so reduces mobile consumption further by 35%!",
                style = MaterialTheme.typography.bodySmall,
                color = Color.LightGray
            )
        }
    }
}

@Composable
fun SystemIntentRow(
    title: String,
    description: String,
    tag: String,
    isOledMode: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isOledMode) Color.Black else Color(0xFF0A0712))
            .border(
                width = if (isOledMode) 1.5.dp else 1.2.dp,
                color = if (isOledMode) MaterialTheme.colorScheme.primary else Color.DarkGray,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable { onClick() }
            .testTag(tag)
            .padding(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = Color.White)
                Spacer(modifier = Modifier.height(4.dp))
                Text(description, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            }
            Icon(Icons.Default.OpenInNew, contentDescription = "Trigger link", tint = Color.Gray, modifier = Modifier.size(20.dp))
        }
    }
}

// -------------------------------------------------------------
// Immersive Diagnostic Interactive Screen Overlay
// -------------------------------------------------------------
@Composable
fun FullscreenDiagnosticScreen(
    color: Color,
    labelText: String,
    onDismiss: () -> Unit
) {
    // We use a Box covering the screen, requesting fully immersive system bars dismissal during hold
    val interactionSource = remember { MutableInteractionSource() }
    
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(color)
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) { onDismiss() }
            .testTag("fullscreen_diagnostic"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            // High Contrast Text to identify current test
            Text(
                text = labelText,
                color = if (color == Color.White) Color.Black else Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                textAlign = TextAlign.Center,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .background(
                        (if (color == Color.White) Color.White else Color.Black).copy(alpha = 0.75f),
                        RoundedCornerShape(10.dp)
                    )
                    .border(
                        width = 1.dp,
                        color = if (color == Color.White) Color.Black else Color.White,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Tap anywhere to exit fullscreen diagnostic tool",
                color = if (color == Color.White) Color.Black.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.7f),
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .background(
                        (if (color == Color.White) Color.White else Color.Black).copy(alpha = 0.5f),
                        CircleShape
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}
