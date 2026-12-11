package com.hatcorp.controldqs.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.hatcorp.controldqs.BuildConfig
import com.hatcorp.controldqs.R
import com.hatcorp.controldqs.engine.CtrldEngine
import com.hatcorp.controldqs.ui.components.PrimaryButton
import com.hatcorp.controldqs.ui.theme.Mist
import com.hatcorp.controldqs.ui.theme.Navy900
import com.hatcorp.controldqs.ui.theme.Violet300

@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    val closeFocus = remember { FocusRequester() }
    val engineLoaded = remember { CtrldEngine.isAvailable() }
    LaunchedEffect(Unit) { closeFocus.requestFocus() }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            colors = SurfaceDefaults.colors(containerColor = Navy900),
            modifier = Modifier.width(560.dp),
        ) {
            Column(
                modifier = Modifier.padding(36.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
                Text(
                    stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Violet300,
                )
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.about_body), style = MaterialTheme.typography.bodyMedium, color = Mist)
                Text(stringResource(R.string.about_source), style = MaterialTheme.typography.bodyMedium, color = Mist)
                Text(
                    stringResource(
                        R.string.about_engine,
                        BuildConfig.CTRLD_VERSION,
                        stringResource(if (engineLoaded) R.string.about_engine_ready else R.string.about_engine_missing),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Mist,
                )
                Text(stringResource(R.string.about_licenses), style = MaterialTheme.typography.bodySmall, color = Mist)
                Spacer(Modifier.height(12.dp))
                PrimaryButton(
                    text = stringResource(R.string.action_close),
                    onClick = onDismiss,
                    modifier = Modifier.focusRequester(closeFocus),
                )
            }
        }
    }
}
