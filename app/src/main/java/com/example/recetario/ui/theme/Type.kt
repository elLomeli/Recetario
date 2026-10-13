package com.example.recetario.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.recetario.R

val LoraFamily = FontFamily(Font(R.font.lora_semibold, FontWeight.SemiBold))

val NunitoSansFamily = FontFamily(
    Font(R.font.nunito_sans_regular, FontWeight.Normal),
    Font(R.font.nunito_sans_semibold, FontWeight.SemiBold),
    Font(R.font.nunito_sans_bold, FontWeight.Bold),
)

private val defaults = Typography()

private fun TextStyle.serif() = copy(fontFamily = LoraFamily, fontWeight = FontWeight.SemiBold)

private fun TextStyle.sans(weight: FontWeight) = copy(fontFamily = NunitoSansFamily, fontWeight = weight)

val CaveatFamily = FontFamily(Font(R.font.caveat_semibold, FontWeight.SemiBold))

val HandwrittenTextStyle = TextStyle(
    fontFamily = CaveatFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 24.sp,
    lineHeight = 30.sp,
)

val HandwrittenSignatureTextStyle = HandwrittenTextStyle.copy(fontSize = 30.sp, lineHeight = 36.sp)

val HandwrittenNumberTextStyle = HandwrittenTextStyle.copy(fontSize = 36.sp, lineHeight = 36.sp)

val HandwrittenLargeNumberTextStyle = HandwrittenTextStyle.copy(fontSize = 72.sp, lineHeight = 72.sp)

val CookingStepTextStyle = TextStyle(
    fontFamily = NunitoSansFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 28.sp,
    lineHeight = 40.sp,
)

val CookingStepLargeTextStyle = TextStyle(
    fontFamily = NunitoSansFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 36.sp,
    lineHeight = 50.sp,
)

val CookingIngredientTextStyle = TextStyle(
    fontFamily = NunitoSansFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 24.sp,
    lineHeight = 32.sp,
)

val RecetarioTypography = Typography(
    displayLarge = defaults.displayLarge.serif(),
    displayMedium = defaults.displayMedium.serif(),
    displaySmall = defaults.displaySmall.serif(),
    headlineLarge = defaults.headlineLarge.serif(),
    headlineMedium = defaults.headlineMedium.serif(),
    headlineSmall = defaults.headlineSmall.serif(),
    titleLarge = defaults.titleLarge.serif(),
    titleMedium = defaults.titleMedium.sans(FontWeight.SemiBold),
    titleSmall = defaults.titleSmall.sans(FontWeight.SemiBold),
    bodyLarge = defaults.bodyLarge.sans(FontWeight.Normal),
    bodyMedium = defaults.bodyMedium.sans(FontWeight.Normal),
    bodySmall = defaults.bodySmall.sans(FontWeight.Normal),
    labelLarge = defaults.labelLarge.sans(FontWeight.SemiBold),
    labelMedium = defaults.labelMedium.sans(FontWeight.SemiBold),
    labelSmall = defaults.labelSmall.sans(FontWeight.SemiBold),
)
