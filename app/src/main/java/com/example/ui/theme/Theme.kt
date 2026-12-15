package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class CardPayExtendedColors(
    val paid: Color,
    val onPaid: Color,
    val paidContainer: Color,
    val partial: Color,
    val onPartial: Color,
    val partialContainer: Color,
    val overdue: Color,
    val onOverdue: Color,
    val overdueContainer: Color,
    val unpaid: Color,
    val unpaidContainer: Color,
    val navyBannerStart: Color,
    val navyBannerEnd: Color
)

val LocalCardPayColors = staticCompositionLocalOf {
    CardPayExtendedColors(
        paid = PaidGreen,
        onPaid = Color.White,
        paidContainer = PaidGreenContainer,
        partial = PartialOrange,
        onPartial = Color.White,
        partialContainer = PartialOrangeContainer,
        overdue = OverdueRed,
        onOverdue = Color.White,
        overdueContainer = OverdueRedContainer,
        unpaid = UnpaidSlate,
        unpaidContainer = UnpaidSlateContainer,
        navyBannerStart = NavyPrimary,
        navyBannerEnd = NavyPrimaryContainer
    )
}

private val CardPayLightColorScheme = lightColorScheme(
    primary = NavyPrimary,
    onPrimary = Color.White,
    primaryContainer = NavyPrimaryContainer,
    onPrimaryContainer = Color.White,
    secondary = PaidGreen,
    onSecondary = Color.White,
    secondaryContainer = PaidGreenContainer,
    onSecondaryContainer = PaidGreen,
    tertiary = PartialOrange,
    onTertiary = Color.White,
    tertiaryContainer = PartialOrangeContainer,
    onTertiaryContainer = PartialOrange,
    error = OverdueRed,
    onError = Color.White,
    errorContainer = OverdueRedContainer,
    onErrorContainer = OverdueRed,
    background = LightBackground,
    onBackground = TextPrimaryLight,
    surface = LightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = TextSecondaryLight,
    outline = LightOutline,
    outlineVariant = LightOutline
)

private val CardPayDarkColorScheme = darkColorScheme(
    primary = Color(0xFF5B9BFF),
    onPrimary = NavyDarkSurface,
    primaryContainer = NavyPrimaryContainer,
    onPrimaryContainer = Color.White,
    secondary = Color(0xFF34D399),
    onSecondary = NavyDarkSurface,
    secondaryContainer = PaidGreenDarkContainer,
    onSecondaryContainer = Color(0xFF6EE7B7),
    tertiary = Color(0xFFFBBF24),
    onTertiary = NavyDarkSurface,
    tertiaryContainer = PartialOrangeDarkContainer,
    onTertiaryContainer = Color(0xFFFCD34D),
    error = Color(0xFFF87171),
    onError = NavyDarkSurface,
    errorContainer = OverdueRedDarkContainer,
    onErrorContainer = Color(0xFFFCA5A5),
    background = DarkBackground,
    onBackground = TextPrimaryDark,
    surface = DarkSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = TextSecondaryDark,
    outline = DarkOutline,
    outlineVariant = DarkOutline
)

val CardPayShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CardPayTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) CardPayDarkColorScheme else CardPayLightColorScheme
    val extendedColors = if (darkTheme) {
        CardPayExtendedColors(
            paid = Color(0xFF34D399),
            onPaid = NavyDarkSurface,
            paidContainer = PaidGreenDarkContainer,
            partial = Color(0xFFF59E0B),
            onPartial = NavyDarkSurface,
            partialContainer = PartialOrangeDarkContainer,
            overdue = Color(0xFFF87171),
            onOverdue = NavyDarkSurface,
            overdueContainer = OverdueRedDarkContainer,
            unpaid = TextSecondaryDark,
            unpaidContainer = UnpaidSlateDarkContainer,
            navyBannerStart = NavyDarkCard,
            navyBannerEnd = NavyDarkElevated
        )
    } else {
        CardPayExtendedColors(
            paid = PaidGreen,
            onPaid = Color.White,
            paidContainer = PaidGreenContainer,
            partial = PartialOrange,
            onPartial = Color.White,
            partialContainer = PartialOrangeContainer,
            overdue = OverdueRed,
            onOverdue = Color.White,
            overdueContainer = OverdueRedContainer,
            unpaid = UnpaidSlate,
            unpaidContainer = UnpaidSlateContainer,
            navyBannerStart = NavyPrimary,
            navyBannerEnd = NavyPrimaryContainer
        )
    }

    CompositionLocalProvider(LocalCardPayColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CardPayTypography,
            shapes = CardPayShapes,
            content = content
        )
    }
}
