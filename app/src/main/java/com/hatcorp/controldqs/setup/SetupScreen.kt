package com.hatcorp.controldqs.setup

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.hatcorp.controldqs.R
import com.hatcorp.controldqs.about.AboutDialog
import com.hatcorp.controldqs.ui.components.AppBackground
import com.hatcorp.controldqs.ui.components.PrimaryButton
import com.hatcorp.controldqs.ui.components.RoundIconButton
import com.hatcorp.controldqs.ui.components.SecondaryButton
import com.hatcorp.controldqs.ui.components.TvTextField
import com.hatcorp.controldqs.engine.UpstreamProtocol
import com.hatcorp.controldqs.ui.ResolverError
import com.hatcorp.controldqs.ui.UiState
import com.hatcorp.controldqs.ui.theme.ControlDQSTheme
import com.hatcorp.controldqs.ui.theme.ErrorRed
import com.hatcorp.controldqs.vpn.FailureReason
import com.hatcorp.controldqs.vpn.VpnStatus
import com.hatcorp.controldqs.vpn.VpnStatusStore
import kotlinx.coroutines.delay
import com.hatcorp.controldqs.ui.theme.Mist
import com.hatcorp.controldqs.ui.theme.Navy900
import com.hatcorp.controldqs.ui.theme.Outline
import com.hatcorp.controldqs.ui.theme.SuccessGreen
import com.hatcorp.controldqs.ui.theme.Violet300

/**
 * First screen of the app. Two columns sized for a 16:9 TV:
 * help text on the left, the form on the right (the same fields as the official phone app).
 */
@Composable
fun SetupScreen(
    state: UiState,
    vpnStatus: VpnStatus,
    resolverField: TextFieldState,
    clientField: TextFieldState,
    onConfigure: () -> Unit,
    onCancel: (() -> Unit)?,
    onOpenPreferences: () -> Unit,
    onUsePhone: () -> Unit,
) {
    var showAbout by rememberSaveable { mutableStateOf(false) }
    val resolverFocus = remember { FocusRequester() }
    val clientFocus = remember { FocusRequester() }
    val configureFocus = remember { FocusRequester() }

    // Fields just filled in from a phone: go straight to Configure.
    LaunchedEffect(state.receivedFromPhone) {
        if (state.receivedFromPhone) configureFocus.requestFocus() else resolverFocus.requestFocus()
    }

    AppBackground {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 64.dp, vertical = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(56.dp),
        ) {
            IntroColumn(modifier = Modifier.weight(1f).fillMaxHeight())

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.Center,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Navy900.copy(alpha = 0.72f), RoundedCornerShape(28.dp))
                        .padding(32.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    TvTextField(
                        state = resolverField,
                        label = stringResource(R.string.resolver_id_label),
                        placeholder = stringResource(R.string.resolver_id_placeholder),
                        leadingIcon = painterResource(R.drawable.ic_key),
                        isError = state.resolverError != null,
                        supportingText = when (state.resolverError) {
                            ResolverError.Empty -> stringResource(R.string.resolver_id_error_empty)
                            ResolverError.Invalid -> stringResource(R.string.resolver_id_error_invalid)
                            null -> stringResource(R.string.resolver_id_hint)
                        },
                        imeAction = ImeAction.Next,
                        focusRequester = resolverFocus,
                        onImeAction = { clientFocus.requestFocus() },
                    )
                    TvTextField(
                        state = clientField,
                        inputTransformation = InputTransformation.maxLengthTrim(ResolverInput.MAX_CLIENT_NAME),
                        label = stringResource(R.string.client_name_label),
                        placeholder = stringResource(R.string.client_name_placeholder),
                        leadingIcon = painterResource(R.drawable.ic_tv),
                        imeAction = ImeAction.Done,
                        focusRequester = clientFocus,
                        onImeAction = { configureFocus.requestFocus() },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        PrimaryButton(
                            text = stringResource(R.string.action_configure),
                            onClick = onConfigure,
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(configureFocus),
                        )
                        // "Cancel" appears when the user opened the form from the status screen.
                        if (onCancel != null) {
                            SecondaryButton(
                                text = stringResource(R.string.action_cancel),
                                onClick = onCancel,
                                modifier = Modifier.weight(1f),
                                height = 60.dp,
                            )
                        }
                    }
                    if (state.receivedFromPhone) {
                        Text(
                            stringResource(R.string.setup_received_from_phone),
                            style = MaterialTheme.typography.bodyMedium,
                            color = SuccessGreen,
                        )
                    } else {
                        SecondaryButton(
                            text = stringResource(R.string.action_use_phone),
                            onClick = onUsePhone,
                            modifier = Modifier.fillMaxWidth(),
                            height = 52.dp,
                        )
                    }
                    StatusBanner(vpnStatus = vpnStatus, permissionDenied = state.permissionDenied)
                }
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 40.dp, bottom = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            RoundIconButton(
                icon = Icons.Filled.Settings,
                contentDescription = stringResource(R.string.prefs_title),
                onClick = onOpenPreferences,
            )
            RoundIconButton(
                icon = Icons.Outlined.Info,
                contentDescription = stringResource(R.string.action_about),
                onClick = { showAbout = true },
            )
        }
    }

    if (showAbout) AboutDialog(onDismiss = { showAbout = false })
}

