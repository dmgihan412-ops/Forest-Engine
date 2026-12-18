package com.example.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.Shapes
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

private val StcDarkColorScheme = darkColorScheme(
    primary = EmeraldButton,
    onPrimary = Color.White,
    primaryContainer = DesignCardInner,
    onPrimaryContainer = Color(0xFFD1FAE5),
    secondary = NavSkyBlue,
    onSecondary = Color.White,
    secondaryContainer = NavSkySoft,
    onSecondaryContainer = TextOnDarkPrimary,
    tertiary = AmberGold,
    onTertiary = Color.White,
    tertiaryContainer = AmberSoftBg,
    onTertiaryContainer = AmberDarkText,
    background = MidnightNavyBg,
    onBackground = TextOnDarkPrimary,
    surface = CardDarkSurface,
    onSurface = TextOnDarkPrimary,
    surfaceVariant = FieldDarkSurface,
    onSurfaceVariant = TextOnDarkSecondary,
    surfaceContainerHigh = FieldDarkSurface,
    surfaceContainerHighest = FieldDarkSurface,
    outline = CardDarkBorder,
    outlineVariant = Color(0xFF263348),
    error = AlertRed,
    onError = Color.White,
    errorContainer = AlertRedSoft,
    onErrorContainer = Color(0xFFFECACA)
)

val StcShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp)
)

/**
 * Provides immediate spring press-down scale and subtle dim feedback without consuming clicks,
 * ensuring every interactive button/chip gives unmistakable tactile press confirmation.
 */
fun Modifier.tactilePress(
    enabled: Boolean = true,
    pressedScale: Float = 0.94f
): Modifier = composed {
    if (!enabled) return@composed this
    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "tactile_scale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            alpha = if (isPressed) 0.88f else 1f
        }
        .pointerInput(enabled) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                isPressed = true
                waitForUpOrCancellation()
                isPressed = false
            }
        }
}

/**
 * Shared dark input field colors matching the slate input boxes in the reference design.
 */
@Composable
fun stcTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = FieldDarkSurface,
    unfocusedContainerColor = FieldDarkSurface,
    disabledContainerColor = Color(0xFF161E2C),
    focusedTextColor = TextOnDarkPrimary,
    unfocusedTextColor = TextOnDarkPrimary,
    disabledTextColor = TextOnDarkMuted,
    focusedBorderColor = EmeraldButton,
    unfocusedBorderColor = CardDarkBorder,
    disabledBorderColor = Color(0xFF263348),
    focusedLabelColor = ForestMintBorder,
    unfocusedLabelColor = TextOnDarkSecondary,
    disabledLabelColor = TextOnDarkMuted,
    focusedPlaceholderColor = TextOnDarkMuted,
    unfocusedPlaceholderColor = TextOnDarkMuted,
    cursorColor = EmeraldButton
)

/**
 * High-contrast FilterChip colors so every tab/chip remains clearly visible in both states.
 */
@Composable
fun stcFilterChipColors(
    selectedColor: Color = EmeraldButton,
    unselectedColor: Color = FieldDarkSurface
): SelectableChipColors = FilterChipDefaults.filterChipColors(
    selectedContainerColor = selectedColor,
    selectedLabelColor = Color.White,
    selectedLeadingIconColor = Color.White,
    containerColor = unselectedColor,
    labelColor = TextOnDarkPrimary,
    iconColor = TextOnDarkSecondary
)

@Composable
fun stcFilterChipBorder(selected: Boolean): BorderStroke = BorderStroke(
    width = 1.dp,
    color = if (selected) ForestMintBorder.copy(alpha = 0.7f) else CardDarkBorder
)

@Composable
fun StcForestryTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = StcDarkColorScheme,
        typography = AppTypography,
        shapes = StcShapes,
        content = content
    )
}
