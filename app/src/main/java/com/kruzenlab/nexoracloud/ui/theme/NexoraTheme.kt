package com.kruzenlab.nexoracloud.ui.theme

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kruzenlab.nexoracloud.data.local.LocalFileDatabase
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ThemePreferences(
    val themeName: LavenderThemeName = LavenderThemeName.Ocean,
    val appStyle: AppStyle = AppStyle.System,
    val surfaceAlpha: Float = 0.72f,
    val backdropBlurDp: Float = 12f,
    val backdropDimAlpha: Float = 0.36f,
    val wallpaperPath: String = "",
    val wallpaperScale: WallpaperScale = WallpaperScale.Crop,
    val contrastMode: ContrastMode = ContrastMode.Auto
) {
    val hasWallpaper: Boolean
        get() = wallpaperPath.isNotBlank() && File(wallpaperPath).isFile

    val isGlassActive: Boolean
        get() = appStyle == AppStyle.Transparent || hasWallpaper
}

@Immutable
data class NexoraExtendedColors(
    val palette: LavenderPalette,
    val isDark: Boolean,
    val isNight: Boolean,
    val isTransparent: Boolean,
    val hasWallpaper: Boolean,
    val cardSurface: Color,
    val cardSurfaceElevated: Color,
    val navBarSurface: Color,
    val hairlineBorder: Color,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color
)

val LocalNexoraColors = staticCompositionLocalOf {
    buildExtendedColors(LavenderPalettes.Ocean.light, isDark = false, isNight = false, prefs = ThemePreferences())
}

object ThemeSettingsStore {
    fun load(db: LocalFileDatabase): ThemePreferences = ThemePreferences(
        themeName = LavenderThemeName.fromString(db.getSetting(LocalFileDatabase.SETTING_THEME_NAME, LavenderThemeName.Ocean.name)),
        appStyle = AppStyle.fromString(db.getSetting(LocalFileDatabase.SETTING_APP_STYLE, AppStyle.System.name)),
        surfaceAlpha = db.getSetting(LocalFileDatabase.SETTING_SURFACE_ALPHA, "0.72").toFloatOrNull()?.coerceIn(0.15f, 0.95f) ?: 0.72f,
        backdropBlurDp = db.getSetting(LocalFileDatabase.SETTING_BACKDROP_BLUR_DP, "12").toFloatOrNull()?.coerceIn(0f, 32f) ?: 12f,
        backdropDimAlpha = db.getSetting(LocalFileDatabase.SETTING_BACKDROP_DIM_ALPHA, "0.36").toFloatOrNull()?.coerceIn(0f, 0.85f) ?: 0.36f,
        wallpaperPath = db.getSetting(LocalFileDatabase.SETTING_WALLPAPER_PATH, ""),
        wallpaperScale = WallpaperScale.fromString(db.getSetting(LocalFileDatabase.SETTING_WALLPAPER_SCALE, WallpaperScale.Crop.name)),
        contrastMode = ContrastMode.fromString(db.getSetting(LocalFileDatabase.SETTING_CONTRAST_MODE, ContrastMode.Auto.name))
    )

    fun save(db: LocalFileDatabase, prefs: ThemePreferences) {
        db.setSetting(LocalFileDatabase.SETTING_THEME_NAME, prefs.themeName.name)
        db.setSetting(LocalFileDatabase.SETTING_APP_STYLE, prefs.appStyle.name)
        db.setSetting(LocalFileDatabase.SETTING_SURFACE_ALPHA, prefs.surfaceAlpha.toString())
        db.setSetting(LocalFileDatabase.SETTING_BACKDROP_BLUR_DP, prefs.backdropBlurDp.toString())
        db.setSetting(LocalFileDatabase.SETTING_BACKDROP_DIM_ALPHA, prefs.backdropDimAlpha.toString())
        db.setSetting(LocalFileDatabase.SETTING_WALLPAPER_PATH, prefs.wallpaperPath)
        db.setSetting(LocalFileDatabase.SETTING_WALLPAPER_SCALE, prefs.wallpaperScale.name)
        db.setSetting(LocalFileDatabase.SETTING_CONTRAST_MODE, prefs.contrastMode.name)
    }

    /**
     * Copies a user-selected Gallery/SAF image into app-private theme storage so it persists
     * cleanly across app restarts even if temporary URI permissions expire.
     */
    fun importGalleryWallpaper(context: Context, db: LocalFileDatabase, uri: Uri): String? {
        val themeDir = File(context.applicationContext.filesDir, "themes").apply { mkdirs() }
        themeDir.listFiles()?.forEach { old ->
            if (old.name.startsWith("custom_bg_")) old.delete()
        }
        val dest = File(themeDir, "custom_bg_${System.currentTimeMillis()}.img")
        val copied = runCatching {
            context.applicationContext.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            true
        }.getOrDefault(false)
        if (!copied || !dest.isFile || dest.length() <= 0L) {
            dest.delete()
            return null
        }
        db.setSetting(LocalFileDatabase.SETTING_WALLPAPER_PATH, dest.absolutePath)
        return dest.absolutePath
    }

