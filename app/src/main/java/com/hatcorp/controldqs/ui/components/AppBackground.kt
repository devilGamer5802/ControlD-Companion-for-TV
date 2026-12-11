package com.hatcorp.controldqs.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import com.hatcorp.controldqs.ui.theme.Navy900
import com.hatcorp.controldqs.ui.theme.Navy950
import com.hatcorp.controldqs.ui.theme.Violet500

/** Deep navy gradient with a soft violet sweep across the screen. */
@Composable
fun AppBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(Brush.verticalGradient(listOf(Navy900, Navy950)))

                val sweep = Path().apply {
                    moveTo(-size.width * 0.05f, size.height * 1.00f)
                    cubicTo(
                        size.width * 0.30f, size.height * 0.88f,
                        size.width * 0.55f, size.height * 1.02f,
                        size.width * 1.05f, size.height * 0.90f,
                    )
                }
                drawPath(
                    path = sweep,
                    brush = Brush.horizontalGradient(
                        listOf(Violet500.copy(alpha = 0.7f), Violet500.copy(alpha = 0.05f)),
                    ),
                    style = Stroke(width = size.minDimension * 0.006f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Violet500.copy(alpha = 0.16f), Color.Transparent),
                        center = Offset(size.width * 0.78f, size.height * 0.55f),
                        radius = size.minDimension * 0.7f,
                    ),
                    radius = size.minDimension * 0.7f,
                    center = Offset(size.width * 0.78f, size.height * 0.55f),
                )
            },
    ) {
        // Text placed straight on the background (not inside a Surface) should be light, not black.
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            content()
        }
    }
}
