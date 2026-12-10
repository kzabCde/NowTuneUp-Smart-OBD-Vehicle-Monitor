package com.nowtuneup.app

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandMore
import com.nowtuneup.app.ui.navigation.AppBottomNavigation
import com.nowtuneup.app.ui.navigation.AppDestination
import com.nowtuneup.app.ui.navigation.AppNavigationRail
import com.nowtuneup.app.ui.vehicle.GarageScreen
import com.nowtuneup.app.ui.dashboard.WorkspaceManagerScreen
import com.nowtuneup.app.ui.screens.HistoryWorkspace
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextOverflow
import com.nowtuneup.app.ui.components.NtuEmptyState
import com.nowtuneup.app.ui.motion.NowTuneUpLogoMark
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nowtuneup.app.data.dashboard.DashboardDefaults
import com.nowtuneup.app.domain.model.ConnectionState
import com.nowtuneup.app.domain.model.DashboardConfig
import com.nowtuneup.app.feature.timeslip.TimeSlipScreen
import com.nowtuneup.app.presentation.dashboard.MainViewModel
import com.nowtuneup.app.presentation.theme.NtuTheme
import com.nowtuneup.app.ui.adaptive.AdaptiveLayoutResolver
import com.nowtuneup.app.ui.adaptive.ResolvedDeviceLayout
import com.nowtuneup.app.ui.connection.ConnectionScreen
import com.nowtuneup.app.ui.dashboard.DashboardScreen
import com.nowtuneup.app.ui.dashboard.editor.DashboardEditor
import com.nowtuneup.app.ui.screens.DiagnosticsScreen
import com.nowtuneup.app.ui.screens.GaugeAppearanceScreen
import com.nowtuneup.app.ui.screens.LiveDataScreen
import com.nowtuneup.app.ui.screens.DrivingTelemetryScreen
import com.nowtuneup.app.ui.screens.SettingsScreen
import com.nowtuneup.app.ui.vehicle.VehicleProfilesScreen
import com.nowtuneup.app.ui.vehicle.rememberVehicleProfileRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { NtuApp() }
    }
}

