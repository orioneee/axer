package io.github.orioneee.internal.presentation.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.plex_mono_medium
import io.github.orioneee.axer.generated.resources.plex_mono_regular
import io.github.orioneee.axer.generated.resources.plex_mono_semibold
import io.github.orioneee.axer.generated.resources.plex_sans_medium
import io.github.orioneee.axer.generated.resources.plex_sans_regular
import io.github.orioneee.axer.generated.resources.plex_sans_semibold
import org.jetbrains.compose.resources.Font

/*
 * Axer design system.
 *
 * Axer is a traffic/log inspector, so the UI reads like an instrument, not a
 * marketing page: dense rows separated by hairlines, quiet graphite neutrals,
 * and color only where it carries meaning (status, slowness, unread, selection).
 * The orange accent continues the one used by the request inspector.
 */

/** Color tokens. Use these instead of raw colors or Material roles in new UI. */
@Immutable
internal data class AxerPalette(
    /** Behind panels: split-pane gutters, empty detail panes. */
    val canvas: Color,
    /** Panels, lists, toolbars. */
    val surface: Color,
    /** Inputs, code blocks, hover/pressed fills on surface. */
    val surfaceRaised: Color,
    /** Hairlines between rows and around controls. */
    val line: Color,
    /** Borders that must stay visible (focus-less inputs, dividers between panes). */
    val lineStrong: Color,
    /** Primary text. */
    val ink: Color,
    /** Secondary text: hosts, descriptions, idle controls. */
    val inkMuted: Color,
    /** Tertiary text: timestamps, placeholders, idle meters. */
    val inkFaint: Color,
    /** Selection, unread, active filters, focus. Never decoration. */
    val accent: Color,
    /** Accent fill behind selected content. */
    val accentSoft: Color,
    val onAccent: Color,
    /** 2xx. */
    val success: Color,
    /** 3xx. */
    val redirect: Color,
    /** Slow requests. */
    val warning: Color,
    /** 4xx/5xx, network failures, destructive actions. */
    val danger: Color,
    val isDark: Boolean,
)

internal object AxerPalettes {
    val Light = AxerPalette(
        canvas = Color(0xFFF4F5F7),
        surface = Color(0xFFFFFFFF),
        surfaceRaised = Color(0xFFF0F2F5),
        line = Color(0xFFE6E8EC),
        lineStrong = Color(0xFFCDD2DA),
        ink = Color(0xFF16181D),
        inkMuted = Color(0xFF5B6270),
        inkFaint = Color(0xFF8C93A0),
        accent = Color(0xFFE95224),
        accentSoft = Color(0xFFFDEEE9),
        onAccent = Color(0xFFFFFFFF),
        success = Color(0xFF087D3D),
        redirect = Color(0xFF2F64C9),
        warning = Color(0xFFB25F00),
        danger = Color(0xFFCC2F27),
        isDark = false,
    )

    val Dark = AxerPalette(
        canvas = Color(0xFF15171B),
        surface = Color(0xFF1B1E23),
        surfaceRaised = Color(0xFF24282F),
        line = Color(0xFF2B3038),
        lineStrong = Color(0xFF3A404B),
        ink = Color(0xFFE8EAEE),
        inkMuted = Color(0xFFA3AAB6),
        inkFaint = Color(0xFF707784),
        accent = Color(0xFFFF906E),
        accentSoft = Color(0xFF31282A),
        onAccent = Color(0xFF1B1E23),
        success = Color(0xFF80E4A1),
        redirect = Color(0xFF8FB3FF),
        warning = Color(0xFFF2B266),
        danger = Color(0xFFFF8D85),
        isDark = true,
    )
}

/** Type tokens: IBM Plex Sans for interface text, IBM Plex Mono for protocol literals and code. */
@Immutable
internal data class AxerType(
    /** Empty-state and dialog titles. 17/24 SemiBold. */
    val heading: TextStyle,
    /** Toolbar titles. 15/20 SemiBold. */
    val title: TextStyle,
    /** Primary row text (URLs, names). 13/18. */
    val body: TextStyle,
    /** Primary row text that needs attention (unread). 13/18 Medium. */
    val bodyStrong: TextStyle,
    /** Secondary row text (hosts). 12/16. */
    val meta: TextStyle,
    /** Numbers that sit in columns (times, durations, counts): tabular figures. 12/16. */
    val numeric: TextStyle,
    /** Buttons, filter tokens. 12/16 Medium. */
    val label: TextStyle,
    /** Navigation labels and badges. 11/14 Medium. */
    val caption: TextStyle,
    /** HTTP methods and status codes. Mono 12/18 SemiBold, same line box as [body]. */
    val protocol: TextStyle,
    /** Code and snippets. Mono 12/18. */
    val code: TextStyle,
)

internal object AxerSpace {
    val xxs = 2.dp
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

/** Radius by hierarchy: small controls, inputs/blocks, containers. */
internal object AxerRadius {
    val s = 6.dp
    val m = 8.dp
    val l = 12.dp
}

internal val LocalAxerPalette = compositionLocalOf { AxerPalettes.Light }
internal val LocalAxerType = staticCompositionLocalOf {
    axerType(sans = FontFamily.Default, mono = FontFamily.Monospace)
}

/** Entry point for design tokens: `AxerDesign.colors.ink`, `AxerDesign.type.body`. */
internal object AxerDesign {
    val colors: AxerPalette
        @Composable @ReadOnlyComposable get() = LocalAxerPalette.current

