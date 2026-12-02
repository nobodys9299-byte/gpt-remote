package com.gptremote.mitv.ui

import android.content.Context
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Input
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalLaundryService
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.gptremote.mitv.haptic.HapticStrength
import com.gptremote.mitv.model.ActiveSessionItem
import com.gptremote.mitv.model.BrandOption
import com.gptremote.mitv.model.ConnectionStatus
import com.gptremote.mitv.model.DeviceCategory
import com.gptremote.mitv.model.LaunchableApp
import com.gptremote.mitv.model.MouseButton
import com.gptremote.mitv.model.ProductCatalog
import com.gptremote.mitv.model.ProductType
import com.gptremote.mitv.model.RemoteButton
import com.gptremote.mitv.model.RemoteUiState
import com.gptremote.mitv.model.TransferHistoryItem
import com.gptremote.mitv.model.TransportMode
import com.gptremote.mitv.model.TvDevice
import com.gptremote.mitv.ui.components.AppLogoBadge
import com.gptremote.mitv.ui.components.ConnectProductSheet
import com.gptremote.mitv.ui.components.DPadControl
import com.gptremote.mitv.ui.components.KeyboardSheet
import com.gptremote.mitv.ui.components.MediaVolumeBar
import com.gptremote.mitv.ui.components.PcFileSharePanel
import com.gptremote.mitv.ui.components.PcScreenSharePanel
import com.gptremote.mitv.ui.components.PhoneSharePanel
import com.gptremote.mitv.ui.components.QrScannerDialog
import com.gptremote.mitv.ui.components.SettingsSheet
import com.gptremote.mitv.ui.components.TouchpadControl
import com.gptremote.mitv.ui.components.TvCompanionSheetDialog
import com.gptremote.mitv.ui.components.TvFileExplorerDialog
import com.gptremote.mitv.ui.components.TvSheetMode
import com.gptremote.mitv.ui.theme.AppAccentTheme
import com.gptremote.mitv.ui.theme.ConnectedGreen
import com.gptremote.mitv.ui.theme.MiOrange
import com.gptremote.mitv.ui.theme.RemoteBg
import com.gptremote.mitv.ui.theme.RemoteBorder
import com.gptremote.mitv.ui.theme.RemoteSurface
import com.gptremote.mitv.ui.theme.RemoteSurfaceElevated
import com.gptremote.mitv.ui.theme.TextPrimary
import com.gptremote.mitv.ui.theme.TextSecondary
import com.gptremote.mitv.ui.theme.WifiBlue
import com.gptremote.mitv.wifi.BulbDynamicEffect
import com.gptremote.mitv.wifi.BulbSceneConfig
import com.gptremote.mitv.wifi.BulbScheduleItem
import com.gptremote.mitv.wifi.DiscoveredDlnaTv
import com.gptremote.mitv.wifi.DiscoveredSmartBulb
import com.gptremote.mitv.wifi.HostedMediaItem
import com.gptremote.mitv.wifi.SharedPcFile
import com.gptremote.mitv.wifi.TvBrowseEntry
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

private enum class RemoteSubTab(val label: String) {
    PRIMARY("Remote"),
    TOUCHPAD("Touchpad"),
    SCREEN("Screen"),
    FILES("Files"),
    APPS("Apps")
}

@Composable
fun RemoteScreen(
    brand: BrandOption,
    uiState: RemoteUiState,
    hasBluetoothPermissions: Boolean,
    onNavigateBack: () -> Unit,
    onRequestBluetoothPermissions: () -> Unit,
    onMakeDiscoverable: () -> Unit,
    onScanBluetooth: () -> Unit,
    onConnectBluetooth: (TvDevice.BluetoothTv) -> Unit,
    onScanWifiTv: () -> Unit,
    onConnectWifiTv: (TvDevice.WifiTv) -> Unit,
    onScanWifiPc: () -> Unit,
    onConnectWifiPc: (TvDevice.WifiPc) -> Unit,
    onConnectManualIp: (host: String, category: DeviceCategory) -> Unit,
    onQrScanned: (String, Boolean) -> Unit,
    onScanBulbs: () -> Unit,
    onSelectBulb: (DiscoveredSmartBulb) -> Unit,
    onConnectManualBulb: (String) -> Unit,
    onBulbAction: (power: Boolean?, brightness: Int?, rgb: Triple<Int, Int, Int>?, tempKelvin: Int?, irAction: String?, silent: Boolean) -> Unit,
    onRunBulbScene: (BulbSceneConfig) -> Unit = {},
    onSetBulbSleepTimer: (Int) -> Unit = {},
    onAddOrUpdateBulbSchedule: (BulbScheduleItem) -> Unit = {},
    onToggleBulbSchedule: (String, Boolean) -> Unit = { _, _ -> },
    onDeleteBulbSchedule: (String) -> Unit = {},
    onMildHaptic: () -> Unit = {},
    onPickDownloadLocation: () -> Unit = {},
    onResetDownloadLocation: () -> Unit = {},
    onBrowseTvStorage: (String) -> Unit = {},
    onLoadTvInstalledApps: () -> Unit = {},
    onDownloadTvEntries: (List<TvBrowseEntry>) -> Unit = {},
    onEnableIr: () -> Unit,
    onSubmitWifiPin: (String) -> Unit,
    onDisconnect: () -> Unit,
    onStartPcMirror: () -> Unit,
    onStopPcMirror: () -> Unit,
    onTapMirroredScreen: (Float, Float) -> Unit,
    onMoveMirroredScreen: (Float, Float) -> Unit,
    onOpenFullscreenMirror: () -> Unit = {},
    onStartPhoneCast: () -> Unit,
    onStopPhoneCast: () -> Unit,
    onRefreshPcFiles: () -> Unit,
    onPickFileToSend: () -> Unit,
    onShareAppsToPc: () -> Unit,
    onDownloadPcFile: (SharedPcFile) -> Unit,
    onPausePcTransfer: () -> Unit = {},
    onResumePcTransfer: () -> Unit = {},
    onCancelPcTransfer: () -> Unit = {},
    onStartPhoneShareHost: () -> Unit,
    onStartLocalHotspot: () -> Unit,
    onStopLocalHotspot: () -> Unit,
    onOpenHotspotSettings: () -> Unit,
    onPickHostFileToShare: () -> Unit,
    onShareHostApps: () -> Unit,
    onDisconnectPhonePeer: () -> Unit = {},
    onRefreshPeerPhoneFiles: () -> Unit,
    onPickFileForPeerPhone: () -> Unit,
    onShareAppsToPeerPhone: () -> Unit,
    onDownloadFromPeerPhone: (SharedPcFile) -> Unit,
    onPausePhoneTransfer: () -> Unit = {},
    onResumePhoneTransfer: () -> Unit = {},
    onCancelPhoneTransfer: () -> Unit = {},
    onOpenHistoryFile: (TransferHistoryItem) -> Unit,
    onScanTvCompanion: () -> Unit,
    onConnectTvManual: (host: String, token: String) -> Unit,
    onSelectTvCompanion: (host: String, name: String, token: String) -> Unit,
    onDisconnectTv: () -> Unit,
    onRefreshTvFiles: () -> Unit,
    onPickFilesForTv: () -> Unit,
    onShareAppsToTv: () -> Unit,
    onDownloadTvFile: (SharedPcFile) -> Unit,
    onPauseTvTransfer: () -> Unit = {},
    onResumeTvTransfer: () -> Unit = {},
    onCancelTvTransfer: () -> Unit = {},
    onStartPhoneCastToTv: () -> Unit,
    onOpenSystemCastSettings: () -> Unit,
    onStartTvBrowserHost: () -> Unit,
    onAddBrowserDlnaFiles: () -> Unit,
    onOpenInTvBrowser: () -> Unit,
    onScanDlna: () -> Unit,
    onSelectDlnaRenderer: (DiscoveredDlnaTv) -> Unit,
    onCastMediaDlna: (HostedMediaItem) -> Unit,
    onDlnaPlaybackAction: (String) -> Unit,
    onButtonPress: (RemoteButton, Boolean) -> Unit,
    onApplianceAction: (String) -> Unit,
    onLaunchApp: (LaunchableApp) -> Unit,
    onCloseApp: (LaunchableApp) -> Unit = {},
    onSendText: (String) -> Unit,
    onMouseMove: (dx: Int, dy: Int, wheel: Int) -> Unit,
    onMouseClick: (MouseButton) -> Unit,
    onSelectHapticStrength: (HapticStrength) -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onSelectAccentTheme: (AppAccentTheme) -> Unit,
    onClearBanner: () -> Unit,
    onOpenActiveSession: (ActiveSessionItem) -> Unit = {},
    onDisconnectSession: (ActiveSessionItem) -> Unit = {},
    onSyncTuya: ((clientId: String, clientSecret: String, endpoint: String) -> Unit)? = null
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var showConnectSheet by remember { mutableStateOf(false) }
    var showKeyboardSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showPhoneQrScanner by remember { mutableStateOf(false) }
    var tvSheetMode by remember { mutableStateOf<TvSheetMode?>(null) }
    var showTvExplorer by remember { mutableStateOf(false) }
    var bulbPower by remember { mutableStateOf(true) }

    val statusError = (uiState.status as? ConnectionStatus.Error)?.message
    val bannerMessage = uiState.lastStatusBanner ?: statusError
    LaunchedEffect(bannerMessage) {
        if (!bannerMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(bannerMessage)
            onClearBanner()
        }
    }

    LaunchedEffect(uiState.status) {
        if (uiState.status is ConnectionStatus.AwaitingWifiPin) {
            showConnectSheet = true
        }
    }

    if (showTvExplorer) {
        TvFileExplorerDialog(
            uiState = uiState,
            onBrowsePath = onBrowseTvStorage,
            onLoadApps = onLoadTvInstalledApps,
            onDownloadSelected = onDownloadTvEntries,
            onPickDownloadLocation = onPickDownloadLocation,
            onDismiss = { showTvExplorer = false }
        )
    }

    tvSheetMode?.let { mode ->
        TvCompanionSheetDialog(
            uiState = uiState,
            sheetMode = mode,
            preferNonAndroidTab = brand.id == "tv_samsung" || brand.id == "tv_lg",
            onScanTvCompanion = onScanTvCompanion,
            onScanTvQr = { showPhoneQrScanner = true },
            onConnectTvManual = onConnectTvManual,
            onSelectTvCompanion = onSelectTvCompanion,
            onDisconnectTv = onDisconnectTv,
            onRefreshTvFiles = onRefreshTvFiles,
            onSendFilesToTv = onPickFilesForTv,
            onSendAppsToTv = onShareAppsToTv,
            onOpenTvExplorer = {
                onBrowseTvStorage("")
                showTvExplorer = true
            },
            onDownloadTvFile = onDownloadTvFile,
            onPauseTvTransfer = onPauseTvTransfer,
            onResumeTvTransfer = onResumeTvTransfer,
            onCancelTvTransfer = onCancelTvTransfer,
            onStartPhoneCastToTv = onStartPhoneCastToTv,
            onStopPhoneCast = onStopPhoneCast,
            onOpenSystemCastSettings = onOpenSystemCastSettings,
            onStartTvBrowserHost = onStartTvBrowserHost,
            onAddBrowserDlnaFiles = onAddBrowserDlnaFiles,
            onOpenInTvBrowser = onOpenInTvBrowser,
            onScanDlna = onScanDlna,
            onSelectDlnaRenderer = onSelectDlnaRenderer,
            onCastMediaDlna = onCastMediaDlna,
            onDlnaPlaybackAction = onDlnaPlaybackAction,
            onOpenHistoryFile = onOpenHistoryFile,
            onDismiss = { tvSheetMode = null }
        )
    }

    if (showPhoneQrScanner) {
        val stayInPhoneShare = brand.productType == ProductType.PHONE_TO_PHONE
        QrScannerDialog(
            title = if (stayInPhoneShare) "Scan Phone or TV QR Code" else "Scan Device QR Code",
            subtitle = if (stayInPhoneShare) {
                "Point camera at another Phone's Receive QR or the Android TV Companion QR"
            } else {
                "Point camera at Phone Share, PC, or Smart TV QR code"
            },
            onScanned = { payload ->
                showPhoneQrScanner = false
                onQrScanned(payload, stayInPhoneShare)
            },
            onDismiss = { showPhoneQrScanner = false }
        )
    }

    Scaffold(
        containerColor = RemoteBg,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            RemoteTopBar(
                brand = brand,
                uiState = uiState,
                onBack = onNavigateBack,
                onOpenConnect = {
                    if (brand.productType == ProductType.PHONE_TO_PHONE) {
                        showPhoneQrScanner = true
                    } else {
                        showConnectSheet = true
                    }
                },
                onOpenSettings = { showSettingsSheet = true },
                onOpenActiveSession = onOpenActiveSession,
                onDisconnectSession = onDisconnectSession,
                onPowerClick = {
                    when (brand.productType) {
                        ProductType.AC,
                        ProductType.FRIDGE,
                        ProductType.WASHING_MACHINE,
                        ProductType.CEILING_FAN -> onApplianceAction("power")
                        ProductType.SMART_BULB -> {
                            onMildHaptic()
                            bulbPower = !bulbPower
                            onBulbAction(
                                bulbPower,
                                null,
                                null,
                                null,
                                if (bulbPower) "power_on" else "power_off",
                                false
                            )
                        }
                        else -> onButtonPress(RemoteButton.POWER, true)
                    }
                }
            )

            // Dedicated Product Remote Body — ZERO false buttons
            when (brand.productType) {
                ProductType.SMART_TV -> TvRemoteBody(
                    brand = brand,
                    uiState = uiState,
                    onButtonPress = onButtonPress,
                    onMouseMove = onMouseMove,
                    onMouseClick = onMouseClick,
                    onLaunchApp = onLaunchApp,
                    onCloseApp = onCloseApp,
                    onOpenKeyboard = { showKeyboardSheet = true },
                    onOpenTvFileShare = { tvSheetMode = TvSheetMode.FILE_SHARE },
                    onOpenTvScreenCast = { tvSheetMode = TvSheetMode.SCREEN_CAST }
                )

                ProductType.PC_LAPTOP -> PcRemoteBody(
                    uiState = uiState,
                    onButtonPress = onButtonPress,
                    onMouseMove = onMouseMove,
                    onMouseClick = onMouseClick,
                    onLaunchApp = onLaunchApp,
                    onCloseApp = onCloseApp,
                    onOpenKeyboard = { showKeyboardSheet = true },
                    onStartPcMirror = onStartPcMirror,
                    onStopPcMirror = onStopPcMirror,
                    onTapMirroredScreen = onTapMirroredScreen,
                    onMoveMirroredScreen = onMoveMirroredScreen,
                    onOpenFullscreenMirror = onOpenFullscreenMirror,
                    onStartPhoneCast = onStartPhoneCast,
                    onStopPhoneCast = onStopPhoneCast,
                    onRefreshPcFiles = onRefreshPcFiles,
                    onPickFileToSend = onPickFileToSend,
                    onShareAppsToPc = onShareAppsToPc,
                    onDownloadPcFile = onDownloadPcFile,
                    onPausePcTransfer = onPausePcTransfer,
                    onResumePcTransfer = onResumePcTransfer,
                    onCancelPcTransfer = onCancelPcTransfer,
                    onOpenHistoryFile = onOpenHistoryFile,
                    onOpenConnect = { showConnectSheet = true }
                )

                ProductType.AC -> AcRemoteBody(onAction = onApplianceAction)

                ProductType.FRIDGE -> FridgeRemoteBody(onAction = onApplianceAction)

                ProductType.WASHING_MACHINE -> WashingMachineRemoteBody(onAction = onApplianceAction)

                ProductType.SET_TOP_BOX -> SetTopBoxRemoteBody(
                    brand = brand,
                    onButtonPress = onButtonPress,
                    onLaunchApp = onLaunchApp,
                    onCloseApp = onCloseApp
                )

                ProductType.SOUNDBAR -> SoundbarRemoteBody(onButtonPress = onButtonPress)

                ProductType.PROJECTOR -> ProjectorRemoteBody(
                    brand = brand,
                    uiState = uiState,
                    onButtonPress = onButtonPress,
                    onMouseMove = onMouseMove,
                    onMouseClick = onMouseClick,
                    onLaunchApp = onLaunchApp,
                    onCloseApp = onCloseApp
                )

                ProductType.CEILING_FAN -> FanRemoteBody(onAction = onApplianceAction)

                ProductType.SMART_BULB -> SmartBulbRemoteBody(
                    isPowerOn = bulbPower,
                    sleepRemainingSec = uiState.bulbSleepRemainingSec,
                    schedules = uiState.bulbSchedules,
                    onTogglePower = {
                        onMildHaptic()
                        bulbPower = !bulbPower
                        onBulbAction(
                            bulbPower,
                            null,
                            null,
                            null,
                            if (bulbPower) "power_on" else "power_off",
                            false
                        )
                    },
                    onBulbAction = { power, bright, rgb, kelvin, irAction, silent ->
                        if (power == true) bulbPower = true
                        onBulbAction(power, bright, rgb, kelvin, irAction, silent)
                    },
                    onRunBulbScene = { scene ->
                        onMildHaptic()
                        bulbPower = true
                        onRunBulbScene(scene)
                    },
                    onSetSleepTimer = { mins ->
                        onMildHaptic()
                        onSetBulbSleepTimer(mins)
                    },
                    onAddOrUpdateSchedule = onAddOrUpdateBulbSchedule,
                    onToggleSchedule = onToggleBulbSchedule,
                    onDeleteSchedule = onDeleteBulbSchedule,
                    onMildHaptic = onMildHaptic
                )

                ProductType.PHONE_TO_PHONE -> PhoneSharePanel(
                    uiState = uiState,
                    onStartHost = onStartPhoneShareHost,
                    onStartLocalHotspot = onStartLocalHotspot,
                    onStopLocalHotspot = onStopLocalHotspot,
                    onOpenHotspotSettings = onOpenHotspotSettings,
                    onAddHostFiles = onPickHostFileToShare,
                    onShareHostApps = onShareHostApps,
                    onScanPeerQr = { showPhoneQrScanner = true },
                    onDisconnectPeer = onDisconnectPhonePeer,
                    onRefreshPeerFiles = onRefreshPeerPhoneFiles,
                    onSendFilesToPeer = onPickFileForPeerPhone,
                    onSendAppsToPeer = onShareAppsToPeerPhone,
                    onDownloadFromPeer = onDownloadFromPeerPhone,
                    onSendFilesToTv = onPickFilesForTv,
                    onSendAppsToTv = onShareAppsToTv,
                    onOpenTvExplorer = {
                        onBrowseTvStorage("")
                        showTvExplorer = true
                    },
                    onDisconnectTv = onDisconnectTv,
                    onPickDownloadLocation = onPickDownloadLocation,
                    onMildHaptic = onMildHaptic,
                    onOpenHistoryFile = onOpenHistoryFile,
                    onPauseTransfer = onPausePhoneTransfer,
                    onResumeTransfer = onResumePhoneTransfer,
                    onCancelTransfer = onCancelPhoneTransfer
                )
            }
        }
    }

    if (showConnectSheet) {
        ConnectProductSheet(
            brand = brand,
            uiState = uiState,
            hasBluetoothPermissions = hasBluetoothPermissions,
            onRequestBluetoothPermissions = onRequestBluetoothPermissions,
            onMakeDiscoverable = onMakeDiscoverable,
            onScanBluetooth = onScanBluetooth,
            onConnectBluetooth = onConnectBluetooth,
            onScanWifiTv = onScanWifiTv,
            onConnectWifiTv = onConnectWifiTv,
            onScanWifiPc = onScanWifiPc,
            onConnectWifiPc = onConnectWifiPc,
            onConnectManualIp = onConnectManualIp,
            onQrScanned = { rawQr -> onQrScanned(rawQr, false) },
            onScanBulbs = onScanBulbs,
            onSelectBulb = onSelectBulb,
            onConnectManualBulb = onConnectManualBulb,
            onEnableIr = onEnableIr,
            onSubmitWifiPin = onSubmitWifiPin,
            onDisconnect = onDisconnect,
            onDismiss = { showConnectSheet = false }
        )
    }

    if (showKeyboardSheet) {
        KeyboardSheet(
            onSendText = onSendText,
            onButtonPress = { btn -> onButtonPress(btn, false) },
            onDismiss = { showKeyboardSheet = false }
        )
    }

    if (showSettingsSheet) {
        SettingsSheet(
            hapticStrength = uiState.hapticStrength,
            soundEnabled = uiState.soundEnabled,
            accentTheme = uiState.accentTheme,
            onSelectHapticStrength = onSelectHapticStrength,
            onToggleSound = onToggleSound,
            onSelectAccentTheme = onSelectAccentTheme,
            onScanQrCode = { showPhoneQrScanner = true },
            phoneQrPayload = uiState.phoneHostQrUrl,
            onRequestHostQr = onStartPhoneShareHost,
            tuyaStatus = uiState.tuyaStatus,
            tuyaIsSyncing = uiState.tuyaIsSyncing,
            tuyaClientId = uiState.tuyaClientId,
            tuyaClientSecret = uiState.tuyaClientSecret,
            tuyaEndpoint = uiState.tuyaEndpoint,
            tuyaSyncedCount = uiState.tuyaSyncedCount,
            onSyncTuya = onSyncTuya,
            downloadLocationLabel = uiState.downloadLocationLabel,
            onPickDownloadLocation = onPickDownloadLocation,
            onResetDownloadLocation = onResetDownloadLocation,
            onDismiss = { showSettingsSheet = false }
        )
    }
}

