package io.github.jonassjoh.kronaby.android.ui.designsystem

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import io.github.jonassjoh.kronaby.android.R

@OptIn(ExperimentalTextApi::class)
internal val NavigationFont = FontFamily(
    Font(
        R.font.hanken_grotesk,
        weight = FontWeight.Light,
        variationSettings = FontVariation.Settings(FontVariation.weight(300)),
    ),
    Font(
        R.font.hanken_grotesk,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
)

internal val NavigationTitleStyle = TextStyle(
    fontFamily = NavigationFont,
    fontWeight = FontWeight.Light,
    fontSize = 19.sp,
    lineHeight = 28.sp,
    letterSpacing = 3.8.sp,
    textAlign = TextAlign.Center,
)