    fun clearWallpaper(context: Context, db: LocalFileDatabase) {
        File(context.applicationContext.filesDir, "themes").listFiles()?.forEach { old ->
            if (old.name.startsWith("custom_bg_")) old.delete()
        }
        db.setSetting(LocalFileDatabase.SETTING_WALLPAPER_PATH, "")
    }
}

private fun resolveEffectivePalette(
    prefs: ThemePreferences,
    systemDark: Boolean
): Pair<LavenderPalette, Boolean> {
    val pair = LavenderPalettes.forName(prefs.themeName)
    val isDark = when {
        prefs.contrastMode == ContrastMode.Dark -> true
        prefs.contrastMode == ContrastMode.Light -> false
        prefs.appStyle == AppStyle.Dark || prefs.appStyle == AppStyle.Night -> true
        prefs.appStyle == AppStyle.Light -> false
        prefs.appStyle == AppStyle.Transparent -> systemDark || prefs.hasWallpaper
        else -> systemDark
    }
    var p = if (isDark) pair.dark else pair.light
    if (prefs.appStyle == AppStyle.Night) {
        p = p.copy(
            background = Color(0xFF000000),
            surface = Color(0xFF000000),
            surfaceContainerLowest = Color(0xFF000000),
            surfaceContainerLow = Color(0xFF0A0A0C),
            surfaceContainer = Color(0xFF121215),
            surfaceContainerHigh = Color(0xFF1B1B1F),
            surfaceContainerHighest = Color(0xFF25252A)
        )
    }
    return p to isDark
}

private fun buildExtendedColors(
    palette: LavenderPalette,
    isDark: Boolean,
    isNight: Boolean,
    prefs: ThemePreferences
): NexoraExtendedColors {
    val glass = prefs.isGlassActive
    val alpha = if (glass) prefs.surfaceAlpha.coerceIn(0.15f, 0.95f) else 1f
    val highAlpha = if (glass) (prefs.surfaceAlpha + 0.12f).coerceIn(0.25f, 0.98f) else 1f
    val border = if (glass) {
        if (isDark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.12f)
    } else {
        palette.outlineVariant.copy(alpha = 0.65f)
    }

    return NexoraExtendedColors(
        palette = palette,
        isDark = isDark,
        isNight = isNight,
        isTransparent = prefs.appStyle == AppStyle.Transparent,
        hasWallpaper = prefs.hasWallpaper,
        cardSurface = if (glass) palette.surfaceContainerLow.copy(alpha = alpha) else palette.surfaceContainerLow,
        cardSurfaceElevated = if (glass) palette.surfaceContainerHigh.copy(alpha = highAlpha) else palette.surfaceContainerHigh,
        navBarSurface = if (glass) palette.surfaceContainer.copy(alpha = (alpha + 0.14f).coerceIn(0.40f, 0.96f)) else palette.surfaceContainer,
        hairlineBorder = border,
        success = if (isDark) Color(0xFF34D399) else Color(0xFF059669),
        successContainer = if (isDark) Color(0xFF12362A) else Color(0xFFD1FAE5),
        warning = if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706),
        warningContainer = if (isDark) Color(0xFF3B2E13) else Color(0xFFFEF3C7),
        danger = palette.error,
        dangerContainer = palette.errorContainer
    )
}

