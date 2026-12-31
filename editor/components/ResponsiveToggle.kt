package com.example.editor.components

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.hardware.input.InputManager
import android.os.Build
import android.view.InputDevice
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBright
import com.example.ui.theme.InputBg
import com.example.ui.theme.PanelBorderLight
import com.example.ui.theme.TextPrimary

/**
 * Global toggle presentation mode shared across all screens, panels, and dialogs.
 * Null falls back to [rememberIsDesktopToggleMode] so previews and isolated hosts remain responsive.
 */
val LocalUseDesktopToggles = compositionLocalOf<Boolean?> { null }
val LocalUseDesktopWorkspace = compositionLocalOf<Boolean?> { null }

/**
 * Provides a single reactive source of truth for:
 * - toggle controls (square desktop checkboxes vs mobile switches)
 * - structural layout mode (multi-pane desktop workspace vs drawer/tabbed mobile workspace)
 */
@Composable
fun ProvideResponsiveToggleMode(content: @Composable () -> Unit) {
    val (isDesktopToggle, isDesktopWorkspace) = rememberResponsiveModes()
    CompositionLocalProvider(
        LocalUseDesktopToggles provides isDesktopToggle,
        LocalUseDesktopWorkspace provides isDesktopWorkspace
    ) {
        content()
    }
}

@Composable
fun useDesktopToggles(): Boolean {
    return LocalUseDesktopToggles.current ?: rememberResponsiveModes().first
}

/**
 * True on desktop computers, laptops, ChromeOS, DeX, devices with a physical mouse,
 * or tablets with enough real horizontal AND vertical space (>= 840dp × >= 520dp).
 * Phones in landscape (e.g., 914dp × 411dp) return false so they receive the dedicated
 * touch-optimized mobile drawer/tabbed layout instead of crammed desktop panes.
 */
@Composable
fun useDesktopWorkspace(): Boolean {
    return LocalUseDesktopWorkspace.current ?: rememberResponsiveModes().second
}

@Composable
fun rememberIsDesktopToggleMode(): Boolean {
    return rememberResponsiveModes().first
}

@Composable
private fun rememberResponsiveModes(): Pair<Boolean, Boolean> {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    var inputRevision by remember { mutableIntStateOf(0) }

    DisposableEffect(context) {
        val inputManager = context.getSystemService(Context.INPUT_SERVICE) as? InputManager
        val listener = object : InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) { inputRevision++ }
            override fun onInputDeviceRemoved(deviceId: Int) { inputRevision++ }
            override fun onInputDeviceChanged(deviceId: Int) { inputRevision++ }
        }
        inputManager?.registerInputDeviceListener(listener, null)
        onDispose {
            inputManager?.unregisterInputDeviceListener(listener)
        }
    }

    val isDesktopPlatform = remember(context) {
        val pm = context.packageManager
        val hasPc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            pm.hasSystemFeature(PackageManager.FEATURE_PC)
        } else {
            false
        }
        hasPc ||
            pm.hasSystemFeature("org.chromium.arc") ||
            pm.hasSystemFeature("org.chromium.arc.device_management")
    }

    val hasHardwareMouse = remember(inputRevision) {
        hasPhysicalMousePointer()
    }

    val uiModeType = configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
    val isDeskMode = uiModeType == Configuration.UI_MODE_TYPE_DESK
    val isNoTouch = configuration.touchscreen == Configuration.TOUCHSCREEN_NOTOUCH
    val isDesktopSignal = isDesktopPlatform || isDeskMode || isNoTouch || hasHardwareMouse
    // Width-based responsive breakpoint (Material 3 Expanded class >= 840dp) plus desktop signals.
    val isDesktopToggle = configuration.screenWidthDp >= 840 || isDesktopSignal
    // Full multi-pane desktop workspace activates on any wide landscape/desktop window (>= 840dp) or desktop signal.
    // Narrow portrait screens (< 840dp) keep the dedicated touch-first mobile drawer layout.
    val isDesktopWorkspace = configuration.screenWidthDp >= 840 || isDesktopSignal

    return isDesktopToggle to isDesktopWorkspace
}

private fun hasPhysicalMousePointer(): Boolean {
    return try {
        InputDevice.getDeviceIds().any { id ->
            val device = InputDevice.getDevice(id) ?: return@any false
            !device.isVirtual &&
                (device.sources and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE
        }
    } catch (_: Throwable) {
        false
    }
}

/**
 * Responsive boolean toggle control:
 * - Mobile: Material 3 [Switch] preserving the existing touch UI and styling.
 * - Desktop / Computer: Traditional square checkbox (blue fill with white check when checked,
 *   empty square when unchecked) clickable in a single click.
 */
@Composable
fun ResponsiveToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    checkedColor: Color = AccentBlue,
    checkedThumbColor: Color = Color.White,
    switchColors: SwitchColors? = null,
    checkboxSize: Dp = 18.dp
) {
    val isDesktop = useDesktopToggles()
    if (isDesktop) {
        DesktopCheckbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier,
            enabled = enabled,
            checkedColor = checkedColor,
            checkMarkColor = checkedThumbColor,
            boxSize = checkboxSize
        )
    } else {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = switchColors ?: SwitchDefaults.colors(
                checkedThumbColor = checkedThumbColor,
                checkedTrackColor = checkedColor
            ),
            modifier = modifier
        )
    }
}

