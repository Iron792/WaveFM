package com.ironic7.wavefm.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ironic7.wavefm.R
import com.ironic7.wavefm.model.OfflineHardwareStatus
import com.ironic7.wavefm.ui.WaveFmViewModel
import com.ironic7.wavefm.ui.components.InlineVolumeSlider
import com.ironic7.wavefm.ui.components.WaveFmLoader
import com.ironic7.wavefm.ui.components.groupedCardShape
import com.ironic7.wavefm.ui.components.material3Scrollbar
import com.ironic7.wavefm.ui.icons.WaveFmIcons
import com.ironic7.wavefm.ui.theme.AppThemeMode
import com.ironic7.wavefm.ui.theme.FrequencyMonoLabelStyle
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    themeMode: AppThemeMode,
    amoledBlack: Boolean,
    dynamicColor: Boolean,
    selectedState: String,
    volumeFraction: Float,
    formattedSleepTimer: String?,
    accentColor: Color,
    isDarkSurface: Boolean,
    offlineStatus: OfflineHardwareStatus,
    isValidatingCustomStream: Boolean,
    onThemeModeSelected: (AppThemeMode) -> Unit,
    onAmoledBlackToggled: (Boolean) -> Unit,
    onDynamicColorToggled: (Boolean) -> Unit,
    onOpenStatePicker: () -> Unit,
    onVolumeChanged: (Float) -> Unit,
    onOpenSleepTimer: () -> Unit,
    onAddCustomStream: (String, String, () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var showThemeDialog by remember { mutableStateOf(false) }
    var customName by remember { mutableStateOf("") }
    var customUrl by remember { mutableStateOf("") }

    val isNameValid = customName.trim().isNotEmpty()
    val isUrlValid = WaveFmViewModel.isValidStreamUrl(customUrl)
    val showInlineUrlError = customUrl.isNotBlank() && !isUrlValid
    val canSubmitStream = isNameValid && isUrlValid
    val onAccentColor = remember(accentColor) {
        if (accentColor.luminance() > 0.42f) Color(0xFF101216) else Color.White
    }
    val switchColors = SwitchDefaults.colors(
        checkedThumbColor = onAccentColor,
        checkedTrackColor = accentColor,
    )
    val amoledToggleEnabled = themeMode != AppThemeMode.LIGHT
    val showDynamicColorRow = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val appearanceRowCount = if (showDynamicColorRow) 3 else 2
    val openThemeDialog = remember { { showThemeDialog = true } }

    val themeModeLabel = stringResource(
        when (themeMode) {
            AppThemeMode.SYSTEM -> R.string.theme_system
            AppThemeMode.LIGHT -> R.string.theme_light
            AppThemeMode.DARK -> R.string.theme_dark
        }
    )

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 620.dp)
                    .material3Scrollbar(
                        state = listState,
                        thumbColor = accentColor.copy(alpha = 0.65f),
                        enableScrubbing = true,
                    )
                    .testTag("settings_list"),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 8.dp,
                    bottom = 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                // Section 1: Appearance
                item(key = "header_appearance", contentType = "header") {
                    SettingsSectionHeader(
                        title = stringResource(R.string.settings_section_appearance),
                        accentColor = accentColor,
                        isFirst = true,
                    )
                }

                item(key = "row_theme_mode", contentType = "settings_group") {
                    SettingsClickableRow(
                        title = stringResource(R.string.settings_theme_mode),
                        subtitle = themeModeLabel,
                        shape = groupedCardShape(0, appearanceRowCount),
                        accentColor = accentColor,
                        trailingText = themeModeLabel,
                        onClick = openThemeDialog,
                        testTag = "theme_mode_picker_row",
                    )
                }

                item(key = "row_amoled_black", contentType = "settings_group") {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_amoled_title),
                        subtitle = stringResource(
                            if (amoledToggleEnabled) {
                                R.string.settings_amoled_subtitle
                            } else {
                                R.string.settings_amoled_light_note
                            }
                        ),
                        checked = amoledBlack,
                        enabled = amoledToggleEnabled,
                        shape = groupedCardShape(1, appearanceRowCount),
                        switchColors = switchColors,
                        onCheckedChange = onAmoledBlackToggled,
                        testTag = "amoled_black_switch",
                    )
                }

                if (showDynamicColorRow) {
                    item(key = "row_dynamic_color", contentType = "settings_group") {
                        SettingsSwitchRow(
                            title = stringResource(R.string.settings_dynamic_color_title),
                            subtitle = stringResource(R.string.settings_dynamic_color_subtitle),
                            checked = dynamicColor,
                            enabled = true,
                            shape = groupedCardShape(2, appearanceRowCount),
                            switchColors = switchColors,
                            onCheckedChange = onDynamicColorToggled,
                            testTag = "dynamic_color_switch",
                        )
                    }
                }

                // Section 2: Regional Radio
                item(key = "header_region", contentType = "header") {
                    SettingsSectionHeader(
                        title = stringResource(R.string.settings_section_region),
                        accentColor = accentColor,
                    )
                }

                item(key = "row_default_state", contentType = "settings_group") {
                    SettingsClickableRow(
                        title = stringResource(R.string.settings_region_title),
                        subtitle = stringResource(R.string.settings_region_subtitle),
                        shape = groupedCardShape(0, 1),
                        accentColor = accentColor,
                        trailingText = selectedState,
                        leadingIcon = WaveFmIcons.LocationPin,
                        onClick = onOpenStatePicker,
                        testTag = "settings_region_row",
                    )
                }

                // Section 3: Audio & Timer
                item(key = "header_audio", contentType = "header") {
                    SettingsSectionHeader(
                        title = stringResource(R.string.settings_section_audio),
                        accentColor = accentColor,
                    )
                }

                item(key = "row_volume", contentType = "settings_group") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = groupedCardShape(0, 2),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shadowElevation = 0.dp,
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_volume_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "${(volumeFraction * 100f).roundToInt()}%",
                                    style = FrequencyMonoLabelStyle,
                                    color = accentColor,
                                )
                            }
                            InlineVolumeSlider(
                                volumeFraction = volumeFraction,
                                accentColor = accentColor,
                                isDarkSurface = isDarkSurface,
                                onVolumeChanged = onVolumeChanged,
                            )
                        }
                    }
                }

                item(key = "row_sleep_timer", contentType = "settings_group") {
                    SettingsClickableRow(
                        title = stringResource(R.string.settings_sleep_timer_row_title),
                        subtitle = formattedSleepTimer?.let {
                            stringResource(R.string.sleep_timer_active_label, it)
                        } ?: stringResource(R.string.settings_sleep_timer_off_desc),
                        shape = groupedCardShape(1, 2),
                        accentColor = accentColor,
                        trailingText = formattedSleepTimer ?: stringResource(R.string.sleep_timer_off),
                        leadingIcon = WaveFmIcons.BedtimeMoon,
                        onClick = onOpenSleepTimer,
                        testTag = "settings_sleep_timer_row",
                    )
                }

                // Section 4: Custom Stream & Hardware
                item(key = "header_streams", contentType = "header") {
                    SettingsSectionHeader(
                        title = stringResource(R.string.settings_section_streams),
                        accentColor = accentColor,
                    )
                }

                item(key = "card_custom_stream", contentType = "settings_group") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = groupedCardShape(0, 2),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shadowElevation = 0.dp,
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = WaveFmIcons.StreamWaves,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = stringResource(R.string.custom_stream_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }

                            OutlinedTextField(
                                value = customName,
                                onValueChange = { customName = it },
                                enabled = !isValidatingCustomStream,
                                singleLine = true,
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.custom_stream_name_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    focusedBorderColor = accentColor,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                ),
                                textStyle = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("custom_stream_name_input"),
                            )

                            OutlinedTextField(
                                value = customUrl,
                                onValueChange = { customUrl = it },
                                enabled = !isValidatingCustomStream,
                                singleLine = true,
                                isError = showInlineUrlError,
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.custom_stream_url_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                supportingText = if (showInlineUrlError) {
                                    {
                                        Text(
                                            text = stringResource(R.string.custom_stream_invalid_url),
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                } else null,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    focusedBorderColor = accentColor,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                ),
                                textStyle = FrequencyMonoLabelStyle,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("custom_stream_url_input"),
                            )

                            FilledTonalButton(
                                onClick = {
                                    onAddCustomStream(customName, customUrl) {
                                        customName = ""
                                        customUrl = ""
                                    }
                                },
                                enabled = canSubmitStream && !isValidatingCustomStream,
                                shape = CircleShape,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = accentColor,
                                    contentColor = onAccentColor,
                                    disabledContainerColor = if (isValidatingCustomStream) {
                                        accentColor.copy(alpha = 0.85f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    disabledContentColor = if (isValidatingCustomStream) {
                                        onAccentColor
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    },
                                ),
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .heightIn(min = 42.dp)
                                    .testTag("custom_stream_submit_button"),
                            ) {
                                AnimatedContent(
                                    targetState = isValidatingCustomStream,
                                    transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(140)) },
                                    label = "custom_stream_submit_content",
                                ) { validating ->
                                    if (validating) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            WaveFmLoader(
                                                size = 20.dp,
                                                color = onAccentColor,
                                                contentDescription = stringResource(R.string.custom_stream_validating),
                                                modifier = Modifier.testTag("custom_stream_validating_loader"),
                                            )
                                            Text(
                                                text = stringResource(R.string.custom_stream_validating),
                                                style = MaterialTheme.typography.labelLarge,
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = stringResource(R.string.custom_stream_add_play),
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "card_hardware_diagnostics", contentType = "settings_group") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = groupedCardShape(1, 2),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shadowElevation = 0.dp,
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = WaveFmIcons.Headphones,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = stringResource(R.string.settings_hardware_info_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Text(
                                text = stringResource(
                                    if (offlineStatus.isHeadsetAntennaConnected) {
                                        R.string.settings_hardware_antenna_plugged
                                    } else {
                                        R.string.settings_hardware_antenna_unplugged
                                    }
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = stringResource(
                                    if (offlineStatus.isHardwareSupported) {
                                        R.string.settings_hardware_chip_available
                                    } else {
                                        R.string.settings_hardware_chip_unavailable
                                    }
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                item(key = "bottom_spacer", contentType = "spacer") {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    if (showThemeDialog) {
        ThemeSelectionDialog(
            currentMode = themeMode,
            accentColor = accentColor,
            onSelectMode = { mode ->
                onThemeModeSelected(mode)
                showThemeDialog = false
            },
            onDismiss = { showThemeDialog = false },
        )
    }
}

@Composable
private fun SettingsSectionHeader(
    title: String,
    accentColor: Color,
    isFirst: Boolean = false,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = accentColor,
        modifier = Modifier.padding(
            top = if (isFirst) 4.dp else 18.dp,
            bottom = 6.dp,
            start = 4.dp,
        ),
    )
}

@Composable
private fun SettingsClickableRow(
    title: String,
    subtitle: String,
    shape: RoundedCornerShape,
    accentColor: Color,
    trailingText: String,
    onClick: () -> Unit,
    testTag: String,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(shape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = accentColor.copy(alpha = 0.14f),
                    shadowElevation = 0.dp,
                ) {
                    Text(
                        text = trailingText,
                        style = MaterialTheme.typography.labelMedium,
                        color = accentColor,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Icon(
                    imageVector = WaveFmIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    shape: RoundedCornerShape,
    switchColors: androidx.compose.material3.SwitchColors,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.52f)
            .clip(shape)
            .clickable(enabled = enabled) { onCheckedChange(!checked) },
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = onCheckedChange,
                colors = switchColors,
                modifier = Modifier.testTag(testTag),
            )
        }
    }
}

@Composable
private fun ThemeSelectionDialog(
    currentMode: AppThemeMode,
    accentColor: Color,
    onSelectMode: (AppThemeMode) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = remember {
        listOf(
            Triple(AppThemeMode.SYSTEM, R.string.theme_system, R.string.settings_theme_system_desc),
            Triple(AppThemeMode.LIGHT, R.string.theme_light, R.string.settings_theme_light_desc),
            Triple(AppThemeMode.DARK, R.string.theme_dark, R.string.settings_theme_dark_desc),
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = stringResource(R.string.settings_theme_dialog_title),
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                options.forEach { (mode, titleRes, descRes) ->
                    val selected = currentMode == mode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(
                                role = Role.RadioButton,
                                onClick = { onSelectMode(mode) },
                            )
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .testTag("theme_mode_${mode.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = null,
                            colors = RadioButtonDefaults.colors(
                                selectedColor = accentColor,
                            ),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(titleRes),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(descRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("theme_dialog_cancel_button"),
            ) {
                Text(
                    text = stringResource(R.string.dialog_cancel),
                    color = accentColor,
                )
            }
        },
    )
}
