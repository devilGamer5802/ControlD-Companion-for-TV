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
import androidx.compose.material.icons.outlined.Info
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.hatcorp.controldqs.R
import com.hatcorp.controldqs.about.AboutDialog
import com.hatcorp.controldqs.ui.components.AppBackground
import com.hatcorp.controldqs.ui.components.PrimaryButton
import com.hatcorp.controldqs.ui.components.RoundIconButton
import com.hatcorp.controldqs.ui.components.TvTextField
import com.hatcorp.controldqs.ui.theme.ControlDQSTheme
import com.hatcorp.controldqs.ui.theme.Mist
import com.hatcorp.controldqs.ui.theme.Navy900
import com.hatcorp.controldqs.ui.theme.Outline
import com.hatcorp.controldqs.ui.theme.SuccessGreen
import com.hatcorp.controldqs.ui.theme.Violet300

@Composable
fun SetupRoute(viewModel: SetupViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SetupScreen(
        state = state,
        resolverField = viewModel.resolverField,
        clientField = viewModel.clientField,
        onConfigure = viewModel::onConfigure,
    )
}

/**
 * First screen of the app. Two columns sized for a 16:9 TV:
 * help text on the left, the form on the right (the same fields as the official phone app).
 */
@Composable
fun SetupScreen(
    state: SetupUiState,
    resolverField: TextFieldState,
    clientField: TextFieldState,
    onConfigure: () -> Unit,
) {
    var showAbout by rememberSaveable { mutableStateOf(false) }
    val resolverFocus = remember { FocusRequester() }
    val clientFocus = remember { FocusRequester() }
    val configureFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) { resolverFocus.requestFocus() }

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
                    verticalArrangement = Arrangement.spacedBy(20.dp),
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
                    Spacer(Modifier.height(4.dp))
                    PrimaryButton(
                        text = stringResource(R.string.action_configure),
                        onClick = onConfigure,
                        modifier = Modifier.focusRequester(configureFocus),
                    )
                    state.readyConfig?.let { ReadyBanner(it) }
                }
            }
        }

        RoundIconButton(
            icon = Icons.Outlined.Info,
            contentDescription = stringResource(R.string.action_about),
            onClick = { showAbout = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 40.dp, bottom = 28.dp),
        )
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
private fun ReadyBanner(config: ReadyConfig) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(24.dp))
        Text(
            text = if (config.clientName != null) {
                stringResource(R.string.setup_ready_with_client, config.resolverId, config.clientName)
            } else {
                stringResource(R.string.setup_ready, config.resolverId)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = Mist,
        )
    }
}

@Preview(device = "id:tv_1080p")
@Composable
private fun SetupScreenPreview() {
    ControlDQSTheme {
        SetupScreen(
            state = SetupUiState(readyConfig = ReadyConfig("x-hagezi-ultimate", "TREX-ULTIMATE")),
            resolverField = TextFieldState("x-hagezi-ultimate"),
            clientField = TextFieldState("TREX-ULTIMATE"),
            onConfigure = {},
        )
    }
}