/**
 * Responsive label + toggle row:
 * - Mobile: Preserves the existing horizontal label + [Switch] layout unchanged.
 * - Desktop / Computer: Places a square checkbox directly beside the option name so clicking
 *   either the box or the label toggles the same underlying state immediately.
 */
@Composable
fun ResponsiveToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    toggleModifier: Modifier = Modifier,
    enabled: Boolean = true,
    labelColor: Color = TextPrimary,
    labelFontSize: TextUnit = 10.sp,
    checkedColor: Color = AccentBlue,
    checkedThumbColor: Color = Color.White,
    switchColors: SwitchColors? = null,
    checkboxSize: Dp = 16.dp,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.SpaceBetween,
    spacedBy: Dp = 8.dp
) {
    val isDesktop = useDesktopToggles()
    if (isDesktop) {
        val interactionSource = remember { MutableInteractionSource() }
        val isHovered by interactionSource.collectIsHoveredAsState()
        val rowBg = if (isHovered && enabled) AccentBlue.copy(alpha = 0.08f) else Color.Transparent

        Row(
            modifier = modifier
                .clip(RoundedCornerShape(3.dp))
                .background(rowBg)
                .hoverable(interactionSource = interactionSource, enabled = enabled)
                .toggleable(
                    value = checked,
                    enabled = enabled,
                    role = Role.Checkbox,
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true, color = AccentBlueBright),
                    onValueChange = onCheckedChange
                )
                .padding(vertical = 2.dp, horizontal = 2.dp)
                .alpha(if (enabled) 1f else 0.5f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacedBy, Alignment.Start)
        ) {
            DesktopCheckboxBox(
                checked = checked,
                enabled = enabled,
                hovered = isHovered,
                checkedColor = checkedColor,
                checkMarkColor = checkedThumbColor,
                boxSize = checkboxSize
            )
            Text(
                text = label,
                color = labelColor,
                fontSize = labelFontSize
            )
        }
    } else {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (horizontalArrangement == Arrangement.SpaceBetween) {
                Arrangement.SpaceBetween
            } else {
                Arrangement.spacedBy(spacedBy)
            }
        ) {
            Text(
                text = label,
                color = labelColor,
                fontSize = labelFontSize
            )
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                colors = switchColors ?: SwitchDefaults.colors(
                    checkedThumbColor = checkedThumbColor,
                    checkedTrackColor = checkedColor
                ),
                modifier = toggleModifier
            )
        }
    }
}

/**
 * Standalone interactive square checkbox used on desktop/computer screens.
 */
@Composable
fun DesktopCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    checkedColor: Color = AccentBlue,
    checkMarkColor: Color = Color.White,
    boxSize: Dp = 18.dp
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = boxSize)
            .clip(RoundedCornerShape(2.dp))
            .hoverable(interactionSource = interactionSource, enabled = enabled)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Checkbox,
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = 16.dp, color = AccentBlueBright),
                onValueChange = onCheckedChange
            ),
        contentAlignment = Alignment.Center
    ) {
        DesktopCheckboxBox(
            checked = checked,
            enabled = enabled,
            hovered = isHovered,
            checkedColor = checkedColor,
            checkMarkColor = checkMarkColor,
            boxSize = boxSize
        )
    }
}

/**
 * Pure visual square checkbox box (shared across rows, standalone checkboxes, menus, and chips).
 */
@Composable
fun DesktopCheckboxBox(
    checked: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    hovered: Boolean = false,
    checkedColor: Color = AccentBlue,
    checkMarkColor: Color = Color.White,
    boxSize: Dp = 16.dp
) {
    val bgColor by animateColorAsState(
        targetValue = if (checked) checkedColor else InputBg,
        label = "checkbox_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            checked -> checkedColor
            hovered && enabled -> AccentBlueBright
            else -> PanelBorderLight
        },
        label = "checkbox_border"
    )

    Box(
        modifier = modifier
            .size(boxSize)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(2.dp))
            .background(bgColor)
            .border(BorderStroke(1.5.dp, borderColor), RoundedCornerShape(2.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            Icon(
                imageVector = BlenderIcons.Check,
                contentDescription = null,
                tint = checkMarkColor,
                modifier = Modifier.size(boxSize * 0.78f)
            )
        }
    }
}
