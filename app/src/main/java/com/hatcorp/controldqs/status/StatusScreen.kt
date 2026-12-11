package com.hatcorp.controldqs.status

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.hatcorp.controldqs.R
import com.hatcorp.controldqs.about.AboutDialog
import com.hatcorp.controldqs.engine.UpstreamProtocol
import com.hatcorp.controldqs.ui.components.AppBackground
import com.hatcorp.controldqs.ui.components.PrimaryButton
import com.hatcorp.controldqs.ui.components.RoundIconButton
import com.hatcorp.controldqs.ui.components.SecondaryButton
import com.hatcorp.controldqs.ui.theme.ControlDQSTheme
import com.hatcorp.controldqs.ui.theme.Mist
import com.hatcorp.controldqs.ui.theme.Navy900
import com.hatcorp.controldqs.ui.theme.Outline
import com.hatcorp.controldqs.ui.theme.SuccessGreen
import com.hatcorp.controldqs.ui.theme.Violet300
import com.hatcorp.controldqs.ui.theme.Violet500
import com.hatcorp.controldqs.vpn.VpnStatus
import com.hatcorp.controldqs.vpn.VpnStatusStore
import kotlinx.coroutines.delay

/**
 * Shown while the VPN is connecting or connected: a big status badge on the left,
 * connection details and the Disconnect / Change settings buttons on the right.
 */
@Composable
fun StatusScreen(
    status: VpnStatus,
    /** Saved client name, shown while still connecting. */
    clientName: String?,
    onDisconnect: () -> Unit,
    onChangeSettings: () -> Unit,
    onOpenPreferences: () -> Unit,
) {
    var showAbout by rememberSaveable { mutableStateOf(false) }
    val disconnectFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { disconnectFocus.requestFocus() }

    val connected = status as? VpnStatus.Connected
    val resolverId = when (status) {
        is VpnStatus.Connected -> status.resolverId
        is VpnStatus.Connecting -> status.resolverId
        else -> ""
    }

    AppBackground {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 64.dp, vertical = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // ---- left: status badge
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                StatusBadge(connected = connected != null)
                Spacer(Modifier.height(28.dp))
                Text(
                    text = stringResource(if (connected != null) R.string.status_title_protected else R.string.status_title_connecting),
                    style = MaterialTheme.typography.displaySmall,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (connected?.reconnecting == true) {
                        stringResource(R.string.status_subtitle_reconnecting)
                    } else if (connected != null) {
                        stringResource(R.string.status_subtitle_protected, protocolLabel(connected.protocol))
                    } else {
                        stringResource(R.string.status_subtitle_connecting)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = Mist,
                    textAlign = TextAlign.Center,
                )
            }

            // ---- right: details + actions
            Column(
                modifier = Modifier
                    .weight(1f)
                    .background(Navy900.copy(alpha = 0.72f), RoundedCornerShape(28.dp))
                    .padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                DetailRow(stringResource(R.string.resolver_id_label), resolverId)
                DetailRow(
                    stringResource(R.string.detail_client),
                    (connected?.clientName ?: clientName) ?: stringResource(R.string.detail_client_default),
                )
                if (connected != null) {
                    DetailRow(stringResource(R.string.detail_protocol), protocolLabel(connected.protocol))
                    val now by produceState(System.currentTimeMillis()) {
                        while (true) {
                            value = System.currentTimeMillis()
                            delay(1_000)
                        }
                    }
                    DetailRow(stringResource(R.string.detail_uptime), formatDuration(now - connected.sinceMillis))
                    val queries = VpnStatusStore.queryCount.get() // re-read on every tick above
                    DetailRow(
                        stringResource(R.string.detail_queries),
                        pluralStringResource(R.plurals.detail_queries_value, queries.toInt(), queries),
                    )
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Outline))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    PrimaryButton(
                        text = stringResource(R.string.action_disconnect),
                        onClick = onDisconnect,
                        modifier = Modifier.weight(1f).focusRequester(disconnectFocus),
                    )
                    SecondaryButton(
                        text = stringResource(R.string.action_change_settings),
                        onClick = onChangeSettings,
                        modifier = Modifier.weight(1f),
                        height = 60.dp,
                    )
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
private fun StatusBadge(connected: Boolean) {
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse",
    )
    val glow = if (connected) SuccessGreen else Violet500
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(200.dp)) {
        Box(
            Modifier
                .size(200.dp)
                .alpha(if (connected) 1f else pulse)
                .background(Brush.radialGradient(listOf(glow.copy(alpha = 0.35f), Color.Transparent)), CircleShape),
        )
        Box(
            Modifier
                .size(128.dp)
                .background(Navy900, CircleShape)
                .background(glow.copy(alpha = 0.12f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_stat_shield),
                contentDescription = null,
                tint = if (connected) SuccessGreen else Violet300,
                modifier = Modifier.size(72.dp),
            )
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Mist, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1)
    }
}

@Composable
private fun protocolLabel(protocol: UpstreamProtocol) = stringResource(
    if (protocol == UpstreamProtocol.DOH3) R.string.protocol_doh3 else R.string.protocol_doh,
)

/** 3725000 ms -> "1:02:05". */
internal fun formatDuration(millis: Long): String {
    val total = (millis / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@Preview(device = "id:tv_1080p")
@Composable
private fun StatusScreenPreview() {
    ControlDQSTheme {
        StatusScreen(
            status = VpnStatus.Connected("x-hagezi-ultimate", "TREX-ULTIMATE", UpstreamProtocol.DOH3, System.currentTimeMillis() - 65_000),
            clientName = "TREX-ULTIMATE",
            onDisconnect = {},
            onChangeSettings = {},
            onOpenPreferences = {},
        )
    }
}
