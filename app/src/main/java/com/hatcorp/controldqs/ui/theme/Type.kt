package com.hatcorp.controldqs.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.tv.material3.Typography
import com.hatcorp.controldqs.R

/** Plus Jakarta Sans (SIL OFL 1.1), bundled as one variable font file. */
private fun jakarta(weight: Int) = Font(
    resId = R.font.plus_jakarta_sans,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val PlusJakartaSans = FontFamily(
    jakarta(400),
    jakarta(500),
    jakarta(600),
    jakarta(700),
    jakarta(800),
)

private fun TextStyle.jakarta() = copy(fontFamily = PlusJakartaSans)

private val Base = Typography()

val AppTypography = Typography(
    displayLarge = Base.displayLarge.jakarta(),
    displayMedium = Base.displayMedium.jakarta(),
    displaySmall = Base.displaySmall.jakarta(),
    headlineLarge = Base.headlineLarge.jakarta(),
    headlineMedium = Base.headlineMedium.jakarta(),
    headlineSmall = Base.headlineSmall.jakarta(),
    titleLarge = Base.titleLarge.jakarta(),
    titleMedium = Base.titleMedium.jakarta(),
    titleSmall = Base.titleSmall.jakarta(),
    bodyLarge = Base.bodyLarge.jakarta(),
    bodyMedium = Base.bodyMedium.jakarta(),
    bodySmall = Base.bodySmall.jakarta(),
    labelLarge = Base.labelLarge.jakarta(),
    labelMedium = Base.labelMedium.jakarta(),
    labelSmall = Base.labelSmall.jakarta(),
)