@Composable
private fun RemoteTopBar(
    brand: BrandOption,
    uiState: RemoteUiState,
    onBack: () -> Unit,
    onOpenConnect: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenActiveSession: (ActiveSessionItem) -> Unit,
    onDisconnectSession: (ActiveSessionItem) -> Unit,
    onPowerClick: () -> Unit
) {
    val accent = MiOrange
    val sessions = uiState.activeSessions
    var showSessionMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilledTonalIconButton(
            onClick = onBack,
            modifier = Modifier.size(44.dp),
            shape = CircleShape,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = RemoteSurfaceElevated,
                contentColor = TextPrimary
            )
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
        }

        val matchingConnected = uiState.isConnectedForBrand(brand)
        val (pillTitle, dotColor, icon) = when {
            brand.productType == ProductType.PHONE_TO_PHONE -> {
                when {
                    uiState.peerPhoneName != null -> Triple("Phone: ${uiState.peerPhoneName}", ConnectedGreen, Icons.Rounded.QrCodeScanner)
                    uiState.connectedTvCompanion != null -> Triple("TV: ${uiState.connectedTvCompanion.name}", ConnectedGreen, Icons.Rounded.QrCodeScanner)
                    else -> Triple("Scan Phone / TV QR", WifiBlue, Icons.Rounded.QrCodeScanner)
                }
            }
            brand.productType == ProductType.SMART_BULB -> {
                uiState.connectedBulb?.let {
                    Triple(it.name, ConnectedGreen, Icons.Rounded.Lightbulb)
                } ?: if (uiState.irActive && uiState.hasIrEmitter) {
                    Triple("${brand.name} • IR Ready", ConnectedGreen, Icons.Rounded.SettingsRemote)
                } else {
                    Triple("Connect ${brand.name}", TextSecondary, Icons.Rounded.Lightbulb)
                }
            }
            matchingConnected && uiState.status is ConnectionStatus.Connected -> {
                val st = uiState.status
                val ic = if (st.device.transport == TransportMode.BLUETOOTH_HID) {
                    Icons.Rounded.Bluetooth
                } else {
                    Icons.Rounded.Wifi
                }
                Triple(st.device.name, ConnectedGreen, ic)
            }
            uiState.status is ConnectionStatus.Connecting -> {
                val ic = if (uiState.status.transport == TransportMode.BLUETOOTH_HID) {
                    Icons.Rounded.Bluetooth
                } else {
                    Icons.Rounded.Wifi
                }
                Triple("Connecting...", accent, ic)
            }
            uiState.status is ConnectionStatus.AwaitingWifiPin -> {
                Triple("Enter PIN", WifiBlue, Icons.Rounded.Wifi)
            }
            uiState.irActive && uiState.hasIrEmitter -> {
                Triple("${brand.name} • IR Ready", ConnectedGreen, Icons.Rounded.SettingsRemote)
            }
            else -> {
                val ic = if (brand.productType == ProductType.PC_LAPTOP) Icons.Rounded.Wifi else Icons.Rounded.Bluetooth
                Triple("Connect ${brand.name}", TextSecondary, ic)
            }
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(RemoteSurfaceElevated)
                    .border(1.dp, RemoteBorder, RoundedCornerShape(22.dp))
                    .clickable(onClick = onOpenConnect)
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(icon, contentDescription = null, tint = dotColor, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = pillTitle,
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (sessions.size > 1) {
                Box {
                    Row(
                        modifier = Modifier
                            .height(44.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(ConnectedGreen.copy(alpha = 0.16f))
                            .border(1.dp, ConnectedGreen.copy(alpha = 0.65f), RoundedCornerShape(22.dp))
                            .clickable { showSessionMenu = true }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "${sessions.size}",
                            color = ConnectedGreen,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Switch connected device",
                            tint = ConnectedGreen,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = showSessionMenu,
                        onDismissRequest = { showSessionMenu = false },
                        containerColor = RemoteSurfaceElevated
                    ) {
                        sessions.forEach { session ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(ConnectedGreen)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = session.title,
                                                color = TextPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = session.subtitle,
                                                color = TextSecondary,
                                                fontSize = 11.sp,
                                                maxLines = 1
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                showSessionMenu = false
                                                onDisconnectSession(session)
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Disconnect ${session.title}",
                                                tint = Color(0xFFF87171),
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    showSessionMenu = false
                                    onOpenActiveSession(session)
                                }
                            )
                        }
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (brand.productType != ProductType.PHONE_TO_PHONE) {
                FilledTonalIconButton(
                    onClick = onPowerClick,
                    modifier = Modifier.size(44.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color(0xFF341A1D),
                        contentColor = Color(0xFFF87171)
                    )
                ) {
                    Icon(Icons.Rounded.PowerSettingsNew, contentDescription = "Power")
                }
            }
            FilledTonalIconButton(
                onClick = onOpenSettings,
                modifier = Modifier.size(44.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = RemoteSurfaceElevated,
                    contentColor = TextPrimary
                )
            ) {
                Icon(Icons.Rounded.Menu, contentDescription = "Menu")
            }
        }
    }
}

@Composable
private fun TvRemoteBody(
    brand: BrandOption,
    uiState: RemoteUiState,
    onButtonPress: (RemoteButton, Boolean) -> Unit,
    onMouseMove: (Int, Int, Int) -> Unit,
    onMouseClick: (MouseButton) -> Unit,
    onLaunchApp: (LaunchableApp) -> Unit,
    onCloseApp: (LaunchableApp) -> Unit = {},
    onOpenKeyboard: () -> Unit,
    onOpenTvFileShare: () -> Unit,
    onOpenTvScreenCast: () -> Unit
) {
    val tabs = remember(brand) {
        buildList {
            add(RemoteSubTab.PRIMARY)
            add(RemoteSubTab.TOUCHPAD)
            if (brand.supportsAppLaunch) add(RemoteSubTab.APPS)
        }
    }
    var selectedTab by remember(brand) { mutableStateOf(RemoteSubTab.PRIMARY) }

    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        tabs.forEachIndexed { index, tab ->
            val icon = when (tab) {
                RemoteSubTab.PRIMARY -> Icons.Rounded.Gamepad
                RemoteSubTab.TOUCHPAD -> Icons.Rounded.TouchApp
                RemoteSubTab.SCREEN -> Icons.Rounded.Cast
                RemoteSubTab.FILES -> Icons.Rounded.Folder
                RemoteSubTab.APPS -> Icons.Rounded.Apps
            }
            SegmentedButton(
                selected = selectedTab == tab,
                onClick = { selectedTab = tab },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                icon = { Icon(icon, contentDescription = null) },
                label = { Text(tab.label, fontSize = 12.sp) }
            )
        }
    }

    when (selectedTab) {
        RemoteSubTab.PRIMARY -> {
            DPadControl(
                onButtonPress = { btn -> onButtonPress(btn, btn == RemoteButton.DPAD_CENTER) }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                NavCircleButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") {
                    onButtonPress(RemoteButton.BACK, false)
                }
                NavCircleButton(Icons.Rounded.Home, "Home", highlight = true) {
                    onButtonPress(RemoteButton.HOME, true)
                }
                NavCircleButton(Icons.Rounded.Menu, "Menu") {
                    onButtonPress(RemoteButton.MENU, false)
                }
                NavCircleButton(Icons.Rounded.Keyboard, "Keyboard") {
                    onOpenKeyboard()
                }
            }
            MediaVolumeBar(
                onButtonPress = { btn -> onButtonPress(btn, btn == RemoteButton.MUTE) },
                showChannelRocker = true,
                showMediaRow = true
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickShortcutButton(Icons.Rounded.Search, "Search", Modifier.weight(1f)) {
                    onButtonPress(RemoteButton.SEARCH, false)
                }
                QuickShortcutButton(Icons.AutoMirrored.Rounded.Input, "Input", Modifier.weight(1f)) {
                    onButtonPress(RemoteButton.TV_INPUT, false)
                }
                QuickShortcutButton(Icons.Rounded.Settings, "Settings", Modifier.weight(1f)) {
                    onButtonPress(RemoteButton.SETTINGS, false)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickShortcutButton(
                    icon = Icons.Rounded.Folder,
                    label = if (uiState.connectedTvCompanion != null) "TV Share (Live)" else "File Share TV",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenTvFileShare
                )
                QuickShortcutButton(
                    icon = Icons.Rounded.Cast,
                    label = if (uiState.isCastingToTv) "Casting TV" else "Screen Cast TV",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenTvScreenCast
                )
            }
        }

        RemoteSubTab.TOUCHPAD -> {
            TouchpadControl(
                transportMode = (uiState.status as? ConnectionStatus.Connected)?.device?.transport
                    ?: uiState.activeTransport,
                onMouseMove = onMouseMove,
                onMouseClick = onMouseClick,
                onButtonFallback = { btn -> onButtonPress(btn, false) },
                showClickButtons = false
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                NavCircleButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") {
                    onButtonPress(RemoteButton.BACK, false)
                }
                NavCircleButton(Icons.Rounded.Home, "Home", highlight = true) {
                    onButtonPress(RemoteButton.HOME, true)
                }
                NavCircleButton(Icons.Rounded.Keyboard, "Keyboard") {
                    onOpenKeyboard()
                }
            }
            if (brand.supportsAppLaunch) {
                QuickAppStrip(apps = ProductCatalog.tvApps.take(4), onLaunch = onLaunchApp)
            }
        }

        RemoteSubTab.APPS -> {
            AppLauncherGrid(
                apps = ProductCatalog.tvApps,
                storageKey = "tv_apps_order",
                onLaunch = onLaunchApp,
                onClose = onCloseApp
            )
        }

        RemoteSubTab.SCREEN, RemoteSubTab.FILES -> Unit
    }
}

