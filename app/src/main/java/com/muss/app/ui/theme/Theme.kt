package com.muss.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.muss.app.core.model.AppModule

object MussColors {
    // MUSS PRO (Blue theme from index.html)
    val ProBgLight = Color(0xFFF3F7FF)
    val ProSurfaceLight = Color(0xFFFFFFFF)
    val ProSurface2Light = Color(0xFFE6EEFB)
    val ProFgLight = Color(0xFF0B1B33)
    val ProMutedLight = Color(0xFF586A86)
    val ProLineLight = Color(0xFFD3E0F4)
    val ProAccentLight = Color(0xFF0A66E8)

    val ProBgDark = Color(0xFF04142B)
    val ProSurfaceDark = Color(0xFF0A2147)
    val ProSurface2Dark = Color(0xFF102A56)
    val ProFgDark = Color(0xFFE8F0FF)
    val ProAccentDark = Color(0xFF4D94FF)

    // Debt Ledger & Admin (Teal theme from app.html & admin.html)
    val DebtBgLight = Color(0xFFF2F5F4)
    val DebtSurfaceLight = Color(0xFFFFFFFF)
    val DebtSurface2Light = Color(0xFFE8EEEC)
    val DebtFgLight = Color(0xFF122022)
    val DebtAccentLight = Color(0xFF0B5D54)

    val DebtBgDark = Color(0xFF0E1516)
    val DebtSurfaceDark = Color(0xFF162022)
    val DebtSurface2Dark = Color(0xFF1D2A2C)
    val DebtFgDark = Color(0xFFE9F0EE)
    val DebtAccentDark = Color(0xFF5FD0B8)

    // MUSS STORE (Ink Navy & Saffron theme from store.html)
    val StoreBgLight = Color(0xFFF4F5F2)
    val StoreSurfaceLight = Color(0xFFFFFFFF)
    val StoreSurface2Light = Color(0xFFECEEE9)
    val StoreFgLight = Color(0xFF14181C)
    val StoreAccentLight = Color(0xFF1C2A52)
    val StoreHotLight = Color(0xFFC9731B)

    val StoreBgDark = Color(0xFF0F1317)
    val StoreSurfaceDark = Color(0xFF171C22)
    val StoreSurface2Dark = Color(0xFF1F262E)
    val StoreFgDark = Color(0xFFEEF1EF)
    val StoreAccentDark = Color(0xFFE9B160)

    // Semantic colors
    val GoodLight = Color(0xFF17794A)
    val GoodSoftLight = Color(0xFFDCF1E4)
    val WarnLight = Color(0xFF9A5F00)
    val WarnSoftLight = Color(0xFFFAEDD0)
    val BadLight = Color(0xFFB4291E)
    val BadSoftLight = Color(0xFFF8E0DD)
    val WhatsAppGreen = Color(0xFF1F9D57)

    val GoodDark = Color(0xFF52C98A)
    val BadDark = Color(0xFFF08073)
    val WarnDark = Color(0xFFE8B04A)
}

@Composable
fun MussTheme(
    module: AppModule = AppModule.HUB,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val scheme = when (module) {
        AppModule.DEBT, AppModule.ADMIN -> if (darkTheme) {
            darkColorScheme(
                primary = MussColors.DebtAccentDark,
                onPrimary = Color(0xFF06211C),
                background = MussColors.DebtBgDark,
                onBackground = MussColors.DebtFgDark,
                surface = MussColors.DebtSurfaceDark,
                onSurface = MussColors.DebtFgDark,
                surfaceVariant = MussColors.DebtSurface2Dark,
                secondary = MussColors.DebtAccentDark,
                error = MussColors.BadDark
            )
        } else {
            lightColorScheme(
                primary = MussColors.DebtAccentLight,
                onPrimary = Color.White,
                background = MussColors.DebtBgLight,
                onBackground = MussColors.DebtFgLight,
                surface = MussColors.DebtSurfaceLight,
                onSurface = MussColors.DebtFgLight,
                surfaceVariant = MussColors.DebtSurface2Light,
                secondary = MussColors.DebtAccentLight,
                error = MussColors.BadLight
            )
        }

        AppModule.STORE -> if (darkTheme) {
            darkColorScheme(
                primary = MussColors.StoreAccentDark,
                onPrimary = Color(0xFF16110A),
                background = MussColors.StoreBgDark,
                onBackground = MussColors.StoreFgDark,
                surface = MussColors.StoreSurfaceDark,
                onSurface = MussColors.StoreFgDark,
                surfaceVariant = MussColors.StoreSurface2Dark,
                secondary = MussColors.StoreHotLight,
                error = MussColors.BadDark
            )
        } else {
            lightColorScheme(
                primary = MussColors.StoreAccentLight,
                onPrimary = Color.White,
                background = MussColors.StoreBgLight,
                onBackground = MussColors.StoreFgLight,
                surface = MussColors.StoreSurfaceLight,
                onSurface = MussColors.StoreFgLight,
                surfaceVariant = MussColors.StoreSurface2Light,
                secondary = MussColors.StoreHotLight,
                error = MussColors.BadLight
            )
        }

        else -> if (darkTheme) {
            darkColorScheme(
                primary = MussColors.ProAccentDark,
                onPrimary = Color(0xFF021E45),
                background = MussColors.ProBgDark,
                onBackground = MussColors.ProFgDark,
                surface = MussColors.ProSurfaceDark,
                onSurface = MussColors.ProFgDark,
                surfaceVariant = MussColors.ProSurface2Dark,
                secondary = MussColors.ProAccentDark,
                error = MussColors.BadDark
            )
        } else {
            lightColorScheme(
                primary = MussColors.ProAccentLight,
                onPrimary = Color.White,
                background = MussColors.ProBgLight,
                onBackground = MussColors.ProFgLight,
                surface = MussColors.ProSurfaceLight,
                onSurface = MussColors.ProFgLight,
                surfaceVariant = MussColors.ProSurface2Light,
                secondary = MussColors.ProAccentLight,
                error = MussColors.BadLight
            )
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = scheme,
            content = content
        )
    }
}
