package com.hatcorp.controldqs.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.IconButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.hatcorp.controldqs.ui.theme.Mist
import com.hatcorp.controldqs.ui.theme.Navy700
import com.hatcorp.controldqs.ui.theme.Navy800
import com.hatcorp.controldqs.ui.theme.Outline
import com.hatcorp.controldqs.ui.theme.Violet300
import com.hatcorp.controldqs.ui.theme.Violet400
import com.hatcorp.controldqs.ui.theme.Violet500

/** Big pill button used for the main action on a screen ("Configure"). */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .height(60.dp),
        shape = ButtonDefaults.shape(CircleShape),
        colors = ButtonDefaults.colors(
            containerColor = Violet500,
            contentColor = Color.White,
            focusedContainerColor = Violet400,
            focusedContentColor = Color.White,
            pressedContainerColor = Violet500,
            disabledContainerColor = Navy700,
            disabledContentColor = Mist,
        ),
        glow = ButtonDefaults.glow(focusedGlow = Glow(elevationColor = Violet500, elevation = 12.dp)),
        scale = ButtonDefaults.scale(focusedScale = 1.04f),
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(text = text, style = MaterialTheme.typography.titleLarge, maxLines = 1, softWrap = false)
        }
    }
}

/** Dark pill button for secondary actions. */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    height: Dp = 56.dp,
) {
    Button(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        shape = ButtonDefaults.shape(CircleShape),
        colors = ButtonDefaults.colors(
            containerColor = Navy800,
            contentColor = Color.White,
            focusedContainerColor = Navy700,
            focusedContentColor = Color.White,
        ),
        border = ButtonDefaults.border(
            border = Border(BorderStroke(1.dp, Outline)),
            focusedBorder = Border(BorderStroke(2.dp, Violet300)),
        ),
        scale = ButtonDefaults.scale(focusedScale = 1.03f),
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
            Text(text = text, style = MaterialTheme.typography.titleSmall, maxLines = 1, softWrap = false)
        }
    }
}

/** Round icon button, like the gear / info buttons in the corners of the official app. */
@Composable
fun RoundIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier.size(56.dp),
        shape = IconButtonDefaults.shape(CircleShape),
        colors = IconButtonDefaults.colors(
            containerColor = Navy800,
            contentColor = Color.White,
            focusedContainerColor = Violet500,
            focusedContentColor = Color.White,
        ),
        border = IconButtonDefaults.border(
            border = Border(BorderStroke(1.dp, Outline)),
            focusedBorder = Border(BorderStroke(2.dp, Violet300)),
        ),
    ) {
        Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(26.dp))
    }
}
