package com.hatcorp.controldqs.prefs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.hatcorp.controldqs.R
import com.hatcorp.controldqs.net.DnsMessages
import com.hatcorp.controldqs.ui.components.AppBackground
import com.hatcorp.controldqs.ui.theme.ErrorRed
import com.hatcorp.controldqs.ui.theme.Mist
import com.hatcorp.controldqs.ui.theme.Navy800
import com.hatcorp.controldqs.ui.theme.SuccessGreen
import com.hatcorp.controldqs.ui.theme.Violet300
import com.hatcorp.controldqs.vpn.QueryRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The last few hundred DNS lookups the TV made, newest first, with whether Control D blocked them.
 * Kept in memory only.
 */
@Composable
fun ActivityScreen(
    records: List<QueryRecord>,
    total: Long,
    blocked: Long,
    onBack: () -> Unit,
) {
    val percent = if (total > 0) (blocked * 100 / total) else 0
    AppBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 64.dp, vertical = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ScreenHeader(
                title = stringResource(R.string.prefs_activity),
                subtitle = stringResource(R.string.activity_summary, total, blocked, percent),
                onBack = onBack,
            )
            if (records.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.activity_empty), style = MaterialTheme.typography.titleMedium, color = Mist)
                }
            } else {
                val format = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(records) { record ->
                        ActivityRow(record, format.format(Date(record.timeMillis)))
                    }
                }
                Text(stringResource(R.string.activity_privacy), style = MaterialTheme.typography.bodySmall, color = Mist)
            }
        }
    }
}

@Composable
private fun ActivityRow(record: QueryRecord, time: String) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Navy800, RoundedCornerShape(12.dp))
            .then(if (focused) Modifier.border(2.dp, Violet300, RoundedCornerShape(12.dp)) else Modifier)
            .focusable(interactionSource = interaction)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(time, style = MaterialTheme.typography.bodyMedium, color = Mist, modifier = Modifier.width(90.dp))
        Text(
            record.name,
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(typeLabel(record.type), style = MaterialTheme.typography.bodySmall, color = Mist, modifier = Modifier.width(60.dp))
        OutcomeChip(record.outcome)
    }
}

@Composable
private fun OutcomeChip(outcome: DnsMessages.Outcome) {
    val (label, color) = when (outcome) {
        DnsMessages.Outcome.Blocked -> stringResource(R.string.outcome_blocked) to ErrorRed
        DnsMessages.Outcome.Allowed -> stringResource(R.string.outcome_allowed) to SuccessGreen
        DnsMessages.Outcome.NotFound -> stringResource(R.string.outcome_not_found) to Mist
        DnsMessages.Outcome.Failed -> stringResource(R.string.outcome_failed) to Violet300
    }
    Text(
        label,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        modifier = Modifier
            .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .width(80.dp),
        maxLines = 1,
    )
}

private fun typeLabel(type: Int) = when (type) {
    1 -> "A"
    28 -> "AAAA"
    5 -> "CNAME"
    12 -> "PTR"
    15 -> "MX"
    16 -> "TXT"
    33 -> "SRV"
    65 -> "HTTPS"
    else -> if (type > 0) "#$type" else ""
}
