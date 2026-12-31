package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Strict gray-first technical 3D studio palette (Blender / Lucide inspired).
// Rule: UI chrome is exclusively shades of neutral gray. Blue is reserved ONLY
// for active, toggled-ON, or selected states.
val BgDeep = Color(0xFF1B1B1B)               // Outer frame / viewport base
val HeaderBg = Color(0xFF222222)             // Top workspace header bar
val ToolbarBg = Color(0xFF292929)            // Contextual sub-toolbar
val PanelSurface = Color(0xFF2D2D2D)         // Primary panels (Outliner / Properties / Rail)
val PanelSurfaceElevated = Color(0xFF383838) // Neutral buttons, cards, raised headers
val PanelSurfacePressed = Color(0xFF444444)  // Hover / pressed state
val PanelBorder = Color(0xFF171717)          // Outer panel seam
val PanelBorderLight = Color(0xFF464646)     // Crisp hairline control border
val PanelDivider = Color(0xFF3C3C3C)         // Internal panel divider

val ViewportBgTop = Color(0xFF323232)
val ViewportBgBottom = Color(0xFF202020)

// Reserved strictly for active / selected / ON states
val AccentBlue = Color(0xFF4772B3)           // Active tab, selected tool, checked/ON control
val AccentBlueBright = Color(0xFF6B9BE0)     // Active icon/text highlight on dark surfaces
val AccentBlueSoft = Color(0xFF2C4161)       // Subtle active container tint
val AccentBlueOutline = Color(0xFF7CA7E3)    // Focused/active hairline outline

// 3D viewport object selection accent (not for decorative UI buttons)
val SelectionOrange = Color(0xFFE87D0D)
val SelectionOrangeBright = Color(0xFFFFA033)
val SelectionOrangeSoft = Color(0xFF3A2914)

// 3D Coordinate Axes
val AxisRed = Color(0xFFE05252)
val AxisGreen = Color(0xFF49B862)
val AxisBlue = Color(0xFF4772B3)

// Neutral Gray Typography
val TextPrimary = Color(0xFFE6E6E6)
val TextSecondary = Color(0xFFA8A8A8)
val TextMuted = Color(0xFF767676)

// Neutral Inputs & Technical Node Surfaces
val InputBg = Color(0xFF212121)
val InputBorder = Color(0xFF484848)
val NodeBg = Color(0xFF2A2A2A)
val NodeHeaderGreen = Color(0xFF3E4D44)
val NodeHeaderRed = Color(0xFF4D3E3E)
val NodeHeaderBlue = Color(0xFF3A4654)
val NodeHeaderOrange = Color(0xFF4F463B)
val NodeHeaderPurple = Color(0xFF463E4F)
val SocketYellow = Color(0xFFB5B54A)
val SocketGray = Color(0xFF9A9A9A)
val SocketPurple = Color(0xFF7878B5)
val SocketGreen = Color(0xFF69A869)

// Semantic Status (kept restrained)
val StatusSuccess = Color(0xFF3D9970)
val StatusWarning = Color(0xFFD99536)
val StatusDanger = Color(0xFFD14F4F)
