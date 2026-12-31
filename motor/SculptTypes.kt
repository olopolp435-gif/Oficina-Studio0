package com.example.sculpt

enum class SculptBrush(val label: String) {
    DRAW("Draw"),
    SMOOTH("Smooth"),
    GRAB("Grab"),
    INFLATE("Inflate"),
    CLAY("Clay"),
    CLAY_STRIPS("Clay Strips"),
    CREASE("Crease"),
    FLATTEN("Flatten"),
    PINCH("Pinch"),
    SCRAPE("Scrape"),
    MASK("Mask"),
    TRIM("Cortar")
}

data class SculptSettings(
    val activeBrush: SculptBrush = SculptBrush.DRAW,
    val radius: Float = 0.55f,
    val strength: Float = 0.45f,
    val smoothness: Float = 0.6f,
    val useTouchPressure: Boolean = true,
    val symmetryX: Boolean = true,
    val invert: Boolean = false,
    val dyntopoEnabled: Boolean = false,
    val dyntopoDetail: Float = 0.28f,
    val voxelSize: Float = 0.24f,
    val maxTriangleBudget: Int = 14000
)
