package com.hatcorp.controldqs.prefs

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.hatcorp.controldqs.R
import com.hatcorp.controldqs.ui.components.AppBackground
import com.hatcorp.controldqs.ui.components.SecondaryButton
import com.hatcorp.controldqs.ui.theme.Mist
import com.hatcorp.controldqs.ui.theme.Navy800

/** The tail of ctrld's own log file, for troubleshooting (and for bug reports). */
@Composable
fun EngineLogScreen(
    lines: List<String>?,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
) {
    AppBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 64.dp, vertical = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScreenHeader(
                    title = stringResource(R.string.prefs_engine_log),
                    subtitle = stringResource(R.string.engine_log_subtitle),
                    onBack = onBack,
                    modifier = Modifier.weight(1f),
                )
                SecondaryButton(
                    text = stringResource(R.string.action_refresh),
                    onClick = onRefresh,
                    modifier = Modifier.width(180.dp),
                )
            }
            when {
                lines == null -> Unit // loading
                lines.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.engine_log_empty), style = MaterialTheme.typography.titleMedium, color = Mist)
                }
                else -> {
                    val listState = rememberLazyListState()
                    // Start at the newest line.
                    LaunchedEffect(lines.size) { listState.scrollToItem(lines.lastIndex) }
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(lines) { _, line -> LogLine(line) }
                    }
                }
            }
        }
    }
}

@Composable
private fun LogLine(line: String) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Text(
        text = line,
        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
        color = if (focused) Color.White else Mist,
        modifier = Modifier
            .fillMaxWidth()
            .background(if (focused) Navy800 else Color.Transparent)
            .focusable(interactionSource = interaction)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}