private fun toMaterialColorScheme(p: LavenderPalette, isDark: Boolean, glass: Boolean): ColorScheme {
    val bgColor = if (glass) Color.Transparent else p.background
    val surfColor = if (glass) Color.Transparent else p.surface
    return if (isDark) {
        darkColorScheme(
            primary = p.primary,
            onPrimary = p.onPrimary,
            primaryContainer = p.primaryContainer,
            onPrimaryContainer = p.onPrimaryContainer,
            secondary = p.secondary,
            onSecondary = p.onSecondary,
            secondaryContainer = p.secondaryContainer,
            onSecondaryContainer = p.onSecondaryContainer,
            tertiary = p.tertiary,
            tertiaryContainer = p.tertiaryContainer,
            onTertiaryContainer = p.onTertiaryContainer,
            error = p.error,
            onError = p.onError,
            errorContainer = p.errorContainer,
            onErrorContainer = p.onErrorContainer,
            background = bgColor,
            onBackground = p.onBackground,
            surface = surfColor,
            onSurface = p.onSurface,
            surfaceVariant = p.surfaceVariant,
            onSurfaceVariant = p.onSurfaceVariant,
            outline = p.outline,
            outlineVariant = p.outlineVariant,
            surfaceContainerLowest = p.surfaceContainerLowest,
            surfaceContainerLow = p.surfaceContainerLow,
            surfaceContainer = p.surfaceContainer,
            surfaceContainerHigh = p.surfaceContainerHigh,
            surfaceContainerHighest = p.surfaceContainerHighest
        )
    } else {
        lightColorScheme(
            primary = p.primary,
            onPrimary = p.onPrimary,
            primaryContainer = p.primaryContainer,
            onPrimaryContainer = p.onPrimaryContainer,
            secondary = p.secondary,
            onSecondary = p.onSecondary,
            secondaryContainer = p.secondaryContainer,
            onSecondaryContainer = p.onSecondaryContainer,
            tertiary = p.tertiary,
            tertiaryContainer = p.tertiaryContainer,
            onTertiaryContainer = p.onTertiaryContainer,
            error = p.error,
            onError = p.onError,
            errorContainer = p.errorContainer,
            onErrorContainer = p.onErrorContainer,
            background = bgColor,
            onBackground = p.onBackground,
            surface = surfColor,
            onSurface = p.onSurface,
            surfaceVariant = p.surfaceVariant,
            onSurfaceVariant = p.onSurfaceVariant,
            outline = p.outline,
            outlineVariant = p.outlineVariant,
            surfaceContainerLowest = p.surfaceContainerLowest,
            surfaceContainerLow = p.surfaceContainerLow,
            surfaceContainer = p.surfaceContainer,
            surfaceContainerHigh = p.surfaceContainerHigh,
            surfaceContainerHighest = p.surfaceContainerHighest
        )
    }
}

private val NexoraTypography = Typography(
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Normal),
    labelMedium = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp),
    labelSmall = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun NexoraCloudTheme(
    prefs: ThemePreferences,
    content: @Composable BoxScope.() -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val (palette, isDark) = resolveEffectivePalette(prefs, systemDark)
    val isNight = prefs.appStyle == AppStyle.Night
    val extended = buildExtendedColors(palette, isDark, isNight, prefs)
    val scheme = toMaterialColorScheme(palette, isDark, prefs.isGlassActive)

    CompositionLocalProvider(LocalNexoraColors provides extended) {
        MaterialTheme(
            colorScheme = scheme,
            typography = NexoraTypography
        ) {
            ThemeBackdropContainer(prefs = prefs, palette = palette, isDark = isDark) {
                content()
            }
        }
    }
}

@Composable
private fun ThemeBackdropContainer(
    prefs: ThemePreferences,
    palette: LavenderPalette,
    isDark: Boolean,
    content: @Composable BoxScope.() -> Unit
) {
    val wallpaperBitmap = rememberDecodedWallpaper(prefs.wallpaperPath)
    val scale = if (prefs.wallpaperScale == WallpaperScale.Crop) ContentScale.Crop else ContentScale.Fit

    Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
        if (wallpaperBitmap != null) {
            val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && prefs.backdropBlurDp > 0.5f) {
                Modifier.fillMaxSize().blur(prefs.backdropBlurDp.dp)
            } else {
                Modifier.fillMaxSize()
            }
            Image(
                bitmap = wallpaperBitmap,
                contentDescription = null,
                modifier = blurModifier,
                contentScale = scale
            )
            val scrimColor = if (isDark) Color.Black else Color.White
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scrimColor.copy(alpha = prefs.backdropDimAlpha.coerceIn(0f, 0.85f)))
            )
        } else if (prefs.appStyle == AppStyle.Transparent) {
            // Ambient glass backdrop when Transparent mode is chosen without a custom gallery wallpaper
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                palette.primaryContainer.copy(alpha = if (isDark) 0.55f else 0.72f),
                                palette.background,
                                palette.tertiaryContainer.copy(alpha = if (isDark) 0.45f else 0.65f)
                            )
                        )
                    )
            )
        }
        content()
    }
}

@Composable
private fun rememberDecodedWallpaper(path: String): ImageBitmap? {
    var decoded by remember(path) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(path) {
        decoded = if (path.isBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    val f = File(path)
                    if (!f.isFile) return@runCatching null
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(f.absolutePath, bounds)
                    var sample = 1
                    while (bounds.outWidth / sample > 1920 || bounds.outHeight / sample > 1920) {
                        sample *= 2
                    }
                    BitmapFactory.decodeFile(
                        f.absolutePath,
                        BitmapFactory.Options().apply { inSampleSize = sample }
                    )?.asImageBitmap()
                }.getOrNull()
            }
        }
    }
    return decoded
}