private enum class AppPage(val title: String) {
    CONNECTION("การเชื่อมต่อ"),
    DIAGNOSTICS("ตรวจปัญหา"),
    LIVE("ข้อมูลสด"),
    TELEMETRY("Driving Telemetry"),
    VEHICLES("รถของฉัน"),
    DASHBOARDS("จัดการหน้าปัด"),
    GAUGE_APPEARANCE("รูปลักษณ์เกจ"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NtuApp(viewModel: MainViewModel = hiltViewModel()) {
    var selectedKey by rememberSaveable(key = "primary-destination-v2") { mutableStateOf(AppDestination.HOME.key) }
    val selectedDestination = AppDestination.fromKey(selectedKey)
    var secondaryPages by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    val secondaryPage = AppPage.entries.firstOrNull { it.name == secondaryPages.lastOrNull() }
    val pageState = rememberSaveableStateHolder()
    var performanceActive by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<DashboardConfig?>(null) }
    var editorAppearanceOpen by remember { mutableStateOf(false) }
    val appearanceFromEditor = editingProfile != null && editorAppearanceOpen
    val visiblePage = if (appearanceFromEditor) AppPage.GAUGE_APPEARANCE else secondaryPage
    var choosingTemplate by rememberSaveable { mutableStateOf(false) }
    fun select(destination: AppDestination) {
        if (performanceActive || editingProfile != null) return
        selectedKey = destination.key
        secondaryPages = arrayListOf()
    }
    fun open(page: AppPage) {
        if (performanceActive || editingProfile != null || secondaryPages.lastOrNull() == page.name) return
        if (page == AppPage.GAUGE_APPEARANCE) {
            pageState.removeState("${selectedDestination.key}/${page.name}")
        }
        secondaryPages = ArrayList(secondaryPages + page.name)
    }
    fun closePage() {
        if (appearanceFromEditor) editorAppearanceOpen = false
        else secondaryPages = ArrayList(secondaryPages.dropLast(1))
    }
    fun edit(profile: DashboardConfig) {
        editingProfile = profile.copy()
    }
    val connectionState by viewModel.connection.collectAsState()
    val recording by viewModel.telemetryRecording.collectAsState()
    val errorMessage by viewModel.error.collectAsState()
    val preferences by viewModel.dashboardPreferences.collectAsState()
    val dashboards by viewModel.dashboards.collectAsState()
    val vehicleRepository = rememberVehicleProfileRepository()
    val vehicleProfiles by vehicleRepository.profiles.collectAsState()
    val activeVehicle = vehicleProfiles.firstOrNull { it.isActive }
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val configuration = LocalConfiguration.current
    val deviceLayout = AdaptiveLayoutResolver.resolve(
        requested = preferences.adaptiveLayoutProfile,
        screenWidthDp = configuration.screenWidthDp,
        screenHeightDp = configuration.screenHeightDp,
        smallestWidthDp = configuration.smallestScreenWidthDp,
    )
    val headUnitImmersive = deviceLayout == ResolvedDeviceLayout.HEAD_UNIT && preferences.headUnitImmersive
    val chromeHidden = selectedDestination == AppDestination.HOME &&
        secondaryPage == null && editingProfile == null && dashboards.isNotEmpty() &&
        (preferences.focusMode || preferences.hudMode || headUnitImmersive)
    val useNavigationRail = deviceLayout != ResolvedDeviceLayout.PHONE || configuration.screenWidthDp > configuration.screenHeightDp
    val activity = context as? Activity

    val dashboardDemandVisible = selectedDestination == AppDestination.HOME && secondaryPage == null && editingProfile == null
    val liveDemandVisible = secondaryPage == AppPage.LIVE && editingProfile == null
    val demandLandscape = configuration.screenWidthDp > configuration.screenHeightDp
    LaunchedEffect(viewModel, dashboardDemandVisible, liveDemandVisible, demandLandscape) {
        viewModel.setTelemetryScreen(dashboardDemandVisible, liveDemandVisible, demandLandscape)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.onAppForegrounded()
                Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(preferences.keepScreenOn, connectionState) {
        val previous = view.keepScreenOn
        view.keepScreenOn = preferences.keepScreenOn && connectionState == ConnectionState.CONNECTED
        onDispose { view.keepScreenOn = previous }
    }

    DisposableEffect(preferences.hudMode, preferences.hudBrightnessPercent) {
        val window = activity?.window
        val previous = window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        if (preferences.hudMode && window != null) {
            val attributes = window.attributes
            attributes.screenBrightness = preferences.hudBrightnessPercent.coerceIn(20, 100) / 100f
            window.attributes = attributes
        }
        onDispose {
            if (window != null) {
                val attributes = window.attributes
                attributes.screenBrightness = previous
                window.attributes = attributes
            }
        }
    }

    DisposableEffect(chromeHidden) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        if (chromeHidden) controller?.hide(WindowInsetsCompat.Type.systemBars())
        else controller?.show(WindowInsetsCompat.Type.systemBars())
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    var wasConnected by remember { mutableStateOf(connectionState == ConnectionState.CONNECTED) }
    LaunchedEffect(connectionState) {
        val isConnected = connectionState == ConnectionState.CONNECTED
        if (isConnected && !wasConnected && preferences.autoFocusOnConnect &&
            !performanceActive && editingProfile == null && dashboards.isNotEmpty()
        ) {
            select(AppDestination.HOME)
            viewModel.setFocusMode(true)
        }
        wasConnected = isConnected
    }

    LaunchedEffect(preferences.alertSound, preferences.alertVibration, preferences.muteAlerts) {
        viewModel.alertEvents.collect { alert ->
            if (preferences.muteAlerts) return@collect
            if (preferences.alertSound) {
                val tone = ToneGenerator(AudioManager.STREAM_ALARM, 80)
                tone.startTone(
                    if (alert.severity.name == "CRITICAL") ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD
                    else ToneGenerator.TONE_PROP_BEEP,
                    420,
                )
                delay(450)
                tone.release()
            }
            if (preferences.alertVibration) vibrateAlert(context, alert.severity.name == "CRITICAL")
        }
    }

    BackHandler(enabled = appearanceFromEditor || editingProfile == null &&
        (secondaryPage != null || selectedDestination != AppDestination.HOME || chromeHidden)
    ) {
        when {
            visiblePage != null -> closePage()
            chromeHidden -> { viewModel.setFocusMode(false); viewModel.setHudMode(false); viewModel.setHeadUnitImmersive(false) }
            else -> select(AppDestination.HOME)
        }
    }

    NtuTheme(preferences.theme, reduceMotion = preferences.reduceMotion, gaugeAppearance = preferences.gaugeAppearance) {
        val lightBars = MaterialTheme.colorScheme.background.luminance() > 0.5f
        val legacyNavigationColor = MaterialTheme.colorScheme.surface.toArgb()
        DisposableEffect(lightBars, legacyNavigationColor) {
            activity?.window?.let { window ->
                // Before API 29, edge-to-edge uses an opaque navigation scrim.
                // Match the app palette when its theme differs from Android's theme.
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    @Suppress("DEPRECATION")
                    window.navigationBarColor = legacyNavigationColor
                }
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = lightBars
                    isAppearanceLightNavigationBars = lightBars
                }
            }
            onDispose { }
        }
        Scaffold(
            topBar = {
                if (!chromeHidden && (editingProfile == null || appearanceFromEditor) && visiblePage != AppPage.VEHICLES) {
                    TopAppBar(
                        navigationIcon = {
                            if (visiblePage != null) IconButton(onClick = ::closePage, enabled = !performanceActive) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "กลับ")
                            } else NowTuneUpLogoMark(Modifier.padding(start = 12.dp, end = 6.dp).size(28.dp),
                                foreground = MaterialTheme.colorScheme.onSurface,
                                accent = MaterialTheme.colorScheme.primary,
                                background = MaterialTheme.colorScheme.surface)
                        },
                        title = {
                            Column {
                                Text(visiblePage?.title ?: selectedDestination.title, style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${activeVehicle?.displayName ?: "NowTuneUp"} · ${connectionState.shortLabel()}", style = MaterialTheme.typography.labelSmall,
                                    color = if (connectionState == ConnectionState.ERROR) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        },
                        actions = {
                            if ((recording.active || recording.saving) && visiblePage != AppPage.TELEMETRY) {
                                androidx.compose.material3.TextButton(onClick = { open(AppPage.TELEMETRY) },
                                    enabled = !performanceActive && editingProfile == null) {
                                    Text(if (recording.active) "● REC" else "Saving…", color = MaterialTheme.colorScheme.error)
                                }
                            }
                            if (visiblePage == null) {
                                IconButton(onClick = { open(AppPage.CONNECTION) }, enabled = !performanceActive) {
                                    Icon(if (connectionState == ConnectionState.CONNECTED) Icons.Default.CheckCircle else Icons.Default.Bluetooth,
                                        contentDescription = "การเชื่อมต่อ: ${connectionState.shortLabel()}",
                                        tint = if (connectionState == ConnectionState.CONNECTED) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { open(AppPage.VEHICLES) }, enabled = !performanceActive) {
                                    Icon(Icons.Default.DirectionsCar, contentDescription = "จัดการโปรไฟล์รถ")
                                }
                            }
                        },
                    )
                }
            },
            bottomBar = {
                if (!chromeHidden && editingProfile == null && !useNavigationRail) {
                    AppBottomNavigation(selectedDestination, ::select, enabled = !performanceActive)
                }
            },
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding)) {
                if (!chromeHidden && editingProfile == null && useNavigationRail) {
                    AppNavigationRail(selectedDestination, ::select, enabled = !performanceActive)
                }
                Box(modifier = Modifier.weight(1f)) {
                    val profile = editingProfile
                    if (profile != null) {
                        DashboardEditor(
                            config = profile,
                            drivingMode = preferences.drivingMode,
                            onSave = { saved ->
                                viewModel.saveDashboard(saved) {
                                    if (editingProfile === profile) {
                                        editingProfile = null
                                        select(AppDestination.HOME)
                                    }
                                }
                            },
                            onCancel = { editingProfile = null },
                            appearanceOpen = appearanceFromEditor,
                            onOpenGaugeAppearance = { editorAppearanceOpen = true },
                        )
                        if (appearanceFromEditor) {
                            GaugeAppearanceScreen(
                                appearance = preferences.gaugeAppearance,
                                theme = preferences.theme,
                                onCommit = viewModel::setGaugeAppearance,
                            )
                        }
                    } else AnimatedContent(
                        targetState = selectedDestination to secondaryPage,
                        transitionSpec = {
                            val duration = if (preferences.reduceMotion) 0 else 100
                            fadeIn(tween(duration)) togetherWith fadeOut(tween(duration))
                        },
                        label = "NowTuneUp destination",
                    ) { route ->
                        val destination = route.first
                        pageState.SaveableStateProvider("${destination.key}/${route.second?.name.orEmpty()}") {
                            when (route.second) {
                                AppPage.CONNECTION -> ConnectionScreen(viewModel)
                                AppPage.DIAGNOSTICS -> DiagnosticsScreen(viewModel)
                                AppPage.LIVE -> LiveDataScreen(viewModel, onOpenConnection = { open(AppPage.CONNECTION) },
                                    onOpenTelemetry = { open(AppPage.TELEMETRY) })
                                AppPage.TELEMETRY -> DrivingTelemetryScreen(viewModel, onOpenConnection = { open(AppPage.CONNECTION) },
                                    onOpenDashboard = { select(AppDestination.HOME) })
                                AppPage.VEHICLES -> VehicleProfilesScreen(repository = vehicleRepository,
                                    onContinue = { select(AppDestination.HOME) },
                                    showBackAction = true, onBack = ::closePage)
                                AppPage.DASHBOARDS -> WorkspaceManagerScreen(viewModel,
                                    onCreate = { choosingTemplate = true },
                                    onEdit = ::edit,
                                    onOpen = { id ->
                                        viewModel.selectDashboard(id)
                                        select(AppDestination.HOME)
                                    })
                                AppPage.GAUGE_APPEARANCE -> GaugeAppearanceScreen(
                                    appearance = preferences.gaugeAppearance,
                                    theme = preferences.theme,
                                    onCommit = viewModel::setGaugeAppearance,
                                )
                                null -> when (destination) {
                                    AppDestination.HOME -> Dashboard(
                                        viewModel = viewModel,
                                        immersive = chromeHidden,
                                        headUnitImmersive = headUnitImmersive,
                                        onLiveData = { open(AppPage.LIVE) },
                                        onConnection = { open(AppPage.CONNECTION) },
                                        onManageDashboards = { open(AppPage.DASHBOARDS) },
                                        onCreateDashboard = { choosingTemplate = true },
                                        onEditDashboard = ::edit,
                                    )
                                    AppDestination.PERFORMANCE -> TimeSlipScreen(viewModel,
                                        onOpenHistory = { select(AppDestination.HISTORY) },
                                        onSessionActiveChange = { performanceActive = it })
                                    AppDestination.HISTORY -> HistoryWorkspace(viewModel, onStartPerformance = { select(AppDestination.PERFORMANCE) },
                                        onOpenTelemetry = { open(AppPage.TELEMETRY) })
                                    AppDestination.GARAGE -> GarageScreen(viewModel,
                                        onManageVehicles = { open(AppPage.VEHICLES) },
                                        onConnection = { open(AppPage.CONNECTION) },
                                        onDiagnostics = { open(AppPage.DIAGNOSTICS) },
                                        onLiveData = { open(AppPage.LIVE) },
                                        onTelemetry = { open(AppPage.TELEMETRY) })
                                    AppDestination.SETTINGS -> SettingsScreen(
                                        viewModel,
                                        onOpenGaugeAppearance = { open(AppPage.GAUGE_APPEARANCE) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (choosingTemplate && !preferences.drivingMode) {
            DashboardTemplatePicker(
                onSelect = { edit(it); choosingTemplate = false },
                onDismiss = { choosingTemplate = false },
            )
        }

        errorMessage?.let { message ->
            AlertDialog(
                onDismissRequest = viewModel::dismissError,
                confirmButton = { TextButton(onClick = viewModel::dismissError) { Text("ตกลง") } },
                title = { Text("ดำเนินการไม่สำเร็จ") },
                text = { Text(message) },
            )
        }
    }
}

@Composable
private fun Dashboard(
    viewModel: MainViewModel,
    immersive: Boolean,
    headUnitImmersive: Boolean,
    onLiveData: () -> Unit,
    onConnection: () -> Unit,
    onManageDashboards: () -> Unit,
    onCreateDashboard: () -> Unit,
    onEditDashboard: (DashboardConfig) -> Unit,
) {
    val storageIssues by viewModel.dashboardStorageIssues.collectAsState()
    val workspaceReady by viewModel.dashboardWorkspaceReady.collectAsState()
    val dashboards by viewModel.dashboards.collectAsState()
    val preferences by viewModel.dashboardPreferences.collectAsState()
    val connectionState by viewModel.connection.collectAsState()

    Column(Modifier.fillMaxSize()) {
        if (!immersive) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (workspaceReady && dashboards.isNotEmpty()) {
                    DashboardPicker(
                        dashboards = dashboards,
                        selectedId = preferences.selectedDashboardId,
                        onSelect = { viewModel.selectDashboard(it) },
                        onManage = onManageDashboards,
                    )
                    if (!preferences.drivingMode) {
                        IconButton(onClick = onCreateDashboard) {
                            Icon(Icons.Default.Add, contentDescription = "สร้างหน้าปัด")
                        }
                    }
                }
                TextButton(onClick = onLiveData) { Text("ข้อมูลสด") }
                if (connectionState != ConnectionState.CONNECTED) {
                    TextButton(onClick = onConnection) { Text("เชื่อมต่อ") }
                }
            }
        }
        if (workspaceReady && dashboards.isEmpty()) {
            DashboardProfileEmptyState(drivingMode = preferences.drivingMode, onCreate = onCreateDashboard)
        } else if (workspaceReady) {
            Box(Modifier.weight(1f)) {
                DashboardProfilesPager(
                    viewModel = viewModel,
                    pages = dashboards,
                    headUnitImmersive = headUnitImmersive,
                    onConnection = onConnection,
                    onEdit = { profile ->
                        if (storageIssues.any { it.id == profile.id && it.unreadable }) onManageDashboards()
                        else onEditDashboard(profile)
                    },
                )
            }
        }
    }
}

@Composable
private fun DashboardPicker(
    dashboards: List<DashboardConfig>,
    selectedId: String,
    onSelect: (String) -> Unit,
    onManage: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }) {
            Text("หน้าปัด")
            Icon(Icons.Default.ExpandMore, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            dashboards.forEach { dashboard ->
                DropdownMenuItem(
                    text = { Text(dashboard.name) },
                    trailingIcon = if (dashboard.id == selectedId) {
                        { Icon(Icons.Default.CheckCircle, contentDescription = "กำลังใช้งาน") }
                    } else null,
                    onClick = { expanded = false; onSelect(dashboard.id) },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(text = { Text("จัดการหน้าปัด") }, onClick = { expanded = false; onManage() })
        }
    }
}

@Composable
private fun DashboardTemplatePicker(onSelect: (DashboardConfig) -> Unit, onDismiss: () -> Unit) {
    val templates = remember { DashboardDefaults.presets() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("สร้างหน้าปัด") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                templates.forEach { template ->
                    TextButton(
                        onClick = {
                            val profile = DashboardDefaults.newProfile(name = template.name)
                            onSelect(template.copy(id = profile.id, isDefault = false))
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(template.name) }
                }
                TextButton(
                    onClick = { onSelect(DashboardDefaults.newProfile()) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("หน้าปัดว่าง") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("ยกเลิก") } },
    )
}

@Composable
private fun DashboardProfileEmptyState(drivingMode: Boolean, onCreate: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), contentAlignment = Alignment.Center) {
        if (drivingMode) {
            Text("จอดรถและปิดโหมดขับรถเพื่อสร้างหน้าปัด", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            NtuEmptyState(
                title = "หน้าปัดของคุณ",
                detail = "เลือกแบบพร้อมใช้หรือจัดวางเกจเอง",
                icon = Icons.Default.Speed,
                action = "สร้างหน้าปัด",
                onAction = onCreate,
            )
        }
    }
}

@Composable
private fun DashboardProfilesPager(
    viewModel: MainViewModel,
    pages: List<DashboardConfig>,
    headUnitImmersive: Boolean,
    onConnection: () -> Unit,
    onEdit: (DashboardConfig) -> Unit,
) {
    val preferences by viewModel.dashboardPreferences.collectAsState()
    val connectionState by viewModel.connection.collectAsState()
    val connectionUi by viewModel.connectionUiState.collectAsState()
    val diagnosticOverview by viewModel.diagnosticOverview.collectAsState()
    val alerts by viewModel.activeAlerts.collectAsState()
    val pageIds = remember(pages) { pages.map { it.id } }
    val selectedId = preferences.selectedDashboardId
    val initialPage = pageIds.indexOf(selectedId).coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { pages.size })
    var controlsVisible by remember(preferences.focusMode) { mutableStateOf(!preferences.focusMode) }

    LaunchedEffect(pageIds, selectedId, pagerState) {
        val target = pageIds.indexOf(selectedId)
        if (target >= 0 && target != pagerState.settledPage) {
            pagerState.scrollToPage(target)
        }
        snapshotFlow { pagerState.settledPage }.drop(1).collect { page ->
            pageIds.getOrNull(page)?.let { id ->
                if (id != selectedId) viewModel.selectDashboard(id)
            }
        }
    }
    LaunchedEffect(preferences.focusMode, controlsVisible, preferences.controlsAutoHideSeconds) {
        if (preferences.focusMode && controlsVisible && !preferences.touchLock) {
            delay(preferences.controlsAutoHideSeconds * 1_000L)
            controlsVisible = false
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            userScrollEnabled = preferences.swipePages && !preferences.touchLock && !preferences.hudMode,
            key = { pages[it].id },
        ) { page ->
            val profile = pages[page]
            DashboardScreen(
                config = profile,
                readings = emptyList(),
                readingStats = emptyMap(),
                readingFlow = viewModel.readings,
                statsFlow = viewModel.readingStats,
                preferences = preferences,
                connectionState = connectionState,
                dtcCount = diagnosticOverview?.allDtcs?.size,
                activeAlerts = alerts,
                pageIndex = page,
                pageCount = pages.size,
                controlsVisible = controlsVisible,
                onConnectionAction = onConnection,
                onEdit = { onEdit(profile) },
                onEnterFocus = {
                    controlsVisible = true
                    viewModel.setFocusMode(true)
                },
                onExitFocus = {
                    controlsVisible = true
                    viewModel.setFocusMode(false)
                },
                onExitHud = { viewModel.setHudMode(false) },
                onToggleHudMirror = { viewModel.setHudMirror(!preferences.hudMirror) },
                onToggleControls = { controlsVisible = !controlsVisible },
                onToggleTouchLock = {
                    controlsVisible = true
                    viewModel.setTouchLock(!preferences.touchLock)
                },
                onResetStats = viewModel::resetReadingStats,
                simulated = connectionUi.transportType == com.nowtuneup.app.domain.model.ObdTransportType.MOCK,
            )
        }

        if (headUnitImmersive && !preferences.focusMode && !preferences.hudMode) {
            TextButton(onClick = { viewModel.setHeadUnitImmersive(false) }, modifier = Modifier.align(Alignment.TopEnd)) { Text("ออกจากเต็มจอ") }
        }
    }
}

private fun ConnectionState.shortLabel(): String = when (this) {
    ConnectionState.DISCONNECTED -> "ยังไม่เชื่อมต่อ"
    ConnectionState.DEVICE_DETECTED -> "พบอุปกรณ์"
    ConnectionState.REQUESTING_PERMISSION -> "รออนุญาต"
    ConnectionState.CONNECTING -> "กำลังเชื่อมต่อ"
    ConnectionState.INITIALIZING -> "กำลังเตรียมระบบ"
    ConnectionState.CONNECTED -> "เชื่อมต่อแล้ว"
    ConnectionState.ERROR -> "เชื่อมต่อมีปัญหา"
}

private fun vibrateAlert(context: Context, critical: Boolean) {
    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    } ?: return
    val pattern = if (critical) longArrayOf(0, 220, 100, 220) else longArrayOf(0, 180)
    vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
}
