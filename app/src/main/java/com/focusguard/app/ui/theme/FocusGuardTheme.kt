@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.focusguard.app

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.*
import kotlinx.coroutines.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter


private val dayColors = lightColorScheme(
    primary = Color(0xFF006D60), onPrimary = Color.White,
    primaryContainer = Color(0xFFC4F2E3), onPrimaryContainer = Color(0xFF00483F),
    secondary = Color(0xFF506184), secondaryContainer = Color(0xFFDFE8FB), onSecondaryContainer = Color(0xFF20314F),
    tertiary = Color(0xFFAD521E), background = Color(0xFFF6F8F5), surface = Color.White,
    onBackground = Color(0xFF162923), onSurface = Color(0xFF162923), onSurfaceVariant = Color(0xFF50635D),
    surfaceVariant = Color(0xFFECF1ED), surfaceContainerLow = Color(0xFFF2F6F2),
    outline = Color(0xFF667972), outlineVariant = Color(0xFFDDE6E0)
)
private val nightColors = darkColorScheme(
    primary = Color(0xFF78DBC3), onPrimary = Color(0xFF00382E),
    primaryContainer = Color(0xFF124D43), onPrimaryContainer = Color(0xFFB8F4E5),
    secondary = Color(0xFFB6C8F3), secondaryContainer = Color(0xFF34405F), onSecondaryContainer = Color(0xFFE0E9FF),
    tertiary = Color(0xFFFFB381), background = Color(0xFF101715), surface = Color(0xFF192320),
    onBackground = Color(0xFFE7F0EA), onSurface = Color(0xFFE7F0EA), onSurfaceVariant = Color(0xFFB3C6BE),
    surfaceVariant = Color(0xFF27332F), surfaceContainerLow = Color(0xFF17201C),
    outline = Color(0xFF849A8F), outlineVariant = Color(0xFF33443F)
)
private val font = Typography().run {
    copy(headlineLarge = headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.45).sp),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
        bodyMedium = bodyMedium.copy(lineHeight = 21.sp))
}
object Space {
    val small = 8.dp
    val gap = 16.dp
    val edge = 20.dp
    val shape = RoundedCornerShape(22.dp)
}
@Composable
fun FocusGuardTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) nightColors else dayColors, typography = font, content = content)
}