@Composable
private fun QuickAppStrip(
    apps: List<LaunchableApp>,
    onLaunch: (LaunchableApp) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        apps.forEach { app ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(RemoteSurfaceElevated)
                    .border(1.dp, RemoteBorder, RoundedCornerShape(14.dp))
                    .clickable { onLaunch(app) }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AppLogoBadge(app = app, modifier = Modifier.size(34.dp))
                Text(
                    text = app.name,
                    color = TextSecondary,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PcRemoteBody(
    uiState: RemoteUiState,
    onButtonPress: (RemoteButton, Boolean) -> Unit,
    onMouseMove: (Int, Int, Int) -> Unit,
    onMouseClick: (MouseButton) -> Unit,
    onLaunchApp: (LaunchableApp) -> Unit,
    onCloseApp: (LaunchableApp) -> Unit = {},
    onOpenKeyboard: () -> Unit,
    onStartPcMirror: () -> Unit,
    onStopPcMirror: () -> Unit,
    onTapMirroredScreen: (Float, Float) -> Unit,
    onMoveMirroredScreen: (Float, Float) -> Unit,
    onOpenFullscreenMirror: () -> Unit,
    onStartPhoneCast: () -> Unit,
    onStopPhoneCast: () -> Unit,
    onRefreshPcFiles: () -> Unit,
    onPickFileToSend: () -> Unit,
    onShareAppsToPc: () -> Unit,
    onDownloadPcFile: (SharedPcFile) -> Unit,
    onPausePcTransfer: () -> Unit,
    onResumePcTransfer: () -> Unit,
    onCancelPcTransfer: () -> Unit,
    onOpenHistoryFile: (TransferHistoryItem) -> Unit,
    onOpenConnect: () -> Unit
) {
    // PC tab order: Touchpad | Apps | Screen | Files
    var selectedTab by remember { mutableStateOf(RemoteSubTab.TOUCHPAD) }
    val pcTabs = listOf(
        RemoteSubTab.TOUCHPAD,
        RemoteSubTab.APPS,
        RemoteSubTab.SCREEN,
        RemoteSubTab.FILES
    )

    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        pcTabs.forEachIndexed { index, tab ->
            SegmentedButton(
                selected = selectedTab == tab,
                onClick = { selectedTab = tab },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = pcTabs.size),
                label = { Text(tab.label, fontSize = 12.sp, maxLines = 1) }
            )
        }
    }

    when (selectedTab) {
        RemoteSubTab.TOUCHPAD -> {
            val activeTransport = (uiState.status as? ConnectionStatus.Connected)?.device?.transport
                ?: TransportMode.WIFI_PC
            TouchpadControl(
                transportMode = activeTransport,
                onMouseMove = onMouseMove,
                onMouseClick = onMouseClick,
                onButtonFallback = { btn -> onButtonPress(btn, false) },
                showClickButtons = true
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = { onButtonPress(RemoteButton.ESCAPE, false) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Esc", fontSize = 12.sp, maxLines = 1) }
                FilledTonalButton(
                    onClick = { onButtonPress(RemoteButton.PC_WIN_KEY, true) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Start", fontSize = 12.sp, maxLines = 1) }
                FilledTonalButton(
                    onClick = { onButtonPress(RemoteButton.PC_ALT_TAB, false) },
                    modifier = Modifier.weight(1.1f),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Alt+Tab", fontSize = 12.sp, maxLines = 1) }
                FilledTonalButton(
                    onClick = onOpenKeyboard,
                    modifier = Modifier.weight(0.9f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Keyboard, contentDescription = "Keyboard", modifier = Modifier.size(18.dp))
                }
            }
            QuickAppStrip(apps = ProductCatalog.pcApps.take(4), onLaunch = onLaunchApp)
        }

        RemoteSubTab.SCREEN -> {
            PcScreenSharePanel(
                uiState = uiState,
                onStartPcMirror = onStartPcMirror,
                onStopPcMirror = onStopPcMirror,
                onTapMirroredScreen = onTapMirroredScreen,
                onMoveMirroredScreen = onMoveMirroredScreen,
                onOpenFullscreenMirror = onOpenFullscreenMirror,
                onStartPhoneCast = onStartPhoneCast,
                onStopPhoneCast = onStopPhoneCast,
                onOpenConnect = onOpenConnect
            )
        }

        RemoteSubTab.FILES -> {
            PcFileSharePanel(
                uiState = uiState,
                onRefreshFiles = onRefreshPcFiles,
                onPickFilesToSend = onPickFileToSend,
                onShareAppsToPc = onShareAppsToPc,
                onDownloadFile = onDownloadPcFile,
                onOpenHistoryFile = onOpenHistoryFile,
                onPauseTransfer = onPausePcTransfer,
                onResumeTransfer = onResumePcTransfer,
                onCancelTransfer = onCancelPcTransfer,
                onOpenConnect = onOpenConnect
            )
        }

        RemoteSubTab.APPS -> {
            AppLauncherGrid(
                apps = ProductCatalog.pcApps,
                storageKey = "pc_apps_order",
                onLaunch = onLaunchApp,
                onClose = onCloseApp
            )

            // Shortcut keys & Volume/Media merged into Apps cleanly in 2 balanced rows
            listOf(
                listOf(RemoteButton.PC_COPY to "Copy", RemoteButton.PC_PASTE to "Paste"),
                listOf(RemoteButton.PC_SHOW_DESKTOP to "Desktop", RemoteButton.TAB to "Tab")
            ).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    row.forEach { (btn, label) ->
                        FilledTonalButton(
                            onClick = { onButtonPress(btn, false) },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(label, fontSize = 13.sp, maxLines = 1)
                        }
                    }
                }
            }

            MediaVolumeBar(
                onButtonPress = { btn -> onButtonPress(btn, btn == RemoteButton.MUTE) },
                showChannelRocker = false,
                showMediaRow = true
            )

            Button(
                onClick = onOpenKeyboard,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MiOrange),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.Keyboard, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Open Full PC Keyboard", fontWeight = FontWeight.SemiBold)
            }
        }

        RemoteSubTab.PRIMARY -> Unit
    }
}

@Composable
private fun AcRemoteBody(onAction: (String) -> Unit) {
    var temp by remember { mutableIntStateOf(24) }
    var modeIdx by remember { mutableIntStateOf(0) }
    var fanIdx by remember { mutableIntStateOf(0) }
    var swingOn by remember { mutableStateOf(true) }
    var turboOn by remember { mutableStateOf(false) }
    var sleepOn by remember { mutableStateOf(false) }
    var timerHours by remember { mutableIntStateOf(0) }

    val modes = listOf("Cool", "Dry", "Fan", "Auto", "Heat")
    val fanSpeeds = listOf("Auto", "Low", "Medium", "High")
    val accent = MiOrange

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF1A2436), RemoteSurfaceElevated)
                )
            )
            .border(1.5.dp, WifiBlue.copy(alpha = 0.45f), RoundedCornerShape(24.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(Icons.Rounded.AcUnit, contentDescription = null, tint = WifiBlue, modifier = Modifier.size(30.dp))
        Text(
            text = "${temp}°C",
            color = TextPrimary,
            fontSize = 52.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "${modes[modeIdx]}  •  Fan: ${fanSpeeds[fanIdx]}",
            color = TextSecondary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusBadgePill("Swing: ${if (swingOn) "ON" else "OFF"}", swingOn, WifiBlue)
            StatusBadgePill("Turbo", turboOn, accent)
            StatusBadgePill("Sleep", sleepOn, Color(0xFFA78BFA))
            StatusBadgePill(if (timerHours == 0) "Timer Off" else "${timerHours}h", timerHours > 0, ConnectedGreen)
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FilledTonalButton(
            onClick = {
                if (temp > 16) temp--
                onAction("temp_down")
            },
            modifier = Modifier
                .weight(1f)
                .height(64.dp),
            shape = RoundedCornerShape(18.dp)
        ) {
            Icon(Icons.Rounded.Remove, contentDescription = "Decrease Temp")
            Spacer(modifier = Modifier.width(6.dp))
            Text("Temp -", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
        Button(
            onClick = {
                if (temp < 30) temp++
                onAction("temp_up")
            },
            modifier = Modifier
                .weight(1f)
                .height(64.dp),
            colors = ButtonDefaults.buttonColors(containerColor = accent),
            shape = RoundedCornerShape(18.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Increase Temp")
            Spacer(modifier = Modifier.width(6.dp))
            Text("Temp +", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }

    ApplianceToggleGrid(
        items = listOf(
            ToggleActionItem("Mode (${modes[modeIdx]})", false) {
                modeIdx = (modeIdx + 1) % modes.size
                onAction("mode")
            },
            ToggleActionItem("Fan (${fanSpeeds[fanIdx]})", false) {
                fanIdx = (fanIdx + 1) % fanSpeeds.size
                onAction("fan")
            },
            ToggleActionItem("Swing ${if (swingOn) "ON" else "OFF"}", swingOn) {
                swingOn = !swingOn
                onAction("swing")
            },
            ToggleActionItem("Turbo ${if (turboOn) "ON" else "OFF"}", turboOn) {
                turboOn = !turboOn
                onAction("turbo")
            },
            ToggleActionItem("Sleep ${if (sleepOn) "ON" else "OFF"}", sleepOn) {
                sleepOn = !sleepOn
                onAction("sleep")
            },
            ToggleActionItem(if (timerHours == 0) "Timer Off" else "Timer ${timerHours}h", timerHours > 0) {
                timerHours = when (timerHours) {
                    0 -> 1
                    1 -> 2
                    2 -> 4
                    4 -> 8
                    else -> 0
                }
                onAction("timer")
            }
        )
    )
}

@Composable
private fun FridgeRemoteBody(onAction: (String) -> Unit) {
    var fridgeTemp by remember { mutableIntStateOf(4) }
    var freezerTemp by remember { mutableIntStateOf(-18) }
    var superCool by remember { mutableStateOf(false) }
    var powerFreeze by remember { mutableStateOf(false) }
    var ecoMode by remember { mutableStateOf(false) }
    var iceMaker by remember { mutableStateOf(true) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(22.dp))
                .background(RemoteSurfaceElevated)
                .border(1.5.dp, ConnectedGreen.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Rounded.Kitchen, contentDescription = null, tint = ConnectedGreen)
            Text("Fridge Zone", color = TextSecondary, fontSize = 12.sp)
            Text("${fridgeTemp}°C", color = TextPrimary, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalIconButton(onClick = {
                    if (fridgeTemp > 1) fridgeTemp--
                    onAction("fridge_down")
                }) { Icon(Icons.Rounded.Remove, contentDescription = "Cooler") }
                FilledTonalIconButton(onClick = {
                    if (fridgeTemp < 8) fridgeTemp++
                    onAction("fridge_up")
                }) { Icon(Icons.Rounded.Add, contentDescription = "Warmer") }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(22.dp))
                .background(RemoteSurfaceElevated)
                .border(1.5.dp, WifiBlue.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Rounded.AcUnit, contentDescription = null, tint = WifiBlue)
            Text("Freezer", color = TextSecondary, fontSize = 12.sp)
            Text("${freezerTemp}°C", color = TextPrimary, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalIconButton(onClick = {
                    if (freezerTemp > -24) freezerTemp--
                    onAction("freezer_down")
                }) { Icon(Icons.Rounded.Remove, contentDescription = "Colder") }
                FilledTonalIconButton(onClick = {
                    if (freezerTemp < -14) freezerTemp++
                    onAction("freezer_up")
                }) { Icon(Icons.Rounded.Add, contentDescription = "Warmer") }
            }
        }
    }

    ApplianceToggleGrid(
        items = listOf(
            ToggleActionItem("Super Cool", superCool) {
                superCool = !superCool
                onAction("super_cool")
            },
            ToggleActionItem("Power Freeze", powerFreeze) {
                powerFreeze = !powerFreeze
                onAction("turbo")
            },
            ToggleActionItem("Eco Mode", ecoMode) {
                ecoMode = !ecoMode
                onAction("eco")
            },
            ToggleActionItem("Ice Maker ${if (iceMaker) "ON" else "OFF"}", iceMaker) {
                iceMaker = !iceMaker
                onAction("ice_maker")
            }
        )
    )
}

@Composable
private fun WashingMachineRemoteBody(onAction: (String) -> Unit) {
    var cycleIdx by remember { mutableIntStateOf(0) }
    var spinIdx by remember { mutableIntStateOf(1) }
    var waterTempIdx by remember { mutableIntStateOf(1) }
    var delayHours by remember { mutableIntStateOf(0) }
    var isRunning by remember { mutableStateOf(false) }

    val cycles = listOf("Cotton", "Quick 15'", "Delicates", "Heavy Duty", "Rinse + Spin")
    val spins = listOf("600 RPM", "1000 RPM", "1200 RPM", "1400 RPM")
    val waterTemps = listOf("Cold", "30°C", "40°C", "60°C")
    val washerPurple = Color(0xFFA78BFA)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF231D36), RemoteSurfaceElevated)
                )
            )
            .border(1.5.dp, washerPurple.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(Icons.Rounded.LocalLaundryService, contentDescription = null, tint = washerPurple, modifier = Modifier.size(32.dp))
        Text(cycles[cycleIdx], color = TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text("Spin: ${spins[spinIdx]}  •  Temp: ${waterTemps[waterTempIdx]}", color = TextSecondary, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusBadgePill(if (isRunning) "Washing Active" else "Ready", isRunning, ConnectedGreen)
            StatusBadgePill(if (delayHours == 0) "No Delay" else "Delay ${delayHours}h", delayHours > 0, washerPurple)
        }
    }

    Button(
        onClick = {
            isRunning = !isRunning
            onAction("start_pause")
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp),
        colors = ButtonDefaults.buttonColors(containerColor = if (isRunning) Color(0xFF334155) else MiOrange),
        shape = RoundedCornerShape(18.dp)
    ) {
        Icon(
            imageVector = if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = null
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(if (isRunning) "Pause Wash" else "Start Wash", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }

    ApplianceToggleGrid(
        items = listOf(
            ToggleActionItem("Cycle (${cycles[cycleIdx]})", false) {
                cycleIdx = (cycleIdx + 1) % cycles.size
                onAction("cycle")
            },
            ToggleActionItem("Spin (${spins[spinIdx]})", false) {
                spinIdx = (spinIdx + 1) % spins.size
                onAction("spin")
            },
            ToggleActionItem("Water (${waterTemps[waterTempIdx]})", false) {
                waterTempIdx = (waterTempIdx + 1) % waterTemps.size
                onAction("temp_cycle")
            },
            ToggleActionItem(if (delayHours == 0) "Delay End Off" else "Delay ${delayHours}h", delayHours > 0) {
                delayHours = (delayHours + 2) % 8
                onAction("timer")
            }
        )
    )
}

@Composable
private fun SetTopBoxRemoteBody(
    brand: BrandOption,
    onButtonPress: (RemoteButton, Boolean) -> Unit,
    onLaunchApp: (LaunchableApp) -> Unit,
    onCloseApp: (LaunchableApp) -> Unit = {}
) {
    var selectedTab by remember(brand) { mutableStateOf(RemoteSubTab.PRIMARY) }
    if (brand.supportsAppLaunch) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = selectedTab == RemoteSubTab.PRIMARY,
                onClick = { selectedTab = RemoteSubTab.PRIMARY },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
                icon = { Icon(Icons.Rounded.Gamepad, contentDescription = null) },
                label = { Text("Remote") }
            )
            SegmentedButton(
                selected = selectedTab == RemoteSubTab.APPS,
                onClick = { selectedTab = RemoteSubTab.APPS },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                icon = { Icon(Icons.Rounded.Apps, contentDescription = null) },
                label = { Text("Apps") }
            )
        }
    }

    if (selectedTab == RemoteSubTab.APPS && brand.supportsAppLaunch) {
        AppLauncherGrid(apps = ProductCatalog.tvApps, storageKey = "tv_apps_order", onLaunch = onLaunchApp, onClose = onCloseApp)
    } else {
        DPadControl(onButtonPress = { btn -> onButtonPress(btn, btn == RemoteButton.DPAD_CENTER) })
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            NavCircleButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") {
                onButtonPress(RemoteButton.BACK, false)
            }
            NavCircleButton(Icons.Rounded.Home, "Home", highlight = true) {
                onButtonPress(RemoteButton.HOME, true)
            }
            NavCircleButton(Icons.Rounded.Menu, "Guide") {
                onButtonPress(RemoteButton.GUIDE, false)
            }
            NavCircleButton(Icons.Rounded.Info, "Info") {
                onButtonPress(RemoteButton.INFO, false)
            }
        }
        MediaVolumeBar(
            onButtonPress = { btn -> onButtonPress(btn, btn == RemoteButton.MUTE) },
            showChannelRocker = true,
            showMediaRow = false
        )
        NumberPadGrid(onButtonPress = { btn -> onButtonPress(btn, false) })
    }
}

