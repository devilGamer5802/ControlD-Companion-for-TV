package com.hatcorp.controldqs.prefs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.hatcorp.controldqs.BuildConfig
import com.hatcorp.controldqs.R
import com.hatcorp.controldqs.engine.UpstreamProtocol
import com.hatcorp.controldqs.ui.components.AppBackground
import com.hatcorp.controldqs.ui.theme.ControlDQSTheme
import com.hatcorp.controldqs.ui.theme.Mist
import com.hatcorp.controldqs.ui.theme.Navy700
import com.hatcorp.controldqs.ui.theme.Navy800
import com.hatcorp.controldqs.ui.theme.Navy900
import com.hatcorp.controldqs.ui.theme.Violet300

/**
 * Preferences, modelled on the official app's screen: protocol, plus TV-specific extras
 * (recent DNS activity and the engine log) and version info.
 */
/** Rows that open something, so focus can return to the right one after Back. */
enum class PrefsRow { Protocol, StartOnBoot, Activity, EngineLog }

@Composable
fun PreferencesScreen(
    protocol: UpstreamProtocol,
    vpnConnected: Boolean,
    onProtocolChange: (UpstreamProtocol) -> Unit,
    startOnBoot: Boolean,
    onStartOnBootChange: (Boolean) -> Unit,
    onOpenActivity: () -> Unit,
    onOpenEngineLog: () -> Unit,
    onBack: () -> Unit,
    initialFocus: PrefsRow = PrefsRow.Protocol,
) {
    var choosingProtocol by rememberSaveable { mutableStateOf(false) }
    val focus = remember { PrefsRow.entries.associateWith { FocusRequester() } }
    LaunchedEffect(Unit) { focus.getValue(initialFocus).requestFocus() }

    AppBackground {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 48.dp, vertical = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ScreenHeader(stringResource(R.string.prefs_title), onBack, Modifier.padding(bottom = 12.dp))
                PreferenceRow(
                    title = stringResource(R.string.detail_protocol),
                    value = protocolLabel(protocol),
                    onClick = { choosingProtocol = true },
                    modifier = Modifier.focusRequester(focus.getValue(PrefsRow.Protocol)),
                )
                Text(
                    stringResource(if (vpnConnected) R.string.prefs_protocol_hint_connected else R.string.prefs_protocol_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = Mist,
                    modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
                )
                PreferenceRow(
                    title = stringResource(R.string.prefs_start_on_boot),
                    value = stringResource(if (startOnBoot) R.string.value_on else R.string.value_off),
                    onClick = { onStartOnBootChange(!startOnBoot) },
                    modifier = Modifier.focusRequester(focus.getValue(PrefsRow.StartOnBoot)),
                )
                Text(
                    stringResource(R.string.prefs_start_on_boot_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = Mist,
                    modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
                )
                PreferenceRow(
                    title = stringResource(R.string.prefs_activity),
                    value = null,
                    onClick = onOpenActivity,
                    modifier = Modifier.focusRequester(focus.getValue(PrefsRow.Activity)),
                )
                PreferenceRow(
                    title = stringResource(R.string.prefs_engine_log),
                    value = null,
                    onClick = onOpenEngineLog,
                    modifier = Modifier.focusRequester(focus.getValue(PrefsRow.EngineLog)),
                )
                PreferenceRow(
                    title = stringResource(R.string.prefs_version),
                    value = "${BuildConfig.VERSION_NAME} · ctrld ${BuildConfig.CTRLD_VERSION}",
                )
            }
        }
    }

    if (choosingProtocol) {
        ProtocolDialog(
            current = protocol,
            onSelect = {
                choosingProtocol = false
                if (it != protocol) onProtocolChange(it)
            },
            onDismiss = { choosingProtocol = false },
        )
    }
}

@Composable
fun protocolLabel(protocol: UpstreamProtocol) = stringResource(
    when (protocol) {
        UpstreamProtocol.DOH3 -> R.string.protocol_doh3_vpn
        UpstreamProtocol.DOH -> R.string.protocol_doh_vpn
    },
)

/** The two choices from the official app's protocol drop-down, as a TV-friendly dialog. */
@Composable
private fun ProtocolDialog(
    current: UpstreamProtocol,
    onSelect: (UpstreamProtocol) -> Unit,
    onDismiss: () -> Unit,
) {
    val selectedFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { selectedFocus.requestFocus() }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            colors = SurfaceDefaults.colors(containerColor = Navy900),
            modifier = Modifier.width(560.dp),
        ) {
            Column(Modifier.padding(32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.detail_protocol), style = MaterialTheme.typography.headlineSmall)
                listOf(
                    UpstreamProtocol.DOH3 to R.string.protocol_doh3_desc,
                    UpstreamProtocol.DOH to R.string.protocol_doh_desc,
                ).forEach { (option, description) ->
                    Surface(
                        onClick = { onSelect(option) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (option == current) Modifier.focusRequester(selectedFocus) else Modifier),
                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(16.dp)),
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = Navy800,
                            focusedContainerColor = Navy700,
                            contentColor = Color.White,
                            focusedContentColor = Color.White,
                        ),
                        border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(2.dp, Violet300))),
                    ) {
                        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(protocolLabel(option), style = MaterialTheme.typography.titleMedium)
                                Text(stringResource(description), style = MaterialTheme.typography.bodySmall, color = Mist)
                            }
                            if (option == current) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = Violet300, modifier = Modifier.size(26.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(device = "id:tv_1080p")
@Composable
private fun PreferencesPreview() {
    ControlDQSTheme {
        PreferencesScreen(UpstreamProtocol.DOH3, true, {}, true, {}, {}, {}, {})
    }
}