    val type: AxerType
        @Composable @ReadOnlyComposable get() = LocalAxerType.current
}

internal class AxerFonts(val sans: FontFamily, val mono: FontFamily)

@Composable
internal fun rememberAxerFonts(): AxerFonts {
    val sansRegular = Font(Res.font.plex_sans_regular, FontWeight.Normal)
    val sansMedium = Font(Res.font.plex_sans_medium, FontWeight.Medium)
    val sansSemiBold = Font(Res.font.plex_sans_semibold, FontWeight.SemiBold)
    val monoRegular = Font(Res.font.plex_mono_regular, FontWeight.Normal)
    val monoMedium = Font(Res.font.plex_mono_medium, FontWeight.Medium)
    val monoSemiBold = Font(Res.font.plex_mono_semibold, FontWeight.SemiBold)
    return remember(sansRegular, sansMedium, sansSemiBold, monoRegular, monoMedium, monoSemiBold) {
        AxerFonts(
            sans = FontFamily(sansRegular, sansMedium, sansSemiBold),
            mono = FontFamily(monoRegular, monoMedium, monoSemiBold),
        )
    }
}

private val centeredLine = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None,
)

internal fun axerType(sans: FontFamily, mono: FontFamily): AxerType {
    val body = TextStyle(
        fontFamily = sans,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        lineHeightStyle = centeredLine,
    )
    val meta = TextStyle(
        fontFamily = sans,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        lineHeightStyle = centeredLine,
    )
    return AxerType(
        heading = TextStyle(
            fontFamily = sans,
            fontWeight = FontWeight.SemiBold,
            fontSize = 17.sp,
            lineHeight = 24.sp,
            letterSpacing = (-0.2).sp,
        ),
        title = TextStyle(
            fontFamily = sans,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            letterSpacing = (-0.1).sp,
            lineHeightStyle = centeredLine,
        ),
        body = body,
        bodyStrong = body.copy(fontWeight = FontWeight.Medium),
        meta = meta,
        numeric = meta.copy(fontFeatureSettings = "tnum"),
        label = meta.copy(fontWeight = FontWeight.Medium),
        caption = meta.copy(fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp),
        protocol = TextStyle(
            fontFamily = mono,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            lineHeightStyle = centeredLine,
        ),
        code = TextStyle(
            fontFamily = mono,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 18.sp,
        ),
    )
}

/** Same type family for screens that still use Material text styles. */
internal fun materialTypography(sans: FontFamily): Typography {
    val t = Typography()
    fun TextStyle.plex() = copy(fontFamily = sans)
    return Typography(
        displayLarge = t.displayLarge.plex(),
        displayMedium = t.displayMedium.plex(),
        displaySmall = t.displaySmall.plex(),
        headlineLarge = t.headlineLarge.plex(),
        headlineMedium = t.headlineMedium.plex(),
        // Dialog titles: sized like the rest of the tool, not like a phone app.
        headlineSmall = t.titleLarge.plex().copy(
            fontSize = 17.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.SemiBold,
        ),
        titleLarge = t.titleLarge.plex(),
        titleMedium = t.titleMedium.plex(),
        titleSmall = t.titleSmall.plex(),
        bodyLarge = t.bodyLarge.plex(),
        bodyMedium = t.bodyMedium.plex(),
        bodySmall = t.bodySmall.plex(),
        labelLarge = t.labelLarge.plex(),
        labelMedium = t.labelMedium.plex(),
        labelSmall = t.labelSmall.plex(),
    )
}

/** Material roles derived from the palette, so screens not yet redesigned stay coherent. */
internal fun AxerPalette.toMaterialColorScheme(): ColorScheme {
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    val dangerSoft = danger.copy(alpha = if (isDark) 0.18f else 0.10f).compositeOver(surface)
    return base.copy(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = accentSoft,
        onPrimaryContainer = ink,
        inversePrimary = accent,
        secondary = inkMuted,
        onSecondary = surface,
        secondaryContainer = surfaceRaised,
        onSecondaryContainer = ink,
        tertiary = redirect,
        onTertiary = surface,
        tertiaryContainer = surfaceRaised,
        onTertiaryContainer = ink,
        error = danger,
        onError = surface,
        errorContainer = dangerSoft,
        onErrorContainer = danger,
        background = canvas,
        onBackground = ink,
        surface = surface,
        onSurface = ink,
        surfaceVariant = surfaceRaised,
        onSurfaceVariant = inkMuted,
        surfaceTint = surface,
        inverseSurface = ink,
        inverseOnSurface = surface,
        outline = lineStrong,
        outlineVariant = line,
        surfaceBright = surface,
        surfaceDim = canvas,
        surfaceContainerLowest = surface,
        surfaceContainerLow = surface,
        surfaceContainer = canvas,
        surfaceContainerHigh = surfaceRaised,
        surfaceContainerHighest = surfaceRaised,
    )
}

/** Animates theme switches so the design tokens move together with the Material scheme. */
@Composable
internal fun animatePalette(target: AxerPalette): AxerPalette {
    val spec = spring<Color>(stiffness = Spring.StiffnessMediumLow)

    @Composable
    fun Color.animated(label: String) = animateColorAsState(this, spec, label = label).value

    return AxerPalette(
        canvas = target.canvas.animated("canvas"),
        surface = target.surface.animated("surface"),
        surfaceRaised = target.surfaceRaised.animated("surfaceRaised"),
        line = target.line.animated("line"),
        lineStrong = target.lineStrong.animated("lineStrong"),
        ink = target.ink.animated("ink"),
        inkMuted = target.inkMuted.animated("inkMuted"),
        inkFaint = target.inkFaint.animated("inkFaint"),
        accent = target.accent.animated("accent"),
        accentSoft = target.accentSoft.animated("accentSoft"),
        onAccent = target.onAccent.animated("onAccent"),
        success = target.success.animated("success"),
        redirect = target.redirect.animated("redirect"),
        warning = target.warning.animated("warning"),
        danger = target.danger.animated("danger"),
        isDark = target.isDark,
    )
}