@Composable
private fun SoundbarRemoteBody(onButtonPress: (RemoteButton, Boolean) -> Unit) {
    val inputs = listOf("HDMI ARC", "Bluetooth", "Optical", "AUX")
    val eqModes = listOf("Music", "Movie", "Night", "Voice")
    var inputIdx by remember { mutableIntStateOf(0) }
    var eqIdx by remember { mutableIntStateOf(0) }
    var bassLevel by remember { mutableIntStateOf(0) }
    val audioPink = Color(0xFFF472B6)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF2B1A2B), RemoteSurfaceElevated)
                )
            )
            .border(1.5.dp, audioPink.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(Icons.Rounded.Speaker, contentDescription = null, tint = audioPink, modifier = Modifier.size(30.dp))
        Text(
            text = inputs[inputIdx],
            color = TextPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusBadgePill("EQ: ${eqModes[eqIdx]}", true, audioPink)
            StatusBadgePill("Bass ${if (bassLevel >= 0) "+$bassLevel" else "$bassLevel"}", true, WifiBlue)
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        inputs.forEachIndexed { idx, label ->
            FilterChip(
                selected = inputIdx == idx,
                onClick = {
                    inputIdx = idx
                    onButtonPress(RemoteButton.TV_INPUT, false)
                },
                label = { Text(label, fontSize = 11.sp, maxLines = 1) },
                modifier = Modifier.weight(1f)
            )
        }
    }

    MediaVolumeBar(
        onButtonPress = { btn -> onButtonPress(btn, btn == RemoteButton.MUTE) },
        showChannelRocker = false,
        showMediaRow = true
    )

    ApplianceToggleGrid(
        items = listOf(
            ToggleActionItem("Bass -", false) {
                if (bassLevel > -6) bassLevel--
                onButtonPress(RemoteButton.BASS_DOWN, false)
            },
            ToggleActionItem("Bass +", false) {
                if (bassLevel < 6) bassLevel++
                onButtonPress(RemoteButton.BASS_UP, false)
            },
            ToggleActionItem("EQ: ${eqModes[eqIdx]}", true) {
                eqIdx = (eqIdx + 1) % eqModes.size
                onButtonPress(RemoteButton.EQ_MODE, false)
            },
            ToggleActionItem("Source Next", false) {
                inputIdx = (inputIdx + 1) % inputs.size
                onButtonPress(RemoteButton.TV_INPUT, false)
            }
        )
    )
}

