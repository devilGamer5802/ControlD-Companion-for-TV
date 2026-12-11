package com.hatcorp.controldqs.pairing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.hatcorp.controldqs.R
import com.hatcorp.controldqs.prefs.ScreenHeader
import com.hatcorp.controldqs.ui.components.AppBackground
import com.hatcorp.controldqs.ui.components.SecondaryButton
import com.hatcorp.controldqs.ui.theme.ControlDQSTheme
import com.hatcorp.controldqs.ui.theme.ErrorRed
import com.hatcorp.controldqs.ui.theme.Mist
import com.hatcorp.controldqs.ui.theme.Navy900
import com.hatcorp.controldqs.ui.theme.Violet300

/** What the "Use your phone" screen shows. */
sealed interface PairingUi {
    data class Waiting(val url: String) : PairingUi
    data object NoNetwork : PairingUi
    data object Expired : PairingUi
    data object Received : PairingUi
}

@Composable
fun PairingScreen(state: PairingUi, onRetry: () -> Unit, onBack: () -> Unit) {
    val retryFocus = remember { FocusRequester() }
    val needsRetry = state is PairingUi.NoNetwork || state is PairingUi.Expired
    LaunchedEffect(needsRetry) { if (needsRetry) retryFocus.requestFocus() }

    AppBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 64.dp, vertical = 36.dp),
        ) {
            ScreenHeader(stringResource(R.string.pairing_title), onBack)
            Row(
                modifier = Modifier.fillMaxSize().padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Step(1, stringResource(R.string.pairing_step_wifi))
                    Step(2, stringResource(R.string.pairing_step_scan))
                    Step(3, stringResource(R.string.pairing_step_send))
                    if (state is PairingUi.Waiting) {
                        Text(
                            stringResource(R.string.pairing_or_open),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Mist,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                        Text(
                            state.url,
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                            color = Violet300,
                        )
                    }
                    Text(
                        stringResource(R.string.pairing_privacy),
                        style = MaterialTheme.typography.bodySmall,
                        color = Mist,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .width(300.dp)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    when (state) {
                        is PairingUi.Waiting -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            QrCode(
                                text = state.url,
                                contentDescription = stringResource(R.string.pairing_qr_description),
                                modifier = Modifier.size(260.dp),
                            )
                            Text(
                                stringResource(R.string.pairing_waiting),
                                style = MaterialTheme.typography.bodyMedium,
                                color = Mist,
                                modifier = Modifier.padding(top = 14.dp),
                            )
                        }
                        PairingUi.Received -> Message(stringResource(R.string.pairing_received), Mist)
                        PairingUi.NoNetwork, PairingUi.Expired -> Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            Message(
                                stringResource(
                                    if (state is PairingUi.NoNetwork) R.string.pairing_no_network else R.string.pairing_expired,
                                ),
                                ErrorRed,
                            )
                            SecondaryButton(
                                text = stringResource(R.string.pairing_new_code),
                                onClick = onRetry,
                                modifier = Modifier.focusRequester(retryFocus),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Step(number: Int, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(Navy900, RoundedCornerShape(50)),
            contentAlignment = Alignment.Center,
        ) {
            Text("$number", style = MaterialTheme.typography.titleMedium, color = Violet300)
        }
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Message(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = color, textAlign = TextAlign.Center)
}

@Preview(device = "id:tv_1080p")
@Composable
private fun PairingPreview() {
    ControlDQSTheme {
        PairingScreen(PairingUi.Waiting("http://192.168.1.42:41235/?t=abcdefghijklmnop"), {}, {})
    }
}
