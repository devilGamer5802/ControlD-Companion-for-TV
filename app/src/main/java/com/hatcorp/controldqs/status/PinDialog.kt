package com.hatcorp.controldqs.status

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.hatcorp.controldqs.R
import com.hatcorp.controldqs.ui.components.PrimaryButton
import com.hatcorp.controldqs.ui.components.SecondaryButton
import com.hatcorp.controldqs.ui.components.TvTextField
import com.hatcorp.controldqs.ui.theme.Mist
import com.hatcorp.controldqs.ui.theme.Navy900

/**
 * Asks for the Control D deactivation PIN. ctrld refuses to stop without it when the
 * device has one set in the Control D dashboard.
 */
@Composable
fun PinDialog(
    pinField: TextFieldState,
    wrongPin: Boolean,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val fieldFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { fieldFocus.requestFocus() }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            colors = SurfaceDefaults.colors(containerColor = Navy900),
            modifier = Modifier.width(560.dp),
        ) {
            Column(modifier = Modifier.padding(36.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.pin_title), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(R.string.pin_body), style = MaterialTheme.typography.bodyMedium, color = Mist)
                TvTextField(
                    state = pinField,
                    label = stringResource(R.string.pin_label),
                    placeholder = "••••",
                    leadingIcon = painterResource(R.drawable.ic_key),
                    secure = true,
                    keyboardType = KeyboardType.NumberPassword,
                    inputTransformation = InputTransformation.maxLengthTrim(12),
                    imeAction = ImeAction.Done,
                    isError = wrongPin,
                    supportingText = if (wrongPin) stringResource(R.string.pin_wrong) else null,
                    focusRequester = fieldFocus,
                    onImeAction = onSubmit,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    PrimaryButton(
                        text = stringResource(R.string.action_disconnect),
                        onClick = onSubmit,
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryButton(
                        text = stringResource(R.string.action_cancel),
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        height = 60.dp,
                    )
                }
            }
        }
    }
}
