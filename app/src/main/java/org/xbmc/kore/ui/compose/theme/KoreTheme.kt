/*
 * Copyright 2026 XBMC Foundation. All rights reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *    http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
@file:SuppressLint("RestrictedApi")

package org.xbmc.kore.ui.compose.theme

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceManager
import com.google.android.material.color.utilities.DynamicScheme
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.MaterialDynamicColors
import com.google.android.material.color.utilities.SchemeTonalSpot
import org.xbmc.kore.R
import org.xbmc.kore.Settings

/**
 * The user's theme choice, from the same preferences the rest of the app uses
 */
data class ThemePreference(val color: String, val variant: String) {
    companion object {
        fun read(context: Context): ThemePreference {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return ThemePreference(
                prefs.getString(Settings.KEY_PREF_THEME_COLOR, Settings.DEFAULT_PREF_THEME_COLOR)!!,
                prefs.getString(Settings.KEY_PREF_THEME_VARIANT, Settings.DEFAULT_PREF_THEME_VARIANT)!!
            )
        }
    }
}

/**
 * Kore's Material 3 Expressive theme. Each Kore theme color generates a complete Material color scheme (including
 * the surface container roles) from its primary color, and "System colors" uses Dynamic Color where available.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun KoreTheme(
    preference: ThemePreference = ThemePreference.read(LocalContext.current),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val dark = when (preference.variant) {
        Settings.THEME_VARIANT_LIGHT -> false
        Settings.THEME_VARIANT_DARK -> true
        else -> isSystemInDarkTheme()
    }
    val colorScheme = remember(preference, dark) { koreColorScheme(context, preference.color, dark) }

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(),
        content = content
    )
}

fun isDarkTheme(context: Context, preference: ThemePreference): Boolean = when (preference.variant) {
    Settings.THEME_VARIANT_LIGHT -> false
    Settings.THEME_VARIANT_DARK -> true
    else -> (context.resources.configuration.uiMode and
             android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
}

private fun koreColorScheme(context: Context, themeColor: String, dark: Boolean): ColorScheme {
    if (themeColor == Settings.THEME_COLOR_SYSTEM && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        return if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
    val seedRes = when (themeColor) {
        Settings.THEME_COLOR_YELLOW -> R.color.theme_kore_yellow_light_primary
        Settings.THEME_COLOR_PURPLE -> R.color.theme_kore_purple_light_primary
        Settings.THEME_COLOR_GREEN -> R.color.theme_kore_green_light_primary
        else -> R.color.theme_kore_light_primary
    }
    val scheme = SchemeTonalSpot(Hct.fromInt(ContextCompat.getColor(context, seedRes)), dark, 0.0)
    return scheme.toColorScheme(dark)
}

private fun DynamicScheme.toColorScheme(dark: Boolean): ColorScheme {
    val c = MaterialDynamicColors()
    fun role(color: com.google.android.material.color.utilities.DynamicColor) = Color(color.getArgb(this))
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = role(c.primary()),
        onPrimary = role(c.onPrimary()),
        primaryContainer = role(c.primaryContainer()),
        onPrimaryContainer = role(c.onPrimaryContainer()),
        inversePrimary = role(c.inversePrimary()),
        secondary = role(c.secondary()),
        onSecondary = role(c.onSecondary()),
        secondaryContainer = role(c.secondaryContainer()),
        onSecondaryContainer = role(c.onSecondaryContainer()),
        tertiary = role(c.tertiary()),
        onTertiary = role(c.onTertiary()),
        tertiaryContainer = role(c.tertiaryContainer()),
        onTertiaryContainer = role(c.onTertiaryContainer()),
        background = role(c.background()),
        onBackground = role(c.onBackground()),
        surface = role(c.surface()),
        onSurface = role(c.onSurface()),
        surfaceVariant = role(c.surfaceVariant()),
        onSurfaceVariant = role(c.onSurfaceVariant()),
        surfaceTint = role(c.surfaceTint()),
        inverseSurface = role(c.inverseSurface()),
        inverseOnSurface = role(c.inverseOnSurface()),
        error = role(c.error()),
        onError = role(c.onError()),
        errorContainer = role(c.errorContainer()),
        onErrorContainer = role(c.onErrorContainer()),
        outline = role(c.outline()),
        outlineVariant = role(c.outlineVariant()),
        scrim = role(c.scrim()),
        surfaceBright = role(c.surfaceBright()),
        surfaceDim = role(c.surfaceDim()),
        surfaceContainerLowest = role(c.surfaceContainerLowest()),
        surfaceContainerLow = role(c.surfaceContainerLow()),
        surfaceContainer = role(c.surfaceContainer()),
        surfaceContainerHigh = role(c.surfaceContainerHigh()),
        surfaceContainerHighest = role(c.surfaceContainerHighest()),
    )
}