@Composable
private fun ProjectorRemoteBody(
    brand: BrandOption,
    uiState: RemoteUiState,
    onButtonPress: (RemoteButton, Boolean) -> Unit,
    onMouseMove: (Int, Int, Int) -> Unit,
    onMouseClick: (MouseButton) -> Unit,
    onLaunchApp: (LaunchableApp) -> Unit,
    onCloseApp: (LaunchableApp) -> Unit = {}
) {
    val tabs = remember(brand) {
        buildList {
            add(RemoteSubTab.PRIMARY)
            add(RemoteSubTab.TOUCHPAD)
            if (brand.supportsAppLaunch) add(RemoteSubTab.APPS)
        }
    }
    var selectedTab by remember(brand) { mutableStateOf(RemoteSubTab.PRIMARY) }

    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        tabs.forEachIndexed { idx, tab ->
            val icon = when (tab) {
                RemoteSubTab.PRIMARY -> Icons.Rounded.Gamepad
                RemoteSubTab.TOUCHPAD -> Icons.Rounded.TouchApp
                RemoteSubTab.SCREEN, RemoteSubTab.FILES, RemoteSubTab.APPS -> Icons.Rounded.Apps
            }
            SegmentedButton(
                selected = selectedTab == tab,
                onClick = { selectedTab = tab },
                shape = SegmentedButtonDefaults.itemShape(idx, tabs.size),
                icon = { Icon(icon, contentDescription = null) },
                label = { Text(tab.label, fontSize = 12.sp) }
            )
        }
    }

    when (selectedTab) {
        RemoteSubTab.PRIMARY -> {
            DPadControl(onButtonPress = { btn -> onButtonPress(btn, btn == RemoteButton.DPAD_CENTER) })
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                NavCircleButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") {
                    onButtonPress(RemoteButton.BACK, false)
                }
                NavCircleButton(Icons.Rounded.Home, "Home", highlight = true) {
                    onButtonPress(RemoteButton.HOME, true)
                }
                NavCircleButton(Icons.Rounded.Menu, "Menu") {
                    onButtonPress(RemoteButton.MENU, false)
                }
                NavCircleButton(Icons.AutoMirrored.Rounded.Input, "Source") {
                    onButtonPress(RemoteButton.TV_INPUT, false)
                }
            }
            MediaVolumeBar(
                onButtonPress = { btn -> onButtonPress(btn, btn == RemoteButton.MUTE) },
                showChannelRocker = false,
                showMediaRow = false
            )
            FilledTonalButton(
                onClick = { onButtonPress(RemoteButton.KEYSTONE, false) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) { Text("Keystone / Focus Settings") }
        }

        RemoteSubTab.TOUCHPAD -> {
            TouchpadControl(
                transportMode = (uiState.status as? ConnectionStatus.Connected)?.device?.transport
                    ?: uiState.activeTransport,
                onMouseMove = onMouseMove,
                onMouseClick = onMouseClick,
                onButtonFallback = { btn -> onButtonPress(btn, false) },
                showClickButtons = false
            )
            if (brand.supportsAppLaunch) {
                QuickAppStrip(apps = ProductCatalog.tvApps.take(4), onLaunch = onLaunchApp)
            }
        }

        RemoteSubTab.APPS -> {
            AppLauncherGrid(apps = ProductCatalog.tvApps, storageKey = "tv_apps_order", onLaunch = onLaunchApp, onClose = onCloseApp)
        }

        RemoteSubTab.SCREEN, RemoteSubTab.FILES -> Unit
    }
}

