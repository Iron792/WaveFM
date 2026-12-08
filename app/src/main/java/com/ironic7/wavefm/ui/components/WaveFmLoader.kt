package com.ironic7.wavefm.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Computes a crisp, dynamic container color for Expressive contained loaders that stays
 * harmonized with the active station accent across Light, Dark, and Pure AMOLED Black themes.
 */
@Composable
fun waveFmLoaderContainerColor(
    accentColor: Color,
    isDarkSurface: Boolean,
): Color {
    val baseSurface = if (isDarkSurface) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    return accentColor.copy(alpha = if (isDarkSurface) 0.20f else 0.16f).compositeOver(baseSurface)
}

/**
 * Lightweight uncontained Material 3 Expressive morphing loader.
 * Sized strictly to [size] to prevent any layout jump inside buttons or icon slots.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WaveFmLoader(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    contentDescription: String? = null,
) {
    val semanticModifier = if (contentDescription != null) {
        modifier.semantics { this.contentDescription = contentDescription }
    } else {
        modifier
    }
    LoadingIndicator(
        modifier = semanticModifier.size(size),
        color = color,
    )
}

/**
 * Material 3 Expressive ContainedLoadingIndicator synced to the active station accent palette,
 * with an optional centered status label for directory and on-demand state loading.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WaveFmContainedLoader(
    accentColor: Color,
    isDarkSurface: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    label: String? = null,
    containerColor: Color = waveFmLoaderContainerColor(accentColor, isDarkSurface),
    indicatorColor: Color = accentColor,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ContainedLoadingIndicator(
            modifier = Modifier.size(size),
            containerColor = containerColor,
            indicatorColor = indicatorColor,
        )
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
