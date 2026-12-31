package com.example.editor.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Unified Blender-inspired technical contour icon set.
 * All icons share a 24x24 grid, 1.6dp uniform stroke width, round caps/joins,
 * and balanced proportions so every toolbar, rail, Outliner, and Properties panel
 * looks like one cohesive professional 3D application.
 */
object BlenderIcons {
    private const val S = 1.65f
    private val ink = SolidColor(Color.White)

    private fun icon(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .path(
                stroke = ink,
                strokeLineWidth = S,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = block
            ).build()

    // --- Core Navigation & Menu ---
    val Menu: ImageVector by lazy {
        icon("B_Menu") {
            moveTo(4f, 7f); lineTo(20f, 7f)
            moveTo(4f, 12f); lineTo(20f, 12f)
            moveTo(4f, 17f); lineTo(20f, 17f)
        }
    }

    val Plus: ImageVector by lazy {
        icon("B_Plus") {
            moveTo(12f, 5f); lineTo(12f, 19f)
            moveTo(5f, 12f); lineTo(19f, 12f)
        }
    }

    val Close: ImageVector by lazy {
        icon("B_Close") {
            moveTo(6f, 6f); lineTo(18f, 18f)
            moveTo(18f, 6f); lineTo(6f, 18f)
        }
    }

    val ChevronDown: ImageVector by lazy {
        icon("B_ChevronDown") {
            moveTo(7f, 10f); lineTo(12f, 15f); lineTo(17f, 10f)
        }
    }

    val ChevronRight: ImageVector by lazy {
        icon("B_ChevronRight") {
            moveTo(10f, 7f); lineTo(15f, 12f); lineTo(10f, 17f)
        }
    }

    val ChevronUp: ImageVector by lazy {
        icon("B_ChevronUp") {
            moveTo(7f, 14f); lineTo(12f, 9f); lineTo(17f, 14f)
        }
    }

    val Undo: ImageVector by lazy {
        icon("B_Undo") {
            moveTo(8f, 7f); lineTo(4f, 11f); lineTo(8f, 15f)
            moveTo(4f, 11f); lineTo(15f, 11f)
            curveTo(18.5f, 11f, 20f, 13f, 20f, 15.5f)
            curveTo(20f, 17.5f, 18.5f, 19f, 16f, 19f)
        }
    }

    val Redo: ImageVector by lazy {
        icon("B_Redo") {
            moveTo(16f, 7f); lineTo(20f, 11f); lineTo(16f, 15f)
            moveTo(20f, 11f); lineTo(9f, 11f)
            curveTo(5.5f, 11f, 4f, 13f, 4f, 15.5f)
            curveTo(4f, 17.5f, 5.5f, 19f, 8f, 19f)
        }
    }

    val More: ImageVector by lazy {
        ImageVector.Builder("B_More", 24.dp, 24.dp, 24f, 24f)
            .path(fill = ink) {
                moveTo(6f, 10.6f); curveTo(6.77f, 10.6f, 7.4f, 11.23f, 7.4f, 12f)
                curveTo(7.4f, 12.77f, 6.77f, 13.4f, 6f, 13.4f)
                curveTo(5.23f, 13.4f, 4.6f, 12.77f, 4.6f, 12f)
                curveTo(4.6f, 11.23f, 5.23f, 10.6f, 6f, 10.6f); close()
                moveTo(12f, 10.6f); curveTo(12.77f, 10.6f, 13.4f, 11.23f, 13.4f, 12f)
                curveTo(13.4f, 12.77f, 12.77f, 13.4f, 12f, 13.4f)
                curveTo(11.23f, 13.4f, 10.6f, 12.77f, 10.6f, 12f)
                curveTo(10.6f, 11.23f, 11.23f, 10.6f, 12f, 10.6f); close()
                moveTo(18f, 10.6f); curveTo(18.77f, 10.6f, 19.4f, 11.23f, 19.4f, 12f)
                curveTo(19.4f, 12.77f, 18.77f, 13.4f, 18f, 13.4f)
                curveTo(17.23f, 13.4f, 16.6f, 12.77f, 16.6f, 12f)
                curveTo(16.6f, 11.23f, 17.23f, 10.6f, 18f, 10.6f); close()
            }.build()
    }

    // --- Left Tool Rail Icons (matching Blender T-Panel) ---
    val SelectBox: ImageVector by lazy {
        icon("B_SelectBox") {
            // Dashed selection box
            moveTo(5f, 8f); lineTo(5f, 5f); lineTo(8f, 5f)
            moveTo(11.5f, 5f); lineTo(13.5f, 5f)
            moveTo(17f, 5f); lineTo(19f, 5f); lineTo(19f, 8f)
            moveTo(5f, 11.5f); lineTo(5f, 13.5f)
            moveTo(5f, 17f); lineTo(5f, 19f); lineTo(8f, 19f)
            moveTo(11.5f, 19f); lineTo(13.5f, 19f)
            moveTo(19f, 11.5f); lineTo(19f, 13.5f)
            // Small cursor pointer bottom-right
            moveTo(13.5f, 13f); lineTo(13.5f, 20f); lineTo(15.8f, 17.8f); lineTo(19f, 18.2f); close()
        }
    }

    val Cursor3D: ImageVector by lazy {
        icon("B_Cursor3D") {
            // Circle
            moveTo(18f, 12f)
            curveTo(18f, 15.31f, 15.31f, 18f, 12f, 18f)
            curveTo(8.69f, 18f, 6f, 15.31f, 6f, 12f)
            curveTo(6f, 8.69f, 8.69f, 6f, 12f, 6f)
            curveTo(15.31f, 6f, 18f, 8.69f, 18f, 12f)
            // Crosshair lines extending outside circle
            moveTo(12f, 3f); lineTo(12f, 8.5f)
            moveTo(12f, 15.5f); lineTo(12f, 21f)
            moveTo(3f, 12f); lineTo(8.5f, 12f)
            moveTo(15.5f, 12f); lineTo(21f, 12f)
        }
    }

    val Move: ImageVector by lazy {
        icon("B_Move") {
            moveTo(12f, 3.5f); lineTo(12f, 20.5f)
            moveTo(3.5f, 12f); lineTo(20.5f, 12f)
            // Arrow heads
            moveTo(9.5f, 6f); lineTo(12f, 3.5f); lineTo(14.5f, 6f)
            moveTo(9.5f, 18f); lineTo(12f, 20.5f); lineTo(14.5f, 18f)
            moveTo(6f, 9.5f); lineTo(3.5f, 12f); lineTo(6f, 14.5f)
            moveTo(18f, 9.5f); lineTo(20.5f, 12f); lineTo(18f, 14.5f)
        }
    }

    val Rotate: ImageVector by lazy {
        icon("B_Rotate") {
            // Outer rotation ring
            moveTo(19.5f, 12f)
            curveTo(19.5f, 16.14f, 16.14f, 19.5f, 12f, 19.5f)
            curveTo(7.86f, 19.5f, 4.5f, 16.14f, 4.5f, 12f)
            curveTo(4.5f, 7.86f, 7.86f, 4.5f, 12f, 4.5f)
            curveTo(16.14f, 4.5f, 19.5f, 7.86f, 19.5f, 12f)
            // Tilted meridian ellipse
            moveTo(4.8f, 12f)
            curveTo(4.8f, 9.5f, 8f, 8f, 12f, 8f)
            curveTo(16f, 8f, 19.2f, 9.5f, 19.2f, 12f)
            curveTo(19.2f, 14.5f, 16f, 16f, 12f, 16f)
            curveTo(8f, 16f, 4.8f, 14.5f, 4.8f, 12f)
            // Center pivot
            moveTo(12f, 11.2f); lineTo(12f, 12.8f)
        }
    }

    val Scale: ImageVector by lazy {
        icon("B_Scale") {
            // Small inner box
            moveTo(5f, 12.5f); lineTo(11.5f, 12.5f); lineTo(11.5f, 19f); lineTo(5f, 19f); close()
            // Outer frame
            moveTo(5f, 9.5f); lineTo(5f, 5f); lineTo(19f, 5f); lineTo(19f, 19f); lineTo(14.5f, 19f)
            // Diagonal arrow
            moveTo(11.5f, 12.5f); lineTo(16.5f, 7.5f)
            moveTo(13.2f, 7.5f); lineTo(16.5f, 7.5f); lineTo(16.5f, 10.8f)
        }
    }

    val Transform: ImageVector by lazy {
        icon("B_Transform") {
            // Orbit arc
            moveTo(18f, 7.5f)
            curveTo(16.5f, 5.5f, 14.4f, 4.5f, 12f, 4.5f)
            curveTo(7.86f, 4.5f, 4.5f, 7.86f, 4.5f, 12f)
            curveTo(4.5f, 16.14f, 7.86f, 19.5f, 12f, 19.5f)
            curveTo(15.2f, 19.5f, 17.9f, 17.5f, 19f, 14.7f)
            // Axis arrows inside
            moveTo(12f, 12f); lineTo(12f, 7f)
            moveTo(10.5f, 8.5f); lineTo(12f, 7f); lineTo(13.5f, 8.5f)
            moveTo(12f, 12f); lineTo(17f, 12f)
            moveTo(15.5f, 10.5f); lineTo(17f, 12f); lineTo(15.5f, 13.5f)
            moveTo(12f, 12f); lineTo(8.5f, 15.5f)
        }
    }

    val Annotate: ImageVector by lazy {
        icon("B_Annotate") {
            moveTo(15.5f, 4.5f); lineTo(19.5f, 8.5f); lineTo(9f, 19f); lineTo(4.5f, 19.5f); lineTo(5f, 15f); close()
            moveTo(13f, 7f); lineTo(17f, 11f)
        }
    }

    val Measure: ImageVector by lazy {
        icon("B_Measure") {
            moveTo(4f, 16f)
            curveTo(4f, 11.58f, 7.58f, 8f, 12f, 8f)
            curveTo(16.42f, 8f, 20f, 11.58f, 20f, 16f)
            close()
            moveTo(8f, 16f); lineTo(8f, 14f)
            moveTo(12f, 16f); lineTo(12f, 12.5f)
            moveTo(16f, 16f); lineTo(16f, 14f)
        }
    }

    val AddCube: ImageVector by lazy {
        icon("B_AddCube") {
            moveTo(12f, 4f); lineTo(19f, 8f); lineTo(19f, 16f); lineTo(12f, 20f); lineTo(5f, 16f); lineTo(5f, 8f); close()
            moveTo(5f, 8f); lineTo(12f, 12f); lineTo(19f, 8f)
            moveTo(12f, 12f); lineTo(12f, 20f)
        }
    }

    // --- Context Bar & Viewport Overlays ---
    val ObjectMode: ImageVector by lazy {
        icon("B_ObjectMode") {
            moveTo(12f, 4f); lineTo(19f, 8f); lineTo(19f, 16f); lineTo(12f, 20f); lineTo(5f, 16f); lineTo(5f, 8f); close()
        }
    }

    val EditModeVertex: ImageVector by lazy {
        icon("B_EditVertex") {
            moveTo(5f, 5f); lineTo(19f, 5f); lineTo(19f, 19f); lineTo(5f, 19f); close()
            moveTo(5f, 5f); lineTo(6f, 6f)
            moveTo(19f, 5f); lineTo(18f, 6f)
            moveTo(5f, 19f); lineTo(6f, 18f)
            moveTo(19f, 19f); lineTo(18f, 18f)
        }
    }

    val EditModeEdge: ImageVector by lazy {
        icon("B_EditEdge") {
            moveTo(6f, 18f); lineTo(18f, 6f)
            moveTo(5f, 5f); lineTo(19f, 5f); lineTo(19f, 19f); lineTo(5f, 19f); close()
        }
    }

    val EditModeFace: ImageVector by lazy {
        icon("B_EditFace") {
            moveTo(5f, 5f); lineTo(19f, 5f); lineTo(19f, 19f); lineTo(5f, 19f); close()
            moveTo(9f, 9f); lineTo(15f, 9f); lineTo(15f, 15f); lineTo(9f, 15f); close()
        }
    }

    val OrientationGlobal: ImageVector by lazy {
        icon("B_Global") {
            moveTo(19f, 12f)
            curveTo(19f, 15.87f, 15.87f, 19f, 12f, 19f)
            curveTo(8.13f, 19f, 5f, 15.87f, 5f, 12f)
            curveTo(5f, 8.13f, 8.13f, 5f, 12f, 5f)
            curveTo(15.87f, 5f, 19f, 8.13f, 19f, 12f)
            moveTo(5f, 12f); lineTo(19f, 12f)
            moveTo(12f, 5f)
            curveTo(14.8f, 7.2f, 14.8f, 16.8f, 12f, 19f)
            moveTo(12f, 5f)
            curveTo(9.2f, 7.2f, 9.2f, 16.8f, 12f, 19f)
        }
    }

    val Pivot: ImageVector by lazy {
        icon("B_Pivot") {
            moveTo(12f, 4f); lineTo(12f, 8f)
            moveTo(12f, 16f); lineTo(12f, 20f)
            moveTo(4f, 12f); lineTo(8f, 12f)
            moveTo(16f, 12f); lineTo(20f, 12f)
            moveTo(15f, 12f)
            curveTo(15f, 13.66f, 13.66f, 15f, 12f, 15f)
            curveTo(10.34f, 15f, 9f, 13.66f, 9f, 12f)
            curveTo(9f, 10.34f, 10.34f, 9f, 12f, 9f)
            curveTo(13.66f, 9f, 15f, 10.34f, 15f, 12f)
        }
    }

    val Magnet: ImageVector by lazy {
        icon("B_Magnet") {
            moveTo(6f, 5f); lineTo(6f, 12f)
            curveTo(6f, 15.3f, 8.7f, 18f, 12f, 18f)
            curveTo(15.3f, 18f, 18f, 15.3f, 18f, 12f)
            lineTo(18f, 5f)
            moveTo(6f, 9f); lineTo(9.5f, 9f); lineTo(9.5f, 5f); lineTo(6f, 5f)
            moveTo(14.5f, 5f); lineTo(14.5f, 9f); lineTo(18f, 9f); lineTo(18f, 5f)
        }
    }

    val Proportional: ImageVector by lazy {
        icon("B_Proportional") {
            moveTo(4f, 17f)
            curveTo(7.5f, 17f, 9f, 7f, 12f, 7f)
            curveTo(15f, 7f, 16.5f, 17f, 20f, 17f)
            moveTo(12f, 17f); lineTo(12f, 19f)
        }
    }

    val Overlays: ImageVector by lazy {
        icon("B_Overlays") {
            moveTo(14f, 11f)
            curveTo(14f, 14.31f, 11.31f, 17f, 8f, 17f)
            curveTo(4.69f, 17f, 2f, 14.31f, 2f, 11f)
            curveTo(2f, 7.69f, 4.69f, 5f, 8f, 5f)
            curveTo(11.31f, 5f, 14f, 7.69f, 14f, 11f)
            moveTo(16f, 8f)
            curveTo(19.31f, 8f, 22f, 10.69f, 22f, 14f)
            curveTo(22f, 17.31f, 19.31f, 20f, 16f, 20f)
            curveTo(13.2f, 20f, 10.8f, 18.1f, 10.2f, 15.5f)
        }
    }

    val ShadingWire: ImageVector by lazy {
        icon("B_ShadingWire") {
            moveTo(19f, 12f)
            curveTo(19f, 15.87f, 15.87f, 19f, 12f, 19f)
            curveTo(8.13f, 19f, 5f, 15.87f, 5f, 12f)
            curveTo(5f, 8.13f, 8.13f, 5f, 12f, 5f)
            curveTo(15.87f, 5f, 19f, 8.13f, 19f, 12f)
            moveTo(5.5f, 10f); lineTo(18.5f, 10f)
            moveTo(5.5f, 14f); lineTo(18.5f, 14f)
            moveTo(10f, 5.5f); lineTo(10f, 18.5f)
            moveTo(14f, 5.5f); lineTo(14f, 18.5f)
        }
    }

    val ShadingSolid: ImageVector by lazy {
        ImageVector.Builder("B_ShadingSolid", 24.dp, 24.dp, 24f, 24f)
            .path(fill = SolidColor(Color(0xFFD0D0D0)), stroke = ink, strokeLineWidth = 1.2f) {
                moveTo(19f, 12f)
                curveTo(19f, 15.87f, 15.87f, 19f, 12f, 19f)
                curveTo(8.13f, 19f, 5f, 15.87f, 5f, 12f)
                curveTo(5f, 8.13f, 8.13f, 5f, 12f, 5f)
                curveTo(15.87f, 5f, 19f, 8.13f, 19f, 12f); close()
            }.build()
    }

    val ShadingMaterial: ImageVector by lazy {
        ImageVector.Builder("B_ShadingMaterial", 24.dp, 24.dp, 24f, 24f)
            .path(stroke = ink, strokeLineWidth = S) {
                moveTo(19f, 12f)
                curveTo(19f, 15.87f, 15.87f, 19f, 12f, 19f)
                curveTo(8.13f, 19f, 5f, 15.87f, 5f, 12f)
                curveTo(5f, 8.13f, 8.13f, 5f, 12f, 5f)
                curveTo(15.87f, 5f, 19f, 8.13f, 19f, 12f); close()
                moveTo(12f, 5f); lineTo(12f, 19f)
                moveTo(5f, 12f); lineTo(19f, 12f)
            }
            .path(fill = SolidColor(Color(0xFFD0D0D0))) {
                moveTo(12f, 5f); curveTo(15.87f, 5f, 19f, 8.13f, 19f, 12f); lineTo(12f, 12f); close()
                moveTo(12f, 19f); curveTo(8.13f, 19f, 5f, 15.87f, 5f, 12f); lineTo(12f, 12f); close()
            }.build()
    }

    val ShadingRendered: ImageVector by lazy {
        icon("B_ShadingRendered") {
            moveTo(19f, 12f)
            curveTo(19f, 15.87f, 15.87f, 19f, 12f, 19f)
            curveTo(8.13f, 19f, 5f, 15.87f, 5f, 12f)
            curveTo(5f, 8.13f, 8.13f, 5f, 12f, 5f)
            curveTo(15.87f, 5f, 19f, 8.13f, 19f, 12f)
            moveTo(12f, 12f); lineTo(16.5f, 7.5f)
            moveTo(11f, 8.5f); curveTo(10f, 8.5f, 9f, 9.5f, 9f, 10.5f)
        }
    }

    // --- Floating Viewport Controls ---
    val Zoom: ImageVector by lazy {
        icon("B_Zoom") {
            moveTo(15f, 10.5f)
            curveTo(15f, 12.99f, 12.99f, 15f, 10.5f, 15f)
            curveTo(8.01f, 15f, 6f, 12.99f, 6f, 10.5f)
            curveTo(6f, 8.01f, 8.01f, 6f, 10.5f, 6f)
            curveTo(12.99f, 6f, 15f, 8.01f, 15f, 10.5f)
            moveTo(14f, 14f); lineTo(19.5f, 19.5f)
        }
    }

    val PanHand: ImageVector by lazy {
        icon("B_PanHand") {
            moveTo(8f, 13f); lineTo(8f, 7.5f)
            moveTo(11f, 12f); lineTo(11f, 5f)
            moveTo(14f, 12f); lineTo(14f, 6f)
            moveTo(17f, 13f); lineTo(17f, 8.5f)
            moveTo(8f, 13f); curveTo(6.5f, 12f, 5f, 13.5f, 6.2f, 15.2f)
            lineTo(9.5f, 19f); lineTo(15.5f, 19f); lineTo(17f, 15.5f); lineTo(17f, 13f)
        }
    }

    val Camera: ImageVector by lazy {
        icon("B_Camera") {
            moveTo(4f, 8f); lineTo(15f, 8f); lineTo(15f, 17f); lineTo(4f, 17f); close()
            moveTo(15f, 11f); lineTo(20f, 8.5f); lineTo(20f, 16.5f); lineTo(15f, 14f)
        }
    }

    val Grid: ImageVector by lazy {
        icon("B_Grid") {
            moveTo(4f, 4f); lineTo(20f, 4f); lineTo(20f, 20f); lineTo(4f, 20f); close()
            moveTo(4f, 9.33f); lineTo(20f, 9.33f)
            moveTo(4f, 14.66f); lineTo(20f, 14.66f)
            moveTo(9.33f, 4f); lineTo(9.33f, 20f)
            moveTo(14.66f, 4f); lineTo(14.66f, 20f)
        }
    }

    val FrameObject: ImageVector by lazy {
        icon("B_FrameObject") {
            moveTo(4f, 8f); lineTo(4f, 4f); lineTo(8f, 4f)
            moveTo(16f, 4f); lineTo(20f, 4f); lineTo(20f, 8f)
            moveTo(20f, 16f); lineTo(20f, 20f); lineTo(16f, 20f)
            moveTo(8f, 20f); lineTo(4f, 20f); lineTo(4f, 16f)
            moveTo(12f, 8.5f); lineTo(15f, 10.2f); lineTo(15f, 13.8f); lineTo(12f, 15.5f); lineTo(9f, 13.8f); lineTo(9f, 10.2f); close()
        }
    }

    // --- Outliner & Properties Category Icons ---
    val Collection: ImageVector by lazy {
        icon("B_Collection") {
            moveTo(3f, 7f); lineTo(3f, 19f); lineTo(21f, 19f); lineTo(21f, 9f); lineTo(11f, 9f); lineTo(9f, 7f); close()
        }
    }

    val MeshTriangle: ImageVector by lazy {
        icon("B_MeshTriangle") {
            moveTo(12f, 5f); lineTo(20f, 18f); lineTo(4f, 18f); close()
        }
    }

    val Light: ImageVector by lazy {
        icon("B_Light") {
            moveTo(12f, 8f)
            curveTo(14.21f, 8f, 16f, 9.79f, 16f, 12f)
            curveTo(16f, 14.21f, 14.21f, 16f, 12f, 16f)
            curveTo(9.79f, 16f, 8f, 14.21f, 8f, 12f)
            curveTo(8f, 9.79f, 9.79f, 8f, 12f, 8f)
            moveTo(12f, 3f); lineTo(12f, 5.5f)
            moveTo(12f, 18.5f); lineTo(12f, 21f)
            moveTo(3f, 12f); lineTo(5.5f, 12f)
            moveTo(18.5f, 12f); lineTo(21f, 12f)
            moveTo(5.6f, 5.6f); lineTo(7.4f, 7.4f)
            moveTo(16.6f, 16.6f); lineTo(18.4f, 18.4f)
            moveTo(18.4f, 5.6f); lineTo(16.6f, 7.4f)
            moveTo(7.4f, 16.6f); lineTo(5.6f, 18.4f)
        }
    }

    val EyeOpen: ImageVector by lazy {
        icon("B_EyeOpen") {
            moveTo(3f, 12f); curveTo(6f, 6.5f, 18f, 6.5f, 21f, 12f)
            curveTo(18f, 17.5f, 6f, 17.5f, 3f, 12f)
            moveTo(14.5f, 12f)
            curveTo(14.5f, 13.38f, 13.38f, 14.5f, 12f, 14.5f)
            curveTo(10.62f, 14.5f, 9.5f, 13.38f, 9.5f, 12f)
            curveTo(9.5f, 10.62f, 10.62f, 9.5f, 12f, 9.5f)
            curveTo(13.38f, 9.5f, 14.5f, 10.62f, 14.5f, 12f)
        }
    }

    val EyeClosed: ImageVector by lazy {
        icon("B_EyeClosed") {
            moveTo(4f, 13f); curveTo(7f, 17f, 17f, 17f, 20f, 13f)
            moveTo(4f, 4f); lineTo(20f, 20f)
        }
    }

    val Lock: ImageVector by lazy {
        icon("B_Lock") {
            moveTo(6f, 11f); lineTo(18f, 11f); lineTo(18f, 20f); lineTo(6f, 20f); close()
            moveTo(8.5f, 11f); lineTo(8.5f, 7.5f)
            curveTo(8.5f, 5.57f, 10.07f, 4f, 12f, 4f)
            curveTo(13.93f, 4f, 15.5f, 5.57f, 15.5f, 7.5f)
            lineTo(15.5f, 11f)
        }
    }

    val Unlock: ImageVector by lazy {
        icon("B_Unlock") {
            moveTo(6f, 11f); lineTo(18f, 11f); lineTo(18f, 20f); lineTo(6f, 20f); close()
            moveTo(8.5f, 11f); lineTo(8.5f, 7.5f)
            curveTo(8.5f, 5.57f, 10.07f, 4f, 12f, 4f)
            curveTo(13.5f, 4f, 14.8f, 4.9f, 15.3f, 6.2f)
        }
    }

    val ModifierWrench: ImageVector by lazy {
        icon("B_Wrench") {
            moveTo(14.7f, 6.3f)
            curveTo(13.5f, 7.5f, 13.5f, 9.4f, 14.4f, 10.6f)
            lineTo(6.2f, 18.8f)
            curveTo(5.6f, 19.4f, 4.6f, 19.4f, 4f, 18.8f)
            curveTo(3.4f, 18.2f, 3.4f, 17.2f, 4f, 16.6f)
            lineTo(12.2f, 8.4f)
            curveTo(13.4f, 9.3f, 15.3f, 9.3f, 16.5f, 8.1f)
            lineTo(18.5f, 6.1f)
            curveTo(19.3f, 7.6f, 19f, 9.6f, 17.6f, 11f)
            moveTo(14.7f, 6.3f); lineTo(16.7f, 4.3f)
        }
    }

    val ObjectProp: ImageVector by lazy {
        icon("B_ObjectProp") {
            moveTo(5f, 8f); lineTo(5f, 5f); lineTo(8f, 5f)
            moveTo(16f, 5f); lineTo(19f, 5f); lineTo(19f, 8f)
            moveTo(19f, 16f); lineTo(19f, 19f); lineTo(16f, 19f)
            moveTo(8f, 19f); lineTo(5f, 19f); lineTo(5f, 16f)
            moveTo(9f, 9f); lineTo(15f, 9f); lineTo(15f, 15f); lineTo(9f, 15f); close()
        }
    }

    val MaterialGlobe: ImageVector by lazy {
        icon("B_MaterialGlobe") {
            moveTo(19f, 12f)
            curveTo(19f, 15.87f, 15.87f, 19f, 12f, 19f)
            curveTo(8.13f, 19f, 5f, 15.87f, 5f, 12f)
            curveTo(5f, 8.13f, 8.13f, 5f, 12f, 5f)
            curveTo(15.87f, 5f, 19f, 8.13f, 19f, 12f)
            moveTo(5.3f, 10f); lineTo(18.7f, 10f)
            moveTo(5.3f, 14f); lineTo(18.7f, 14f)
            moveTo(12f, 5f); lineTo(12f, 19f)
        }
    }

    val Constraints: ImageVector by lazy {
        icon("B_Constraints") {
            moveTo(9f, 15f); lineTo(6f, 18f)
            curveTo(4.9f, 19.1f, 3.9f, 18.1f, 5f, 17f)
            lineTo(8f, 14f)
            moveTo(15f, 9f); lineTo(18f, 6f)
            curveTo(19.1f, 4.9f, 20.1f, 5.9f, 19f, 7f)
            lineTo(16f, 10f)
            moveTo(9.5f, 14.5f); lineTo(14.5f, 9.5f)
        }
    }

    val RenderSettings: ImageVector by lazy {
        icon("B_RenderSettings") {
            moveTo(4f, 6f); lineTo(20f, 6f); lineTo(20f, 18f); lineTo(4f, 18f); close()
            moveTo(8f, 14f); lineTo(11f, 10.5f); lineTo(13.5f, 13f); lineTo(16f, 10f); lineTo(18.5f, 14f)
        }
    }

    val Trash: ImageVector by lazy {
        icon("B_Trash") {
            moveTo(5f, 7f); lineTo(19f, 7f)
            moveTo(9f, 7f); lineTo(9f, 4.5f); lineTo(15f, 4.5f); lineTo(15f, 7f)
            moveTo(7f, 7f); lineTo(8f, 19.5f); lineTo(16f, 19.5f); lineTo(17f, 7f)
            moveTo(10.5f, 11f); lineTo(10.5f, 16f)
            moveTo(13.5f, 11f); lineTo(13.5f, 16f)
        }
    }

    val Copy: ImageVector by lazy {
        icon("B_Copy") {
            moveTo(9f, 9f); lineTo(19f, 9f); lineTo(19f, 19f); lineTo(9f, 19f); close()
            moveTo(5f, 15f); lineTo(5f, 5f); lineTo(15f, 5f)
        }
    }

    val Rename: ImageVector by lazy {
        icon("B_Rename") {
            moveTo(4f, 17f); lineTo(20f, 17f)
            moveTo(14f, 5f); lineTo(17.5f, 8.5f); lineTo(9.5f, 16.5f); lineTo(6f, 16.5f); lineTo(6f, 13f); close()
        }
    }

    val Settings: ImageVector by lazy {
        icon("B_Settings") {
            // Crisp outer gear silhouette + inner hub ring (unmistakably Settings/Preferences)
            moveTo(12f, 8.8f)
            curveTo(13.77f, 8.8f, 15.2f, 10.23f, 15.2f, 12f)
            curveTo(15.2f, 13.77f, 13.77f, 15.2f, 12f, 15.2f)
            curveTo(10.23f, 15.2f, 8.8f, 13.77f, 8.8f, 12f)
            curveTo(8.8f, 10.23f, 10.23f, 8.8f, 12f, 8.8f); close()
            // 8 gear teeth around radius ~8.5
            moveTo(10.6f, 3.2f); lineTo(13.4f, 3.2f); lineTo(13.9f, 5.5f)
            lineTo(15.6f, 6.2f); lineTo(17.6f, 4.9f); lineTo(19.6f, 6.9f)
            lineTo(18.3f, 8.9f); lineTo(19.0f, 10.6f); lineTo(21.2f, 11.1f)
            lineTo(21.2f, 13.9f); lineTo(19.0f, 14.4f); lineTo(18.3f, 16.1f)
            lineTo(19.6f, 18.1f); lineTo(17.6f, 20.1f); lineTo(15.6f, 18.8f)
            lineTo(13.9f, 19.5f); lineTo(13.4f, 21.6f); lineTo(10.6f, 21.6f)
            lineTo(10.1f, 19.5f); lineTo(8.4f, 18.8f); lineTo(6.4f, 20.1f)
            lineTo(4.4f, 18.1f); lineTo(5.7f, 16.1f); lineTo(5.0f, 14.4f)
            lineTo(2.8f, 13.9f); lineTo(2.8f, 11.1f); lineTo(5.0f, 10.6f)
            lineTo(5.7f, 8.9f); lineTo(4.4f, 6.9f); lineTo(6.4f, 4.9f)
            lineTo(8.4f, 6.2f); lineTo(10.1f, 5.5f); close()
        }
    }

    val Search: ImageVector by lazy {
        icon("B_Search") {
            moveTo(15.5f, 11f)
            curveTo(15.5f, 13.49f, 13.49f, 15.5f, 11f, 15.5f)
            curveTo(8.51f, 15.5f, 6.5f, 13.49f, 6.5f, 11f)
            curveTo(6.5f, 8.51f, 8.51f, 6.5f, 11f, 6.5f)
            curveTo(13.49f, 6.5f, 15.5f, 8.51f, 15.5f, 11f)
            moveTo(14.3f, 14.3f); lineTo(19.5f, 19.5f)
        }
    }

    val PanelToggle: ImageVector by lazy {
        icon("B_PanelToggle") {
            moveTo(4f, 5f); lineTo(20f, 5f); lineTo(20f, 19f); lineTo(4f, 19f); close()
            moveTo(14f, 5f); lineTo(14f, 19f)
        }
    }

    // --- Animation Controls (used ONLY in AnimationScreen) ---
    val Play: ImageVector by lazy {
        icon("B_Play") {
            moveTo(7f, 5f); lineTo(19f, 12f); lineTo(7f, 19f); close()
        }
    }

    val Pause: ImageVector by lazy {
        icon("B_Pause") {
            moveTo(7.5f, 5f); lineTo(7.5f, 19f)
            moveTo(16.5f, 5f); lineTo(16.5f, 19f)
        }
    }

    val SkipStart: ImageVector by lazy {
        icon("B_SkipStart") {
            moveTo(6f, 5f); lineTo(6f, 19f)
            moveTo(18f, 5f); lineTo(9f, 12f); lineTo(18f, 19f); close()
        }
    }

    val SkipEnd: ImageVector by lazy {
        icon("B_SkipEnd") {
            moveTo(18f, 5f); lineTo(18f, 19f)
            moveTo(6f, 5f); lineTo(15f, 12f); lineTo(6f, 19f); close()
        }
    }

    val StepBack: ImageVector by lazy {
        icon("B_StepBack") {
            moveTo(16f, 6f); lineTo(8f, 12f); lineTo(16f, 18f); close()
        }
    }

    val StepForward: ImageVector by lazy {
        icon("B_StepForward") {
            moveTo(8f, 6f); lineTo(16f, 12f); lineTo(8f, 18f); close()
        }
    }

    val KeyframeDiamond: ImageVector by lazy {
        icon("B_Keyframe") {
            moveTo(12f, 5f); lineTo(19f, 12f); lineTo(12f, 19f); lineTo(5f, 12f); close()
        }
    }

    val CurveEditor: ImageVector by lazy {
        icon("B_Curve") {
            moveTo(4f, 18f); lineTo(20f, 18f)
            moveTo(5f, 16f); curveTo(9f, 16f, 11f, 6f, 19f, 6f)
        }
    }

    // --- Modeling / Sculpt / UV / Texture / Node Icons ---
    val Extrude: ImageVector by lazy {
        icon("B_Extrude") {
            moveTo(6f, 13f); lineTo(12f, 10f); lineTo(18f, 13f); lineTo(12f, 16f); close()
            moveTo(6f, 13f); lineTo(6f, 18f); lineTo(12f, 21f); lineTo(18f, 18f); lineTo(18f, 13f)
            moveTo(12f, 10f); lineTo(12f, 3.5f)
            moveTo(9f, 6.5f); lineTo(12f, 3.5f); lineTo(15f, 6.5f)
        }
    }

    val Inset: ImageVector by lazy {
        icon("B_Inset") {
            moveTo(4f, 4f); lineTo(20f, 4f); lineTo(20f, 20f); lineTo(4f, 20f); close()
            moveTo(8.5f, 8.5f); lineTo(15.5f, 8.5f); lineTo(15.5f, 15.5f); lineTo(8.5f, 15.5f); close()
        }
    }

    val Bevel: ImageVector by lazy {
        icon("B_Bevel") {
            moveTo(4f, 14f); lineTo(10f, 4f); lineTo(20f, 4f); lineTo(20f, 20f); lineTo(4f, 20f); close()
            moveTo(4f, 14f); lineTo(10f, 10f); lineTo(10f, 4f)
        }
    }

    val LoopCut: ImageVector by lazy {
        icon("B_LoopCut") {
            moveTo(5f, 5f); lineTo(19f, 5f); lineTo(19f, 19f); lineTo(5f, 19f); close()
            moveTo(12f, 5f); lineTo(12f, 19f)
        }
    }

    val Subdivide: ImageVector by lazy {
        icon("B_Subdivide") {
            moveTo(4f, 4f); lineTo(20f, 4f); lineTo(20f, 20f); lineTo(4f, 20f); close()
            moveTo(12f, 4f); lineTo(12f, 20f)
            moveTo(4f, 12f); lineTo(20f, 12f)
        }
    }

    val Mirror: ImageVector by lazy {
        icon("B_Mirror") {
            moveTo(12f, 4f); lineTo(12f, 20f)
            moveTo(9f, 7f); lineTo(4f, 12f); lineTo(9f, 17f); close()
            moveTo(15f, 7f); lineTo(20f, 12f); lineTo(15f, 17f); close()
        }
    }

    val Brush: ImageVector by lazy {
        icon("B_Brush") {
            moveTo(18f, 4f); lineTo(20f, 6f); lineTo(12f, 14f); lineTo(10f, 12f); close()
            moveTo(10f, 12f); curveTo(7f, 12f, 5f, 14f, 5f, 17f)
            curveTo(5f, 18.8f, 4f, 19.5f, 4f, 19.5f)
            curveTo(8f, 19.5f, 12f, 18f, 12f, 14f)
        }
    }

    val Smooth: ImageVector by lazy {
        icon("B_Smooth") {
            moveTo(4f, 15f)
            curveTo(7f, 9f, 11f, 9f, 13f, 13f)
            curveTo(15f, 17f, 18f, 15f, 20f, 9f)
        }
    }

    val NodeGraph: ImageVector by lazy {
        icon("B_NodeGraph") {
            moveTo(3f, 6f); lineTo(9f, 6f); lineTo(9f, 11f); lineTo(3f, 11f); close()
            moveTo(15f, 13f); lineTo(21f, 13f); lineTo(21f, 18f); lineTo(15f, 18f); close()
            moveTo(9f, 8.5f); curveTo(12f, 8.5f, 12f, 15.5f, 15f, 15.5f)
        }
    }

    val ImageIcon: ImageVector by lazy {
        icon("B_Image") {
            moveTo(4f, 5f); lineTo(20f, 5f); lineTo(20f, 19f); lineTo(4f, 19f); close()
            moveTo(4f, 16f); lineTo(9f, 11f); lineTo(13.5f, 15f); lineTo(16.5f, 12f); lineTo(20f, 16f)
            moveTo(15.5f, 8.5f); curveTo(15.5f, 9.33f, 14.83f, 10f, 14f, 10f)
            curveTo(13.17f, 10f, 12.5f, 9.33f, 12.5f, 8.5f)
            curveTo(12.5f, 7.67f, 13.17f, 7f, 14f, 7f)
            curveTo(14.83f, 7f, 15.5f, 7.67f, 15.5f, 8.5f)
        }
    }

    val Download: ImageVector by lazy {
        icon("B_Download") {
            moveTo(12f, 4f); lineTo(12f, 15f)
            moveTo(7.5f, 10.5f); lineTo(12f, 15f); lineTo(16.5f, 10.5f)
            moveTo(5f, 19f); lineTo(19f, 19f)
        }
    }

    val Check: ImageVector by lazy {
        icon("B_Check") {
            moveTo(5f, 12.5f); lineTo(10f, 17.5f); lineTo(19f, 7f)
        }
    }

    val Layers: ImageVector by lazy {
        icon("B_Layers") {
            moveTo(12f, 4f); lineTo(20f, 8.5f); lineTo(12f, 13f); lineTo(4f, 8.5f); close()
            moveTo(4f, 12.5f); lineTo(12f, 17f); lineTo(20f, 12.5f)
            moveTo(4f, 16.5f); lineTo(12f, 21f); lineTo(20f, 16.5f)
        }
    }

    val History: ImageVector by lazy {
        icon("B_History") {
            moveTo(4f, 12f)
            curveTo(4f, 7.58f, 7.58f, 4f, 12f, 4f)
            curveTo(16.42f, 4f, 20f, 7.58f, 20f, 12f)
            curveTo(20f, 16.42f, 16.42f, 20f, 12f, 20f)
            curveTo(9.1f, 20f, 6.56f, 18.46f, 5.15f, 16.15f)
            moveTo(4f, 7.5f); lineTo(4f, 12f); lineTo(8.5f, 12f)
            moveTo(12f, 8f); lineTo(12f, 12f); lineTo(15f, 13.8f)
        }
    }

    val Restore: ImageVector by lazy {
        icon("B_Restore") {
            moveTo(5f, 12f)
            curveTo(5f, 8.13f, 8.13f, 5f, 12f, 5f)
            curveTo(15.87f, 5f, 19f, 8.13f, 19f, 12f)
            curveTo(19f, 15.87f, 15.87f, 19f, 12f, 19f)
            moveTo(5f, 7.5f); lineTo(5f, 12f); lineTo(9.5f, 12f)
        }
    }

    val Save: ImageVector by lazy {
        icon("B_Save") {
            moveTo(5f, 4f); lineTo(16f, 4f); lineTo(20f, 8f); lineTo(20f, 20f); lineTo(5f, 20f); close()
            moveTo(8f, 4f); lineTo(8f, 9f); lineTo(15f, 9f); lineTo(15f, 4f)
            moveTo(8f, 20f); lineTo(8f, 14f); lineTo(17f, 14f); lineTo(17f, 20f)
        }
    }

    val FolderOpen: ImageVector by lazy {
        icon("B_FolderOpen") {
            moveTo(3.5f, 7f); lineTo(9f, 7f); lineTo(11f, 9.5f); lineTo(20.5f, 9.5f)
            lineTo(20.5f, 18.5f); lineTo(3.5f, 18.5f); close()
        }
    }

    val Upload: ImageVector by lazy {
        icon("B_Upload") {
            moveTo(12f, 15f); lineTo(12f, 4f)
            moveTo(7.5f, 8.5f); lineTo(12f, 4f); lineTo(16.5f, 8.5f)
            moveTo(5f, 19f); lineTo(19f, 19f)
        }
    }

    val Loop: ImageVector by lazy {
        icon("B_Loop") {
            moveTo(17f, 5f); lineTo(20f, 8f); lineTo(17f, 11f)
            moveTo(4f, 11f); curveTo(4f, 9.3f, 5.3f, 8f, 7f, 8f); lineTo(20f, 8f)
            moveTo(7f, 19f); lineTo(4f, 16f); lineTo(7f, 13f)
            moveTo(20f, 13f); curveTo(20f, 14.7f, 18.7f, 16f, 17f, 16f); lineTo(4f, 16f)
        }
    }

    val Sliders: ImageVector by lazy {
        icon("B_Sliders") {
            moveTo(4f, 7f); lineTo(10f, 7f)
            moveTo(14f, 7f); lineTo(20f, 7f)
            moveTo(10f, 5f); lineTo(14f, 5f); lineTo(14f, 9f); lineTo(10f, 9f); close()
            moveTo(4f, 17f); lineTo(8f, 17f)
            moveTo(12f, 17f); lineTo(20f, 17f)
            moveTo(8f, 15f); lineTo(12f, 15f); lineTo(12f, 19f); lineTo(8f, 19f); close()
            moveTo(4f, 12f); lineTo(14f, 12f)
            moveTo(18f, 12f); lineTo(20f, 12f)
            moveTo(14f, 10f); lineTo(18f, 10f); lineTo(18f, 14f); lineTo(14f, 14f); close()
        }
    }

    val Hub: ImageVector by lazy {
        icon("B_Hub") {
            moveTo(12f, 9f); curveTo(13.66f, 9f, 15f, 10.34f, 15f, 12f)
            curveTo(15f, 13.66f, 13.66f, 15f, 12f, 15f)
            curveTo(10.34f, 15f, 9f, 13.66f, 9f, 12f)
            curveTo(9f, 10.34f, 10.34f, 9f, 12f, 9f); close()
            moveTo(12f, 4f); lineTo(12f, 9f)
            moveTo(12f, 15f); lineTo(12f, 20f)
            moveTo(4.5f, 7.5f); lineTo(9.4f, 10.5f)
            moveTo(14.6f, 13.5f); lineTo(19.5f, 16.5f)
            moveTo(19.5f, 7.5f); lineTo(14.6f, 10.5f)
            moveTo(9.4f, 13.5f); lineTo(4.5f, 16.5f)
        }
    }

    val Film: ImageVector by lazy {
        icon("B_Film") {
            moveTo(4f, 5f); lineTo(20f, 5f); lineTo(20f, 19f); lineTo(4f, 19f); close()
            moveTo(8f, 5f); lineTo(8f, 19f)
            moveTo(16f, 5f); lineTo(16f, 19f)
            moveTo(4f, 12f); lineTo(20f, 12f)
        }
    }

    val Shield: ImageVector by lazy {
        icon("B_Shield") {
            moveTo(12f, 3.5f); lineTo(19f, 6.5f); lineTo(19f, 12f)
            curveTo(19f, 16.2f, 15.9f, 19.3f, 12f, 20.5f)
            curveTo(8.1f, 19.3f, 5f, 16.2f, 5f, 12f)
            lineTo(5f, 6.5f); close()
        }
    }

    val Refresh: ImageVector by lazy {
        icon("B_Refresh") {
            moveTo(19f, 12f)
            curveTo(19f, 15.87f, 15.87f, 19f, 12f, 19f)
            curveTo(8.13f, 19f, 5f, 15.87f, 5f, 12f)
            curveTo(5f, 8.13f, 8.13f, 5f, 12f, 5f)
            curveTo(14.4f, 5f, 16.52f, 6.2f, 17.8f, 8.05f)
            moveTo(18f, 4.5f); lineTo(18f, 8.3f); lineTo(14.2f, 8.3f)
        }
    }

    val Home: ImageVector by lazy {
        icon("B_Home") {
            moveTo(4f, 11f); lineTo(12f, 4.5f); lineTo(20f, 11f)
            moveTo(6f, 10f); lineTo(6f, 19.5f); lineTo(18f, 19.5f); lineTo(18f, 10f)
            moveTo(10f, 19.5f); lineTo(10f, 14f); lineTo(14f, 14f); lineTo(14f, 19.5f)
        }
    }

    val ArrowBack: ImageVector by lazy {
        icon("B_ArrowBack") {
            moveTo(19f, 12f); lineTo(5f, 12f)
            moveTo(11f, 6f); lineTo(5f, 12f); lineTo(11f, 18f)
        }
    }

    val Maximize: ImageVector by lazy {
        icon("B_Maximize") {
            moveTo(4f, 9f); lineTo(4f, 4f); lineTo(9f, 4f)
            moveTo(15f, 4f); lineTo(20f, 4f); lineTo(20f, 9f)
            moveTo(20f, 15f); lineTo(20f, 20f); lineTo(15f, 20f)
            moveTo(9f, 20f); lineTo(4f, 20f); lineTo(4f, 15f)
        }
    }

    val Minimize: ImageVector by lazy {
        icon("B_Minimize") {
            moveTo(9f, 4f); lineTo(9f, 9f); lineTo(4f, 9f)
            moveTo(15f, 4f); lineTo(15f, 9f); lineTo(20f, 9f)
            moveTo(20f, 15f); lineTo(15f, 15f); lineTo(15f, 20f)
            moveTo(4f, 15f); lineTo(9f, 15f); lineTo(9f, 20f)
        }
    }

    val Keyboard: ImageVector by lazy {
        icon("B_Keyboard") {
            moveTo(3f, 6f); lineTo(21f, 6f); lineTo(21f, 18f); lineTo(3f, 18f); close()
            moveTo(6.5f, 10f); lineTo(7.5f, 10f)
            moveTo(10.5f, 10f); lineTo(11.5f, 10f)
            moveTo(14.5f, 10f); lineTo(15.5f, 10f)
            moveTo(17.5f, 10f); lineTo(18f, 10f)
            moveTo(7f, 14f); lineTo(17f, 14f)
        }
    }

    val Palette: ImageVector by lazy {
        icon("B_Palette") {
            moveTo(12f, 4f)
            curveTo(16.42f, 4f, 20f, 7.13f, 20f, 11f)
            curveTo(20f, 13.5f, 18.2f, 14.5f, 16f, 14.5f)
            lineTo(14.5f, 14.5f)
            curveTo(13.4f, 14.5f, 12.8f, 15.2f, 13.2f, 16.5f)
            curveTo(13.5f, 17.5f, 13.2f, 20f, 11.2f, 20f)
            curveTo(6.8f, 20f, 4f, 16.42f, 4f, 12f)
            curveTo(4f, 7.58f, 7.58f, 4f, 12f, 4f)
            moveTo(8f, 10f); lineTo(8.1f, 10f)
            moveTo(11.5f, 7.8f); lineTo(11.6f, 7.8f)
            moveTo(15.5f, 9.5f); lineTo(15.6f, 9.5f)
        }
    }

    val Info: ImageVector by lazy {
        icon("B_Info") {
            moveTo(19f, 12f)
            curveTo(19f, 15.87f, 15.87f, 19f, 12f, 19f)
            curveTo(8.13f, 19f, 5f, 15.87f, 5f, 12f)
            curveTo(5f, 8.13f, 8.13f, 5f, 12f, 5f)
            curveTo(15.87f, 5f, 19f, 8.13f, 19f, 12f)
            moveTo(12f, 11f); lineTo(12f, 16f)
            moveTo(12f, 8f); lineTo(12f, 8.2f)
        }
    }

    val PersonRig: ImageVector by lazy {
        icon("B_PersonRig") {
            moveTo(14.2f, 6.2f)
            curveTo(14.2f, 7.42f, 13.22f, 8.4f, 12f, 8.4f)
            curveTo(10.78f, 8.4f, 9.8f, 7.42f, 9.8f, 6.2f)
            curveTo(9.8f, 4.98f, 10.78f, 4f, 12f, 4f)
            curveTo(13.22f, 4f, 14.2f, 4.98f, 14.2f, 6.2f)
            moveTo(7f, 10.5f); lineTo(17f, 10.5f)
            moveTo(12f, 8.5f); lineTo(12f, 15f)
            moveTo(12f, 15f); lineTo(8.5f, 20f)
            moveTo(12f, 15f); lineTo(15.5f, 20f)
        }
    }
}