@Composable
private fun FanRemoteBody(onAction: (String) -> Unit) {
    var speed by remember { mutableIntStateOf(3) }
    var boost by remember { mutableStateOf(false) }
    var breeze by remember { mutableStateOf(false) }
    var ledOn by remember { mutableStateOf(true) }
    var timerHrs by remember { mutableIntStateOf(0) }
    val teal = Color(0xFF2DD4BF)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF142D2E), RemoteSurfaceElevated)
                )
            )
            .border(1.5.dp, teal.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(Icons.Rounded.Air, contentDescription = null, tint = teal, modifier = Modifier.size(30.dp))
        Text("Fan Speed", color = TextSecondary, fontSize = 13.sp)
        Text("Level $speed", color = TextPrimary, fontSize = 38.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusBadgePill("Boost", boost, MiOrange)
            StatusBadgePill("Breeze", breeze, teal)
            StatusBadgePill(if (ledOn) "LED On" else "LED Off", ledOn, Color(0xFFFDE047))
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        (1..5).forEach { lvl ->
            val selected = speed == lvl
            FilledTonalButton(
                onClick = {
                    val prev = speed
                    speed = lvl
                    onAction(if (lvl >= prev) "speed_up" else "speed_down")
                },
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = "$lvl",
                    color = if (selected) MiOrange else TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    ApplianceToggleGrid(
        items = listOf(
            ToggleActionItem("Boost", boost) {
                boost = !boost
                onAction("boost")
            },
            ToggleActionItem("Sleep / Breeze", breeze) {
                breeze = !breeze
                onAction("sleep")
            },
            ToggleActionItem(if (timerHrs == 0) "Timer Off" else "Timer ${timerHrs}h", timerHrs > 0) {
                timerHrs = (timerHrs + 2) % 10
                onAction("timer")
            },
            ToggleActionItem("LED Light", ledOn) {
                ledOn = !ledOn
                onAction("light")
            }
        )
    )
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SmartBulbRemoteBody(
    isPowerOn: Boolean,
    sleepRemainingSec: Int,
    schedules: List<BulbScheduleItem>,
    onTogglePower: () -> Unit,
    onBulbAction: (power: Boolean?, brightness: Int?, rgb: Triple<Int, Int, Int>?, tempKelvin: Int?, irAction: String?, silent: Boolean) -> Unit,
    onRunBulbScene: (BulbSceneConfig) -> Unit,
    onSetSleepTimer: (Int) -> Unit,
    onAddOrUpdateSchedule: (BulbScheduleItem) -> Unit,
    onToggleSchedule: (String, Boolean) -> Unit,
    onDeleteSchedule: (String) -> Unit,
    onMildHaptic: () -> Unit
) {
    val context = LocalContext.current
    var modeTab by remember { mutableIntStateOf(0) } // 0 = Colour, 1 = White
    var hue by remember { mutableFloatStateOf(24f) }
    var saturation by remember { mutableFloatStateOf(88f) }
    var brightness by remember { mutableFloatStateOf(100f) }
    var tempKelvin by remember { mutableFloatStateOf(3500f) }
    var activeSceneId by remember { mutableStateOf("") }

    var allScenes by remember { mutableStateOf(loadSavedBulbScenes(context)) }
    var editingScene by remember { mutableStateOf<BulbSceneConfig?>(null) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showScheduleDialog by remember { mutableStateOf(false) }

    val whiteDisplayColor = remember(tempKelvin) {
        when {
            tempKelvin < 3100f -> Color(0xFFFFC978)
            tempKelvin < 4700f -> Color(0xFFFFF3DC)
            else -> Color(0xFFBAE6FD)
        }
    }
    val currentColourRgb = remember(hue, saturation) { hsvToRgbTuple(hue, saturation, 100f) }
    val activeAccent = if (!isPowerOn) {
        TextSecondary
    } else if (modeTab == 0) {
        val (r, g, b) = currentColourRgb
        Color(r, g, b)
    } else {
        whiteDisplayColor
    }

    editingScene?.let { targetScene ->
        EditBulbSceneDialog(
            scene = targetScene,
            onMildHaptic = onMildHaptic,
            onReset = {
                val resetScene = defaultBulbScenes().firstOrNull { it.id == targetScene.id } ?: targetScene
                val updated = allScenes.map { if (it.id == targetScene.id) resetScene else it }
                allScenes = updated
                saveBulbScenes(context, updated)
                editingScene = null
                onMildHaptic()
                onRunBulbScene(resetScene)
            },
            onSave = { edited ->
                val updated = allScenes.map { if (it.id == edited.id) edited else it }
                allScenes = updated
                saveBulbScenes(context, updated)
                editingScene = null
                activeSceneId = edited.id
                onMildHaptic()
                onRunBulbScene(edited)
            },
            onDismiss = { editingScene = null }
        )
    }

    if (showSleepDialog) {
        BulbSleepTimerDialog(
            currentRemainingSec = sleepRemainingSec,
            onSelectMinutes = { mins ->
                showSleepDialog = false
                onSetSleepTimer(mins)
            },
            onDismiss = { showSleepDialog = false }
        )
    }

    if (showScheduleDialog) {
        BulbScheduleDialog(
            schedules = schedules,
            onMildHaptic = onMildHaptic,
            onAddOrUpdate = onAddOrUpdateSchedule,
            onToggle = onToggleSchedule,
            onDelete = onDeleteSchedule,
            onDismiss = { showScheduleDialog = false }
        )
    }

    // Light controls Card (No duplicate small power icon — large prominent ON/OFF button inside card)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(RemoteSurfaceElevated)
            .border(1.dp, RemoteBorder, RoundedCornerShape(22.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Light controls",
                color = TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (isPowerOn) "${brightness.roundToInt()}% • ON" else "OFF",
                color = if (isPowerOn) activeAccent else TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Large prominent ON/OFF toggle button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (isPowerOn) activeAccent.copy(alpha = 0.18f) else RemoteSurface
                )
                .border(
                    width = 1.5.dp,
                    color = if (isPowerOn) activeAccent.copy(alpha = 0.75f) else RemoteBorder,
                    shape = RoundedCornerShape(16.dp)
                )
                .clickable(onClick = onTogglePower)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.PowerSettingsNew,
                contentDescription = "Toggle Power",
                tint = if (isPowerOn) activeAccent else TextSecondary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = if (isPowerOn) "Light is ON  •  Tap to Turn Off" else "Light is OFF  •  Tap to Turn On",
                color = if (isPowerOn) TextPrimary else TextSecondary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Colour | White Mode Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(RemoteSurface)
                .border(1.dp, RemoteBorder, RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(0 to "Colour", 1 to "White").forEach { (tabIdx, title) ->
                val selected = modeTab == tabIdx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) Color(0xFF2B313F) else Color.Transparent)
                        .clickable {
                            onMildHaptic()
                            modeTab = tabIdx
                            activeSceneId = ""
                            val b = brightness.roundToInt().coerceIn(1, 100)
                            if (tabIdx == 0) {
                                val rgb = hsvToRgbTuple(hue, saturation, 100f)
                                onBulbAction(true, b, rgb, null, "bulb_amber", false)
                            } else {
                                val k = tempKelvin.roundToInt().coerceIn(2200, 6500)
                                onBulbAction(true, b, null, k, if (k >= 4500) "bulb_cool" else "bulb_warm", false)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        color = if (selected) TextPrimary else TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        if (modeTab == 0) {
            val huePureColor = remember(hue) {
                val (r, g, b) = hsvToRgbTuple(hue, 100f, 100f)
                Color(r, g, b)
            }
            val currentSatColor = remember(hue, saturation) {
                val (r, g, b) = hsvToRgbTuple(hue, saturation, 100f)
                Color(r, g, b)
            }

            // HUE Slider
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("HUE", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("${hue.roundToInt()}°", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                BoundedSpectrumSlider(
                    value = hue,
                    minVal = 0f,
                    maxVal = 360f,
                    trackColors = listOf(
                        Color(0xFFFF0000),
                        Color(0xFFFFFF00),
                        Color(0xFF00FF00),
                        Color(0xFF00FFFF),
                        Color(0xFF0000FF),
                        Color(0xFFFF00FF),
                        Color(0xFFFF0000)
                    ),
                    thumbTint = huePureColor,
                    hapticStep = 8f,
                    onMildHaptic = onMildHaptic,
                    onValueChange = { newHue ->
                        hue = newHue
                        activeSceneId = ""
                        val rgb = hsvToRgbTuple(newHue, saturation, 100f)
                        onBulbAction(true, brightness.roundToInt().coerceIn(1, 100), rgb, null, null, true)
                    },
                    onValueChangeFinished = { finalHue ->
                        hue = finalHue
                        val rgb = hsvToRgbTuple(finalHue, saturation, 100f)
                        onBulbAction(true, brightness.roundToInt().coerceIn(1, 100), rgb, null, "bulb_amber", false)
                    }
                )
            }

            // SATURATION Slider
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("SATURATION", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("${saturation.roundToInt()}%", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                BoundedSpectrumSlider(
                    value = saturation,
                    minVal = 0f,
                    maxVal = 100f,
                    trackColors = listOf(Color(0xFFFFFFFF), huePureColor),
                    thumbTint = currentSatColor,
                    hapticStep = 4f,
                    onMildHaptic = onMildHaptic,
                    onValueChange = { newSat ->
                        saturation = newSat
                        activeSceneId = ""
                        val rgb = hsvToRgbTuple(hue, newSat, 100f)
                        onBulbAction(true, brightness.roundToInt().coerceIn(1, 100), rgb, null, null, true)
                    },
                    onValueChangeFinished = { finalSat ->
                        saturation = finalSat
                        val rgb = hsvToRgbTuple(hue, finalSat, 100f)
                        onBulbAction(true, brightness.roundToInt().coerceIn(1, 100), rgb, null, "bulb_amber", false)
                    }
                )
            }

            // COLOUR BRIGHTNESS Slider (Preserves current Colour mode — never switches to white!)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("BRIGHTNESS", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("${brightness.roundToInt()}%", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                BoundedSpectrumSlider(
                    value = brightness,
                    minVal = 1f,
                    maxVal = 100f,
                    trackColors = listOf(Color(0xFF171B24), currentSatColor),
                    thumbTint = currentSatColor,
                    hapticStep = 4f,
                    onMildHaptic = onMildHaptic,
                    onValueChange = { newBright ->
                        brightness = newBright
                        val b = newBright.roundToInt().coerceIn(1, 100)
                        val rgb = hsvToRgbTuple(hue, saturation, 100f)
                        onBulbAction(true, b, rgb, null, null, true)
                    },
                    onValueChangeFinished = { finalBright ->
                        brightness = finalBright
                        val b = finalBright.roundToInt().coerceIn(1, 100)
                        val rgb = hsvToRgbTuple(hue, saturation, 100f)
                        onBulbAction(true, b, rgb, null, if (b >= 50) "bright_up" else "bright_down", false)
                    }
                )
            }

            // Quick Colour Swatches Row
            val quickSwatches = listOf(
                Triple(255, 68, 68) to "bulb_red",
                Triple(255, 145, 0) to "bulb_amber",
                Triple(255, 224, 51) to "bulb_warm",
                Triple(34, 211, 114) to "bulb_green",
                Triple(0, 212, 255) to "bulb_cool",
                Triple(59, 130, 246) to "bulb_blue",
                Triple(168, 85, 247) to "bulb_purple",
                Triple(244, 63, 94) to "bulb_red"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickSwatches.forEach { (rgb, irKey) ->
                    val (qh, qs) = rgbToHueSatTuple(rgb)
                    val swColor = Color(rgb.first, rgb.second, rgb.third)
                    val chosen = kotlin.math.abs(hue - qh) < 12f && kotlin.math.abs(saturation - qs) < 15f && activeSceneId.isEmpty()
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(CircleShape)
                            .background(swColor)
                            .border(
                                width = if (chosen) 2.5.dp else 1.dp,
                                color = if (chosen) Color.White else RemoteBorder.copy(alpha = 0.45f),
                                shape = CircleShape
                            )
                            .clickable {
                                onMildHaptic()
                                hue = qh
                                saturation = qs
                                activeSceneId = ""
                                onBulbAction(true, brightness.roundToInt().coerceIn(1, 100), rgb, null, irKey, false)
                            }
                    )
                }
            }
        } else {
            // WHITE TEMPERATURE Slider
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("TEMPERATURE", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("${tempKelvin.roundToInt()}K", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                BoundedSpectrumSlider(
                    value = tempKelvin,
                    minVal = 2200f,
                    maxVal = 6500f,
                    trackColors = listOf(
                        Color(0xFFFF9636),
                        Color(0xFFFFE5BA),
                        Color(0xFFFFFBF2),
                        Color(0xFFCDE9FF),
                        Color(0xFF93C5FD)
                    ),
                    thumbTint = whiteDisplayColor,
                    hapticStep = 150f,
                    onMildHaptic = onMildHaptic,
                    onValueChange = { newK ->
                        tempKelvin = newK
                        activeSceneId = ""
                        val k = newK.roundToInt().coerceIn(2200, 6500)
                        onBulbAction(true, brightness.roundToInt().coerceIn(1, 100), null, k, null, true)
                    },
                    onValueChangeFinished = { finalK ->
                        tempKelvin = finalK
                        val k = finalK.roundToInt().coerceIn(2200, 6500)
                        onBulbAction(true, brightness.roundToInt().coerceIn(1, 100), null, k, if (k >= 4500) "bulb_cool" else "bulb_warm", false)
                    }
                )
            }

            // WHITE BRIGHTNESS Slider
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("BRIGHTNESS", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("${brightness.roundToInt()}%", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                BoundedSpectrumSlider(
                    value = brightness,
                    minVal = 1f,
                    maxVal = 100f,
                    trackColors = listOf(Color(0xFF1A1E28), whiteDisplayColor),
                    thumbTint = whiteDisplayColor,
                    hapticStep = 4f,
                    onMildHaptic = onMildHaptic,
                    onValueChange = { newBright ->
                        brightness = newBright
                        val b = newBright.roundToInt().coerceIn(1, 100)
                        onBulbAction(true, b, null, tempKelvin.roundToInt().coerceIn(2200, 6500), null, true)
                    },
                    onValueChangeFinished = { finalBright ->
                        brightness = finalBright
                        val b = finalBright.roundToInt().coerceIn(1, 100)
                        onBulbAction(true, b, null, tempKelvin.roundToInt().coerceIn(2200, 6500), if (b >= 50) "bright_up" else "bright_down", false)
                    }
                )
            }

            // Quick White Presets
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(2700 to "Warm", 4000 to "Neutral", 5500 to "Day", 6500 to "Cool").forEach { (kelvin, label) ->
                    val chosen = kotlin.math.abs(tempKelvin - kelvin) < 400f
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (chosen) Color(0xFF2563EB).copy(alpha = 0.25f) else RemoteSurface)
                            .border(1.dp, if (chosen) Color(0xFF3B82F6) else RemoteBorder, RoundedCornerShape(12.dp))
                            .clickable {
                                onMildHaptic()
                                tempKelvin = kelvin.toFloat()
                                activeSceneId = ""
                                onBulbAction(true, brightness.roundToInt().coerceIn(1, 100), null, kelvin, if (kelvin >= 4500) "bulb_cool" else "bulb_warm", false)
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (chosen) TextPrimary else TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    // Tab-Separated SCENES section (White tab shows only White scenes; Colour tab shows only Colour scenes)
    val visibleScenes = remember(allScenes, modeTab) {
        allScenes.filter { it.isWhiteTab == (modeTab == 1) }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("SCENES", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text("Tap to apply • Hold to edit", color = TextSecondary.copy(alpha = 0.78f), fontSize = 11.sp)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        visibleScenes.chunked(3).forEach { rowScenes ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowScenes.forEach { sc ->
                    val selected = activeSceneId == sc.id
                    val primaryRgb = sc.colors.firstOrNull() ?: Triple(255, 180, 100)
                    val swatchColor = if (sc.isWhiteTab) {
                        when {
                            sc.tempKelvin < 3100 -> Color(0xFFFFB563)
                            sc.tempKelvin < 4700 -> Color(0xFFFFEDD5)
                            else -> Color(0xFFBAE6FD)
                        }
                    } else {
                        Color(primaryRgb.first, primaryRgb.second, primaryRgb.third)
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) swatchColor.copy(alpha = 0.18f) else RemoteSurfaceElevated)
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) swatchColor else RemoteBorder,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .combinedClickable(
                                onClick = {
                                    activeSceneId = sc.id
                                    brightness = sc.brightnessPct.toFloat().coerceIn(1f, 100f)
                                    if (sc.isWhiteTab) {
                                        tempKelvin = sc.tempKelvin.toFloat().coerceIn(2200f, 6500f)
                                    } else {
                                        val firstColor = sc.colors.firstOrNull()
                                        if (firstColor != null) {
                                            val (h, s) = rgbToHueSatTuple(firstColor)
                                            hue = h
                                            saturation = s
                                        }
                                    }
                                    onRunBulbScene(sc)
                                },
                                onLongClick = {
                                    onMildHaptic()
                                    editingScene = sc
                                }
                            )
                            .padding(horizontal = 10.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(
                                    if (sc.colors.size > 1 && !sc.isWhiteTab) {
                                        Brush.linearGradient(
                                            sc.colors.take(3).map { Color(it.first, it.second, it.third) }
                                        )
                                    } else {
                                        Brush.linearGradient(listOf(swatchColor, swatchColor.copy(alpha = 0.7f)))
                                    }
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = sc.label,
                                color = TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (sc.effect != BulbDynamicEffect.STATIC) {
                                    "${sc.effect.label} • ${sc.brightnessPct}%"
                                } else {
                                    "${sc.brightnessPct}%"
                                },
                                color = TextSecondary,
                                fontSize = 10.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
                repeat((3 - rowScenes.size).coerceAtLeast(0)) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }

    // Sleep timer row + Schedule row directly below it
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(RemoteSurfaceElevated)
            .border(1.dp, RemoteBorder, RoundedCornerShape(18.dp))
    ) {
        val sleepText = if (sleepRemainingSec > 0) {
            val mins = sleepRemainingSec / 60
            val secs = sleepRemainingSec % 60
            if (mins > 0) "${mins}m ${secs}s left" else "${secs}s left"
        } else {
            "Off"
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    onMildHaptic()
                    showSleepDialog = true
                }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = Color(0xFFFBBF24), modifier = Modifier.size(20.dp))
                Column {
                    Text("Sleep timer", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("Automatically turn bulb off after countdown", color = TextSecondary, fontSize = 11.sp)
                }
            }
            Text(
                text = "$sleepText  ›",
                color = if (sleepRemainingSec > 0) ConnectedGreen else TextSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(RemoteBorder.copy(alpha = 0.6f))
        )

        val enabledCount = schedules.count { it.enabled }
        val scheduleSummary = when {
            schedules.isEmpty() -> "Add timer"
            enabledCount > 0 -> "$enabledCount active"
            else -> "${schedules.size} paused"
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    onMildHaptic()
                    showScheduleDialog = true
                }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = WifiBlue, modifier = Modifier.size(20.dp))
                Column {
                    Text("Schedule", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("Daily / custom weekday ON & OFF timers", color = TextSecondary, fontSize = 11.sp)
                }
            }
            Text(
                text = "$scheduleSummary  ›",
                color = if (enabledCount > 0) WifiBlue else TextSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun BoundedSpectrumSlider(
    value: Float,
    minVal: Float,
    maxVal: Float,
    trackColors: List<Color>,
    thumbTint: Color,
    hapticStep: Float,
    onMildHaptic: () -> Unit,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (Float) -> Unit
) {
    val density = LocalDensity.current
    val currentOnChange by rememberUpdatedState(onValueChange)
    val currentOnCommit by rememberUpdatedState(onValueChangeFinished)
    val currentOnHaptic by rememberUpdatedState(onMildHaptic)
    var lastSentMs by remember { mutableLongStateOf(0L) }
    var lastHapticVal by remember { mutableFloatStateOf(value) }
    var dragCurrentVal by remember { mutableFloatStateOf(value) }
    dragCurrentVal = value

    val span = (maxVal - minVal).coerceAtLeast(1f)
    val fraction = ((value - minVal) / span).coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        val thumbSizeDp = 24.dp
        val trackHeightDp = 26.dp
        val widthPx = with(density) { maxWidth.toPx() }
        val thumbPx = with(density) { thumbSizeDp.toPx() }
        val usablePx = (widthPx - thumbPx).coerceAtLeast(1f)
        val thumbRadiusPx = thumbPx / 2f

        fun mapX(xPx: Float): Float {
            val f = ((xPx - thumbRadiusPx) / usablePx).coerceIn(0f, 1f)
            return minVal + f * span
        }

        // Gradient pill track
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeightDp)
                .clip(CircleShape)
                .background(Brush.horizontalGradient(trackColors))
                .border(1.dp, RemoteBorder.copy(alpha = 0.65f), CircleShape)
                .pointerInput(minVal, maxVal) {
                    detectTapGestures { offset ->
                        val mapped = mapX(offset.x)
                        currentOnHaptic()
                        dragCurrentVal = mapped
                        currentOnCommit(mapped)
                    }
                }
                .pointerInput(minVal, maxVal) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            val mapped = mapX(offset.x)
                            dragCurrentVal = mapped
                            lastHapticVal = mapped
                            currentOnHaptic()
                            currentOnChange(mapped)
                            lastSentMs = System.currentTimeMillis()
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val mapped = mapX(change.position.x)
                            dragCurrentVal = mapped
                            if (kotlin.math.abs(mapped - lastHapticVal) >= hapticStep) {
                                lastHapticVal = mapped
                                currentOnHaptic()
                            }
                            val now = System.currentTimeMillis()
                            if (now - lastSentMs >= 75L) {
                                lastSentMs = now
                                currentOnChange(mapped)
                            }
                        },
                        onDragEnd = {
                            currentOnCommit(dragCurrentVal)
                        },
                        onDragCancel = {
                            currentOnCommit(dragCurrentVal)
                        }
                    )
                }
        )

        // Bounded circular thumb constrained cleanly inside track ends
        val thumbOffsetPx = (fraction * usablePx).roundToInt()
        Box(
            modifier = Modifier
                .offset { IntOffset(thumbOffsetPx, 0) }
                .size(thumbSizeDp)
                .clip(CircleShape)
                .background(Color.White)
                .border(2.5.dp, Color(0xFF141821), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(thumbTint)
            )
        }
    }
}

@Composable
private fun EditBulbSceneDialog(
    scene: BulbSceneConfig,
    onMildHaptic: () -> Unit,
    onReset: () -> Unit,
    onSave: (BulbSceneConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(scene.id) { mutableStateOf(scene.label) }
    var effect by remember(scene.id) { mutableStateOf(scene.effect) }
    var speed by remember(scene.id) { mutableFloatStateOf(scene.speedPct.toFloat().coerceIn(10f, 100f)) }
    var bright by remember(scene.id) { mutableFloatStateOf(scene.brightnessPct.toFloat().coerceIn(5f, 100f)) }
    var kelvin by remember(scene.id) { mutableFloatStateOf(scene.tempKelvin.toFloat().coerceIn(2200f, 6500f)) }
    var colors by remember(scene.id) { mutableStateOf(scene.colors.ifEmpty { listOf(Triple(255, 160, 80)) }) }
    var selectedIdx by remember(scene.id) { mutableIntStateOf(0) }

    val safeIdx = selectedIdx.coerceIn(0, (colors.size - 1).coerceAtLeast(0))
    val activeTriple = colors.getOrElse(safeIdx) { Triple(255, 160, 80) }
    val (initH, initS) = rgbToHueSatTuple(activeTriple)
    var editHue by remember(safeIdx, colors) { mutableFloatStateOf(initH) }
    var editSat by remember(safeIdx, colors) { mutableFloatStateOf(initS) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = RemoteBg,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, RemoteBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .heightIn(max = 680.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, tint = MiOrange, modifier = Modifier.size(18.dp))
                        Text("Edit Scene", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 24) name = it },
                    label = { Text("Scene Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Dynamic Effect", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BulbDynamicEffect.entries.forEach { eff ->
                        val active = effect == eff
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) MiOrange else RemoteSurfaceElevated)
                                .border(1.dp, if (active) MiOrange else RemoteBorder, RoundedCornerShape(12.dp))
                                .clickable {
                                    onMildHaptic()
                                    effect = eff
                                }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = eff.label,
                                color = if (active) Color.White else TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Speed & Brightness sliders
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Dynamic Speed", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("${speed.roundToInt()}%", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    BoundedSpectrumSlider(
                        value = speed,
                        minVal = 10f,
                        maxVal = 100f,
                        trackColors = listOf(Color(0xFF283044), MiOrange),
                        thumbTint = MiOrange,
                        hapticStep = 5f,
                        onMildHaptic = onMildHaptic,
                        onValueChange = { speed = it },
                        onValueChangeFinished = { speed = it }
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Brightness", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("${bright.roundToInt()}%", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    BoundedSpectrumSlider(
                        value = bright,
                        minVal = 5f,
                        maxVal = 100f,
                        trackColors = listOf(Color(0xFF1E222E), Color(0xFFFACC15)),
                        thumbTint = Color(0xFFFACC15),
                        hapticStep = 5f,
                        onMildHaptic = onMildHaptic,
                        onValueChange = { bright = it },
                        onValueChangeFinished = { bright = it }
                    )
                }

                if (scene.isWhiteTab) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Temperature", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text("${kelvin.roundToInt()}K", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        BoundedSpectrumSlider(
                            value = kelvin,
                            minVal = 2200f,
                            maxVal = 6500f,
                            trackColors = listOf(Color(0xFFFF9636), Color(0xFFFFF8EC), Color(0xFF93C5FD)),
                            thumbTint = Color(0xFFFFF2DB),
                            hapticStep = 180f,
                            onMildHaptic = onMildHaptic,
                            onValueChange = { kelvin = it },
                            onValueChangeFinished = { kelvin = it }
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Scene Colours (${colors.size}/6)", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        if (colors.size > 1) {
                            TextButton(
                                onClick = {
                                    onMildHaptic()
                                    val mutable = colors.toMutableList()
                                    mutable.removeAt(safeIdx)
                                    colors = mutable
                                    selectedIdx = (safeIdx - 1).coerceAtLeast(0)
                                }
                            ) {
                                Text("Remove selected", color = Color(0xFFF87171), fontSize = 11.sp)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        colors.forEachIndexed { idx, rgb ->
                            val swColor = Color(rgb.first, rgb.second, rgb.third)
                            val isSel = idx == safeIdx
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(swColor)
                                    .border(
                                        width = if (isSel) 2.5.dp else 1.dp,
                                        color = if (isSel) Color.White else RemoteBorder,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        onMildHaptic()
                                        selectedIdx = idx
                                    }
                            )
                        }
                        if (colors.size < 6) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(RemoteSurfaceElevated)
                                    .border(1.dp, RemoteBorder, CircleShape)
                                    .clickable {
                                        onMildHaptic()
                                        val nextHue = ((editHue + 55f) % 360f)
                                        val added = hsvToRgbTuple(nextHue, 92f, 100f)
                                        colors = colors + added
                                        selectedIdx = colors.lastIndex
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Add color", tint = TextPrimary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    val pureHue = remember(editHue) {
                        val (r, g, b) = hsvToRgbTuple(editHue, 100f, 100f)
                        Color(r, g, b)
                    }
                    BoundedSpectrumSlider(
                        value = editHue,
                        minVal = 0f,
                        maxVal = 360f,
                        trackColors = listOf(
                            Color(0xFFFF0000), Color(0xFFFFFF00), Color(0xFF00FF00),
                            Color(0xFF00FFFF), Color(0xFF0000FF), Color(0xFFFF00FF), Color(0xFFFF0000)
                        ),
                        thumbTint = pureHue,
                        hapticStep = 10f,
                        onMildHaptic = onMildHaptic,
                        onValueChange = { nh ->
                            editHue = nh
                            val updatedRgb = hsvToRgbTuple(nh, editSat, 100f)
                            colors = colors.toMutableList().also { it[safeIdx] = updatedRgb }
                        },
                        onValueChangeFinished = { nh ->
                            editHue = nh
                            val updatedRgb = hsvToRgbTuple(nh, editSat, 100f)
                            colors = colors.toMutableList().also { it[safeIdx] = updatedRgb }
                        }
                    )
                    BoundedSpectrumSlider(
                        value = editSat,
                        minVal = 0f,
                        maxVal = 100f,
                        trackColors = listOf(Color.White, pureHue),
                        thumbTint = Color(activeTriple.first, activeTriple.second, activeTriple.third),
                        hapticStep = 5f,
                        onMildHaptic = onMildHaptic,
                        onValueChange = { ns ->
                            editSat = ns
                            val updatedRgb = hsvToRgbTuple(editHue, ns, 100f)
                            colors = colors.toMutableList().also { it[safeIdx] = updatedRgb }
                        },
                        onValueChangeFinished = { ns ->
                            editSat = ns
                            val updatedRgb = hsvToRgbTuple(editHue, ns, 100f)
                            colors = colors.toMutableList().also { it[safeIdx] = updatedRgb }
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(onClick = onReset) {
                        Text("Reset", color = WifiBlue, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = onDismiss, shape = RoundedCornerShape(12.dp)) {
                        Text("Cancel", fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            onSave(
                                scene.copy(
                                    label = name.trim().ifBlank { scene.label },
                                    effect = effect,
                                    speedPct = speed.roundToInt().coerceIn(10, 100),
                                    brightnessPct = bright.roundToInt().coerceIn(5, 100),
                                    tempKelvin = kelvin.roundToInt().coerceIn(2200, 6500),
                                    colors = colors
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MiOrange),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Submit", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun BulbSleepTimerDialog(
    currentRemainingSec: Int,
    onSelectMinutes: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var customMin by remember { mutableFloatStateOf(if (currentRemainingSec > 60) (currentRemainingSec / 60f).coerceIn(1f, 180f) else 30f) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = RemoteBg,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, RemoteBorder)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Timer, contentDescription = null, tint = Color(0xFFFBBF24))
                        Text("Sleep Timer", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                val presets = listOf(0 to "Off", 15 to "15 min", 30 to "30 min", 45 to "45 min", 60 to "1 hour", 120 to "2 hours")
                presets.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (mins, label) ->
                            FilledTonalButton(
                                onClick = { onSelectMinutes(mins) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(label, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Custom duration", color = TextSecondary, fontSize = 12.sp)
                    Text("${customMin.roundToInt()} min", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = customMin,
                    onValueChange = { customMin = it },
                    valueRange = 1f..180f
                )

                Button(
                    onClick = { onSelectMinutes(customMin.roundToInt()) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = MiOrange),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Start ${customMin.roundToInt()} min Timer", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun BulbScheduleDialog(
    schedules: List<BulbScheduleItem>,
    onMildHaptic: () -> Unit,
    onAddOrUpdate: (BulbScheduleItem) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var addingNew by remember { mutableStateOf(false) }
    var hour12 by remember { mutableIntStateOf(6) }
    var minute by remember { mutableIntStateOf(30) }
    var isPm by remember { mutableStateOf(true) }
    var turnOn by remember { mutableStateOf(true) }
    var cycleMask by remember { mutableIntStateOf(127) } // 0 = Once, 127 = Everyday

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = RemoteBg,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, RemoteBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .heightIn(max = 660.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = WifiBlue)
                        Text("Bulb Schedules", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                if (schedules.isEmpty() && !addingNew) {
                    Text(
                        text = "No schedules yet. Tap Add Timer below to automatically switch your smart bulb on or off at a chosen time.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }

                schedules.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(RemoteSurfaceElevated)
                            .border(1.dp, RemoteBorder, RoundedCornerShape(16.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.formatTime(), color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = "${if (item.turnOn) "Turn On" else "Turn Off"} • ${item.formatCycle()}",
                                color = if (item.turnOn) ConnectedGreen else Color(0xFFF87171),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Switch(
                            checked = item.enabled,
                            onCheckedChange = {
                                onMildHaptic()
                                onToggle(item.id, it)
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = ConnectedGreen)
                        )
                        IconButton(onClick = {
                            onMildHaptic()
                            onDelete(item.id)
                        }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = Color(0xFFF87171))
                        }
                    }
                }

                if (addingNew) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(RemoteSurfaceElevated)
                            .border(1.dp, WifiBlue.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("New Schedule", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                IconButton(onClick = { hour12 = if (hour12 >= 12) 1 else hour12 + 1 }) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Hour +", tint = TextPrimary)
                                }
                                Text(String.format("%02d", hour12), color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                IconButton(onClick = { hour12 = if (hour12 <= 1) 12 else hour12 - 1 }) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Hour -", tint = TextPrimary)
                                }
                            }
                            Text(" : ", color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                IconButton(onClick = { minute = (minute + 5) % 60 }) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Min +5", tint = TextPrimary)
                                }
                                Text(String.format("%02d", minute), color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                IconButton(onClick = { minute = (minute + 55) % 60 }) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Min -5", tint = TextPrimary)
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(false to "AM", true to "PM").forEach { (pmFlag, lbl) ->
                                    val chosen = isPm == pmFlag
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (chosen) WifiBlue else RemoteSurface)
                                            .clickable { isPm = pmFlag }
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            lbl,
                                            color = if (chosen) Color(0xFF062033) else TextSecondary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(true to "Turn On", false to "Turn Off").forEach { (flag, lbl) ->
                                val chosen = turnOn == flag
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (chosen) (if (flag) ConnectedGreen.copy(alpha = 0.25f) else Color(0xFFF87171).copy(alpha = 0.25f)) else RemoteSurface)
                                        .border(1.dp, if (chosen) (if (flag) ConnectedGreen else Color(0xFFF87171)) else RemoteBorder, RoundedCornerShape(12.dp))
                                        .clickable { turnOn = flag }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(lbl, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val dayNames = listOf("S", "M", "T", "W", "T", "F", "S")
                            dayNames.forEachIndexed { idx, d ->
                                val bit = 1 shl idx
                                val on = (cycleMask and bit) != 0
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(CircleShape)
                                        .background(if (on) MiOrange else RemoteSurface)
                                        .clickable { cycleMask = cycleMask xor bit }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(d, color = if (on) Color.White else TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { addingNew = false },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) { Text("Cancel") }
                            Button(
                                onClick = {
                                    val h24 = when {
                                        !isPm && hour12 == 12 -> 0
                                        isPm && hour12 != 12 -> hour12 + 12
                                        else -> hour12
                                    }
                                    onAddOrUpdate(
                                        BulbScheduleItem(
                                            hour24 = h24,
                                            minute = minute,
                                            turnOn = turnOn,
                                            daysMask = cycleMask,
                                            enabled = true
                                        )
                                    )
                                    addingNew = false
                                    onMildHaptic()
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = MiOrange),
                                shape = RoundedCornerShape(12.dp)
                            ) { Text("Save Timer", fontWeight = FontWeight.Bold) }
                        }
                    }
                } else {
                    Button(
                        onClick = { addingNew = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = MiOrange),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Schedule Timer", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun hsvToRgbTuple(hue: Float, satPct: Float, valPct: Float = 100f): Triple<Int, Int, Int> {
    val c = AndroidColor.HSVToColor(
        floatArrayOf(
            hue.coerceIn(0f, 360f),
            (satPct / 100f).coerceIn(0f, 1f),
            (valPct / 100f).coerceIn(0f, 1f)
        )
    )
    return Triple(AndroidColor.red(c), AndroidColor.green(c), AndroidColor.blue(c))
}

private fun rgbToHueSatTuple(rgb: Triple<Int, Int, Int>): Pair<Float, Float> {
    val hsv = FloatArray(3)
    AndroidColor.RGBToHSV(rgb.first, rgb.second, rgb.third, hsv)
    return hsv[0] to (hsv[1] * 100f)
}

private fun defaultBulbScenes(): List<BulbSceneConfig> = listOf(
    // White tab scenes ONLY
    BulbSceneConfig("w_reading", "Reading", true, BulbDynamicEffect.STATIC, 50, listOf(Triple(255, 224, 180)), 95, 4200, "bulb_white"),
    BulbSceneConfig("w_focus", "Focus", true, BulbDynamicEffect.STATIC, 50, listOf(Triple(219, 234, 254)), 100, 5600, "bulb_cool"),
    BulbSceneConfig("w_relax", "Relax", true, BulbDynamicEffect.STATIC, 40, listOf(Triple(255, 190, 118)), 65, 2700, "bulb_warm"),
    BulbSceneConfig("w_night", "Night", true, BulbDynamicEffect.STATIC, 30, listOf(Triple(255, 160, 80)), 14, 2200, "bright_down"),
    BulbSceneConfig("w_cozy", "Warm Cozy", true, BulbDynamicEffect.BREATH, 35, listOf(Triple(255, 175, 95)), 55, 2500, "bulb_warm"),
    BulbSceneConfig("w_daylight", "Daylight", true, BulbDynamicEffect.STATIC, 50, listOf(Triple(235, 246, 255)), 100, 6500, "bulb_cool"),
    // Colour tab scenes ONLY
    BulbSceneConfig("c_sunset", "Sunset", false, BulbDynamicEffect.BREATH, 45, listOf(Triple(255, 94, 58), Triple(255, 168, 52), Triple(244, 63, 94)), 88, 3000, "bulb_amber"),
    BulbSceneConfig("c_party", "Party", false, BulbDynamicEffect.FLASH, 85, listOf(Triple(168, 85, 247), Triple(0, 217, 255), Triple(244, 0, 89), Triple(255, 180, 0)), 100, 4000, "bulb_purple"),
    BulbSceneConfig("c_colorful", "Colorful", false, BulbDynamicEffect.BREATH, 65, listOf(Triple(255, 59, 48), Triple(52, 199, 89), Triple(0, 122, 255), Triple(255, 204, 0)), 95, 4000, "bulb_blue"),
    BulbSceneConfig("c_dazzling", "Dazzling", false, BulbDynamicEffect.FLASH, 92, listOf(Triple(0, 245, 212), Triple(255, 0, 110), Triple(131, 56, 236), Triple(255, 190, 11)), 100, 4000, "bulb_cool"),
    BulbSceneConfig("c_ocean", "Ocean", false, BulbDynamicEffect.BREATH, 42, listOf(Triple(14, 165, 233), Triple(20, 184, 166), Triple(37, 99, 235)), 82, 5000, "bulb_blue"),
    BulbSceneConfig("c_romance", "Romance", false, BulbDynamicEffect.BREATH, 36, listOf(Triple(244, 63, 94), Triple(217, 70, 239), Triple(255, 107, 139)), 58, 3000, "bulb_red")
)

private fun loadSavedBulbScenes(context: Context): List<BulbSceneConfig> {
    val defaults = defaultBulbScenes()
    val raw = context.applicationContext
        .getSharedPreferences("gpt_bulb_scenes", Context.MODE_PRIVATE)
        .getString("scenes_json", null)
        ?: return defaults
    return runCatching {
        val arr = JSONArray(raw)
        val byId = HashMap<String, BulbSceneConfig>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val id = obj.optString("id")
            val def = defaults.firstOrNull { it.id == id } ?: continue
            val colsArr = obj.optJSONArray("colors")
            val cols = buildList {
                if (colsArr != null) {
                    for (j in 0 until colsArr.length()) {
                        val cObj = colsArr.optJSONObject(j) ?: continue
                        add(Triple(cObj.optInt("r", 255), cObj.optInt("g", 160), cObj.optInt("b", 80)))
                    }
                }
            }.ifEmpty { def.colors }
            byId[id] = BulbSceneConfig(
                id = id,
                label = obj.optString("label", def.label).ifBlank { def.label },
                isWhiteTab = def.isWhiteTab,
                effect = BulbDynamicEffect.entries.firstOrNull { it.name == obj.optString("effect") } ?: def.effect,
                speedPct = obj.optInt("speedPct", def.speedPct).coerceIn(10, 100),
                colors = cols,
                brightnessPct = obj.optInt("brightnessPct", def.brightnessPct).coerceIn(5, 100),
                tempKelvin = obj.optInt("tempKelvin", def.tempKelvin).coerceIn(2200, 6500),
                irKey = def.irKey
            )
        }
        defaults.map { byId[it.id] ?: it }
    }.getOrDefault(defaults)
}

private fun saveBulbScenes(context: Context, list: List<BulbSceneConfig>) {
    val arr = JSONArray()
    list.forEach { sc ->
        val obj = JSONObject()
        obj.put("id", sc.id)
        obj.put("label", sc.label)
        obj.put("effect", sc.effect.name)
        obj.put("speedPct", sc.speedPct)
        obj.put("brightnessPct", sc.brightnessPct)
        obj.put("tempKelvin", sc.tempKelvin)
        val cols = JSONArray()
        sc.colors.forEach { (r, g, b) ->
            cols.put(JSONObject().apply {
                put("r", r)
                put("g", g)
                put("b", b)
            })
        }
        obj.put("colors", cols)
        arr.put(obj)
    }
    context.applicationContext
        .getSharedPreferences("gpt_bulb_scenes", Context.MODE_PRIVATE)
        .edit()
        .putString("scenes_json", arr.toString())
        .apply()
}

@Composable
private fun AppLauncherGrid(
    apps: List<LaunchableApp>,
    storageKey: String,
    onLaunch: (LaunchableApp) -> Unit,
    onClose: (LaunchableApp) -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var orderedApps by remember(apps, storageKey) {
        mutableStateOf(loadAppOrder(context, storageKey, apps))
    }
    val itemBounds = remember(storageKey) { HashMap<String, Rect>() }
    var draggedId by remember { mutableStateOf<String?>(null) }
    var pointerRoot by remember { mutableStateOf(Offset.Zero) }
    var touchAnchor by remember { mutableStateOf(Offset.Zero) }
    var lastSwapMs by remember { mutableLongStateOf(0L) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = if (draggedId != null) "Drag to reorder app" else "Tap to open • Tap × to close • Hold to reorder",
            color = if (draggedId != null) MiOrange else TextSecondary,
            fontSize = 11.sp
        )

        orderedApps.chunked(2).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row.forEach { app ->
                    val isDragged = draggedId == app.id
                    val rect = itemBounds[app.id]
                    val delta = if (isDragged && rect != null) {
                        pointerRoot - rect.topLeft - touchAnchor
                    } else {
                        Offset.Zero
                    }
                    val activeAccent = MiOrange

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(66.dp)
                            .zIndex(if (isDragged) 10f else 0f)
                            .graphicsLayer {
                                translationX = delta.x
                                translationY = delta.y
                                scaleX = if (isDragged) 1.05f else 1f
                                scaleY = if (isDragged) 1.05f else 1f
                            }
                            .onGloballyPositioned { coords ->
                                itemBounds[app.id] = coords.boundsInRoot()
                            }
                            .clip(RoundedCornerShape(18.dp))
                            .background(RemoteSurfaceElevated)
                            .border(
                                width = if (isDragged) 2.dp else 1.dp,
                                color = if (isDragged) activeAccent else RemoteBorder,
                                shape = RoundedCornerShape(18.dp)
                            )
                            .pointerInput(app.id) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { startOffset ->
                                        val r = itemBounds[app.id] ?: return@detectDragGesturesAfterLongPress
                                        draggedId = app.id
                                        touchAnchor = startOffset
                                        pointerRoot = r.topLeft + startOffset
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        pointerRoot += dragAmount
                                        val now = System.currentTimeMillis()
                                        if (now - lastSwapMs >= 140L) {
                                            val hit = itemBounds.entries.firstOrNull { (otherId, otherRect) ->
                                                otherId != app.id && otherRect.contains(pointerRoot)
                                            }?.key
                                            if (hit != null) {
                                                val fromIdx = orderedApps.indexOfFirst { it.id == app.id }
                                                val toIdx = orderedApps.indexOfFirst { it.id == hit }
                                                if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
                                                    val mutable = orderedApps.toMutableList()
                                                    mutable.add(toIdx, mutable.removeAt(fromIdx))
                                                    orderedApps = mutable
                                                    lastSwapMs = now
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                            }
                                        }
                                    },
                                    onDragEnd = {
                                        draggedId = null
                                        saveAppOrder(context, storageKey, orderedApps)
                                    },
                                    onDragCancel = {
                                        draggedId = null
                                        saveAppOrder(context, storageKey, orderedApps)
                                    }
                                )
                            }
                            .clickable { onLaunch(app) }
                            .padding(start = 10.dp, end = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppLogoBadge(app = app)
                        Text(
                            text = app.name,
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF2B181C))
                                .border(1.dp, Color(0xFFF87171).copy(alpha = 0.45f), CircleShape)
                                .clickable { onClose(app) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close ${app.name}",
                                tint = Color(0xFFF87171),
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
                if (row.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

private data class ToggleActionItem(
    val label: String,
    val active: Boolean,
    val onClick: () -> Unit
)

@Composable
private fun ApplianceToggleGrid(items: List<ToggleActionItem>) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items.chunked(2).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row.forEach { item ->
                    val accent = MiOrange
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (item.active) accent.copy(alpha = 0.2f) else RemoteSurfaceElevated)
                            .border(
                                width = 1.dp,
                                color = if (item.active) accent else RemoteBorder,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clickable(onClick = item.onClick)
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = item.label,
                            color = if (item.active) accent else TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (row.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun StatusBadgePill(text: String, active: Boolean, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) color.copy(alpha = 0.2f) else RemoteSurface)
            .border(1.dp, if (active) color.copy(alpha = 0.65f) else RemoteBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            color = if (active) color else TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun NumberPadGrid(onButtonPress: (RemoteButton) -> Unit) {
    val rows = listOf(
        listOf(RemoteButton.DIGIT_1 to "1", RemoteButton.DIGIT_2 to "2", RemoteButton.DIGIT_3 to "3"),
        listOf(RemoteButton.DIGIT_4 to "4", RemoteButton.DIGIT_5 to "5", RemoteButton.DIGIT_6 to "6"),
        listOf(RemoteButton.DIGIT_7 to "7", RemoteButton.DIGIT_8 to "8", RemoteButton.DIGIT_9 to "9"),
        listOf(RemoteButton.BACK to "CLR", RemoteButton.DIGIT_0 to "0", RemoteButton.ENTER to "OK")
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { (btn, label) ->
                    FilledTonalButton(
                        onClick = { onButtonPress(btn) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(label, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun NavCircleButton(
    icon: ImageVector,
    label: String,
    highlight: Boolean = false,
    onClick: () -> Unit
) {
    val accent = MiOrange
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        FilledTonalIconButton(
            onClick = onClick,
            modifier = Modifier.size(56.dp),
            shape = CircleShape,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = if (highlight) accent.copy(alpha = 0.22f) else RemoteSurfaceElevated,
                contentColor = if (highlight) accent else TextPrimary
            )
        ) {
            Icon(imageVector = icon, contentDescription = label)
        }
        Text(text = label, color = TextSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun QuickShortcutButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(14.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(17.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = label, fontSize = 12.sp)
    }
}

private const val APP_ORDER_PREFS = "gpt_app_order"

private fun loadAppOrder(
    context: Context,
    key: String,
    defaults: List<LaunchableApp>
): List<LaunchableApp> {
    val csv = context.applicationContext.getSharedPreferences(APP_ORDER_PREFS, Context.MODE_PRIVATE)
        .getString(key, null)
    if (csv.isNullOrBlank()) return defaults
    val list = csv.split(',')
        .mapNotNull { id -> defaults.firstOrNull { it.id == id } }
        .distinctBy { it.id }
        .toMutableList()
    defaults.forEach { app -> if (list.none { it.id == app.id }) list.add(app) }
    return list
}

private fun saveAppOrder(context: Context, key: String, list: List<LaunchableApp>) {
    context.applicationContext.getSharedPreferences(APP_ORDER_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putString(key, list.joinToString(",") { it.id })
        .apply()
}
