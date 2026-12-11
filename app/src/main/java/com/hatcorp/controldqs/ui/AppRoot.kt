package com.hatcorp.controldqs.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hatcorp.controldqs.pairing.PairingScreen
import com.hatcorp.controldqs.pairing.PairingUi
import com.hatcorp.controldqs.prefs.ActivityScreen
import com.hatcorp.controldqs.prefs.EngineLogScreen
import com.hatcorp.controldqs.prefs.PreferencesScreen
import com.hatcorp.controldqs.prefs.PrefsRow
import com.hatcorp.controldqs.setup.SetupScreen
import com.hatcorp.controldqs.status.PinDialog
import com.hatcorp.controldqs.status.StatusScreen
import com.hatcorp.controldqs.vpn.QueryLog
import kotlinx.coroutines.delay
import com.hatcorp.controldqs.vpn.VpnStatus

private enum class Screen { Main, Preferences, Activity, EngineLog, Pairing }

/**
 * Top of the UI. Shows the status screen while the VPN is up (or coming up) and the setup form
 * otherwise, and handles the two system prompts: VPN consent and (Android 13+) notifications.
 */
@Composable
fun AppRoot(viewModel: MainViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val vpnStatus by viewModel.vpnStatus.collectAsStateWithLifecycle()
    val pinPrompt by viewModel.pinPrompt.collectAsStateWithLifecycle()
    val saved by viewModel.savedSettings.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Android's "Allow ControlD Companion to set up a VPN connection?" dialog.
    val vpnConsent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        viewModel.onVpnPermissionResult(result.resultCode == Activity.RESULT_OK)
    }
    LaunchedEffect(state.needsVpnPermission) {
        if (state.needsVpnPermission) {
            val intent = VpnService.prepare(context)
            if (intent == null) viewModel.onVpnPermissionResult(true) else vpnConsent.launch(intent)
        }
    }

    // Android 13+ hides the status notification unless the user allows notifications. Ask once,
    // the first time the VPN starts connecting; the VPN works either way.
    var askedForNotifications by rememberSaveable { mutableStateOf(false) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(vpnStatus is VpnStatus.Connecting) {
        if (vpnStatus is VpnStatus.Connecting && !askedForNotifications && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askedForNotifications = true
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    var screen by rememberSaveable { mutableStateOf(Screen.Main) }
    var prefsFocus by rememberSaveable { mutableStateOf(PrefsRow.Protocol) }
    BackHandler(enabled = screen != Screen.Main) {
        when (screen) {
            Screen.Pairing -> viewModel.stopPairing()
            Screen.Preferences -> prefsFocus = PrefsRow.Protocol
            else -> Unit
        }
        screen = if (screen == Screen.Activity || screen == Screen.EngineLog) Screen.Preferences else Screen.Main
    }

    val vpnActive = vpnStatus is VpnStatus.Connected || vpnStatus is VpnStatus.Connecting
    when (screen) {
        Screen.Preferences -> {
            PreferencesScreen(
                protocol = saved.protocol,
                vpnConnected = vpnActive,
                onProtocolChange = viewModel::onProtocolChange,
                startOnBoot = saved.startOnBoot,
                onStartOnBootChange = viewModel::onStartOnBootChange,
                onOpenActivity = {
                    prefsFocus = PrefsRow.Activity
                    screen = Screen.Activity
                },
                onOpenEngineLog = {
                    prefsFocus = PrefsRow.EngineLog
                    viewModel.loadEngineLog()
                    screen = Screen.EngineLog
                },
                onBack = {
                    prefsFocus = PrefsRow.Protocol
                    screen = Screen.Main
                },
                initialFocus = prefsFocus,
            )
            return
        }
        Screen.Activity -> {
            val records by QueryLog.records.collectAsStateWithLifecycle()
            ActivityScreen(
                records = records,
                total = QueryLog.total.get(),
                blocked = QueryLog.blocked.get(),
                onBack = { screen = Screen.Preferences },
            )
            return
        }
        Screen.EngineLog -> {
            val lines by viewModel.engineLog.collectAsStateWithLifecycle()
            EngineLogScreen(
                lines = lines,
                onRefresh = viewModel::loadEngineLog,
                onBack = { screen = Screen.Preferences },
            )
            return
        }
        Screen.Pairing -> {
            val pairing by viewModel.pairing.collectAsStateWithLifecycle()
            // Once the phone has sent the details, show "Received" for a moment, then the filled-in form.
            LaunchedEffect(pairing) {
                if (pairing == PairingUi.Received) {
                    delay(1_500)
                    viewModel.stopPairing()
                    screen = Screen.Main
                }
            }
            pairing?.let { state ->
                PairingScreen(
                    state = state,
                    onRetry = viewModel::startPairing,
                    onBack = {
                        viewModel.stopPairing()
                        screen = Screen.Main
                    },
                )
            }
            return
        }
        Screen.Main -> Unit
    }

    if (vpnActive && !state.editing) {
        StatusScreen(
            status = vpnStatus,
            clientName = saved.clientName,
            onDisconnect = viewModel::onDisconnect,
            onChangeSettings = viewModel::onEditSettings,
            onOpenPreferences = { screen = Screen.Preferences },
        )
    } else {
        SetupScreen(
            state = state,
            vpnStatus = vpnStatus,
            resolverField = viewModel.resolverField,
            clientField = viewModel.clientField,
            onConfigure = viewModel::onConfigure,
            onCancel = if (vpnActive) viewModel::onCancelEdit else null,
            onOpenPreferences = { screen = Screen.Preferences },
            onUsePhone = {
                viewModel.startPairing()
                screen = Screen.Pairing
            },
        )
    }

    pinPrompt?.let { prompt ->
        PinDialog(
            pinField = viewModel.pinField,
            wrongPin = prompt.wrongPin,
            onSubmit = viewModel::onPinSubmit,
            onDismiss = viewModel::onPinDismiss,
        )
    }
}
