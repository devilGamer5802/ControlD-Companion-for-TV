package com.hatcorp.controldqs.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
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
import com.hatcorp.controldqs.setup.SetupScreen
import com.hatcorp.controldqs.status.PinDialog
import com.hatcorp.controldqs.status.StatusScreen
import com.hatcorp.controldqs.vpn.VpnStatus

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

    val vpnActive = vpnStatus is VpnStatus.Connected || vpnStatus is VpnStatus.Connecting
    if (vpnActive && !state.editing) {
        StatusScreen(
            status = vpnStatus,
            clientName = saved.clientName,
            onDisconnect = viewModel::onDisconnect,
            onChangeSettings = viewModel::onEditSettings,
        )
    } else {
        SetupScreen(
            state = state,
            vpnStatus = vpnStatus,
            resolverField = viewModel.resolverField,
            clientField = viewModel.clientField,
            onConfigure = viewModel::onConfigure,
            onCancel = if (vpnActive) viewModel::onCancelEdit else null,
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