@Composable
private fun IntroColumn(modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.size(72.dp),
            )
            Text(
                text = stringResource(R.string.brand_title),
                style = MaterialTheme.typography.headlineMedium,
                color = Mist,
            )
        }
        Box(
            Modifier
                .padding(vertical = 20.dp)
                .width(120.dp)
                .height(2.dp)
                .background(Outline),
        )
        Text(stringResource(R.string.setup_headline), style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.setup_intro),
            style = MaterialTheme.typography.titleMedium,
            color = Mist,
        )
        Spacer(Modifier.height(24.dp))
        listOf(R.string.setup_step_1, R.string.setup_step_2, R.string.setup_step_3).forEachIndexed { i, step ->
            Row(modifier = Modifier.padding(bottom = 10.dp)) {
                Text("${i + 1}.", style = MaterialTheme.typography.bodyLarge, color = Violet300, modifier = Modifier.width(28.dp))
                Text(stringResource(step), style = MaterialTheme.typography.bodyLarge, color = Mist)
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            stringResource(R.string.unofficial_notice),
            style = MaterialTheme.typography.bodySmall,
            color = Mist.copy(alpha = 0.6f),
        )
    }
}

@Composable
private fun StatusBanner(vpnStatus: VpnStatus, permissionDenied: Boolean) {
    val (icon, tint, text) = when {
        permissionDenied -> Triple(Icons.Filled.Warning, ErrorRed, stringResource(R.string.error_permission_denied))
        vpnStatus is VpnStatus.Connecting -> Triple(Icons.Filled.Refresh, Violet300, stringResource(R.string.status_connecting))
        vpnStatus is VpnStatus.Connected -> {
            val queries by produceState(VpnStatusStore.queryCount.get(), vpnStatus) {
                while (true) {
                    value = VpnStatusStore.queryCount.get()
                    delay(1_000)
                }
            }
            val protocol = stringResource(
                if (vpnStatus.protocol == UpstreamProtocol.DOH3) R.string.protocol_doh3 else R.string.protocol_doh,
            )
            Triple(
                Icons.Filled.CheckCircle,
                SuccessGreen,
                stringResource(R.string.status_connected, protocol, vpnStatus.resolverId) + "\n" +
                    pluralStringResource(R.plurals.status_queries, queries.toInt(), queries),
            )
        }
        vpnStatus is VpnStatus.Failed -> Triple(
            Icons.Filled.Warning,
            ErrorRed,
            failureText(vpnStatus),
        )
        else -> return
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = Mist)
    }
}

/** User-facing text for a failed connection, with Control D's own message when it gave one. */
@Composable
fun failureText(failed: VpnStatus.Failed): String {
    val base = stringResource(
        when (failed.reason) {
            FailureReason.PermissionRevoked -> R.string.error_permission_revoked
            FailureReason.ResolverUnreachable -> R.string.error_resolver_unreachable
            FailureReason.ResolverRejected -> R.string.error_resolver_rejected
            FailureReason.EngineStopped -> R.string.error_engine_stopped
            FailureReason.TunFailed -> R.string.error_tun_failed
        },
    )
    val detail = failed.detail?.takeIf { failed.reason == FailureReason.ResolverRejected && it.isNotBlank() }
    return if (detail != null) stringResource(R.string.error_with_detail, base, detail) else base
}

@Preview(device = "id:tv_1080p")
@Composable
private fun SetupScreenPreview() {
    ControlDQSTheme {
        SetupScreen(
            state = UiState(),
            vpnStatus = VpnStatus.Connected("x-hagezi-ultimate", "TREX-ULTIMATE", UpstreamProtocol.DOH3, 0L),
            resolverField = TextFieldState("x-hagezi-ultimate"),
            clientField = TextFieldState("TREX-ULTIMATE"),
            onConfigure = {},
            onCancel = {},
            onOpenPreferences = {},
            onUsePhone = {},
        )
    }
}
